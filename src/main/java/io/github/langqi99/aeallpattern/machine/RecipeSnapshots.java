package io.github.langqi99.aeallpattern.machine;

import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Shared helpers for adapter catalogs built from {@link RecipeSnapshot}s. */
public final class RecipeSnapshots {
    private RecipeSnapshots() {
    }

    /**
     * Sorts in place by {@code fingerprint().stableKey()}, hashing each snapshot once instead of
     * once per comparison. The order equals {@code Comparator.comparing(s -> s.fingerprint().stableKey())}
     * (stable for equal keys).
     */
    public static void sortByStableKey(List<RecipeSnapshot> snapshots) {
        sortByStableKey(snapshots, RecipeSnapshot::fingerprint);
    }

    /** Same as {@link #sortByStableKey(List)} for any element carrying a fingerprint. */
    public static <T> void sortByStableKey(List<T> items, Function<T, RecipeFingerprint> fingerprint) {
        if (items.size() < 2) {
            return;
        }
        record Keyed<E>(String key, E item) {
        }
        List<Keyed<T>> keyed = new ArrayList<>(items.size());
        for (T item : items) {
            keyed.add(new Keyed<>(fingerprint.apply(item).stableKey(), item));
        }
        keyed.sort(Comparator.comparing(Keyed::key));
        for (int i = 0; i < keyed.size(); i++) {
            items.set(i, keyed.get(i).item());
        }
    }
}
