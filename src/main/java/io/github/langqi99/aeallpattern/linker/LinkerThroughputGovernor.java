package io.github.langqi99.aeallpattern.linker;

/**
 * Server-wide brake for linker work per tick. Linkers run unbounded (every bound machine, every
 * queued craft, every waiting output) while the server keeps up. When the TPS stays below a
 * threshold for a whole window, the per-linker work budget halves; after a further low window it
 * halves again down to a floor. Once the TPS has been back at the recovery level for a window, the
 * budget doubles again until it is unbounded. One step per window keeps it from oscillating.
 */
public final class LinkerThroughputGovernor {
    /** Per-linker work units per tick for each level; level 0 is unbounded. */
    static final int[] LEVELS = {Integer.MAX_VALUE, 512, 256, 128, 64, 32, 16};
    private static final double MAX_TPS = 20.0;
    private static final double RECOVERY_MARGIN = 1.0;

    private static LinkerThroughputGovernor server = new LinkerThroughputGovernor(18.0, 200);

    private final double minTps;
    private final long windowTicks;
    private int level;
    private long lowSince = -1;
    private long okSince = -1;

    public LinkerThroughputGovernor(double minTps, long windowTicks) {
        this.minTps = Math.max(1.0, Math.min(MAX_TPS, minTps));
        this.windowTicks = Math.max(1, windowTicks);
    }

    /** Feeds one server tick's smoothed tick time in milliseconds. */
    public void sample(double averageTickMillis, long tick) {
        double tps = averageTickMillis <= 1000.0 / MAX_TPS ? MAX_TPS : 1000.0 / averageTickMillis;
        if (tps < minTps) {
            okSince = -1;
            if (lowSince < 0) {
                lowSince = tick;
            } else if (tick - lowSince >= windowTicks) {
                level = Math.min(LEVELS.length - 1, level + 1);
                lowSince = tick;
            }
        } else if (tps >= Math.min(MAX_TPS, minTps + RECOVERY_MARGIN)) {
            lowSince = -1;
            if (level == 0) {
                okSince = -1;
            } else if (okSince < 0) {
                okSince = tick;
            } else if (tick - okSince >= windowTicks) {
                level--;
                okSince = tick;
            }
        } else {
            // Between threshold and recovery: hold the current level.
            lowSince = -1;
            okSince = -1;
        }
    }

    /** Work units (dispatch attempts, returned stacks, finished checks) one linker may use per tick. */
    public int budget() {
        return LEVELS[level];
    }

    public boolean throttled() {
        return level > 0;
    }

    boolean sameSettings(double minTps, long windowTicks) {
        return this.minTps == Math.max(1.0, Math.min(MAX_TPS, minTps)) && this.windowTicks == Math.max(1, windowTicks);
    }

    /** The server-wide instance linkers read their budget from. */
    public static LinkerThroughputGovernor server() {
        return server;
    }

    /** Called once per server tick; picks up config changes without losing the window state needlessly. */
    public static void tickServer(double averageTickMillis, long tick, double minTps, long windowTicks) {
        if (!server.sameSettings(minTps, windowTicks)) {
            server = new LinkerThroughputGovernor(minTps, windowTicks);
        }
        server.sample(averageTickMillis, tick);
    }

    public static void reset() {
        server = new LinkerThroughputGovernor(server.minTps, server.windowTicks);
    }
}
