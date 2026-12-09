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
        if (!enabled) {
            return 1;
        }
        return limits.getOrDefault(patternKey, 1);
    }

    /** Ramps this recipe up when it used its whole limit, halves it when the machine refused. */
    public void completed(String patternKey, int accepted, boolean blocked, boolean enabled) {
        if (!enabled) {
            limits.remove(patternKey);
            return;
        }
        int limit = limits.getOrDefault(patternKey, 1);
        if (blocked) {
            limit = Math.max(1, limit / 2);
        } else if (accepted >= limit) {
            limit = Math.min(MAX, limit * 2);
        }
        limits.put(patternKey, limit);
    }

    int trackedPatterns() {
        return limits.size();
    }
}
