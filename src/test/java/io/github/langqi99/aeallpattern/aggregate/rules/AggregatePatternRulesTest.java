package io.github.langqi99.aeallpattern.aggregate.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregatePatternRulesTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void overridesApplyOnlySetBits() {
        var base = AggregatePatternOptions.DEFAULT;
        var o = OptionOverrides.NONE.with(7, true).with(1, false);
        assertTrue(o.applyTo(base).removeInputFluids());
        assertFalse(o.applyTo(base).ignoreOutputComponents());
        assertEquals(base.skipProbabilisticMainOutput(), o.applyTo(base).skipProbabilisticMainOutput());
        assertEquals(base.recipeFilters(), o.applyTo(base).recipeFilters());
        assertNull(o.with(7, null).get(7));
    }

    @Test
    void blankQueryRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RecipeRule("  ", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
        assertThrows(IllegalArgumentException.class, () -> new RecipeRule("x".repeat(65), AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
    }

    @Test
    void blankQueryRejectedByCodec() {
        var json = com.google.gson.JsonParser.parseString("{\"query\":\" \",\"scope\":\"outputs\",\"action\":\"exclude\"}");
        assertTrue(RecipeRule.CODEC.parse(JsonOps.INSTANCE, json).result().isEmpty());
    }

    @Test
    void excludeNormalizesOverrides() {
        var rule = new RecipeRule("a", AggregateSearchMode.ALL, RuleAction.EXCLUDE, OptionOverrides.NONE.with(0, true));
        assertTrue(rule.overrides().isEmpty());
    }

    @Test
    void overridesIgnoreNonOverridableBits() {
        assertEquals(OptionOverrides.NONE, new OptionOverrides(1 << 14, 1 << 14));
        assertEquals(0x3FFF, new OptionOverrides(-1, -1).setMask());
    }

    @Test
    void migrateNonInvertedKeepsDisabledAsForcedOff() {
        var old = new AggregatePatternSelection(false, List.of("b"));
        var r = AggregatePatternRules.migrate(old, List.of("a", "b", "c"));
        assertEquals(ManualState.FOLLOW, r.manualState("a"));
        assertEquals(ManualState.FORCED_OFF, r.manualState("b"));
        assertEquals(old.reconciled(List.of("a", "b", "c")), r.legacySelection(List.of("a", "b", "c")));
    }

    @Test
    void migrateInvertedForcesEverythingElseOff() {
        var old = new AggregatePatternSelection(true, List.of("a"));
        var r = AggregatePatternRules.migrate(old, List.of("a", "b", "c"));
        assertEquals(ManualState.FORCED_ON, r.manualState("a"));
        assertEquals(ManualState.FORCED_OFF, r.manualState("b"));
        assertEquals(ManualState.FORCED_OFF, r.manualState("c"));
        assertEquals(old.reconciled(List.of("a", "b", "c")), r.legacySelection(List.of("a", "b", "c")));
    }

    @Test
    void migrateTieKeepsLegacySelection() {
        var current = List.of("a", "b");
        var old = new AggregatePatternSelection(true, List.of("a"));
        assertEquals(old.reconciled(current), AggregatePatternRules.migrate(old, current).legacySelection(current));
    }

    @Test
    void legacySelectionIgnoresInvalidCatalogIds() {
        var current = java.util.Arrays.asList("a", "b", "c", "x".repeat(161), " ", null);
        var old = new AggregatePatternSelection(true, List.of("a"));
        var r = AggregatePatternRules.migrate(old, current);
        assertEquals(old.reconciled(current), r.legacySelection(current));
    }

    @Test
    void legacySelectionMatchesForNoneEnabledAndNonInvertedTie() {
        var current = List.of("a", "b");
        var none = new AggregatePatternSelection(true, List.of());
        assertEquals(none.reconciled(current), AggregatePatternRules.migrate(none, current).legacySelection(current));
        var tie = new AggregatePatternSelection(false, List.of("a"));
        assertEquals(tie.reconciled(current), AggregatePatternRules.migrate(tie, current).legacySelection(current));
    }

    @Test
    void migrateNullOrAllEnabledIsEmpty() {
        assertSame(AggregatePatternRules.EMPTY, AggregatePatternRules.migrate(null, List.of("a")));
        assertSame(AggregatePatternRules.EMPTY, AggregatePatternRules.migrate(AggregatePatternSelection.ALL_ENABLED, List.of("a")));
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(false, List.of("gone")), List.of("a"));
        assertTrue(r.manual().isEmpty());
    }

    @Test
    void reconcileDropsMissingAndNewFollowRules() {
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b"))
                .withRecipeOptions("b", OptionOverrides.NONE.with(0, true))
                .reconciled(List.of("a", "c"));
        assertFalse(r.manual().containsKey("b"));
        assertFalse(r.recipeOptions().containsKey("b"));
        assertEquals(ManualState.FOLLOW, r.manualState("c"));
    }

    @Test
    void ruleLimitAndMoves() {
        var r = AggregatePatternRules.EMPTY;
        for (int i = 0; i < 33; i++) {
            r = r.withRuleAdded(new RecipeRule("q" + i, AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
        }
        assertEquals(32, r.rules().size());
        assertEquals("q1", r.withRuleMoved(1, -1).rules().getFirst().query());
        assertSame(r, r.withRuleMoved(0, -1));
    }

    @Test
    void manualAndOptionEditing() {
        var r = AggregatePatternRules.EMPTY
                .withManual("a", ManualState.FORCED_ON)
                .withManual("b", ManualState.FORCED_OFF)
                .withRecipeOptions("a", OptionOverrides.NONE.with(2, false));
        assertTrue(r.hasRulesOrOptions());
        assertEquals(ManualState.FORCED_OFF, r.manualState("b"));
        assertFalse(r.withManual("b", ManualState.FOLLOW).manual().containsKey("b"));
        assertFalse(r.withRecipeOptions("a", OptionOverrides.NONE).hasRulesOrOptions());
        assertTrue(r.withoutAllManual().manual().isEmpty());
        assertEquals(1, r.withoutManual(List.of("a")).manual().size());
        assertThrows(IllegalArgumentException.class, () -> AggregatePatternRules.EMPTY.withManual("x".repeat(161), ManualState.FORCED_ON));
    }

    @Test
    void codecRoundTrip() {
        var r = AggregatePatternRules.EMPTY
                .withRuleAdded(new RecipeRule("@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE))
                .withRuleAdded(new RecipeRule("$tag", AggregateSearchMode.INPUTS, RuleAction.SET_OPTIONS, OptionOverrides.NONE.with(7, true).with(1, false)))
                .withManual("a", ManualState.FORCED_ON)
                .withManual("b", ManualState.FORCED_OFF)
                .withRecipeOptions("c", OptionOverrides.NONE.with(3, true));
        var json = AggregatePatternRules.CODEC.encodeStart(JsonOps.INSTANCE, r).getOrThrow();
        var decoded = AggregatePatternRules.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(r, decoded);
        assertEquals(List.of("a", "b"), List.copyOf(decoded.manual().keySet()));
    }

    @Test
    void migrateInvertedStoresBaselineInsteadOfForcedOffIds() {
        var old = new AggregatePatternSelection(true, List.of("a"));
        var r = AggregatePatternRules.migrate(old, List.of("a", "b", "c"));
        assertEquals(java.util.Map.of("a", true), r.manual());
        assertEquals(java.util.Set.of("b".hashCode(), "c".hashCode()), r.baselineOff());
        // Recipes that were not in the catalog at migration follow the rules.
        assertEquals(ManualState.FOLLOW, r.manualState("d"));
    }

    @Test
    void manualEditsOverrideTheBaseline() {
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c"));
        assertSame(r, r.withManual("b", ManualState.FORCED_OFF));
        var follow = r.withManual("b", ManualState.FOLLOW);
        assertEquals(ManualState.FOLLOW, follow.manualState("b"));
        assertEquals(ManualState.FORCED_OFF, follow.manualState("c"));
        assertFalse(follow.baselineOff().contains("b".hashCode()));
        var on = r.withManual("b", ManualState.FORCED_ON);
        assertEquals(ManualState.FORCED_ON, on.manualState("b"));
        assertEquals(ManualState.FORCED_OFF, on.withManual("b", ManualState.FORCED_OFF).manualState("b"));
        assertEquals(ManualState.FOLLOW, on.withManual("b", ManualState.FOLLOW).manualState("b"));
    }

    @Test
    void resetsClearTheBaseline() {
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c"));
        var partial = r.withoutManual(List.of("a", "b"));
        assertEquals(ManualState.FOLLOW, partial.manualState("a"));
        assertEquals(ManualState.FOLLOW, partial.manualState("b"));
        assertEquals(ManualState.FORCED_OFF, partial.manualState("c"));
        assertSame(r, r.withoutManual(List.of("zzz")));
        assertTrue(r.withoutAllManual().isEmpty());
    }

    @Test
    void reconcileDropsBaselineHashesOfRemovedRecipes() {
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c"));
        var reconciled = r.reconciled(List.of("a", "c"));
        assertEquals(java.util.Set.of("c".hashCode()), reconciled.baselineOff());
        assertSame(r, r.reconciled(List.of("a", "b", "c")));
    }

    @Test
    void codecStoresForcedListsAndBaselineArray() {
        var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c"))
                .withManual("c", ManualState.FORCED_ON)
                .withManual("d", ManualState.FORCED_OFF);
        var tag = (net.minecraft.nbt.CompoundTag) AggregatePatternRules.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, r)
                .getOrThrow();
        assertFalse(tag.contains("manual"));
        assertEquals(net.minecraft.nbt.Tag.TAG_LIST, tag.getTagType("forced_on"));
        assertEquals(net.minecraft.nbt.Tag.TAG_LIST, tag.getTagType("forced_off"));
        assertEquals(net.minecraft.nbt.Tag.TAG_INT_ARRAY, tag.getTagType("baseline_off"));
        var decoded = AggregatePatternRules.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag)
                .getOrThrow();
        assertEquals(r, decoded);
        assertEquals(ManualState.FORCED_OFF, decoded.manualState("b"));
        assertEquals(ManualState.FORCED_ON, decoded.manualState("c"));
        // Equal values always encode to equal tags (sorted baseline), so loads never rewrite the stack.
        assertEquals(tag, AggregatePatternRules.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, decoded).result().orElseThrow());
    }

    @Test
    void invertedMigrationOfLargeCatalogStaysSmall() throws java.io.IOException {
        List<String> ids = new java.util.ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            ids.add(String.format("examplemod:some_long_recipe_path/processing/recipe_number_%08d", i));
        }
        var old = new AggregatePatternSelection(true, ids.subList(0, 100));
        var r = AggregatePatternRules.migrate(old, ids);
        var tag = AggregatePatternRules.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, r).result().orElseThrow();
        var root = new net.minecraft.nbt.CompoundTag();
        root.put("rules", tag);
        var bytes = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.write(root, new java.io.DataOutputStream(bytes));
        assertTrue(bytes.size() < 64 * 1024, "migrated tag is " + bytes.size() + " bytes");
        assertEquals(old.reconciled(ids), r.legacySelection(ids));
    }

    /** A present but unreadable field must fail the whole value, or the store would erase it. */
    @Test
    void codecRejectsUnreadablePresentFields() {
        for (String json : List.of(
                "{\"rules\":[{\"query\":\"x\",\"scope\":\"outputs\",\"action\":\"future_action\"}]}",
                "{\"rules\":[{\"query\":\"x\",\"scope\":\"outputs\",\"action\":\"exclude\"},"
                        + "{\"query\":\" \",\"scope\":\"outputs\",\"action\":\"exclude\"}],\"forced_off\":[\"a\"]}",
                "{\"rules\":[{\"query\":\"x\",\"scope\":\"outputs\",\"action\":\"set_options\",\"overrides\":{\"set\":\"?\"}}]}",
                "{\"forced_on\":5}",
                "{\"baseline_off\":\"?\"}")) {
            assertTrue(AggregatePatternRules.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(json))
                    .result().isEmpty(), json);
        }
        assertEquals(AggregatePatternRules.EMPTY, AggregatePatternRules.CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("{}")).result().orElseThrow());
    }

    @Test
    void legacySelectionKeepsInvertedModeAcrossNoOpClicksAtTies() {
        var current = List.of("a", "b");
        var old = new AggregatePatternSelection(true, List.of("a"));
        var clicked = AggregatePatternRules.migrate(old, current)
                .withManual("a", ManualState.FORCED_OFF)
                .withManual("a", ManualState.FOLLOW);
        assertEquals(old.reconciled(current), clicked.legacySelection(current));
    }

    /** Item keys are written through the registries. */
    private static <T> DynamicOps<T> registryOps(DynamicOps<T> ops) {
        return RegistryOps.create(ops, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
    }

    private static IngredientChoices someChoices() {
        var potion = AEItemKey.of(PotionContents.createItemStack(Items.POTION, Potions.HEALING));
        var birch = AEItemKey.of(Items.BIRCH_PLANKS);
        return new IngredientChoices(List.of(birch, potion),
                Map.of("a", List.of(potion), "b", List.of(AEItemKey.of(Items.GLASS), birch)));
    }

    private static <T> T encode(DynamicOps<T> ops, AggregatePatternRules rules) {
        return AggregatePatternRules.CODEC.encodeStart(registryOps(ops), rules)
                .getOrThrow();
    }

    private static <T> AggregatePatternRules decode(DynamicOps<T> ops, T value) {
        return AggregatePatternRules.CODEC.parse(registryOps(ops), value)
                .getOrThrow();
    }

    @Test
    void ingredientChoicesRoundTrip() {
        var rules = AggregatePatternRules.EMPTY.withIngredients(someChoices());
        assertEquals(someChoices(), decode(NbtOps.INSTANCE, encode(NbtOps.INSTANCE, rules)).ingredients());
        assertEquals(someChoices(), decode(JsonOps.INSTANCE, encode(JsonOps.INSTANCE, rules)).ingredients());
    }

    @Test
    void oldRulesHaveNoIngredientFields() {
        var rules = AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_OFF);
        var tag = (CompoundTag) encode(NbtOps.INSTANCE, rules);
        assertFalse(tag.contains("ingredients"));
        assertFalse(tag.contains("recipe_ingredients"));
        assertEquals(IngredientChoices.EMPTY, decode(NbtOps.INSTANCE, tag).ingredients());
    }

    @Test
    void itemsOfRemovedModsAreSkipped() {
        String removed = "{\"id\":\"removedmod:planks\"}";
        String birch = "{\"id\":\"minecraft:birch_planks\"}";
        var json = com.google.gson.JsonParser.parseString("{\"forced_off\":[\"x\"],"
                + "\"ingredients\":[" + removed + "," + birch + "],"
                + "\"recipe_ingredients\":[{\"id\":\"a\",\"items\":[" + removed + "," + birch + "]},"
                + "{\"id\":\"b\",\"items\":[" + removed + "]}]}");
        var rules = decode(JsonOps.INSTANCE, json);
        var kept = List.of(AEItemKey.of(Items.BIRCH_PLANKS));
        assertEquals(new IngredientChoices(kept, Map.of("a", kept)), rules.ingredients());
        assertEquals(ManualState.FORCED_OFF, rules.manualState("x"));
    }

    @Test
    void everyEditKeepsTheIngredients() {
        var rule = new RecipeRule("q", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE);
        var other = new RecipeRule("r", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE);
        var rules = AggregatePatternRules.EMPTY
                .withIngredients(someChoices())
                .withRuleAdded(rule)
                .withRuleAdded(other)
                .withManual("a", ManualState.FORCED_ON);
        for (var edited : List.of(
                rules,
                rules.withManual("b", ManualState.FORCED_OFF),
                rules.withoutManual(List.of("a")),
                rules.withoutAllManual(),
                rules.withRuleReplaced(0, other),
                rules.withRuleRemoved(0),
                rules.withRuleMoved(0, 1),
                rules.withRecipeOptions("a", OptionOverrides.NONE.with(2, false)))) {
            assertEquals(someChoices(), edited.ingredients(), edited.toString());
        }
    }

    @Test
    void reconcileDropsTheIngredientsOfMissingRecipes() {
        var rules = AggregatePatternRules.EMPTY.withIngredients(someChoices());
        assertSame(rules, rules.reconciled(List.of("a", "b")));
        var reconciled = rules.reconciled(List.of("b")).ingredients();
        assertEquals(someChoices().everywhere(), reconciled.everywhere());
        assertEquals(java.util.Set.of("b"), reconciled.byRecipe().keySet());
    }

    @Test
    void ingredientsAreContentButNoRules() {
        var rules = AggregatePatternRules.EMPTY.withIngredients(someChoices());
        assertFalse(rules.isEmpty());
        assertFalse(rules.hasRulesOrOptions());
    }

    /** Published ids and older versions depend on the list form, the order and the choice at a tie. */
    @Test
    void legacySelectionIsWhatAnOlderVersionStoresForTheStates() {
        var random = new Random(7);
        for (int round = 0; round < 2_000; round++) {
            // A catalog in any order, with repeated and invalid ids.
            List<String> ids = random.ints(random.nextInt(14), 0, 11)
                    .mapToObj(index -> index == 10 ? " " : "r" + index).toList();
            Map<String, Boolean> manual = new LinkedHashMap<>();
            Set<Integer> baseline = new HashSet<>();
            for (int index = 0; index < 10; index++) {
                if (random.nextInt(3) == 0) {
                    manual.put("r" + index, random.nextInt(3) == 0);
                }
                if (round % 2 == 0 && random.nextInt(3) == 0) {
                    baseline.add(("r" + index).hashCode());
                }
            }
            var rules = new AggregatePatternRules(List.of(), manual, Map.of(), baseline);
            Map<ManualState, List<String>> byState = ids.stream().filter(id -> !id.isBlank())
                    .collect(Collectors.groupingBy(rules::manualState));
            boolean inverted = !baseline.isEmpty() || byState.containsKey(ManualState.FORCED_ON);
            List<String> off = byState.getOrDefault(ManualState.FORCED_OFF, List.of());
            List<String> listed = inverted
                    ? ids.stream().filter(id -> !id.isBlank() && !off.contains(id)).toList() : off;
            assertEquals(new AggregatePatternSelection(inverted, listed).reconciled(ids), rules.legacySelection(ids),
                    () -> rules + " over " + ids);
        }
    }

    /** Caches compare the rules by identity. */
    @Test
    void aSelectionWithTheSameStatesReturnsTheSameRules() {
        var ids = List.of("a", "b", "c");
        var rules = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), ids)
                .withManual("c", ManualState.FOLLOW);
        assertSame(rules, rules.withSelection(new AggregatePatternSelection(true, List.of("c", "a")), ids));
        assertSame(rules, rules.withSelection(new AggregatePatternSelection(false, List.of("b", "gone")), ids));
    }

    /** "Aa" and "BB" have the same hash: through the baseline, switching one off would take the other along. */
    @Test
    void aSelectionSwitchesNoRecipeOffThroughASharedHash() {
        assertEquals("Aa".hashCode(), "BB".hashCode());
        var ids = List.of("Aa", "BB", "c", "d");
        var rules = AggregatePatternRules.EMPTY.withSelection(new AggregatePatternSelection(true, List.of("Aa")), ids);
        assertEquals(Map.of("BB", false), rules.manual());
        assertEquals(Set.of("c".hashCode(), "d".hashCode()), rules.baselineOff());
        assertEquals(ManualState.FOLLOW, rules.manualState("Aa"));
    }

    /** A catalog that cannot be read reports no id; nothing may be dropped then. */
    @Test
    void reconcilingWithAnUnknownCatalogKeepsEverything() {
        var rules = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b"))
                .withRecipeOptions("a", OptionOverrides.NONE.with(3, true));
        assertSame(rules, rules.reconciled(List.of()));
    }

    /** The tooltip counts with this; a pin beats the migration baseline. */
    @Test
    void switchedOffCountSubtractsPinsThatTurnABaselinedRecipeOn() {
        var off = AggregatePatternRules.migrate(
                new AggregatePatternSelection(true, List.of("a")), List.of("a", "b", "c", "d"));
        assertEquals(3, off.switchedOffCount());
        var pinned = new AggregatePatternRules(List.of(), Map.of("b", true, "e", false),
                Map.of(), off.baselineOff());
        assertEquals(3, pinned.switchedOffCount());
        assertEquals(0, AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_ON).switchedOffCount());
    }
}
