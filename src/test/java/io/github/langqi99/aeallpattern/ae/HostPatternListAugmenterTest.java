package io.github.langqi99.aeallpattern.ae;

import static io.github.langqi99.aeallpattern.ae.TestPatterns.marker;
import static io.github.langqi99.aeallpattern.ae.TestPatterns.pattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HostPatternListAugmenterTest {
    @BeforeAll
    static void bootstrap() {
        TestPatterns.bootstrap();
    }

    static final class PrivateListHost {
        private final List<IPatternDetails> patterns = new ArrayList<>();
    }

    static final class Logic {
        private final List<IPatternDetails> patterns = new ArrayList<>();
        private final Set<AEKey> patternInputs = new HashSet<>();
    }

    static final class NestedLogicHost {
        private final Logic logic = new Logic();
    }

    static final class CachedHost {
        private final Logic logic = new Logic();
    }

    static final class ImmutableHost {
        private final List<IPatternDetails> patterns;

        ImmutableHost(List<IPatternDetails> patterns) {
            this.patterns = patterns;
        }
    }

    static final class TwoListHost {
        private final List<IPatternDetails> shadowCopy = new ArrayList<>();
        private final List<IPatternDetails> published = new ArrayList<>();
    }

    @Test
    void augmenterReplacesMarkerInPrivateList() {
        var host = new PrivateListHost();
        var before = pattern("before");
        var after = pattern("after");
        var marker = marker(pattern("delegate"));
        var first = pattern("child-1");
        var second = pattern("child-2");
        host.patterns.addAll(List.of(before, marker, after));

        assertTrue(HostPatternListAugmenter.augment(host, marker, List.of(first, second)));

        assertEquals(List.of(before, first, second, after), host.patterns);
    }

    @Test
    void augmenterFindsListInNestedLogicField() {
        var host = new NestedLogicHost();
        var marker = marker(pattern("delegate"));
        var child = pattern("child");
        host.logic.patterns.add(marker);

        assertTrue(HostPatternListAugmenter.augment(host, marker, List.of(child)));

        assertEquals(List.of(child), host.logic.patterns);
    }

    @Test
    void augmenterFillsPatternInputs() {
        var host = new NestedLogicHost();
        var marker = marker(pattern("delegate"));
        host.logic.patterns.add(marker);

        assertTrue(HostPatternListAugmenter.augment(host, marker,
                List.of(pattern("oak", Items.OAK_LOG), pattern("birch", Items.BIRCH_LOG))));

        assertEquals(Set.of(AEItemKey.of(Items.OAK_LOG), AEItemKey.of(Items.BIRCH_LOG)), host.logic.patternInputs);
    }

    @Test
    void augmenterSkipsNullPossibleInputsAndPublishesEveryChild() {
        var host = new NestedLogicHost();
        var marker = marker(pattern("delegate"));
        var nullChild = TestPatterns.patternWithNullPossibleInput("null-child", Items.OAK_LOG);
        var plainChild = pattern("birch", Items.BIRCH_LOG);
        host.logic.patterns.add(marker);

        assertTrue(HostPatternListAugmenter.augment(host, marker, List.of(nullChild, plainChild)));

        assertEquals(List.of(nullChild, plainChild), host.logic.patterns, "a null possible input dropped a child");
        assertEquals(Set.of(AEItemKey.of(Items.OAK_LOG), AEItemKey.of(Items.BIRCH_LOG)), host.logic.patternInputs);
    }

    @Test
    void augmenterReturnsFalseForImmutableList() {
        var marker = marker(pattern("delegate"));
        var host = new ImmutableHost(List.of(marker));

        assertFalse(HostPatternListAugmenter.augment(host, marker, List.of(pattern("child"))));

        assertEquals(List.of(marker), host.patterns);
    }

    @Test
    void augmenterReturnsFalseWhenNoListHoldsMarker() {
        var host = new PrivateListHost();
        var unrelated = pattern("unrelated");
        host.patterns.add(unrelated);

        assertFalse(HostPatternListAugmenter.augment(host, marker(pattern("delegate")), List.of(pattern("child"))));

        assertEquals(List.of(unrelated), host.patterns);
    }

    @Test
    void augmenterCachesFieldPathPerClass() {
        var firstHost = new CachedHost();
        var secondHost = new CachedHost();
        var firstMarker = marker(pattern("delegate-1"));
        var secondMarker = marker(pattern("delegate-2"));
        firstHost.logic.patterns.add(firstMarker);
        secondHost.logic.patterns.add(secondMarker);
        int searches = HostPatternListAugmenter.searchCount();

        assertTrue(HostPatternListAugmenter.augment(firstHost, firstMarker, List.of(pattern("child-1"))));
        assertTrue(HostPatternListAugmenter.augment(secondHost, secondMarker, List.of(pattern("child-2"))));

        assertEquals(searches + 1, HostPatternListAugmenter.searchCount(), "second host of the class searched again");
        assertEquals("logic.patterns", HostPatternListAugmenter.cachedPath(CachedHost.class));
        assertEquals(1, secondHost.logic.patterns.size());
        assertFalse(secondHost.logic.patterns.contains(secondMarker));
    }

    @Test
    void augmenterPrefersPublishedListInstance() {
        var host = new TwoListHost();
        var marker = marker(pattern("delegate"));
        var child = pattern("child");
        host.shadowCopy.add(marker);
        host.published.add(marker);

        assertTrue(HostPatternListAugmenter.augment(host, host.published, marker, List.of(child), true));

        assertEquals(List.of(child), host.published);
        assertEquals(List.of(marker), host.shadowCopy, "augmenter changed a list the host does not publish");
    }

    /** Typed host list that rejects bulk insertion only after {@code clear()} has succeeded. */
    static final class RejectingAddAllList extends ArrayList<IPatternDetails> {
        @Override
        public boolean addAll(java.util.Collection<? extends IPatternDetails> values) {
            throw new ClassCastException("typed list rejects foreign pattern");
        }
    }

    static final class RejectingHost {
        private final List<IPatternDetails> patterns = new RejectingAddAllList();
    }

    @Test
    void augmenterRestoresListWhenAddAllThrows() {
        var host = new RejectingHost();
        var before = pattern("before");
        var marker = marker(pattern("delegate"));
        host.patterns.add(before);
        host.patterns.add(marker);

        assertFalse(HostPatternListAugmenter.augment(host, marker, List.of(pattern("child"))));

        assertEquals(List.of(before, marker), host.patterns, "failed rewrite left the host list damaged");
    }
}
