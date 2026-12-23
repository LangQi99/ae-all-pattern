package io.github.langqi99.aeallpattern.internal.routing.core.planner;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds a stock-only allocation before truncating the product of fuzzy input choices.
 * Each edge carries whole input units. Reverse edges let a narrow slot reclaim a key
 * already assigned to a flexible slot. The caller still validates the resulting plan.
 */
public final class StockAssignment {
    private StockAssignment() {}

    private static final class Edge {
        final int to;
        long free;
        Edge reverse;

        Edge(int to, long free) {
            this.to = to;
            this.free = free;
        }
    }

    private static Edge connect(List<List<Edge>> nodes, int a, int b, long capacity) {
        Edge forward = new Edge(b, capacity);
        Edge back = new Edge(a, 0);
        forward.reverse = back;
        back.reverse = forward;
        nodes.get(a).add(forward);
        nodes.get(b).add(back);
        return forward;
    }

    public static <K> Optional<List<List<CraftInput<K>>>> fit(List<List<CraftInput<K>>> slots,
            long[] counts, Map<K, Long> stock, long runs) {
        if (slots.isEmpty() || slots.size() > 64 || slots.size() != counts.length || runs <= 0) {
            return Optional.empty();
        }
        // Do not model private catalysts, durability or different packaging sizes as fungible stock.
        Map<K, Long> scales = new HashMap<>();
        int edges = 0;
        for (var slot : slots) {
            if (slot.isEmpty() || (edges += slot.size()) > 4096) return Optional.empty();
            for (var input : slot) {
                if (input.returned() || input.remainder() != null
                        || scales.computeIfAbsent(input.key(), key -> input.amount()) != input.amount()) {
                    return Optional.empty();
                }
            }
        }
        int sink = slots.size() + 1;
        List<List<Edge>> nodes = new ArrayList<>();
        for (int i = 0; i <= sink; i++) nodes.add(new ArrayList<>());
        Map<K, Integer> sources = new HashMap<>();
        for (int i = 0; i < slots.size(); i++) {
            if (counts[i] < 1) return Optional.empty();
            connect(nodes, 0, i + 1, counts[i]);
            for (var input : slots.get(i)) {
                int src = sources.computeIfAbsent(input.key(), key -> {
                    int n = nodes.size();
                    nodes.add(new ArrayList<>());
                    connect(nodes, n, sink, stock.getOrDefault(key, 0L) / runs / input.amount());
                    return n;
                });
                connect(nodes, i + 1, src, counts[i]);
            }
        }

        Edge[] via = new Edge[nodes.size()];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int passes = 0; ; passes++) {
            if (passes > edges + slots.size()) return Optional.empty();
            Arrays.fill(via, null);
            queue.clear();
            queue.add(0);
            while (!queue.isEmpty() && via[sink] == null) {
                for (Edge e : nodes.get(queue.removeFirst())) {
                    if (e.free <= 0 || e.to == 0 || via[e.to] != null) continue;
                    via[e.to] = e;
                    queue.add(e.to);
                }
            }
            if (via[sink] == null) break;
            long moved = Long.MAX_VALUE;
            for (int v = sink; v != 0; v = via[v].reverse.to) moved = Math.min(moved, via[v].free);
            for (int v = sink; v != 0; v = via[v].reverse.to) {
                via[v].free -= moved;
                via[v].reverse.free += moved;
            }
        }
        List<List<CraftInput<K>>> result = new ArrayList<>(slots.size());
        for (int i = 0; i < slots.size(); i++) {
            if (nodes.get(0).get(i).free != 0) return Optional.empty();
            List<CraftInput<K>> assigned = new ArrayList<>();
            for (int j = 0; j < slots.get(i).size(); j++) {
                long units = nodes.get(i + 1).get(j + 1).reverse.free;
                CraftInput<K> input = slots.get(i).get(j);
                if (units > 0) assigned.add(CraftInput.of(input.key(), Sat.mul(units, input.amount())));
            }
            result.add(List.copyOf(assigned));
        }
        return Optional.of(List.copyOf(result));
    }
}
