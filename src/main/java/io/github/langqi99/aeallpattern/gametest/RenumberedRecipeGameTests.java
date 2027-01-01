package io.github.langqi99.aeallpattern.gametest;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A crafting job is saved with the ids its recipes had. When a recipe has another one after the restart,
 * its pattern must be read by what it makes from what: AE2 drops the task otherwise, and the job waits forever.
 */
@GameTestHolder(AeAllPattern.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RenumberedRecipeGameTests {
    private static final String UNKNOWN = "aeallpattern:no_such_recipe";

    private RenumberedRecipeGameTests() {
    }

    @GameTest(template = "empty")
    public static void craftingPatternIsReadUnderAnotherRecipeId(GameTestHelper helper) {
        assertRead(helper, id -> crafting(id, new ItemStack(Items.OAK_PLANKS, 4), Items.OAK_LOG),
                "minecraft:oak_planks", "minecraft:spruce_planks", "minecraft:andesite_stairs_from_andesite_stonecutting");
        // The position in the grid counts, and a new tool has a damage value that the pattern does not name.
        assertRead(helper, id -> crafting(id, new ItemStack(Items.IRON_PICKAXE),
                        Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT,
                        Items.AIR, Items.STICK, Items.AIR,
                        Items.AIR, Items.STICK, Items.AIR),
                "minecraft:iron_pickaxe", "minecraft:iron_axe");
        helper.succeed();
    }

    /** Stone can be cut into many things, so the product decides. */
    @GameTest(template = "empty")
    public static void stonecuttingPatternIsReadUnderAnotherRecipeId(GameTestHelper helper) {
        assertRead(helper, id -> PatternDetailsHelper.encodeStonecuttingPattern(
                        new RecipeHolder<>(id, new StonecutterRecipe("", Ingredient.EMPTY, ItemStack.EMPTY)),
                        AEItemKey.of(Items.STONE), AEItemKey.of(Items.STONE_SLAB), false),
                "minecraft:stone_slab_from_stone_stonecutting",
                "minecraft:cobblestone_slab_from_cobblestone_stonecutting", "minecraft:oak_planks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void smithingPatternIsReadUnderAnotherRecipeId(GameTestHelper helper) {
        assertRead(helper, id -> PatternDetailsHelper.encodeSmithingTablePattern(
                        new RecipeHolder<>(id, new SmithingTransformRecipe(
                                Ingredient.EMPTY, Ingredient.EMPTY, Ingredient.EMPTY, ItemStack.EMPTY)),
                        AEItemKey.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), AEItemKey.of(Items.DIAMOND_SWORD),
                        AEItemKey.of(Items.NETHERITE_INGOT), AEItemKey.of(Items.NETHERITE_SWORD), false),
                "minecraft:netherite_sword_smithing", "minecraft:netherite_axe_smithing", "minecraft:oak_planks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void patternWithoutItsRecipeStaysUnreadable(GameTestHelper helper) {
        var planks = crafting(ResourceLocation.parse(UNKNOWN), new ItemStack(Items.OAK_PLANKS, 4), Items.OAK_LOG);
        helper.assertTrue(PatternDetailsHelper.decodePattern(AEItemKey.of(planks), helper.getLevel()) == null,
                "a pattern that is not from this mod was changed");
        for (ItemStack product : List.of(new ItemStack(Items.OAK_PLANKS, 3), new ItemStack(Items.SPRUCE_PLANKS, 4))) {
            var other = virtual(crafting(ResourceLocation.parse(UNKNOWN), product, Items.OAK_LOG));
            helper.assertTrue(PatternDetailsHelper.decodePattern(other, helper.getLevel()) == null,
                    "a recipe with another product was taken for " + product);
        }
        helper.succeed();
    }

    /**
     * @param encode writes the pattern with the given recipe id
     * @param recipeId the id the recipe has now
     * @param others ids of other recipes, one of which the pattern was saved with
     */
    private static void assertRead(GameTestHelper helper, Function<ResourceLocation, ItemStack> encode,
            String recipeId, String... others) {
        // Providers publish the pattern with this definition, so the job finds it again.
        var published = virtual(encode.apply(ResourceLocation.parse(recipeId)));
        for (int index = 0; index <= others.length; index++) {
            String saved = index < others.length ? others[index] : UNKNOWN;
            var job = virtual(encode.apply(ResourceLocation.parse(saved)));
            var read = PatternDetailsHelper.decodePattern(job, helper.getLevel());
            helper.assertTrue(read != null, recipeId + " was not found under the id " + saved);
            helper.assertTrue(read.getDefinition().equals(published),
                    "under the id " + saved + " " + recipeId + " was read as " + read.getDefinition().toStack().getComponentsPatch());
            // A Molecular Assembler saves the craft it works on as an item.
            var assembler = PatternDetailsHelper.decodePattern(job.toStack(), helper.getLevel());
            helper.assertTrue(read.equals(assembler), "a Molecular Assembler lost " + recipeId);
        }
    }

    private static AEItemKey virtual(ItemStack encoded) {
        encoded.set(ModDataComponents.VIRTUAL_PATTERN_ID.get(), "aggregate:renumbered:options=0");
        return AEItemKey.of(encoded);
    }

    private static ItemStack crafting(ResourceLocation id, ItemStack product, Item... grid) {
        var recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, ItemStack.EMPTY, NonNullList.create());
        var inputs = new ItemStack[9];
        Arrays.setAll(inputs, slot -> slot < grid.length ? new ItemStack(grid[slot]) : ItemStack.EMPTY);
        return PatternDetailsHelper.encodeCraftingPattern(new RecipeHolder<>(id, recipe), inputs, product, false, false);
    }
}
