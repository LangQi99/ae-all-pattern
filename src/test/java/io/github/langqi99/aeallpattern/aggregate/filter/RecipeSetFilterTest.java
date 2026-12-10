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
}
