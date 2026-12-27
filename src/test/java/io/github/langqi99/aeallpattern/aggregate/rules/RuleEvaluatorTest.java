package io.github.langqi99.aeallpattern.aggregate.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleEvaluator.Decider;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleEvaluatorTest {
    private static final AggregatePatternOptions BASE = AggregatePatternOptions.DEFAULT;

    private static RecipeRule exclude(String query) {
        return new RecipeRule(query, AggregateSearchMode.ALL, RuleAction.EXCLUDE, OptionOverrides.NONE);
    }

    private static RecipeRule setOpt(int bit, boolean value) {
        return new RecipeRule("x", AggregateSearchMode.ALL, RuleAction.SET_OPTIONS,
                OptionOverrides.NONE.with(bit, value));
    }

    private static AggregatePatternRules rulesWith(RecipeRule... rules) {
        AggregatePatternRules result = AggregatePatternRules.EMPTY;
        for (RecipeRule rule : rules) {
            result = result.withRuleAdded(rule);
        }
        return result;
    }

    @Test
    void excludeRuleRemovesUnlessForcedOn() {
        var rules = rulesWith(exclude("@mekanism"));
        assertFalse(RuleEvaluator.resolve("a", rules, BASE, i -> true).published());
        assertTrue(RuleEvaluator.resolve("a", rules.withManual("a", ManualState.FORCED_ON), BASE, i -> true).published());
        assertEquals(Decider.MANUAL,
                RuleEvaluator.resolve("a", rules.withManual("a", ManualState.FORCED_ON), BASE, i -> true).decider());
    }

    @Test
    void forcedOffBeatsNoMatch() {
        assertFalse(RuleEvaluator.resolve("a",
                AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_OFF), BASE, i -> false).published());
    }

    @Test
    void laterOptionRuleWinsAndReorderFlips() {
        var rules = rulesWith(setOpt(7, true), setOpt(7, false));
        assertFalse(RuleEvaluator.resolve("a", rules, BASE, i -> true).options().removeInputFluids());
        assertTrue(RuleEvaluator.resolve("a", rules.withRuleMoved(1, -1), BASE, i -> true).options().removeInputFluids());
    }

    @Test
    void recipeOverrideBeatsRules() {
        var rules = rulesWith(setOpt(7, true)).withRecipeOptions("a", OptionOverrides.NONE.with(7, false));
        var resolution = RuleEvaluator.resolve("a", rules, BASE, i -> true);
        assertFalse(resolution.options().removeInputFluids());
        assertEquals(Decider.RULE, resolution.decider());
        var onlyRecipe = RuleEvaluator.resolve("a", rules, BASE, i -> false);
        assertFalse(onlyRecipe.options().removeInputFluids());
        assertEquals(Decider.NONE, onlyRecipe.decider());
    }

    @Test
    void emptyRulesReturnBaseUnchanged() {
        var r = RuleEvaluator.resolve("a", AggregatePatternRules.EMPTY, BASE,
                i -> { throw new AssertionError("must not match"); });
        assertTrue(r.published());
        assertSame(BASE, r.options());
        assertEquals(Decider.NONE, r.decider());
        assertEquals(-1, r.ruleIndex());
    }

    @Test
    void excludingRuleIndexReported() {
        var rules = rulesWith(setOpt(7, true), exclude("q"));
        var r = RuleEvaluator.resolve("a", rules, BASE, i -> i == 1);
        assertFalse(r.published());
        assertEquals(Decider.RULE, r.decider());
        assertEquals(1, r.ruleIndex());
    }

    @Test
    void optionRuleReportsLastSettingRule() {
        var rules = rulesWith(setOpt(7, true), setOpt(2, true), exclude("q"));
        var r = RuleEvaluator.resolve("a", rules, BASE, i -> i != 2);
        assertTrue(r.published());
        assertTrue(r.options().removeInputFluids());
        assertEquals(Decider.RULE, r.decider());
        assertEquals(1, r.ruleIndex());
    }

    @Test
    void matchesEvaluatedAtMostOncePerRule() {
        var rules = rulesWith(setOpt(7, true), exclude("q"), setOpt(3, true));
        List<Integer> calls = new ArrayList<>();
        RuleEvaluator.resolve("a", rules.withManual("a", ManualState.FORCED_ON), BASE, i -> {
            calls.add(i);
            return true;
        });
        assertEquals(calls.size(), calls.stream().distinct().count());
    }

    @Test
    void wouldPublishByRulesIgnoresManual() {
        var rules = rulesWith(exclude("q")).withManual("a", ManualState.FORCED_ON);
        assertFalse(RuleEvaluator.wouldPublishByRules(rules, i -> true));
        assertTrue(RuleEvaluator.wouldPublishByRules(rules, i -> false));
        assertTrue(RuleEvaluator.wouldPublishByRules(AggregatePatternRules.EMPTY, i -> true));
    }

    @Test
    void excludingRuleNamesTheFirstMatchingExcludeRule() {
        var rules = rulesWith(setOpt(0, true), exclude("a"), exclude("b"));
        assertEquals(1, RuleEvaluator.excludingRule(rules, i -> true));
        assertEquals(2, RuleEvaluator.excludingRule(rules, i -> i != 1));
        assertEquals(-1, RuleEvaluator.excludingRule(rules, i -> i == 0));
    }
}
