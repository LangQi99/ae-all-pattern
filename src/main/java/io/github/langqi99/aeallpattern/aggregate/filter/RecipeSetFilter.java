package io.github.langqi99.aeallpattern.aggregate.filter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

        int reversiblePairs = 0;
        int droppedReversible = 0;
        if (settings.reversible() != ReversibleMode.OFF) {
            boolean dropBoth = settings.reversible() == ReversibleMode.DROP_BOTH;
            List<Conversion<K>> conversions = new ArrayList<>();
            Map<List<K>, List<Conversion<K>>> byDirection = new HashMap<>();
            for (RecipeShape<K> recipe : survivors) {
                Conversion<K> conversion = conversionOf(recipe, conversions.size());
                if (conversion != null) {
                    conversions.add(conversion);
                    byDirection.computeIfAbsent(List.of(conversion.from(), conversion.to()), k -> new ArrayList<>())
                            .add(conversion);
                }
            }
            Set<String> dropped = new LinkedHashSet<>();
            for (Conversion<K> a : conversions) {
                List<Conversion<K>> reverse = byDirection.get(List.of(a.to(), a.from()));
                if (reverse == null) {
                    continue;
                }
                for (Conversion<K> b : reverse) {
                    if (a.index() >= b.index() || !inverse(a, b)) {
                        continue;
                    }
                    reversiblePairs++;
                    if (dropBoth) {
                        dropped.add(a.patternId());
                        dropped.add(b.patternId());
                    } else if (a.output() > a.input()) {
                        dropped.add(a.patternId());
                    } else if (b.output() > b.input()) {
                        dropped.add(b.patternId());
                    }
                }
            }
            if (!dropped.isEmpty()) {
                List<RecipeShape<K>> next = new ArrayList<>(survivors.size());
                for (RecipeShape<K> recipe : survivors) {
                    if (dropped.contains(recipe.patternId())) {
                        excluded.put(recipe.patternId(), ExclusionReason.REVERSIBLE);
                        droppedReversible++;
                    } else {
                        next.add(recipe);
                    }
                }
                survivors = next;
            }
        }

        return new RecipeSetFilterResult(
                Collections.unmodifiableMap(excluded),
                reversiblePairs, droppedReversible, mergedDuplicates, skippedHidden, 0, 0);
    }

    /** A recipe converting {@code input} units of one key into {@code output} units of another. */
    private record Conversion<K>(int index, String patternId, K from, K to, long input, long output) {}

    private static <K> Conversion<K> conversionOf(RecipeShape<K> recipe, int index) {
        if (recipe.outputs().size() != 1 || recipe.inputs().isEmpty()) {
            return null;
        }
        K from = null;
        long input = 0;
        for (RecipeShape.Slot<K> slot : recipe.inputs()) {
            if (slot.alternatives().size() != 1) {
                return null;
            }
            K key = slot.alternatives().iterator().next();
            if (from != null && !from.equals(key)) {
                return null;
            }
            from = key;
            try {
                input = Math.addExact(input, slot.amount());
            } catch (ArithmeticException e) {
                return null;
            }
        }
        RecipeShape.Amount<K> output = recipe.outputs().get(0);
        if (from.equals(output.key())) {
            return null;
        }
        return new Conversion<>(index, recipe.patternId(), from, output.key(), input, output.amount());
    }

    private static <K> boolean inverse(Conversion<K> a, Conversion<K> b) {
        try {
            return Math.multiplyExact(a.input(), b.input()) == Math.multiplyExact(a.output(), b.output());
        } catch (ArithmeticException e) {
            return false;
        }
    }

    private static <K> List<Object> duplicateKey(RecipeShape<K> recipe) {
        List<Object> slots = new ArrayList<>(recipe.inputs().size());
        for (RecipeShape.Slot<K> slot : recipe.inputs()) {
            slots.add(List.of(Set.copyOf(slot.alternatives()), slot.amount()));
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
