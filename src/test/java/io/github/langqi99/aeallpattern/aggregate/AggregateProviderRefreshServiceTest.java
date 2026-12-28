package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class AggregateProviderRefreshServiceTest {
    private static final Consumer<Object> NOOP = ignored -> {
    };

    @Test
    void trackIgnoresDuplicateOwner() {
        AggregateProviderRefreshService.TrackedProviders providers =
                new AggregateProviderRefreshService.TrackedProviders();
        Object owner = new Object();
        providers.track(owner, NOOP);
        providers.track(owner, ignored -> {
        });
        assertEquals(1, providers.size());
        assertSame(NOOP, providers.snapshot().getFirst().getValue());
    }

    @Test
    void trackKeepsInsertionOrderAndTreatsEqualOwnersAsDistinct() {
        AggregateProviderRefreshService.TrackedProviders providers =
                new AggregateProviderRefreshService.TrackedProviders();
        List<String> owners = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            owners.add(new String("same")); // equal but not identical
            providers.track(owners.get(i), NOOP);
        }
        List<Map.Entry<Object, Consumer<Object>>> snapshot = providers.snapshot();
        assertEquals(20, snapshot.size());
        for (int i = 0; i < 20; i++) {
            assertSame(owners.get(i), snapshot.get(i).getKey());
        }
    }

    @Test
    void trackDropsCollectedOwners() throws InterruptedException {
        AggregateProviderRefreshService.TrackedProviders providers =
                new AggregateProviderRefreshService.TrackedProviders();
        Object kept = new Object();
        providers.track(kept, NOOP);
        providers.track(new Object(), NOOP);
        for (int i = 0; i < 50 && providers.size() > 1; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertEquals(1, providers.size());
        assertSame(kept, providers.snapshot().getFirst().getKey());
    }
}
