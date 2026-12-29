package io.github.langqi99.aeallpattern.aggregate.rules;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Decides per recipe whether it is published and which options it uses.
 *
 * <p>Precedence: manual state, then matching exclude rules, then options per bit (recipe override,
 * last matching option rule, pattern-wide base). {@code ruleMatches} is called at most once per
 * rule index and never when there are no rules.</p>
 */
public final class RuleEvaluator {
    public enum Decider {
        NONE,
        MANUAL,
        RULE
    }

    /** {@code ruleIndex} is -1 unless {@code decider == RULE}. */
    public record Resolution(boolean published, AggregatePatternOptions options, Decider decider, int ruleIndex) {
    }

    private RuleEvaluator() {
    }

    public static Resolution resolve(
            String patternId, AggregatePatternRules rules, AggregatePatternOptions base, IntPredicate ruleMatches) {
        ManualState manual = rules.manualState(patternId);
        if (manual == ManualState.FORCED_OFF) {
            return new Resolution(false, base, Decider.MANUAL, -1);
        }
        boolean forcedOn = manual == ManualState.FORCED_ON;

        List<RecipeRule> list = rules.rules();
        int setMask = 0;
        int valueMask = 0;
        int lastOptionRule = -1;
        for (int index = 0; index < list.size(); index++) {
            RecipeRule rule = list.get(index);
            if (!ruleMatches.test(index)) {
                continue;
            }
            if (rule.action() == RuleAction.EXCLUDE) {
                if (!forcedOn) {
                    return new Resolution(false, base, Decider.RULE, index);
                }
            } else if (!rule.overrides().isEmpty()) {
                OptionOverrides overrides = rule.overrides();
                setMask |= overrides.setMask();
                valueMask = (valueMask & ~overrides.setMask()) | overrides.valueMask();
                lastOptionRule = index;
            }
        }

        OptionOverrides recipe = rules.recipeOptions().get(patternId);
        if (recipe != null && !recipe.isEmpty()) {
            setMask |= recipe.setMask();
            valueMask = (valueMask & ~recipe.setMask()) | recipe.valueMask();
        }

        AggregatePatternOptions options =
                setMask == 0 ? base : new OptionOverrides(setMask, valueMask).applyTo(base);
        Decider decider = forcedOn ? Decider.MANUAL : lastOptionRule >= 0 ? Decider.RULE : Decider.NONE;
        return new Resolution(true, options, decider, !forcedOn && lastOptionRule >= 0 ? lastOptionRule : -1);
    }

    /** Whether the rules alone publish the recipe, ignoring its manual state. */
    public static boolean wouldPublishByRules(AggregatePatternRules rules, IntPredicate ruleMatches) {
        return excludingRule(rules, ruleMatches) < 0;
    }

    /** Index of the first matching exclude rule, ignoring manual states; -1 when the rules publish. */
    public static int excludingRule(AggregatePatternRules rules, IntPredicate ruleMatches) {
        List<RecipeRule> list = rules.rules();
        for (int index = 0; index < list.size(); index++) {
            if (list.get(index).action() == RuleAction.EXCLUDE && ruleMatches.test(index)) {
                return index;
            }
        }
        return -1;
    }
}
