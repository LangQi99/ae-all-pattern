package io.github.langqi99.aeallpattern.aggregate.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CompiledRulesTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static AggregatePatternRules fixedRules() {
        return AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c"))
                .withRuleAdded(new RecipeRule("@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE,
                        OptionOverrides.NONE))
                .withRuleAdded(new RecipeRule("$ingots", AggregateSearchMode.INPUTS, RuleAction.SET_OPTIONS,
                        OptionOverrides.NONE.with(7, true).with(1, false)))
                .withManual("d", ManualState.FORCED_OFF)
                .withRecipeOptions("c", OptionOverrides.NONE.with(3, true));
    }

    /** The hash ends up in virtual pattern ids; it must never change between releases. */
    @Test
    void stableHashIsPinned() {
        assertEquals(2100886495, CompiledRules.of(fixedRules()).stableHash());
    }

    /** Option settings with up to three options set must not share a hash, or an edit has no effect. */
    @Test
    void stableHashSeparatesOptionSettings() {
        List<OptionOverrides> settings = new ArrayList<>();
        addSettings(settings, OptionOverrides.NONE, 0, 3);
        Set<Integer> ofRules = new HashSet<>();
        Set<Integer> ofRecipes = new HashSet<>();
        for (OptionOverrides overrides : settings) {
            ofRules.add(CompiledRules.of(AggregatePatternRules.EMPTY.withRuleAdded(new RecipeRule(
                    "a", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS, overrides))).stableHash());
            ofRecipes.add(CompiledRules.of(AggregatePatternRules.EMPTY.withRecipeOptions("a", overrides))
                    .stableHash());
        }
        assertEquals(settings.size(), ofRules.size());
        assertEquals(settings.size(), ofRecipes.size());
    }

    private static void addSettings(List<OptionOverrides> settings, OptionOverrides base, int from, int more) {
        settings.add(base);
        for (int option = from; more > 0 && option < Integer.bitCount(OptionOverrides.OVERRIDABLE_MASK); option++) {
            addSettings(settings, base.with(option, true), option + 1, more - 1);
            addSettings(settings, base.with(option, false), option + 1, more - 1);
        }
    }

    /** A choice must not rename the recipes it leaves alone. */
    @Test
    void stableHashIgnoresIngredients() {
        var birch = List.of(AEItemKey.of(Items.BIRCH_PLANKS));
        var choices = new IngredientChoices(birch, Map.of("a", birch));
        for (var rules : List.of(AggregatePatternRules.EMPTY, fixedRules())) {
            assertEquals(CompiledRules.of(rules).stableHash(),
                    CompiledRules.of(rules.withIngredients(choices)).stableHash());
        }
    }

    @Test
    void stableHashSeesManualValueAndBaseline() {
        var on = AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_ON);
        var off = AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_OFF);
        assertNotEquals(CompiledRules.of(on).stableHash(), CompiledRules.of(off).stableHash());
        var migrated = fixedRules();
        assertNotEquals(CompiledRules.of(migrated).stableHash(),
                CompiledRules.of(migrated.withManual("b", ManualState.FOLLOW)).stableHash());
    }

    @Test
    void compiledInstancesAreFreshButShareTheParsedRules() {
        var rules = fixedRules();
        var first = CompiledRules.of(rules);
        var second = CompiledRules.of(rules);
        assertNotSame(first, second);
        assertSame(first.rules(), second.rules());
        assertEquals(first.stableHash(), second.stableHash());
    }

    /** The hash is also the expansion cache key, so structured ids must not cancel each other out. */
    @Test
    void stableHashSeparatesSwappedStatesAndEqualIdSums() {
        var off = ManualState.FORCED_OFF;
        var on = ManualState.FORCED_ON;
        var empty = AggregatePatternRules.EMPTY;
        assertNotEquals(CompiledRules.of(empty.withManual("a", on).withManual("b", off)).stableHash(),
                CompiledRules.of(empty.withManual("a", off).withManual("b", on)).stableHash());
        assertNotEquals(CompiledRules.of(empty.withManual("x/r1", off).withManual("x/r4", off)).stableHash(),
                CompiledRules.of(empty.withManual("x/r2", off).withManual("x/r3", off)).stableHash());
        var ids = List.of("x/r0", "x/r1", "x/r2", "x/r3", "x/r4");
        var base = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("x/r0")), ids);
        assertNotEquals(
                CompiledRules.of(base.withManual("x/r1", ManualState.FOLLOW).withManual("x/r4", ManualState.FOLLOW)).stableHash(),
                CompiledRules.of(base.withManual("x/r2", ManualState.FOLLOW).withManual("x/r3", ManualState.FOLLOW)).stableHash());
    }
}
