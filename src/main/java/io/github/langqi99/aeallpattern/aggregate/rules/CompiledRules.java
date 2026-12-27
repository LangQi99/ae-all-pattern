package io.github.langqi99.aeallpattern.aggregate.rules;

import appeng.api.stacks.AEKey;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSearch;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Rules of one aggregate pattern prepared for one expansion pass: every query is parsed once and
 * display names are looked up through one cache per instance. Instances are not thread-safe;
 * {@link #of} is, and hands out a fresh instance per call.
 */
public final class CompiledRules {
    public static final CompiledRules EMPTY = new CompiledRules(AggregatePatternRules.EMPTY);

    /** Recently compiled rules by identity; decoded rules are memoized, so hits are common. */
    private static final int TEMPLATE_CACHE_SIZE = 16;
    private static final ArrayDeque<CompiledRules> TEMPLATES = new ArrayDeque<>(TEMPLATE_CACHE_SIZE);

    private final AggregatePatternRules rules;
    private final AggregatePatternSearch.SearchQuery[] queries;
    private final int stableHash;
    private Function<AEKey, String> names;

    private CompiledRules(AggregatePatternRules rules) {
        this.rules = rules;
        List<RecipeRule> list = rules.rules();
        this.queries = new AggregatePatternSearch.SearchQuery[list.size()];
        for (int index = 0; index < queries.length; index++) {
            queries[index] = AggregatePatternSearch.SearchQuery.parse(list.get(index).query());
        }
        this.stableHash = computeStableHash(rules);
    }

    /** A fresh instance sharing the immutable parts of {@code template}; the name cache is not shared. */
    private CompiledRules(CompiledRules template, Function<AEKey, String> names) {
        this.rules = template.rules;
        this.queries = template.queries;
        this.stableHash = template.stableHash;
        this.names = names;
    }

    public static CompiledRules of(AggregatePatternRules rules) {
        return of(rules, null);
    }

    /**
     * Compiled rules that look display names up through {@code names}, so one operation can share
     * a single name cache with its own searches; null creates a private cache on first use.
     */
    public static CompiledRules of(AggregatePatternRules rules, Function<AEKey, String> names) {
        if (rules == null || rules.isEmpty()) {
            return EMPTY;
        }
        return new CompiledRules(template(rules), names);
    }

    private static CompiledRules template(AggregatePatternRules rules) {
        synchronized (TEMPLATES) {
            for (CompiledRules template : TEMPLATES) {
                if (template.rules == rules) {
                    return template;
                }
            }
        }
        CompiledRules template = new CompiledRules(rules);
        synchronized (TEMPLATES) {
            if (TEMPLATES.size() >= TEMPLATE_CACHE_SIZE) {
                TEMPLATES.removeLast();
            }
            TEMPLATES.addFirst(template);
        }
        return template;
    }

    public AggregatePatternRules rules() {
        return rules;
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /** Publication and effective options of {@code recipe}; rule queries run only when needed. */
    public RuleEvaluator.Resolution resolve(AggregateRecipe recipe, AggregatePatternOptions base) {
        if (rules.isEmpty()) {
            return new RuleEvaluator.Resolution(true, base, RuleEvaluator.Decider.NONE, -1);
        }
        return RuleEvaluator.resolve(recipe.patternId(), rules, base, index -> matches(index, recipe));
    }

    public boolean matches(int ruleIndex, AggregateRecipe recipe) {
        if (names == null) {
            names = AggregatePatternSearch.cachingNameLookup();
        }
        return AggregatePatternSearch.matchesRecipe(
                recipe, queries[ruleIndex], rules.rules().get(ruleIndex).scope(), names);
    }

    /**
     * Hash of the rules that is identical across JVM runs (it ends up in virtual pattern ids):
     * enums are hashed by name, rule order counts, map order does not.
     */
    public int stableHash() {
        return stableHash;
    }

    private static int computeStableHash(AggregatePatternRules rules) {
        int hash = 1;
        for (RecipeRule rule : rules.rules()) {
            int ruleHash = rule.query().hashCode();
            ruleHash = 31 * ruleHash + rule.scope().name().hashCode();
            ruleHash = 31 * ruleHash + rule.action().name().hashCode();
            ruleHash = 31 * ruleHash + overridesHash(rule.overrides());
            hash = 31 * hash + ruleHash;
        }
        int manualHash = 0;
        for (Map.Entry<String, Boolean> entry : rules.manual().entrySet()) {
            manualHash += mix(mix(entry.getKey().hashCode()) + (entry.getValue() ? 1 : 2));
        }
        int optionsHash = 0;
        for (Map.Entry<String, OptionOverrides> entry : rules.recipeOptions().entrySet()) {
            optionsHash += mix(31 * mix(entry.getKey().hashCode()) + overridesHash(entry.getValue()));
        }
        int baselineHash = 0;
        for (int idHash : rules.baselineOff()) {
            baselineHash += mix(idHash);
        }
        return 31 * (31 * (31 * hash + manualHash) + optionsHash) + baselineHash;
    }

    /**
     * MurmurHash3 finalizer. Map entries are summed to be order-independent; without mixing, ids
     * that differ only in a counter cancel each other out.
     */
    private static int mix(int value) {
        value ^= value >>> 16;
        value *= 0x85ebca6b;
        value ^= value >>> 13;
        value *= 0xc2b2ae35;
        return value ^ value >>> 16;
    }

    /** Both masks have 14 bits, so they do not overlap, and {@link #mix} is bijective. */
    private static int overridesHash(OptionOverrides overrides) {
        return mix(overrides.setMask() << 14 | overrides.valueMask());
    }
}
