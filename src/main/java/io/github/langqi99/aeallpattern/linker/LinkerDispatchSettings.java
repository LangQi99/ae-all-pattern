package io.github.langqi99.aeallpattern.linker;

import net.minecraft.nbt.CompoundTag;

/**
 * Per-linker dispatch speed: the smart-batching cap (crafts per recipe and dispatch round) and
 * how many ticks pass between dispatch rounds. Stored apart from {@link LinkerOperationOptions}
 * so its flag layout, and therefore old worlds, stay unchanged.
 */
public record LinkerDispatchSettings(int batchLimit, int dispatchInterval) {
    static final int[] BATCH_LIMITS = {1, 2, 4, 8, 16, 32, 64};
    static final int[] DISPATCH_INTERVALS = {1, 2, 5, 10, 20, 40};
    public static final LinkerDispatchSettings DEFAULT = new LinkerDispatchSettings(64, 1);
    private static final String BATCH_LIMIT_TAG = "BatchLimit";
    private static final String DISPATCH_INTERVAL_TAG = "DispatchInterval";

    /** Snaps both values to the nearest allowed value (ties go to the larger one). */
    public LinkerDispatchSettings {
        batchLimit = BATCH_LIMITS[nearestIndex(BATCH_LIMITS, batchLimit)];
        dispatchInterval = DISPATCH_INTERVALS[nearestIndex(DISPATCH_INTERVALS, dispatchInterval)];
    }

    public LinkerDispatchSettings stepBatchLimit(boolean up) {
        return new LinkerDispatchSettings(step(BATCH_LIMITS, batchLimit, up), dispatchInterval);
    }

    public LinkerDispatchSettings stepDispatchInterval(boolean up) {
        return new LinkerDispatchSettings(batchLimit, step(DISPATCH_INTERVALS, dispatchInterval, up));
    }

    /** True on game ticks where the linker hands buffered crafts to its machines. */
    public boolean dispatchesOn(long gameTime) {
        return gameTime % dispatchInterval == 0;
    }

    /** Both values as one menu data-slot int (indices, 4 bits each). */
    public int pack() {
        return nearestIndex(BATCH_LIMITS, batchLimit) | nearestIndex(DISPATCH_INTERVALS, dispatchInterval) << 4;
    }

    public static LinkerDispatchSettings unpack(int packed) {
        int limitIndex = packed & 15;
        int intervalIndex = packed >> 4 & 15;
        if (packed < 0 || limitIndex >= BATCH_LIMITS.length || intervalIndex >= DISPATCH_INTERVALS.length) {
            return DEFAULT;
        }
        return new LinkerDispatchSettings(BATCH_LIMITS[limitIndex], DISPATCH_INTERVALS[intervalIndex]);
    }

    public static LinkerDispatchSettings load(CompoundTag tag) {
        return new LinkerDispatchSettings(
                tag.contains(BATCH_LIMIT_TAG) ? tag.getInt(BATCH_LIMIT_TAG) : DEFAULT.batchLimit,
                tag.contains(DISPATCH_INTERVAL_TAG) ? tag.getInt(DISPATCH_INTERVAL_TAG) : DEFAULT.dispatchInterval);
    }

    public void save(CompoundTag tag) {
        tag.putInt(BATCH_LIMIT_TAG, batchLimit);
        tag.putInt(DISPATCH_INTERVAL_TAG, dispatchInterval);
    }

    private static int step(int[] values, int current, boolean up) {
        int index = nearestIndex(values, current) + (up ? 1 : -1);
        return values[Math.max(0, Math.min(values.length - 1, index))];
    }

    private static int nearestIndex(int[] values, int value) {
        int best = 0;
        for (int index = 1; index < values.length; index++) {
            if (Math.abs(values[index] - value) <= Math.abs(values[best] - value)) {
                best = index;
            }
        }
        return best;
    }
}
