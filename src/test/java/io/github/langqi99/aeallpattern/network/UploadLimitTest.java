package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UploadLimitTest {
    private static final long TIMEOUT = 100;
    private final UUID player = UUID.randomUUID();
    private final UploadRegistry<String> registry = new UploadRegistry<>(2, TIMEOUT);

    @Test
    void serviceAllowsTwoConcurrentUploadsPerPlayer() {
        assertEquals(2, AggregateGenerationService.MAX_CONCURRENT_UPLOADS_PER_PLAYER);
    }

    @Test
    void thirdConcurrentUploadIsRejected() {
        UUID first = UUID.randomUUID();
        assertNotNull(registry.acquire(player, first, 0, () -> "first"));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), 0, () -> "second"));

        assertNull(registry.acquire(player, UUID.randomUUID(), 0, () -> "third"));
        // Further pages of an upload that already holds a slot keep their upload.
        assertSame("first", registry.acquire(player, first, 1, () -> "replacement"));
        // The limit is per player.
        assertNotNull(registry.acquire(UUID.randomUUID(), UUID.randomUUID(), 1, () -> "other player"));
        assertEquals(2, registry.activeCount(player));
    }

    @Test
    void finishedUploadFreesSlot() {
        UUID first = UUID.randomUUID();
        registry.acquire(player, first, 0, () -> "first");
        registry.acquire(player, UUID.randomUUID(), 0, () -> "second");

        registry.release(player, first);
        assertNotNull(registry.acquire(player, UUID.randomUUID(), 1, () -> "third"));
        assertNull(registry.acquire(player, UUID.randomUUID(), 1, () -> "fourth"));
    }

    @Test
    void timedOutUploadsFreeTheirSlots() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        registry.acquire(player, first, 0, () -> "first");
        registry.acquire(player, second, 50, () -> "second");

        registry.expire(TIMEOUT + 1);
        assertEquals(1, registry.activeCount(player));
        registry.expire(TIMEOUT + 51);
        assertEquals(0, registry.activeCount(player));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), TIMEOUT + 51, () -> "third"));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), TIMEOUT + 51, () -> "fourth"));
    }

    @Test
    void clearDropsEveryUpload() {
        registry.acquire(player, UUID.randomUUID(), 0, () -> "first");
        registry.acquire(player, UUID.randomUUID(), 0, () -> "second");
        registry.clear();
        assertEquals(0, registry.activeCount(player));
    }
}
