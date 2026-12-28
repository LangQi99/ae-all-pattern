package io.github.langqi99.aeallpattern.network;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * In-flight paged uploads, bounded per player so one client cannot pin unbounded server memory
 * with many half-finished uploads. Server thread only.
 *
 * @param <U> the upload state
 */
final class UploadRegistry<U> {
    private final int maxPerPlayer;
    private final long timeoutTicks;
    private final Map<Key, Slot<U>> uploads = new HashMap<>();

    UploadRegistry(int maxPerPlayer, long timeoutTicks) {
        this.maxPerPlayer = maxPerPlayer;
        this.timeoutTicks = timeoutTicks;
    }

    /** Drops uploads that received no page for longer than the timeout. */
    void expire(long now) {
        uploads.values().removeIf(slot -> now - slot.lastUpdateTick > timeoutTicks);
    }

    /**
     * The player's upload with this id with its idle timer reset. A missing upload is created only
     * when {@code mayCreate} (the first page); {@code null} if it is missing and may not be
     * created, or the player already has the maximum number of uploads in flight.
     */
    U acquire(UUID playerId, UUID uploadId, long now, boolean mayCreate, Supplier<U> factory) {
        Key key = new Key(playerId, uploadId);
        Slot<U> slot = uploads.get(key);
        if (slot == null) {
            if (!mayCreate || activeCount(playerId) >= maxPerPlayer) {
                return null;
            }
            slot = new Slot<>(factory.get());
            uploads.put(key, slot);
        }
        slot.lastUpdateTick = now;
        return slot.upload;
    }

    void release(UUID playerId, UUID uploadId) {
        uploads.remove(new Key(playerId, uploadId));
    }

    int activeCount(UUID playerId) {
        int count = 0;
        for (Key key : uploads.keySet()) {
            if (key.playerId().equals(playerId)) {
                count++;
            }
        }
        return count;
    }

    void clear() {
        uploads.clear();
    }

    private record Key(UUID playerId, UUID uploadId) {
    }

    private static final class Slot<U> {
        private final U upload;
        private long lastUpdateTick;

        private Slot(U upload) {
            this.upload = upload;
        }
    }
}
