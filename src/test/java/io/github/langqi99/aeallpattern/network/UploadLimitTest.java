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
        assertNotNull(registry.acquire(player, first, 0, true, () -> "first"));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), 0, true, () -> "second"));

        assertNull(registry.acquire(player, UUID.randomUUID(), 0, true, () -> "third"));
        // Further pages of an upload that already holds a slot keep their upload.
        assertSame("first", registry.acquire(player, first, 1, true, () -> "replacement"));
        // The limit is per player.
        assertNotNull(registry.acquire(UUID.randomUUID(), UUID.randomUUID(), 1, true, () -> "other player"));
        assertEquals(2, registry.activeCount(player));
    }

    @Test
    void laterPageWithoutSlotDoesNotCreateOne() {
        UUID leftover = UUID.randomUUID();
        assertNull(registry.acquire(player, leftover, 0, false, () -> "leftover"));
        assertEquals(0, registry.activeCount(player));
        // A page-0 upload still gets a slot, and later pages reuse it.
        assertSame("first", registry.acquire(player, leftover, 1, true, () -> "first"));
        assertSame("first", registry.acquire(player, leftover, 2, false, () -> "other"));
        assertEquals(1, registry.activeCount(player));
    }

    @Test
    void finishedUploadFreesSlot() {
        UUID first = UUID.randomUUID();
        registry.acquire(player, first, 0, true, () -> "first");
        registry.acquire(player, UUID.randomUUID(), 0, true, () -> "second");

        registry.release(player, first);
        assertNotNull(registry.acquire(player, UUID.randomUUID(), 1, true, () -> "third"));
        assertNull(registry.acquire(player, UUID.randomUUID(), 1, true, () -> "fourth"));
    }

    @Test
    void timedOutUploadsFreeTheirSlots() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        registry.acquire(player, first, 0, true, () -> "first");
        registry.acquire(player, second, 50, true, () -> "second");

        registry.expire(TIMEOUT + 1);
        assertEquals(1, registry.activeCount(player));
        registry.expire(TIMEOUT + 51);
        assertEquals(0, registry.activeCount(player));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), TIMEOUT + 51, true, () -> "third"));
        assertNotNull(registry.acquire(player, UUID.randomUUID(), TIMEOUT + 51, true, () -> "fourth"));
    }

    @Test
    void clearDropsEveryUpload() {
        registry.acquire(player, UUID.randomUUID(), 0, true, () -> "first");
        registry.acquire(player, UUID.randomUUID(), 0, true, () -> "second");
        registry.clear();
        assertEquals(0, registry.activeCount(player));
    }
}
