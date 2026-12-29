package io.github.langqi99.aeallpattern.aggregate.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecipeSetFilterTest {
    private static final RecipeSetFilterSettings DUP =
            new RecipeSetFilterSettings(ReversibleMode.OFF, true, false);

    @SafeVarargs
    private static <T> Set<T> set(T... values) {
        return new LinkedHashSet<>(List.of(values));
    }

    private static RecipeShape.Slot<String> in(String key, long amount) {
        return new RecipeShape.Slot<>(set(key), amount);
    }

    private static RecipeShape.Amount<String> out(String key, long amount) {
        return new RecipeShape.Amount<>(key, amount);
    }

    private static RecipeShape<String> shape(
            String patternId, String recipeId, boolean ordered, boolean hidden,
            List<RecipeShape.Slot<String>> inputs, List<RecipeShape.Amount<String>> outputs) {
        return new RecipeShape<>(patternId, recipeId, ordered, inputs, outputs, hidden);
    }

    private static RecipeShape<String> shape(
            String patternId, String recipeId, RecipeShape.Slot<String> input, RecipeShape.Amount<String> output) {
        return shape(patternId, recipeId, false, false, List.of(input), List.of(output));
    }

    private static RecipeShape<String> plain(String id) {
        return shape(id, "r:" + id, in("x" + id, 1), out("y" + id, 1));
    }

    private static RecipeShape<String> hidden(String id) {
        return shape(id, "r:" + id, false, true, List.of(in("x" + id, 1)), List.of(out("y" + id, 1)));
    }

    private static RecipeSetFilterResult analyzeDup(RecipeShape<String>... recipes) {
        return RecipeSetFilter.analyze(List.of(recipes), DUP);
    }

    @Test
    void inactiveSettingsReturnEmpty() {
        assertSame(RecipeSetFilterResult.EMPTY, RecipeSetFilter.analyze(
                List.of(shape("a", "r:a", in("x", 9), out("y", 1))), RecipeSetFilterSettings.NONE));
    }

    @Test
    void hiddenRecipesSkippedWhenRuleOn() {
        var r = RecipeSetFilter.analyze(List.of(hidden("a"), plain("b")),
                new RecipeSetFilterSettings(ReversibleMode.OFF, false, true));
        assertEquals(ExclusionReason.HIDDEN, r.reason("a"));
        assertNull(r.reason("b"));
        assertTrue(r.isExcluded("a"));
        assertEquals(1, r.skippedHidden());
    }

    @Test
    void hiddenRecipesKeptWhenRuleOff() {
        var r = RecipeSetFilter.analyze(List.of(hidden("a"), plain("b")), DUP);
        assertTrue(r.excluded().isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicatesKeepSmallestRecipeId() {
        var r = analyzeDup(
                shape("p1", "kubejs:copy", in("x", 1), out("y", 4)),
                shape("p2", "minecraft:orig", in("x", 1), out("y", 4)));
        assertEquals(ExclusionReason.DUPLICATE, r.reason("p2"));
        assertNull(r.reason("p1"));
        assertEquals(1, r.mergedDuplicates());
    }

    @Test
    @SuppressWarnings("unchecked")
    void differentAmountsAreNotDuplicates() {
        var r = analyzeDup(
                shape("p1", "r:1", in("x", 1), out("y", 4)),
                shape("p2", "r:2", in("x", 1), out("y", 2)));
        assertTrue(r.excluded().isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void orderedInputsCompareBySlotOrder() {
        var ab = List.of(in("x", 1), in("z", 1));
        var ba = List.of(in("z", 1), in("x", 1));
        var ordered = analyzeDup(
                shape("p1", "r:1", true, false, ab, List.of(out("y", 1))),
                shape("p2", "r:2", true, false, ba, List.of(out("y", 1))));
        assertTrue(ordered.excluded().isEmpty());
        var unordered = analyzeDup(
                shape("p1", "r:1", false, false, ab, List.of(out("y", 1))),
                shape("p2", "r:2", false, false, ba, List.of(out("y", 1))));
        assertEquals(ExclusionReason.DUPLICATE, unordered.reason("p2"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void alternativesComparedAsSets() {
        var r = analyzeDup(
                shape("p1", "r:1", in("x1", 1), out("y", 1)),
                shape("p2", "r:2", false, false,
                        List.of(new RecipeShape.Slot<>(set("x1", "x2"), 1)), List.of(out("y", 1))));
        assertTrue(r.excluded().isEmpty());
        var s = analyzeDup(
                shape("p1", "r:1", false, false,
                        List.of(new RecipeShape.Slot<>(set("x1", "x2"), 1)), List.of(out("y", 1))),
                shape("p2", "r:2", false, false,
                        List.of(new RecipeShape.Slot<>(set("x2", "x1"), 1)), List.of(out("y", 1))));
        assertEquals(ExclusionReason.DUPLICATE, s.reason("p2"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void duplicateTieBreaksOnPatternId() {
        var r = analyzeDup(
                shape("p2", "r:same", in("x", 1), out("y", 1)),
                shape("p1", "r:same", in("x", 1), out("y", 1)));
        assertEquals(ExclusionReason.DUPLICATE, r.reason("p2"));
        assertNull(r.reason("p1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void hiddenDuplicateDoesNotShadowVisibleOne() {
        var settings = new RecipeSetFilterSettings(ReversibleMode.OFF, true, true);
        var r = RecipeSetFilter.analyze(List.of(
                shape("p1", "a:first", false, true, List.of(in("x", 1)), List.of(out("y", 1))),
                shape("p2", "b:second", in("x", 1), out("y", 1))), settings);
        assertEquals(ExclusionReason.HIDDEN, r.reason("p1"));
        assertNull(r.reason("p2"));
        assertEquals(0, r.mergedDuplicates());
    }

    private static final RecipeSetFilterSettings KEEP =
            new RecipeSetFilterSettings(ReversibleMode.KEEP_COMPRESSING, false, false);
    private static final RecipeSetFilterSettings BOTH =
            new RecipeSetFilterSettings(ReversibleMode.DROP_BOTH, false, false);

    /** {@code slots} slots of {@code slotAmount} of {@code from}, producing {@code outAmount} of {@code to}. */
    private static RecipeShape<String> conv(
            String id, String from, String to, int slots, long slotAmount, long outAmount) {
        List<RecipeShape.Slot<String>> inputs = new java.util.ArrayList<>();
        for (int i = 0; i < slots; i++) {
            inputs.add(in(from, slotAmount));
        }
        return shape(id, "r:" + id, false, false, inputs, List.of(out(to, outAmount)));
    }

    private static RecipeShape<String> comp(String id, int slots) {
        return conv(id, "x", "y", slots, 1, 1);
    }

    private static RecipeShape<String> decomp(String id, long in, long outAmount) {
        return conv(id, "y", "x", 1, in, outAmount);
    }

    @SafeVarargs
    private static RecipeSetFilterResult analyze(RecipeSetFilterSettings s, RecipeShape<String>... recipes) {
        return RecipeSetFilter.analyze(List.of(recipes), s);
    }

    @Test
    @SuppressWarnings("unchecked")
    void nineSlotCompressionPairDetected() {
        var r = analyze(KEEP, comp("c", 9), decomp("d", 1, 9));
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("d"));
        assertNull(r.reason("c"));
        assertEquals(1, r.reversiblePairs());
        assertEquals(1, r.droppedReversible());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dropBothRemovesBoth() {
        var r = analyze(BOTH, comp("c", 9), decomp("d", 1, 9));
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("c"));
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("d"));
        assertEquals(1, r.reversiblePairs());
        assertEquals(2, r.droppedReversible());
    }

    @Test
    @SuppressWarnings("unchecked")
    void proportionalAmountsCount() {
        var r = analyze(KEEP, conv("c", "x", "y", 1, 18, 2), decomp("d", 1, 9));
        assertEquals(1, r.reversiblePairs());
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("d"));
        assertNull(r.reason("c"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void nonInverseAmountsIgnored() {
        var r = analyze(KEEP, comp("c", 9), decomp("d", 1, 4));
        assertEquals(0, r.reversiblePairs());
        assertTrue(r.excluded().isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void oneToOneKeptButCountedUnderKeepCompressing() {
        var keep = analyze(KEEP, comp("c", 1), decomp("d", 1, 1));
        assertTrue(keep.excluded().isEmpty());
        assertEquals(1, keep.reversiblePairs());
        assertEquals(0, keep.droppedReversible());
        var both = analyze(BOTH, comp("c", 1), decomp("d", 1, 1));
        assertEquals(ExclusionReason.REVERSIBLE, both.reason("c"));
        assertEquals(ExclusionReason.REVERSIBLE, both.reason("d"));
        assertEquals(1, both.reversiblePairs());
        assertEquals(2, both.droppedReversible());
    }

    /** {@code slots} slots of one item each, every slot accepting all of {@code from}. */
    private static RecipeShape<String> convAny(String id, Set<String> from, String to, int slots, long outAmount) {
        return shape(id, "r:" + id, false, false,
                java.util.Collections.nCopies(slots, new RecipeShape.Slot<>(from, 1)), List.of(out(to, outAmount)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unpackingRecipeWithBlockVariantsIsPaired() {
        var pack = conv("pack", "ingot", "block", 9, 1, 1);
        var unpack = convAny("unpack", set("block", "chiseled", "bricks"), "ingot", 1, 9);
        var keep = analyze(KEEP, pack, unpack);
        assertEquals(Set.of("unpack"), keep.excluded().keySet());
        assertEquals(ExclusionReason.REVERSIBLE, keep.reason("unpack"));
        assertEquals(1, keep.reversiblePairs());
        assertEquals(1, keep.droppedReversible());
        var both = analyze(BOTH, unpack, pack);
        assertEquals(Set.of("pack", "unpack"), both.excluded().keySet());
        assertEquals(1, both.reversiblePairs());
        assertEquals(2, both.droppedReversible());
    }

    @Test
    @SuppressWarnings("unchecked")
    void leadingVariantDoesNotHideThePair() {
        var r = analyze(KEEP, convAny("unpack", set("chiseled", "block"), "ingot", 1, 9),
                conv("pack", "ingot", "block", 9, 1, 1));
        assertEquals(Set.of("unpack"), r.excluded().keySet());
    }

    @Test
    @SuppressWarnings("unchecked")
    void bothRecipesMayAcceptSeveralItems() {
        var r = analyze(KEEP, convAny("pack", set("other_ingot", "ingot"), "block", 9, 1),
                convAny("unpack", set("block", "chiseled"), "ingot", 1, 9));
        assertEquals(Set.of("unpack"), r.excluded().keySet());
        assertEquals(1, r.reversiblePairs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyItemsThatFillEverySlotCount() {
        var shared = shape("pack", "r:pack", false, false,
                List.of(new RecipeShape.Slot<>(set("a", "ingot"), 4), new RecipeShape.Slot<>(set("ingot", "b"), 5)),
                List.of(out("block", 1)));
        assertEquals(Set.of("unpack"),
                analyze(KEEP, shared, conv("unpack", "block", "ingot", 1, 1, 9)).excluded().keySet());

        var mixed = shape("pack", "r:pack", false, false,
                List.of(new RecipeShape.Slot<>(set("a", "ingot"), 4), new RecipeShape.Slot<>(set("a", "b"), 5)),
                List.of(out("block", 1)));
        var r = analyze(KEEP, mixed, conv("unpack", "block", "ingot", 1, 1, 9));
        assertTrue(r.excluded().isEmpty());
        assertEquals(0, r.reversiblePairs());
    }

    /** 3 quartz blocks make 6 slabs, 2 slabs make 1 chiseled block: the amounts cancel out, but nobody undoes anything. */
    @Test
    @SuppressWarnings("unchecked")
    void amountsHaveToMirrorEachOtherWhenThereIsAChoice() {
        var slabs = convAny("slabs", set("quartz_block", "chiseled_quartz_block"), "slab", 3, 6);
        var chiseled = conv("chiseled", "slab", "chiseled_quartz_block", 2, 1, 1);
        for (var settings : List.of(KEEP, BOTH)) {
            var r = analyze(settings, slabs, chiseled);
            assertTrue(r.excluded().isEmpty());
            assertEquals(0, r.reversiblePairs());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void swappingVariantsOneToOneIsNoPair() {
        var r = analyze(BOTH, convAny("1", set("a", "b"), "c", 1, 1), convAny("2", set("c", "d"), "a", 1, 1));
        assertTrue(r.excluded().isEmpty());
        assertEquals(0, r.reversiblePairs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recipeAcceptingItsOwnProductIsNoPair() {
        var r = analyze(BOTH, convAny("copy", set("block", "ingot"), "ingot", 1, 9),
                conv("pack", "ingot", "block", 9, 1, 1));
        assertTrue(r.excluded().isEmpty());
    }

    @Test
    void largeVariantTableStaysAndIsFast() {
        int n = 600;
        List<String> variants = new java.util.ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            variants.add("v" + i);
        }
        List<RecipeShape<String>> recipes = new java.util.ArrayList<>(n + 2);
        for (int i = 0; i < n; i++) {
            Set<String> others = new LinkedHashSet<>(variants);
            others.remove("v" + i);
            // Two to one: equal amounts would be sorted out before the search for pairs.
            recipes.add(convAny("t" + i, others, "v" + i, 2, 1));
        }
        recipes.add(convAny("unpack", new LinkedHashSet<>(variants), "ingot", 1, 9));
        recipes.add(conv("pack", "ingot", "v" + (n - 1), 9, 1, 1));
        long start = System.nanoTime();
        var r = RecipeSetFilter.analyze(recipes, KEEP);
        assertTrue(System.nanoTime() - start < 2_000_000_000L);
        assertEquals(Set.of("unpack"), r.excluded().keySet());
        assertEquals(1, r.reversiblePairs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void offModeExcludesNothing() {
        var r = analyze(new RecipeSetFilterSettings(ReversibleMode.OFF, true, false),
                comp("c", 9), decomp("d", 1, 9));
        assertTrue(r.excluded().isEmpty());
        assertEquals(0, r.reversiblePairs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recipeInSeveralPairsExcludedOnce() {
        var r = analyze(KEEP, comp("c", 9), decomp("d1", 1, 9), decomp("d2", 1, 9));
        assertEquals(2, r.reversiblePairs());
        assertEquals(2, r.droppedReversible());
        var b = analyze(BOTH, comp("c", 9), decomp("d1", 1, 9), decomp("d2", 1, 9));
        assertEquals(3, b.droppedReversible());
    }

    @Test
    @SuppressWarnings("unchecked")
    void earlierExclusionReasonIsKeptForReversiblePair() {
        var hiddenComp = shape("c", "r:c", false, true, List.of(in("x", 1)), List.of(out("y", 1)));
        var s = new RecipeSetFilterSettings(ReversibleMode.DROP_BOTH, false, true);
        var r = analyze(s, hiddenComp, decomp("d", 1, 1));
        assertEquals(ExclusionReason.HIDDEN, r.reason("c"));
        assertNull(r.reason("d"));
        assertEquals(0, r.reversiblePairs());

        var all = new RecipeSetFilterSettings(ReversibleMode.DROP_BOTH, true, false);
        var dup = analyze(all, comp("c", 1), shape("c2", "z:c2", in("x", 1), out("y", 1)), decomp("d", 1, 1));
        assertEquals(ExclusionReason.DUPLICATE, dup.reason("c2"));
        assertEquals(ExclusionReason.REVERSIBLE, dup.reason("c"));
        assertEquals(ExclusionReason.REVERSIBLE, dup.reason("d"));
        assertEquals(1, dup.reversiblePairs());
    }

    private static RecipeShape<String> edge(String id, String from, String to) {
        return shape(id, "r:" + id, in(from, 1), out(to, 1));
    }

    @Test
    @SuppressWarnings("unchecked")
    void threeCycleCountedNotRemoved() {
        var r = analyzeDup(edge("1", "a", "b"), edge("2", "b", "c"), edge("3", "c", "a"));
        assertTrue(r.excluded().isEmpty());
        assertEquals(1, r.cycleGroups());
        assertEquals(3, r.recipesInCycles());
    }

    @Test
    @SuppressWarnings("unchecked")
    void twoCycleIsNotALongerCycle() {
        var r = analyzeDup(edge("1", "x", "y"), edge("2", "y", "x"));
        assertEquals(0, r.cycleGroups());
        assertEquals(0, r.recipesInCycles());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reversiblePairRemovedBeforeCycleCount() {
        // x->y->z->x is a 3-key cycle only while the reversible pair x<->y is still present.
        var r = analyze(BOTH, edge("1", "x", "y"), edge("2", "y", "x"), edge("3", "y", "z"), edge("4", "z", "x"));
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("1"));
        assertEquals(ExclusionReason.REVERSIBLE, r.reason("2"));
        assertEquals(0, r.cycleGroups());
        assertEquals(0, r.recipesInCycles());
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyPrimaryAlternativeFormsEdge() {
        var tag = shape("2", "r:2", false, false,
                List.of(new RecipeShape.Slot<>(set("c", "q"), 1)), List.of(out("a", 1)));
        var r = analyzeDup(edge("1", "a", "b"), edge("3", "b", "c"), tag);
        assertEquals(1, r.cycleGroups());
        assertEquals(3, r.recipesInCycles());
        var secondary = shape("2", "r:2", false, false,
                List.of(new RecipeShape.Slot<>(set("q", "c"), 1)), List.of(out("a", 1)));
        assertEquals(0, analyzeDup(edge("1", "a", "b"), edge("3", "b", "c"), secondary).cycleGroups());
    }

    @Test
    void hundredThousandRecipesUnderTwoSeconds() {
        int n = 100_000;
        List<RecipeShape<String>> recipes = new java.util.ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            recipes.add(edge("p" + i, "k" + i, "k" + ((i + 1) % n)));
        }
        long start = System.nanoTime();
        var r = RecipeSetFilter.analyze(recipes, DUP);
        assertTrue(System.nanoTime() - start < 2_000_000_000L);
        assertEquals(1, r.cycleGroups());
        assertEquals(n, r.recipesInCycles());
    }
}
