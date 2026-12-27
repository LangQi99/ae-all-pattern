package io.github.langqi99.aeallpattern.compat;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * ExtendedAE Plus Smart Doubling for aggregate children.
 *
 * <p>EAP only scales {@link AEProcessingPattern}s, but a provider holding an aggregate publishes
 * {@link AggregatePatternDetails} wrappers, so they were always planned as many 1x crafts. The
 * expanded wrappers are cached and shared by every provider, so no per-pattern flag can carry the
 * setting. Instead, when the crafting plan is built, the setting is read from the providers that
 * actually hold the pattern and the crafts are split the way EAP splits its own patterns (same
 * provider limit, config limit and round-robin rules). EAP is reached through reflection, so it
 * stays optional.</p>
 */
public final class AggregateSmartDoubling {
    private static final Set<String> SUPPORTED_PROVIDERS = Set.of(
            "appeng.helpers.patternprovider.PatternProviderLogic",
            "net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic");
    private static final Method GET_DOUBLING;
    private static final Method GET_LIMIT;
    private static final Method COMPUTED_MUL;
    private static final Field CONFIG_INSTANCE;
    private static final Field CONFIG_MAX_MULTIPLIER;
    private static final Field CONFIG_ROUND_ROBIN;
    private static boolean failureLogged;

    static {
        Method getDoubling = null;
        Method getLimit = null;
        Method computedMul = null;
        Field instance = null;
        Field maxMultiplier = null;
        Field roundRobin = null;
        try {
            Class<?> holder = Class.forName("com.extendedae_plus.api.smartDoubling.ISmartDoublingHolder");
            Class<?> scaler = Class.forName("com.extendedae_plus.util.smartDoubling.PatternScaler");
            getDoubling = holder.getMethod("eap$getSmartDoubling");
            getLimit = holder.getMethod("eap$getProviderSmartDoublingLimit");
            computedMul = scaler.getMethod("getComputedMul", AEProcessingPattern.class, int.class);
            Class<?> config = Class.forName("com.extendedae_plus.config.ModConfig");
            instance = config.getField("INSTANCE");
            maxMultiplier = config.getField("smartScalingMaxMultiplier");
            roundRobin = config.getField("providerRoundRobinEnable");
        } catch (ClassNotFoundException | NoSuchMethodException | NoSuchFieldException | LinkageError absent) {
            getDoubling = null;
        }
        GET_DOUBLING = getDoubling;
        GET_LIMIT = getLimit;
        COMPUTED_MUL = computedMul;
        CONFIG_INSTANCE = instance;
        CONFIG_MAX_MULTIPLIER = maxMultiplier;
        CONFIG_ROUND_ROBIN = roundRobin;
    }

    private AggregateSmartDoubling() {
    }

    /** Returns {@code crafts} with Smart Doubling applied to every aggregate child that allows it. */
    public static Map<IPatternDetails, Long> split(Map<IPatternDetails, Long> crafts, IGrid grid) {
        if (GET_DOUBLING == null || grid == null
                || !(grid.getCraftingService() instanceof CraftingService service)) {
            return crafts;
        }
        Map<IPatternDetails, Long> result = new LinkedHashMap<>();
        boolean changed = false;
        for (Map.Entry<IPatternDetails, Long> entry : crafts.entrySet()) {
            IPatternDetails details = entry.getKey();
            long total = entry.getValue();
            if (!(details instanceof AggregatePatternDetails aggregate) || total <= 1
                    || !(aggregate.delegate() instanceof AEProcessingPattern processing)
                    || reusesOutput(aggregate)) {
                result.merge(details, total, Long::sum);
                continue;
            }
            long limit;
            int providerCount;
            try {
                int[] state = providerState(service, aggregate, processing, total);
                if (state == null) {
                    result.merge(details, total, Long::sum);
                    continue;
                }
                limit = state[0];
                providerCount = state[1];
            } catch (ReflectiveOperationException | RuntimeException error) {
                logFailure(error);
                result.merge(details, total, Long::sum);
                continue;
            }
            changed = true;
            splitCrafts(result, aggregate, total, limit, providerCount);
        }
        return changed ? result : crafts;
    }

    /** A run may supply the next one's input. A single batch would require all seeds up front. */
    private static boolean reusesOutput(AggregatePatternDetails aggregate) {
        var outputs = aggregate.getOutputs();
        for (var input : aggregate.getInputs()) {
            for (var candidate : input.getPossibleInputs()) {
                if (candidate == null) continue;
                for (var output : outputs) {
                    if (output != null && output.what().equals(candidate.what())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * @return {limit per craft (0 = none), provider count}, or null when any provider holding the
     *         pattern does not allow scaling (or is not a provider whose pushPattern we unwrap)
     */
    private static int[] providerState(CraftingService service, AggregatePatternDetails aggregate,
                                       AEProcessingPattern processing, long total)
            throws ReflectiveOperationException {
        int count = 0;
        int limit = 0;
        for (ICraftingProvider provider : service.getProviders(aggregate)) {
            if (!SUPPORTED_PROVIDERS.contains(provider.getClass().getName())
                    || !GET_DOUBLING.getDeclaringClass().isInstance(provider)
                    || !(Boolean) GET_DOUBLING.invoke(provider)) {
                return null;
            }
            int computed = (Integer) COMPUTED_MUL.invoke(null, processing, (Integer) GET_LIMIT.invoke(provider));
            if (computed > 0) {
                limit = limit == 0 ? computed : Math.min(limit, computed);
            }
            if (count < total) {
                count++;
            }
        }
        return count == 0 ? null : new int[] {limit, count};
    }

    /** Same rules as EAP's CraftingSimulationStateMixin.buildCraftingPlan. */
    private static void splitCrafts(Map<IPatternDetails, Long> out, AggregatePatternDetails aggregate,
                                    long total, long perCraftLimit, int providerCount) {
        if (perCraftLimit <= 0) {
            perCraftLimit = configMaxMultiplier();
        }
        if (perCraftLimit <= 0) {
            if (configRoundRobin()) {
                providerCount = (int) Math.max(1, Math.min(providerCount, total));
                long base = total / providerCount;
                long remainder = total % providerCount;
                if (remainder > 0) {
                    out.merge(scaled(aggregate, base + 1), remainder, Long::sum);
                }
                if (providerCount - remainder > 0) {
                    out.merge(scaled(aggregate, base), providerCount - remainder, Long::sum);
                }
            } else {
                out.merge(scaled(aggregate, total), 1L, Long::sum);
            }
            return;
        }
        long full = total / perCraftLimit;
        long remainder = total % perCraftLimit;
        if (full > 0) {
            out.merge(scaled(aggregate, perCraftLimit), full, Long::sum);
        }
        if (remainder > 0) {
            out.merge(scaled(aggregate, remainder), 1L, Long::sum);
        }
    }

    /** A craft of one is the pattern itself, so plans and jobs keep the plain pattern there. */
    private static IPatternDetails scaled(AggregatePatternDetails aggregate, long multiplier) {
        return multiplier == 1 ? aggregate : new ScaledAggregatePatternDetails(aggregate, multiplier);
    }

    private static long configMaxMultiplier() {
        try {
            Object config = CONFIG_INSTANCE.get(null);
            return config == null ? 0 : CONFIG_MAX_MULTIPLIER.getInt(config);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return 0;
        }
    }

    private static boolean configRoundRobin() {
        try {
            Object config = CONFIG_INSTANCE.get(null);
            return config == null || CONFIG_ROUND_ROBIN.getBoolean(config);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return true;
        }
    }

    private static void logFailure(Exception error) {
        if (!failureLogged) {
            failureLogged = true;
            AeAllPattern.LOGGER.warn("Could not apply ExtendedAE Plus Smart Doubling to an aggregate pattern", error);
        }
    }
}
