package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.electronwill.nightconfig.core.CommentedConfig;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import io.github.langqi99.aeallpattern.config.TestLoadedConfigs;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PreferredRecipesTest {
    private static final IngredientPreference VANILLA = IngredientPreference.of(List.of("minecraft"));
    private static final IngredientPreference BOTANIA = IngredientPreference.of(List.of("botania"));
    private static final IngredientPreference EMPTY = IngredientPreference.of(List.of());
    private static final ResourceLocation GLASS_TAG = ResourceLocation.fromNamespaceAndPath("forge", "glass");

    private static final ResourceLocation PLANKS_TAG = ResourceLocation.fromNamespaceAndPath("minecraft", "planks");

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
        // Choices respect the tag expansion limit, and NeoForge refuses to read a config that is not loaded.
        AeAllPatternCommonConfig.SPEC.acceptConfig(
                TestLoadedConfigs.of(AeAllPatternCommonConfig.SPEC, CommentedConfig.inMemory()));
    }

    private static GenericStack stack(Item item, long amount) {
        return new GenericStack(AEItemKey.of(item), amount);
    }

    private static AggregateRecipe recipe(String id, AggregateInputSlot... slots) {
        return new AggregateRecipe(
                id, ResourceLocation.fromNamespaceAndPath("aeallpattern", id), AggregatePatternKind.PROCESSING,
                List.of(slots).stream().map(AggregateInputSlot::primary).toList(), List.of(slots),
                List.of(stack(Items.CHEST, 1)), 0, 1, false);
    }

    @Test
    void tagSlotLeadsWithThePreferredMemberAndKeepsIdTagAmountAndCatalystMark() {
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 3)), Optional.of(GLASS_TAG), true);
        AggregateRecipe stored = recipe("glass", slot);
        AggregateRecipe seen = PreferredRecipes.view(List.of(stored), VANILLA,
                tag -> List.of(Items.GLASS, Items.BLACK_STAINED_GLASS)).getFirst();
        assertEquals(List.of(stack(Items.GLASS, 3)), seen.inputs());
        assertEquals(stored.patternId(), seen.patternId());
        assertEquals(slot.itemTag(), seen.inputSlots().getFirst().itemTag());
        assertTrue(seen.inputSlots().getFirst().viewerCatalyst());
    }

    @Test
    void alternativesAreReorderedNotDropped() {
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1)), Optional.empty());
        AggregateRecipe seen = PreferredRecipes.view(List.of(recipe("planks", slot)),
                IngredientPreference.of(List.of("minecraft:birch_planks")), tag -> List.of()).getFirst();
        assertEquals(List.of(stack(Items.BIRCH_PLANKS, 1), stack(Items.ACACIA_PLANKS, 1)),
                seen.inputSlots().getFirst().alternatives());
    }

    @Test
    void recipesWithoutABetterCandidateAreTheSameObjects() {
        AggregateRecipe exact = recipe("exact", AggregateInputSlot.exact(stack(Items.IRON_INGOT, 1)));
        AggregateRecipe missingTag = recipe("missing", new AggregateInputSlot(
                List.of(stack(Items.GLASS, 1)), Optional.of(ResourceLocation.fromNamespaceAndPath("gone", "tag"))));
        List<AggregateRecipe> seen = PreferredRecipes.view(List.of(exact, missingTag), VANILLA, tag -> List.of());
        assertSame(exact, seen.getFirst());
        assertSame(missingTag, seen.get(1));
    }

    @Test
    void unlistedCandidatesAndAnAlreadyLeadingOneChangeNothing() {
        AggregateRecipe leading = recipe("leading", new AggregateInputSlot(
                List.of(stack(Items.GLASS, 1)), Optional.of(GLASS_TAG)));
        assertSame(leading, PreferredRecipes.view(List.of(leading), VANILLA,
                tag -> List.of(Items.GLASS, Items.BLACK_STAINED_GLASS)).getFirst());
        AggregateRecipe unlisted = recipe("unlisted", new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1)), Optional.of(GLASS_TAG)));
        // Nothing is listed, so the first id leads, and black stained glass is that one.
        assertSame(unlisted, PreferredRecipes.view(List.of(unlisted), BOTANIA,
                tag -> List.of(Items.GLASS, Items.BLACK_STAINED_GLASS)).getFirst());
    }

    @Test
    void changedRecipesKeepOutputFlagsAndHiddenMark() {
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1)), Optional.of(GLASS_TAG));
        AggregateRecipe flagged = new AggregateRecipe(
                "flagged", ResourceLocation.fromNamespaceAndPath("aeallpattern", "flagged"), AggregatePatternKind.PROCESSING,
                List.of(slot.primary()), List.of(slot),
                List.of(stack(Items.CHEST, 1), stack(Items.STICK, 1)), 0b10, 40, true);
        AggregateRecipe seen = PreferredRecipes.view(List.of(flagged), VANILLA, tag -> List.of(Items.GLASS)).getFirst();
        assertEquals(List.of(stack(Items.GLASS, 1)), seen.inputs());
        assertEquals(0b10, seen.probabilisticOutputMask());
        assertTrue(seen.hiddenIngredients());
        assertEquals(40, seen.processingTicks());
        assertEquals(flagged.outputs(), seen.outputs());
        assertEquals(flagged.recipeId(), seen.recipeId());
    }

    @Test
    void anInputThatTheRecipeReturnsIsNotSwapped() {
        // The stored outputs belong to the stored candidate: another tool would not come back as this one.
        AggregateInputSlot byTag = new AggregateInputSlot(
                List.of(stack(Items.DIAMOND_PICKAXE, 1)), Optional.of(ResourceLocation.fromNamespaceAndPath("forge", "tools")));
        AggregateInputSlot byList = new AggregateInputSlot(
                List.of(stack(Items.DIAMOND_PICKAXE, 1), stack(Items.IRON_PICKAXE, 1)), Optional.empty());
        for (AggregateInputSlot slot : List.of(byTag, byList)) {
            AggregateRecipe stored = new AggregateRecipe(
                    "returned", ResourceLocation.fromNamespaceAndPath("aeallpattern", "returned"), AggregatePatternKind.PROCESSING,
                    List.of(slot.primary()), List.of(slot),
                    List.of(stack(Items.CHEST, 1), stack(Items.DIAMOND_PICKAXE, 1)), 0, 1, false);
            assertSame(stored, PreferredRecipes.view(List.of(stored),
                    IngredientPreference.of(List.of("minecraft:iron_pickaxe")),
                    tag -> List.of(Items.DIAMOND_PICKAXE, Items.IRON_PICKAXE)).getFirst());
        }
    }

    @Test
    void onlyMachineRecipesKeepAReturnedInput() {
        // Vanilla recipe kinds compute their result from the inputs, so any candidate is right there.
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1)), Optional.of(GLASS_TAG));
        AggregateRecipe stored = new AggregateRecipe(
                "cut", ResourceLocation.fromNamespaceAndPath("aeallpattern", "cut"), AggregatePatternKind.STONECUTTING,
                List.of(slot.primary()), List.of(slot), List.of(stack(Items.BLACK_STAINED_GLASS, 1)), 0, 1, false);
        assertEquals(List.of(stack(Items.GLASS, 1)), PreferredRecipes.view(List.of(stored), VANILLA,
                tag -> List.of(Items.GLASS, Items.BLACK_STAINED_GLASS)).getFirst().inputs());
    }

    @Test
    void aResultThatCopiesItsInputsKeepsTheStoredInputs() {
        // An armor trim: the stored result shows this armor with this material.
        ItemStack trimmed = new ItemStack(Items.CHAINMAIL_BOOTS);
        CustomData.update(DataComponents.CUSTOM_DATA, trimmed, tag -> tag.putString("Trim", "amethyst"));
        List<AggregateInputSlot> slots = List.of(
                AggregateInputSlot.exact(stack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, 1)),
                new AggregateInputSlot(List.of(stack(Items.CHAINMAIL_BOOTS, 1)),
                        Optional.of(ResourceLocation.fromNamespaceAndPath("minecraft", "trimmable_armor"))),
                new AggregateInputSlot(List.of(stack(Items.AMETHYST_SHARD, 1), stack(Items.DIAMOND, 1)),
                        Optional.empty()));
        IngredientPreference preference =
                IngredientPreference.of(List.of("minecraft", "minecraft:diamond"));
        for (AggregatePatternKind kind : List.of(AggregatePatternKind.SMITHING, AggregatePatternKind.CRAFTING)) {
            AggregateRecipe stored = new AggregateRecipe(
                    "trim", ResourceLocation.fromNamespaceAndPath("minecraft", "trim"), kind,
                    slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                    List.of(new GenericStack(AEItemKey.of(trimmed), 1)), 0, 1, false);
            assertSame(stored, PreferredRecipes.view(List.of(stored), preference,
                    tag -> List.of(Items.NETHERITE_HELMET, Items.CHAINMAIL_BOOTS)).getFirst());
        }
    }

    @Test
    void theProductOfARecipeDoesNotBecomeItsInput() {
        // "Any glass to plain glass" must not turn into "plain glass to plain glass".
        AggregateInputSlot byTag = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1)), Optional.of(GLASS_TAG));
        AggregateInputSlot byList = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1), stack(Items.GLASS, 1),
                        stack(Items.WHITE_STAINED_GLASS, 1)), Optional.empty());
        IngredientPreference plainThenWhite =
                IngredientPreference.of(List.of("minecraft:glass", "minecraft:white_stained_glass"));
        for (AggregateInputSlot slot : List.of(byTag, byList)) {
            AggregateRecipe stored = new AggregateRecipe(
                    "product", ResourceLocation.fromNamespaceAndPath("aeallpattern", "product"), AggregatePatternKind.PROCESSING,
                    List.of(slot.primary()), List.of(slot), List.of(stack(Items.GLASS, 1)), 0, 1, false);
            AggregateRecipe seen = PreferredRecipes.view(List.of(stored), plainThenWhite,
                    tag -> List.of(Items.GLASS, Items.WHITE_STAINED_GLASS, Items.BLACK_STAINED_GLASS)).getFirst();
            assertEquals(List.of(stack(Items.WHITE_STAINED_GLASS, 1)), seen.inputs());
        }
    }

    private static AggregateInputSlot list(Item... items) {
        return new AggregateInputSlot(
                Stream.of(items).map(item -> stack(item, 1)).toList(), Optional.empty());
    }

    private static AggregateRecipe recipe(
            AggregatePatternKind kind, AggregateInputSlot slot, ItemStack result) {
        return new AggregateRecipe(
                "kind", ResourceLocation.fromNamespaceAndPath("aeallpattern", "kind"), kind, List.of(slot.primary()), List.of(slot),
                List.of(new GenericStack(AEItemKey.of(result), 1)), 0, 1, false);
    }

    private static AggregateRecipe seen(AggregateRecipe stored, IngredientPreference preference, Item... members) {
        return PreferredRecipes.view(List.of(stored), preference, tag -> List.of(members)).getFirst();
    }

    @Test
    void unlistedCraftingSlotLeadsWithTheFirstId() {
        AggregateRecipe stored = recipe(AggregatePatternKind.CRAFTING,
                list(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.ACACIA_PLANKS), new ItemStack(Items.CHEST));
        for (IngredientPreference preference : List.of(BOTANIA, EMPTY)) {
            assertEquals(list(Items.ACACIA_PLANKS, Items.OAK_PLANKS, Items.BIRCH_PLANKS),
                    seen(stored, preference).inputSlots().getFirst());
        }
    }

    @Test
    void unlistedTagSlotLeadsWithTheFirstMember() {
        AggregateRecipe stored = recipe("tag", new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 3)), Optional.of(PLANKS_TAG)));
        for (IngredientPreference preference : List.of(BOTANIA, EMPTY)) {
            AggregateRecipe seen = seen(stored, preference,
                    Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.ACACIA_PLANKS);
            assertEquals(List.of(stack(Items.ACACIA_PLANKS, 3)), seen.inputs());
            assertEquals(Optional.of(PLANKS_TAG), seen.inputSlots().getFirst().itemTag());
        }
    }

    @Test
    void unlistedListsOfOtherRecipesStayAsStored() {
        for (AggregatePatternKind kind : List.of(
                AggregatePatternKind.PROCESSING, AggregatePatternKind.STONECUTTING, AggregatePatternKind.SMITHING)) {
            AggregateRecipe stored = recipe(kind, list(Items.OAK_PLANKS, Items.ACACIA_PLANKS),
                    new ItemStack(Items.CHEST));
            assertSame(stored, seen(stored, BOTANIA));
            assertSame(stored, seen(stored, EMPTY));
        }
    }

    @Test
    void anUnlistedProductDoesNotLead() {
        AggregateRecipe stored = recipe(AggregatePatternKind.CRAFTING,
                list(Items.ACACIA_PLANKS, Items.BIRCH_PLANKS, Items.OAK_PLANKS),
                new ItemStack(Items.ACACIA_PLANKS));
        assertEquals(Items.BIRCH_PLANKS,
                ((AEItemKey) seen(stored, BOTANIA).inputs().getFirst().what()).getItem());
        assertSame(stored, seen(stored, EMPTY));
    }

    @Test
    void aFreshToolAsResultIsNoCopy() {
        // A new sword already carries {Damage:0}; that is not data of the inputs.
        AggregateRecipe stored = recipe(AggregatePatternKind.SMITHING,
                list(Items.GOLD_INGOT, Items.DIAMOND), new ItemStack(Items.IRON_SWORD));
        assertEquals(List.of(stack(Items.DIAMOND, 1)),
                seen(stored, IngredientPreference.of(List.of("minecraft:diamond"))).inputs());
    }

    private static AEItemKey key(Item item) {
        return AEItemKey.of(item);
    }

    private static List<AggregateRecipe> withChoices(
            List<AggregateRecipe> view, IngredientChoices choices, Item... members) {
        return PreferredRecipes.withChoices(view, choices, tag -> List.of(members));
    }

    private static List<AEItemKey> choosable(AggregateRecipe recipe, Item... members) {
        return PreferredRecipes.choosable(recipe, 0, tag -> List.of(members));
    }

    @Test
    void theRecipeChoiceBeatsThePatternChoice() {
        AggregateInputSlot planks = list(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.SPRUCE_PLANKS);
        AggregateRecipe glass = recipe("glass", AggregateInputSlot.exact(stack(Items.GLASS, 1)));
        List<AggregateRecipe> chosen = withChoices(
                List.of(recipe("a", planks), recipe("b", planks), glass),
                new IngredientChoices(List.of(key(Items.SPRUCE_PLANKS)),
                        Map.of("a", List.of(key(Items.BIRCH_PLANKS)))));

        AggregateInputSlot a = chosen.getFirst().inputSlots().getFirst();
        assertEquals(List.of(stack(Items.BIRCH_PLANKS, 1), stack(Items.OAK_PLANKS, 1),
                stack(Items.SPRUCE_PLANKS, 1)), a.alternatives());
        assertTrue(a.chosen());
        assertEquals(List.of(stack(Items.BIRCH_PLANKS, 1)), chosen.getFirst().inputs());
        AggregateInputSlot b = chosen.get(1).inputSlots().getFirst();
        assertEquals(stack(Items.SPRUCE_PLANKS, 1), b.primary());
        assertTrue(b.chosen());
        assertSame(glass, chosen.get(2));
    }

    @Test
    void anItemThatAlreadyLeadsIsStillMarkedAsChosen() {
        AggregateRecipe stored = recipe("a", list(Items.OAK_PLANKS, Items.BIRCH_PLANKS));
        AggregateRecipe chosen = withChoices(List.of(stored),
                new IngredientChoices(List.of(key(Items.OAK_PLANKS)), Map.of())).getFirst();
        assertEquals(stored.inputs(), chosen.inputs());
        assertTrue(chosen.inputSlots().getFirst().chosen());
    }

    @Test
    void aTagSlotTakesTheChosenMember() {
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 3)), Optional.of(PLANKS_TAG), true);
        AggregateInputSlot chosen = withChoices(List.of(recipe("tag", slot)),
                new IngredientChoices(List.of(key(Items.BIRCH_PLANKS)), Map.of()),
                Items.OAK_PLANKS, Items.BIRCH_PLANKS).getFirst().inputSlots().getFirst();
        assertEquals(List.of(stack(Items.BIRCH_PLANKS, 3)), chosen.alternatives());
        assertEquals(Optional.of(PLANKS_TAG), chosen.itemTag());
        assertTrue(chosen.viewerCatalyst());
        assertTrue(chosen.chosen());
    }

    @Test
    void productsAndUnknownItemsAreNeverChosen() {
        AggregateRecipe stored = recipe(AggregatePatternKind.CRAFTING,
                list(Items.OAK_PLANKS, Items.ACACIA_PLANKS, Items.BIRCH_PLANKS),
                new ItemStack(Items.ACACIA_PLANKS));
        for (Item item : List.of(Items.ACACIA_PLANKS, Items.STONE)) {
            assertSame(stored, withChoices(List.of(stored),
                    new IngredientChoices(List.of(key(item)), Map.of("kind", List.of(key(item))))).getFirst());
        }
    }

    @Test
    void recordedAndCopiedIngredientsHaveNoChoice() {
        ItemStack trimmed = new ItemStack(Items.CHAINMAIL_BOOTS);
        CustomData.update(DataComponents.CUSTOM_DATA, trimmed, tag -> tag.putString("Trim", "amethyst"));
        AggregateRecipe trim = recipe(
                AggregatePatternKind.SMITHING, list(Items.AMETHYST_SHARD, Items.DIAMOND), trimmed);
        assertEquals(List.of(), choosable(trim));
        AggregateRecipe returned = recipe(AggregatePatternKind.PROCESSING,
                list(Items.DIAMOND_PICKAXE, Items.IRON_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE));
        assertEquals(List.of(), choosable(returned));
        IngredientChoices choices = new IngredientChoices(
                List.of(key(Items.DIAMOND), key(Items.IRON_PICKAXE)), Map.of());
        assertSame(trim, withChoices(List.of(trim), choices).getFirst());
        assertSame(returned, withChoices(List.of(returned), choices).getFirst());
    }

    @Test
    void choosableItemsKeepTheOrderAndSkipProducts() {
        AggregateRecipe byList = recipe(AggregatePatternKind.CRAFTING,
                list(Items.OAK_PLANKS, Items.ACACIA_PLANKS, Items.OAK_PLANKS, Items.BIRCH_PLANKS),
                new ItemStack(Items.ACACIA_PLANKS));
        assertEquals(List.of(key(Items.OAK_PLANKS), key(Items.BIRCH_PLANKS)), choosable(byList));
        AggregateRecipe byTag = recipe("tag", new AggregateInputSlot(
                List.of(stack(Items.BIRCH_PLANKS, 1)), Optional.of(PLANKS_TAG)));
        // The leading item first, then the order AE2 tries the other members in.
        assertEquals(List.of(key(Items.BIRCH_PLANKS), key(Items.OAK_PLANKS), key(Items.ACACIA_PLANKS)),
                choosable(byTag, Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.ACACIA_PLANKS));
    }

    @Test
    void aSingleCandidateIsNoChoice() {
        assertEquals(List.of(), choosable(recipe("one", AggregateInputSlot.exact(stack(Items.GLASS, 1)))));
        assertEquals(List.of(), choosable(recipe("tag", new AggregateInputSlot(
                List.of(stack(Items.GLASS, 1)), Optional.of(GLASS_TAG))), Items.GLASS));
        assertEquals(List.of(), choosable(recipe(AggregatePatternKind.CRAFTING,
                list(Items.OAK_PLANKS, Items.BIRCH_PLANKS), new ItemStack(Items.BIRCH_PLANKS))));
    }

    @Test
    void fluidsAreNoChoice() {
        AggregateRecipe fluids = recipe("fluids", new AggregateInputSlot(
                List.of(new GenericStack(AEFluidKey.of(Fluids.WATER), 1000),
                        new GenericStack(AEFluidKey.of(Fluids.LAVA), 1000)), Optional.empty()));
        assertEquals(List.of(), choosable(fluids));
    }

    @Test
    void aFreshToolMatchesTheSameToolFromATag() {
        AEItemKey fresh = AEItemKey.of(new ItemStack(Items.IRON_PICKAXE));
        AggregateRecipe stored = recipe("tool", new AggregateInputSlot(
                List.of(stack(Items.DIAMOND_PICKAXE, 1), new GenericStack(fresh, 1)), Optional.empty()));
        AggregateRecipe chosen = withChoices(List.of(stored),
                new IngredientChoices(List.of(AEItemKey.of(Items.IRON_PICKAXE)), Map.of())).getFirst();
        assertEquals(new GenericStack(fresh, 1), chosen.inputSlots().getFirst().primary());
        assertTrue(choosable(stored).contains(AEItemKey.of(Items.IRON_PICKAXE)));
    }

    @Test
    void eachTagIsLookedUpOnce() {
        List<ResourceLocation> lookups = new ArrayList<>();
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.BLACK_STAINED_GLASS, 1)), Optional.of(GLASS_TAG));
        PreferredRecipes.view(List.of(recipe("one", slot, slot), recipe("two", slot)), VANILLA, tag -> {
            lookups.add(tag);
            return List.of(Items.GLASS);
        });
        assertEquals(List.of(GLASS_TAG), lookups);
    }

    @Test
    void choicesLookUpEachTagOnce() {
        List<ResourceLocation> lookups = new ArrayList<>();
        AggregateInputSlot slot = new AggregateInputSlot(
                List.of(stack(Items.GLASS, 1)), Optional.of(GLASS_TAG));
        PreferredRecipes.withChoices(List.of(recipe("one", slot, slot), recipe("two", slot)),
                new IngredientChoices(List.of(key(Items.BLACK_STAINED_GLASS)), Map.of()), tag -> {
                    lookups.add(tag);
                    return List.of(Items.GLASS, Items.BLACK_STAINED_GLASS);
                });
        assertEquals(List.of(GLASS_TAG), lookups);
    }
}
