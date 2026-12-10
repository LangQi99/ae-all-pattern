package io.github.langqi99.aeallpattern.aggregate.filter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure recipe-set analysis. Passes run sequentially on the survivors of the previous pass. */
public final class RecipeSetFilter {
    private RecipeSetFilter() {}

    public static <K> RecipeSetFilterResult analyze(List<RecipeShape<K>> recipes, RecipeSetFilterSettings settings) {
        if (!settings.isActive()) {
            return RecipeSetFilterResult.EMPTY;
        }
        Map<String, ExclusionReason> excluded = new LinkedHashMap<>();
        List<RecipeShape<K>> survivors = new ArrayList<>(recipes);

        int skippedHidden = 0;
        if (settings.skipHidden()) {
            List<RecipeShape<K>> next = new ArrayList<>(survivors.size());
            for (RecipeShape<K> recipe : survivors) {
                if (recipe.hidden()) {
                    excluded.put(recipe.patternId(), ExclusionReason.HIDDEN);
                    skippedHidden++;
                } else {
                    next.add(recipe);
                }
            }
            survivors = next;
        }

        int mergedDuplicates = 0;
        if (settings.mergeDuplicates()) {
            Comparator<RecipeShape<K>> order = Comparator
                    .comparing((RecipeShape<K> r) -> r.recipeId())
                    .thenComparing(RecipeShape::patternId);
            Map<List<Object>, RecipeShape<K>> keepers = new HashMap<>();
            for (RecipeShape<K> recipe : survivors) {
                keepers.merge(duplicateKey(recipe), recipe, (a, b) -> order.compare(a, b) <= 0 ? a : b);
            }
            List<RecipeShape<K>> next = new ArrayList<>(survivors.size());
            for (RecipeShape<K> recipe : survivors) {
                if (keepers.get(duplicateKey(recipe)) == recipe) {
                    next.add(recipe);
                } else {
                    excluded.put(recipe.patternId(), ExclusionReason.DUPLICATE);
                    mergedDuplicates++;
                }
            }
            survivors = next;
        }

        return new RecipeSetFilterResult(
                Collections.unmodifiableMap(excluded), 0, 0, mergedDuplicates, skippedHidden, 0, 0);
    }

    private static <K> List<Object> duplicateKey(RecipeShape<K> recipe) {
        List<Object> slots = new ArrayList<>(recipe.inputs().size());
        for (RecipeShape.Slot<K> slot : recipe.inputs()) {
            slots.add(List.of(java.util.Set.copyOf(slot.alternatives()), slot.amount()));
        }
        Object inputs;
        if (recipe.orderedInputs()) {
            inputs = slots;
        } else {
            Map<Object, Integer> multiset = new HashMap<>();
            for (Object slot : slots) {
                multiset.merge(slot, 1, Integer::sum);
            }
            inputs = multiset;
        }
        return List.of(recipe.orderedInputs(), inputs, List.copyOf(recipe.outputs()));
    }
}
