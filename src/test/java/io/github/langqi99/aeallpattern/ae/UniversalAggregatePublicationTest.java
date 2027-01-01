package io.github.langqi99.aeallpattern.ae;

import static io.github.langqi99.aeallpattern.ae.TestPatterns.marker;
import static io.github.langqi99.aeallpattern.ae.TestPatterns.pattern;
import static io.github.langqi99.aeallpattern.ae.TestPatterns.placeholder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import io.github.langqi99.aeallpattern.compat.CompatReport;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UniversalAggregatePublicationTest {
    @BeforeAll
    static void bootstrap() {
        TestPatterns.bootstrap();
    }

    @BeforeEach
    @AfterEach
    void reset() {
        CompatReport.resetForTests();
    }

    /** Models a copy-logic host: its own list, published as-is. */
    static final class CopyLogicHost {
        private final List<IPatternDetails> patterns = new ArrayList<>();

        List<IPatternDetails> getAvailablePatterns() {
            return patterns;
        }
    }

    /** Publishes a fresh copy and keeps nothing a fallback could extend. */
    static final class OpaqueHost {
        private final String name = "opaque";
    }

    @Test
    void fallbackReturnsSameListWithoutMarkers() {
        var host = new CopyLogicHost();
        host.patterns.addAll(List.of(pattern("a"), pattern("b")));
        List<IPatternDetails> published = host.getAvailablePatterns();

        var result = UniversalAggregatePublication.publish(host, published,
                marker -> fail("expander must not run without markers"));

        assertSame(published, result);
    }

    @Test
    void fallbackDropsPlaceholderMarkers() {
        var host = new CopyLogicHost();
        var real = pattern("real");
        host.patterns.addAll(List.of(real, placeholder()));

        var result = UniversalAggregatePublication.publish(host, host.getAvailablePatterns(),
                marker -> fail("placeholders must never be expanded"));

        assertEquals(List.of(real), result);
        assertTrue(CompatReport.snapshot().unsupportedHosts().isEmpty());
    }

    @Test
    void fallbackIsNoOpForAlreadyExpandedHost() {
        var host = new CopyLogicHost();
        var first = pattern("child-1");
        var second = pattern("child-2");
        host.patterns.addAll(List.of(first, second));
        List<IPatternDetails> published = host.getAvailablePatterns();

        var result = UniversalAggregatePublication.publish(host, published,
                marker -> fail("an already expanded host has no marker to expand"));

        assertSame(published, result);
        assertEquals(List.of(first, second), host.patterns);
    }

    @Test
    void fallbackKeepsMarkerWhenHostListMissing() {
        var host = new OpaqueHost();
        var before = pattern("before");
        var marker = marker(pattern("delegate"));
        List<IPatternDetails> published = new ArrayList<>(List.of(before, marker));

        var result = UniversalAggregatePublication.publish(host, published,
                ignored -> List.of(pattern("child-1"), pattern("child-2")));

        assertEquals(List.of(before, marker), result);
        assertEquals(java.util.Set.of(OpaqueHost.class.getName()), CompatReport.snapshot().unsupportedHosts());
    }

    @Test
    void fallbackPublishesDeduplicatedChildrenInStableOrder() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var first = pattern("child-1");
        var second = pattern("child-2");
        var marker = marker(first);
        host.patterns.addAll(List.of(before, marker, first));

        var result = UniversalAggregatePublication.publish(host, host.getAvailablePatterns(),
                ignored -> List.of(first, second, first));

        assertEquals(List.of(before, first, second), result);
        assertEquals(List.of(before, first, second), host.patterns);
    }

    @Test
    void coldExpansionKeepsMarkerInHostList() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var marker = marker(pattern("delegate"));
        var first = pattern("child-1");
        var second = pattern("child-2");
        host.patterns.addAll(List.of(before, marker));

        var partial = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first), false));

        assertEquals(List.of(before, first), partial, "partial publication must be marker-free");
        assertEquals(List.of(before, marker, first), host.patterns,
                "cold expansion removed the marker the completion refresh needs");

        // The completion refresh re-reads the host: the marker is still there, the children finish.
        var complete = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first, second), true));

        assertEquals(List.of(before, first, second), complete);
        assertEquals(List.of(before, first, second), host.patterns);
    }

    @Test
    void completedExpansionReplacesMarker() {
        var host = new CopyLogicHost();
        var marker = marker(pattern("delegate"));
        var first = pattern("child-1");
        var second = pattern("child-2");
        host.patterns.add(marker);

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first, second), true));

        assertEquals(List.of(first, second), result);
        assertEquals(List.of(first, second), host.patterns);
    }

    /** Pending marker as the decoder builds it (the factory is package-private to the aggregate package). */
    private static AggregatePatternMarkerDetails pendingMarker() {
        try {
            var factory = AggregatePatternMarkerDetails.class.getDeclaredMethod(
                    "pending", AEItemKey.class, IPatternDetails.class);
            factory.setAccessible(true);
            return (AggregatePatternMarkerDetails) factory.invoke(null, AEItemKey.of(Items.PAPER), pattern("stand-in"));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @Test
    void pendingMarkerIsExpandedNotPublished() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var pending = pendingMarker();
        host.patterns.addAll(List.of(before, pending));
        int[] calls = {0};

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(), marker -> {
            calls[0]++;
            return new UniversalAggregatePublication.Expansion(List.of(pattern("partial")), false);
        });

        assertEquals(List.of(before), result, "a pending marker or its partial children were published");
        assertEquals(1, calls[0], "the pending marker must schedule its expansion exactly once");
        assertTrue(CompatReport.snapshot().unsupportedHosts().isEmpty());
    }

    @Test
    void pendingMarkerWithoutChildrenPublishesNothing() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        host.patterns.addAll(List.of(before, pendingMarker()));
        int[] calls = {0};

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(), marker -> {
            calls[0]++;
            return new UniversalAggregatePublication.Expansion(List.of(), false);
        });

        assertEquals(List.of(before), result, "a pending marker was published while its expansion runs");
        assertEquals(1, calls[0]);
    }

    @Test
    void pendingMarkerPublishesCompleteChildren() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var first = pattern("child-1");
        var second = pattern("child-2");
        host.patterns.addAll(List.of(before, pendingMarker()));

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first, second), true));

        assertEquals(List.of(before, first, second), result);
        assertEquals(List.of(before, first, second), host.patterns);
    }

    @Test
    void pendingMarkerIsDroppedWhenHostListMissing() {
        var host = new OpaqueHost();
        var before = pattern("before");
        List<IPatternDetails> published = new ArrayList<>(List.of(before, pendingMarker()));

        var result = UniversalAggregatePublication.publishWithStatus(host, published,
                ignored -> new UniversalAggregatePublication.Expansion(List.of(pattern("child")), true));

        assertEquals(List.of(before), result, "fail-closed must drop a pending marker, never publish it");
        assertEquals(java.util.Set.of(OpaqueHost.class.getName()), CompatReport.snapshot().unsupportedHosts());
    }

    @Test
    void staleNormalMarkerIsHiddenWhileRuleActiveExpansionIsIncomplete() {
        // Decoded while warm (old generation); after a reload the rule-active expansion is cold.
        var host = new CopyLogicHost();
        var before = pattern("before");
        var stale = marker(pattern("old-generation-first-child"));
        host.patterns.addAll(List.of(before, stale));
        int[] calls = {0};

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(), marker -> {
            calls[0]++;
            return new UniversalAggregatePublication.Expansion(List.of(), false, true);
        });

        assertEquals(List.of(before), result, "a stale marker was published while a rule-active expansion runs");
        assertEquals(1, calls[0], "the expansion and its completion refresh must still be scheduled");
        assertTrue(CompatReport.snapshot().unsupportedHosts().isEmpty());
    }

    @Test
    void staleNormalMarkerPublishesFilteredChildrenOnceRuleActiveExpansionCompletes() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var first = pattern("child-1");
        host.patterns.addAll(List.of(before, marker(pattern("old-generation-first-child"))));

        var result = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first), true, true));

        assertEquals(List.of(before, first), result);
        assertEquals(List.of(before, first), host.patterns);
    }

    /** A job ordered now keeps its pattern: the child stays when the marker gives way to the complete list. */
    @Test
    void firstChildIsPublishedWhileColdWithRulesOff() {
        var host = new CopyLogicHost();
        var before = pattern("before");
        var first = pattern("child-1");
        var second = pattern("child-2");
        var marker = marker(first);
        host.patterns.addAll(List.of(before, marker));

        var cold = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(), false, false));

        assertEquals(List.of(before, first), cold, "the grid must see the first child, never the marker");
        assertEquals(List.of(before, marker, first), host.patterns,
                "the host must accept the child and keep the marker the completion refresh needs");

        var complete = UniversalAggregatePublication.publishWithStatus(host, host.getAvailablePatterns(),
                ignored -> new UniversalAggregatePublication.Expansion(List.of(first, second), true, false));

        assertEquals(List.of(before, first, second), complete);
        assertEquals(List.of(before, first, second), host.patterns);
    }

    /** Custom host list that cannot even be iterated. */
    static final class BrokenListHost {
        private final List<IPatternDetails> patterns;

        BrokenListHost(IPatternDetails marker) {
            this.patterns = new ArrayList<>(List.of(marker)) {
                @Override
                public java.util.Iterator<IPatternDetails> iterator() {
                    throw new IllegalStateException("custom host list is not iterable");
                }
            };
        }
    }

    @Test
    void publishReturnsPublishedWhenAugmentThrows() {
        var marker = marker(pattern("delegate"));
        var host = new BrokenListHost(marker);
        List<IPatternDetails> published = new ArrayList<>(List.of(pattern("before"), marker));

        var result = UniversalAggregatePublication.publish(host, published,
                ignored -> List.of(pattern("child")));

        assertSame(published, result, "an unexpected host list must leave the publication untouched");
        assertEquals(java.util.Set.of(BrokenListHost.class.getName()), CompatReport.snapshot().unsupportedHosts());
    }
}
