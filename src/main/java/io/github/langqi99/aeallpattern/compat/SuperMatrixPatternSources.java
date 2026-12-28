package io.github.langqi99.aeallpattern.compat;

import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.util.Reflect;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Resolves the pattern inventories of an ExtendedAE Plus super assembler matrix cluster.
 *
 * <p>ExtendedAE Plus 1.6.1-f1 and 1.6.3 expose {@code InternalInventory[] getPatternInventories()};
 * older builds exposed {@code getPatternInventorySources()} returning objects with an
 * {@code inventory()} method. Everything is reflective because the addon is optional. Lives outside
 * the mixin package so the mixin may reference it at runtime.</p>
 */
public final class SuperMatrixPatternSources {
    private SuperMatrixPatternSources() {
    }

    /** Non-null pattern inventories of the cluster; throws if neither known API exists. */
    public static List<InternalInventory> inventories(Object cluster) throws ReflectiveOperationException {
        List<InternalInventory> result = new ArrayList<>();
        try {
            Object inventories = Reflect.invoke(cluster, "getPatternInventories");
            if (inventories == null) {
                // The new API exists but has nothing yet: an empty result, not a legacy lookup.
                return result;
            }
            if (inventories instanceof InternalInventory[] array) {
                for (InternalInventory inventory : array) {
                    if (inventory != null) {
                        result.add(inventory);
                    }
                }
                return result;
            }
        } catch (NoSuchMethodException ignored) {
            // fall through to the legacy API
        }
        Object sources = Reflect.invoke(cluster, "getPatternInventorySources");
        if (sources instanceof Iterable<?> iterable) {
            for (Object source : iterable) {
                if (Reflect.invoke(source, "inventory") instanceof InternalInventory inventory) {
                    result.add(inventory);
                }
            }
        }
        return result;
    }

    /**
     * True for the aggregate marker pattern. ExtendedAE Plus wraps every decoded slot in a strict
     * pattern whose {@code getDefinition()} delegates to the original, so the definition identifies
     * the marker even when wrapped.
     */
    public static boolean isAggregateMarker(IPatternDetails pattern) {
        var definition = pattern.getDefinition();
        return definition != null && definition.toStack().has(ModDataComponents.AGGREGATE_PATTERN.get());
    }

    /** The patterns without markers; the children are appended separately. */
    public static List<IPatternDetails> withoutMarkers(
            List<IPatternDetails> patterns, Predicate<IPatternDetails> isMarker) {
        List<IPatternDetails> result = new ArrayList<>(patterns.size());
        for (IPatternDetails pattern : patterns) {
            if (!isMarker.test(pattern)) {
                result.add(pattern);
            }
        }
        return result;
    }
}
