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
    }

    @Test
    @SuppressWarnings("unchecked")
    void tagSlotDoesNotQualify() {
        var tag = shape("c", "r:c", false, false,
                List.of(new RecipeShape.Slot<>(set("x", "x2"), 9)), List.of(out("y", 1)));
        var r = analyze(KEEP, tag, decomp("d", 1, 9));
        assertEquals(0, r.reversiblePairs());
        assertTrue(r.excluded().isEmpty());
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
}
