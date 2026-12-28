package io.github.langqi99.aeallpattern.compat;

import appeng.api.config.Setting;
import appeng.api.config.YesNo;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.util.IConfigManager;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * ExtendedAE Plus Smart Doubling for aggregate children.
 *
 * <p>EAP only scales {@link AEProcessingPattern}s, but a provider holding an aggregate publishes
 * {@link AggregatePatternDetails} wrappers, so they were always planned as many 1x crafts. The
 * expanded wrappers are cached and shared by every provider, so no per-pattern flag can carry the
 * setting. Instead, when the crafting plan is built, the setting is read from the providers that
 * actually hold the pattern and the crafts are split the way EAP splits its own patterns (same
 * provider limit, config limit and round-robin rules). EAP is reached through reflection, so it
 * stays optional. The names below exist since EAP 1.5.5; older versions simply plan 1x crafts.</p>
 */
public final class AggregateSmartDoubling {
    private static final Set<String> SUPPORTED_PROVIDERS = Set.of(
            "appeng.helpers.patternprovider.PatternProviderLogic",
            "net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic");
    private static final Setting<YesNo> SMART_DOUBLING;
    private static final Method GET_LIMIT;
    private static final Method COMPUTED_MUL;
    private static final IntSupplier CONFIG_MAX_MULTIPLIER;
    private static final BooleanSupplier CONFIG_ROUND_ROBIN;
    private static boolean failureLogged;

    static {
        Setting<YesNo> smartDoubling = null;
        Method getLimit = null;
        Method computedMul = null;
        IntSupplier maxMultiplier = null;
        BooleanSupplier roundRobin = null;
        try {
            Class<?> holder = Class.forName("com.extendedae_plus.api.smartDoubling.ISmartDoublingHolder");
            Class<?> scaler = Class.forName("com.extendedae_plus.util.smartDoubling.PatternScaler");
            getLimit = holder.getMethod("eap$getProviderSmartDoublingLimit");
            computedMul = scaler.getMethod("getComputedMul", IPatternDetails.class, int.class);
            Class<?> config = Class.forName("com.extendedae_plus.config.ModConfigs");
            maxMultiplier = (IntSupplier) config.getField("SMART_SCALING_MAX_MULTIPLIER").get(null);
            roundRobin = (BooleanSupplier) config.getField("PROVIDER_ROUND_ROBIN_ENABLE").get(null);
            smartDoubling = smartDoublingSetting();
        } catch (ReflectiveOperationException | ClassCastException | LinkageError absent) {
            // Without the setting, split() leaves every plan alone.
        }
        SMART_DOUBLING = smartDoubling;
        GET_LIMIT = getLimit;
        COMPUTED_MUL = computedMul;
        CONFIG_MAX_MULTIPLIER = maxMultiplier;
        CONFIG_ROUND_ROBIN = roundRobin;
    }

    private AggregateSmartDoubling() {
    }

    @SuppressWarnings("unchecked")
    private static Setting<YesNo> smartDoublingSetting() throws ReflectiveOperationException {
        return (Setting<YesNo>) Class.forName("com.extendedae_plus.api.config.EAPSettings")
                .getField("SMART_DOUBLING").get(null);
    }

    /** Returns {@code crafts} with Smart Doubling applied to every aggregate child that allows it. */
    public static Map<IPatternDetails, Long> split(Map<IPatternDetails, Long> crafts, IGrid grid) {
        if (SMART_DOUBLING == null || grid == null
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
                    || !GET_LIMIT.getDeclaringClass().isInstance(provider)
                    || !smartDoublingEnabled(provider)) {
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

    /** The button in the provider screen; Advanced AE's provider logic is a copy without a common type. */
    private static boolean smartDoublingEnabled(ICraftingProvider provider) throws ReflectiveOperationException {
        IConfigManager settings = provider instanceof PatternProviderLogic logic
                ? logic.getConfigManager()
                : (IConfigManager) provider.getClass().getMethod("getConfigManager").invoke(provider);
        return settings.hasSetting(SMART_DOUBLING) && settings.getSetting(SMART_DOUBLING) == YesNo.YES;
    }

    /** Same rules as EAP's CraftingSimulationStateMixin.buildCraftingPlan. */
    private static void splitCrafts(Map<IPatternDetails, Long> out, AggregatePatternDetails aggregate,
                                    long total, long perCraftLimit, int providerCount) {
        if (perCraftLimit <= 0) {
            perCraftLimit = CONFIG_MAX_MULTIPLIER.getAsInt();
        }
        if (perCraftLimit <= 0) {
            if (CONFIG_ROUND_ROBIN.getAsBoolean()) {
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

    private static void logFailure(Exception error) {
        if (!failureLogged) {
            failureLogged = true;
            AeAllPattern.LOGGER.warn("Could not apply ExtendedAE Plus Smart Doubling to an aggregate pattern", error);
        }
    }
}
