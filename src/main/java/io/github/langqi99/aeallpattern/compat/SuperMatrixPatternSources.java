package io.github.langqi99.aeallpattern.compat;

import appeng.api.inventories.InternalInventory;
import io.github.langqi99.aeallpattern.util.Reflect;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the pattern inventories of an ExtendedAE Plus super assembler matrix cluster.
 *
 * <p>ExtendedAE Plus 1.6.1-f1 and 1.6.3 expose {@code InternalInventory[] getPatternInventories()};
 * older builds exposed {@code getPatternInventorySources()} returning objects with an
 * {@code inventory()} method. Everything is reflective because the addon is optional. Lives outside
 * the mixin package so the mixin may reference it at runtime.</p>
 */
public final class SuperMatrixPatternSources {
    private static final Set<Class<?>> WARNED = ConcurrentHashMap.newKeySet();

    private SuperMatrixPatternSources() {
    }

    /** Non-null pattern inventories of the cluster; throws if neither known API exists. */
    public static List<InternalInventory> inventories(Object cluster) throws ReflectiveOperationException {
        List<InternalInventory> result = new ArrayList<>();
        try {
            Object inventories = Reflect.invoke(cluster, "getPatternInventories");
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

    /** True the first time a failure is reported for the class, so callers can WARN once. */
    public static boolean firstFailure(Class<?> type) {
        return WARNED.add(type);
    }
}
