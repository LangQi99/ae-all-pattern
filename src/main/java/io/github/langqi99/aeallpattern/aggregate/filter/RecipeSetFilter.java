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
            Map<K, List<Conversion<K>>> byProduct = new HashMap<>();
            for (RecipeShape<K> recipe : survivors) {
                Conversion<K> conversion = conversionOf(recipe, conversions.size());
                if (conversion != null) {
                    conversions.add(conversion);
                    byProduct.computeIfAbsent(conversion.product(), k -> new ArrayList<>()).add(conversion);
                }
            }
            Set<String> dropped = new LinkedHashSet<>();
            for (Conversion<K> a : conversions) {
                for (K item : a.smallestSlot()) {
                    for (Conversion<K> b : byProduct.getOrDefault(item, List.of())) {
                        // Every pair is met from both sides; the index lets it count once.
                        if (a.index() >= b.index() || !inverse(a, b)
                                || !a.accepts(b.product()) || !b.accepts(a.product())) {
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
            int to = ids.computeIfAbsent(recipe.outputs().getFirst().key(), k -> ids.size());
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
            int to = ids.get(recipe.outputs().getFirst().key());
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

    /**
     * A recipe turning {@code input} items into {@code output} units of {@code product}. {@code choice}
     * tells whether any slot takes more than one item. Tags can be large, so nothing intersects the
     * slots up front: an item that fills all of them is also in the smallest one.
     */
    private record Conversion<K>(
            int index, String patternId, List<RecipeShape.Slot<K>> slots, Set<K> smallestSlot, boolean choice,
            K product, long input, long output) {
        /** Whether {@code item} can fill every slot on its own. */
        boolean accepts(K item) {
            for (RecipeShape.Slot<K> slot : slots) {
                if (!slot.alternatives().contains(item)) {
                    return false;
                }
            }
            return true;
        }
    }

    private static <K> Conversion<K> conversionOf(RecipeShape<K> recipe, int index) {
        if (recipe.outputs().size() != 1 || recipe.inputs().isEmpty()) {
            return null;
        }
        Set<K> smallestSlot = recipe.inputs().getFirst().alternatives();
        boolean choice = false;
        long input = 0;
        for (RecipeShape.Slot<K> slot : recipe.inputs()) {
            if (slot.alternatives().size() < smallestSlot.size()) {
                smallestSlot = slot.alternatives();
            }
            choice |= slot.alternatives().size() > 1;
            try {
                input = Math.addExact(input, slot.amount());
            } catch (ArithmeticException e) {
                return null;
            }
        }
        RecipeShape.Amount<K> output = recipe.outputs().getFirst();
        if (choice && input == output.amount()) {
            return null; // only swaps variants of one block, nothing to undo
        }
        var conversion = new Conversion<>(
                index, recipe.patternId(), recipe.inputs(), smallestSlot, choice, output.key(), input, output.amount());
        return conversion.accepts(output.key()) ? null : conversion;
    }

    /**
     * Whether two recipes that accept each other's product undo each other. For two single items the
     * amounts may be multiples (18 to 2 against 1 to 9). As soon as one recipe leaves a choice they
     * have to mirror each other: 3 quartz blocks to 6 slabs is not undone by 2 slabs to 1 chiseled block.
     */
    private static <K> boolean inverse(Conversion<K> a, Conversion<K> b) {
        if (a.choice() || b.choice()) {
            return a.input() == b.output() && a.output() == b.input();
        }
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
