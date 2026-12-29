package io.github.langqi99.aeallpattern.linker;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded 1/2/4/... ramp of already-owned crafts, kept per recipe of one bound machine. Never
 * creates or multiplies materials.
 *
 * <p>The ramp used to be one value per machine that reset to 1 whenever the next queued craft
 * had a different recipe. Machines fed by aggregate patterns or several jobs alternate recipes
 * on almost every entry, so smart batching never got past 1-2 crafts per tick. Each recipe now
 * keeps its own ramp; the least recently used recipes are forgotten beyond
 * {@link #MAX_TRACKED_PATTERNS}.</p>
 */
public final class AdaptiveDispatchBudget {
    public static final int MAX = 64;
    public static final int MAX_TRACKED_PATTERNS = 32;
    private final Map<String, Integer> limits = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > MAX_TRACKED_PATTERNS;
        }
    };

    /** Crafts of this recipe the machine may take this round; 1 when smart batching is off. */
    public int limit(String patternKey, boolean enabled) {
        return limit(patternKey, enabled, MAX);
    }

    /** As {@link #limit(String, boolean)}, never above the linker's configured {@code cap}. */
    public int limit(String patternKey, boolean enabled, int cap) {
        if (!enabled) {
            return 1;
        }
        return Math.min(limits.getOrDefault(patternKey, 1), clampCap(cap));
    }

    /** Ramps this recipe up when it used its whole limit, halves it when the machine refused. */
    public void completed(String patternKey, int accepted, boolean blocked, boolean enabled) {
        completed(patternKey, accepted, blocked, enabled, MAX);
    }

    /** As {@link #completed(String, int, boolean, boolean)}, ramping no higher than {@code cap}. */
    public void completed(String patternKey, int accepted, boolean blocked, boolean enabled, int cap) {
        if (!enabled) {
            limits.remove(patternKey);
            return;
        }
        int limit = limit(patternKey, true, cap);
        if (blocked) {
            limit = Math.max(1, limit / 2);
        } else if (accepted >= limit) {
            limit = Math.min(clampCap(cap), limit * 2);
        }
        limits.put(patternKey, limit);
    }

    private static int clampCap(int cap) {
        return Math.max(1, Math.min(MAX, cap));
    }

    int trackedPatterns() {
        return limits.size();
    }
}
