package io.github.langqi99.aeallpattern.gametest;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.crafting.pattern.EncodedStonecuttingPattern;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.ae.RestoredJobPatterns;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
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

    /** One stone can be cut into many things, so after ids have shifted, the id can name another product. */
    @GameTest(template = "empty")
    public static void stonecuttingRecipeWithAnotherProductIsNotPublished(GameTestHelper helper) {
        var slabs = AggregatePatternExpander.expand(stoneSlabAggregate(helper, "stonecutting_slab_machine",
                "stone_slab_from_stone_stonecutting"), helper.getLevel());
        helper.assertTrue(slabs.size() == 1
                        && slabs.getFirst().getPrimaryOutput().what().equals(AEItemKey.of(Items.STONE_SLAB)),
                "the recipe of stone slabs was not published");
        var stairs = AggregatePatternExpander.expand(stoneSlabAggregate(helper, "stonecutting_stairs_machine",
                "stone_stairs_from_stone_stonecutting"), helper.getLevel());
        helper.assertTrue(stairs.isEmpty(), "a recipe of stone stairs was published for stone slabs");
        helper.succeed();
    }

    /** AE2 reads a stonecutting pattern by its recipe id alone, so the saved task can name another product. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void savedStonecuttingTaskIsFoundByItsProduct(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(providerPos.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(helper.getBlockEntity(providerPos));
            provider.getLogic().getPatternInv().setItemDirect(0, stoneSlabAggregate(helper,
                    "stonecutting_saved_machine", "stone_slab_from_stone_stonecutting"));
            IPatternDetails published = provider.getLogic().getAvailablePatterns().getFirst();

            ItemStack saved = published.getDefinition().toStack();
            var stored = Objects.requireNonNull(saved.get(AEComponents.ENCODED_STONECUTTING_PATTERN));
            saved.set(AEComponents.ENCODED_STONECUTTING_PATTERN, new EncodedStonecuttingPattern(
                    stored.input(), stored.output(), stored.canSubstitute(),
                    ResourceLocation.parse("minecraft:stone_stairs_from_stone_stonecutting")));
            var task = PatternDetailsHelper.decodePattern(AEItemKey.of(saved), helper.getLevel());
            helper.assertTrue(task != null
                            && task.getPrimaryOutput().what().equals(AEItemKey.of(Items.STONE_STAIRS)),
                    "AE2 did not read the saved task as stone stairs");

            Map<IPatternDetails, Long> tasks = new HashMap<>();
            tasks.put(task, 3L);
            var grid = Objects.requireNonNull(provider.getMainNode().getGrid());
            new RestoredJobPatterns().restore(
                    tasks, (CraftingService) grid.getCraftingService(), helper.getLevel().getGameTime());
            helper.assertTrue(tasks.equals(Map.of(published, 3L)), "the task was not replaced: " + tasks);
            helper.succeed();
        });
    }

    /**
     * KubeJS numbers recipes anew on every load. A scan then finds them in another order, which changes the hash of
     * the selection, and with it the ids of all recipes of the pattern.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void machineTaskIsFoundUnderAnotherSelectionHash(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(providerPos.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(helper.getBlockEntity(providerPos));
            ItemStack aggregate = aggregate(helper, "reordered_machine",
                    machineRecipes("", Items.BRICKS, Items.STONE, Items.GLASS, Items.PAPER, Items.BOOK));
            aggregate.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(),
                    new AggregatePatternSelection(false, List.of("stone", "glass")));
            provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
            provider.getLogic().updatePatterns();
            helper.assertTrue(provider.getLogic().getAvailablePatterns().size() == 3, "expected all but stone and glass");
            IPatternDetails before = provider.getLogic().getAvailablePatterns().getFirst();

            aggregate(helper, "reordered_machine",
                    machineRecipes("_2", Items.BRICKS, Items.GLASS, Items.STONE, Items.PAPER, Items.BOOK));
            provider.getLogic().updatePatterns();
            IPatternDetails after = provider.getLogic().getAvailablePatterns().getFirst();
            helper.assertFalse(before.equals(after), "the scan changed no id, so this test proves nothing");

            Map<IPatternDetails, Long> tasks = new HashMap<>(Map.of(before, 3L));
            var crafting = (CraftingService) Objects.requireNonNull(provider.getMainNode().getGrid())
                    .getCraftingService();
            var restored = new RestoredJobPatterns();
            restored.restore(tasks, crafting, 0);
            restored.restore(tasks, crafting, 600);
            helper.assertTrue(tasks.equals(Map.of(after, 3L)), "the task was not replaced");
            helper.succeed();
        });
    }

    /** Each product from one cobblestone, under the ids that a scan finds with this number. */
    private static List<AggregateRecipe> machineRecipes(String number, Item... products) {
        return Stream.of(products).map(product -> {
            String id = BuiltInRegistries.ITEM.getKey(product).getPath() + number;
            return new AggregateRecipe(
                    id, ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, id), AggregatePatternKind.PROCESSING,
                    List.of(new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)),
                    List.of(new GenericStack(AEItemKey.of(product), 1)), 1);
        }).toList();
    }

    /** One recipe that makes two stone slabs from stone, under the given recipe id. */
    private static ItemStack stoneSlabAggregate(GameTestHelper helper, String machine, String recipeId) {
        return aggregate(helper, machine, List.of(new AggregateRecipe(
                "stone-slab", ResourceLocation.withDefaultNamespace(recipeId), AggregatePatternKind.STONECUTTING,
                List.of(new GenericStack(AEItemKey.of(Items.STONE), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.STONE_SLAB), 2)), 1)));
    }

    /** Stores the recipes as the scan of this machine. */
    private static ItemStack aggregate(GameTestHelper helper, String machine, List<AggregateRecipe> recipes) {
        var server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, machine),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        aggregate.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
        return aggregate;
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
