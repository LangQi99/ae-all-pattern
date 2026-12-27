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

        int[] cycles = countCycles(survivors);

        return new RecipeSetFilterResult(
                Collections.unmodifiableMap(excluded),
                reversiblePairs, droppedReversible, mergedDuplicates, skippedHidden, cycles[0], cycles[1]);
    }

    /** Counts strongly connected components of 3+ keys; returns {groups, recipesInThem}. Iterative Tarjan. */
    private static <K> int[] countCycles(List<RecipeShape<K>> recipes) {
        Map<K, Integer> ids = new HashMap<>();
        List<int[]> edges = new ArrayList<>();
        List<RecipeShape<K>> graphRecipes = new ArrayList<>();
        for (RecipeShape<K> recipe : recipes) {
            if (recipe.outputs().size() != 1) {
                continue;
            }
            graphRecipes.add(recipe);
            int to = ids.computeIfAbsent(recipe.outputs().get(0).key(), k -> ids.size());
            for (RecipeShape.Slot<K> slot : recipe.inputs()) {
                if (!slot.alternatives().isEmpty()) {
                    int from = ids.computeIfAbsent(slot.alternatives().iterator().next(), k -> ids.size());
                    edges.add(new int[] {from, to});
                }
            }
        }
        int n = ids.size();
        int[] start = new int[n + 1];
        for (int[] e : edges) {
            start[e[0] + 1]++;
        }
        for (int i = 0; i < n; i++) {
            start[i + 1] += start[i];
        }
        int[] targets = new int[edges.size()];
        int[] fill = start.clone();
        for (int[] e : edges) {
            targets[fill[e[0]]++] = e[1];
        }

        int[] component = new int[n];
        java.util.Arrays.fill(component, -1);
        int[] index = new int[n];
        int[] low = new int[n];
        int[] next = new int[n];
        boolean[] onStack = new boolean[n];
        java.util.Arrays.fill(index, -1);
        int[] stack = new int[n];
        int[] call = new int[n];
        int stackSize = 0;
        int counter = 0;
        int componentCount = 0;
        List<Integer> componentSizes = new ArrayList<>();
        for (int root = 0; root < n; root++) {
            if (index[root] != -1) {
                continue;
            }
            int callSize = 0;
            call[callSize++] = root;
            index[root] = low[root] = counter++;
            stack[stackSize++] = root;
            onStack[root] = true;
            next[root] = start[root];
            while (callSize > 0) {
                int v = call[callSize - 1];
                if (next[v] < start[v + 1]) {
                    int w = targets[next[v]++];
                    if (index[w] == -1) {
                        index[w] = low[w] = counter++;
                        stack[stackSize++] = w;
                        onStack[w] = true;
                        next[w] = start[w];
                        call[callSize++] = w;
                    } else if (onStack[w]) {
                        low[v] = Math.min(low[v], index[w]);
                    }
                } else {
                    callSize--;
                    if (callSize > 0) {
                        int parent = call[callSize - 1];
                        low[parent] = Math.min(low[parent], low[v]);
                    }
                    if (low[v] == index[v]) {
                        int size = 0;
                        int w;
                        do {
                            w = stack[--stackSize];
                            onStack[w] = false;
                            component[w] = componentCount;
                            size++;
                        } while (w != v);
                        componentSizes.add(size);
                        componentCount++;
                    }
                }
            }
        }

        int groups = 0;
        for (int size : componentSizes) {
            if (size >= 3) {
                groups++;
            }
        }
        if (groups == 0) {
            return new int[] {0, 0};
        }
        int inCycles = 0;
        for (RecipeShape<K> recipe : graphRecipes) {
            int to = ids.get(recipe.outputs().get(0).key());
            int c = component[to];
            if (componentSizes.get(c) < 3) {
                continue;
            }
            for (RecipeShape.Slot<K> slot : recipe.inputs()) {
                if (!slot.alternatives().isEmpty()
                        && component[ids.get(slot.alternatives().iterator().next())] == c) {
                    inCycles++;
                    break;
                }
            }
        }
        return new int[] {groups, inCycles};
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
