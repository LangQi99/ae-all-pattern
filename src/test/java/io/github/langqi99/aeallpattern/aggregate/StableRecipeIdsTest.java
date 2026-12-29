package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StableRecipeIdsTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void renumberedRecipesKeepTheIdOfTheirContent() {
        List<AggregateRecipe> stored = List.of(
                recipe("a", "kjs/dust", output(Items.GUNPOWDER, 9), slot(Items.SAND)),
                recipe("b", "kjs/dust_2", output(Items.GUNPOWDER, 1), slot(Items.GRAVEL)));
        List<AggregateRecipe> scanned = List.of(
                recipe("c", "kjs/dust", output(Items.GUNPOWDER, 1), slot(Items.GRAVEL)),
                recipe("d", "kjs/dust_2", output(Items.GUNPOWDER, 9), slot(Items.SAND)));

        assertEquals(List.of("b", "a"), carriedIds(stored, scanned));
    }

    @Test
    void onlyTheIdIsTakenFromTheStoredRecipe() {
        AggregateRecipe scanned = new AggregateRecipe("new", id("kjs/dust_2"), AggregatePatternKind.CRAFTING,
                List.of(stack(Items.SAND, 1)), List.of(slot(Items.SAND)), List.of(output(Items.GUNPOWDER, 1)),
                1, 40, true);
        AggregateRecipe stored = new AggregateRecipe("old", id("kjs/dust"), AggregatePatternKind.CRAFTING,
                List.of(stack(Items.SAND, 1)), List.of(slot(Items.SAND)), List.of(output(Items.GUNPOWDER, 1)), 0, 20);

        AggregateRecipe carried = StableRecipeIds.carryOver(List.of(stored), List.of(scanned)).getFirst();

        assertEquals(new AggregateRecipe("old", id("kjs/dust_2"), AggregatePatternKind.CRAFTING,
                scanned.inputs(), scanned.inputSlots(), scanned.outputs(), 1, 40, true), carried);
    }

    @Test
    void unchangedRecipeKeepsItsIdWhenTheScanComputesAnother() {
        // The client sees an item with or without NBT depending on what touched it before the scan.
        assertEquals(List.of("a"), carriedIds(
                List.of(recipe("a", "battery", output(Items.CLOCK, 1), slot(Items.REDSTONE))),
                List.of(recipe("b", "battery", output(Items.CLOCK, 1), slot(Items.REDSTONE)))));
    }

    @Test
    void randomOutputDataDoesNotCostTheId() {
        assertEquals(List.of("a"), carriedIds(
                List.of(recipe("a", "helmet", tagged(Items.IRON_HELMET, 1), slot(Items.IRON_INGOT))),
                List.of(recipe("b", "helmet", tagged(Items.IRON_HELMET, 2), slot(Items.IRON_INGOT)))));
    }

    @Test
    void renumberedRecipesWithRandomDataKeepTheIdOfTheirIngredients() {
        // Draconic Evolution gear carries a new random id on every start.
        List<AggregateRecipe> stored = List.of(
                recipe("iron", "kjs/sword", tagged(Items.IRON_SWORD, 1), slot(Items.IRON_INGOT)),
                recipe("diamond", "kjs/sword_2", tagged(Items.IRON_SWORD, 2), slot(Items.DIAMOND)));
        List<AggregateRecipe> scanned = List.of(
                recipe("x", "kjs/sword", tagged(Items.IRON_SWORD, 3), slot(Items.DIAMOND)),
                recipe("y", "kjs/sword_2", tagged(Items.IRON_SWORD, 4), slot(Items.IRON_INGOT)));

        assertEquals(List.of("diamond", "iron"), carriedIds(stored, scanned));
    }

    @Test
    void renumberedRecipesThatDifferOnlyInItemDataAreNotMixedUp() {
        List<AggregateRecipe> stored = List.of(
                recipe("first", "kjs/book", tagged(Items.ENCHANTED_BOOK, 1), slot(Items.BOOK)),
                recipe("second", "kjs/book_2", tagged(Items.ENCHANTED_BOOK, 2), slot(Items.BOOK)));
        List<AggregateRecipe> scanned = List.of(
                recipe("x", "kjs/book", tagged(Items.ENCHANTED_BOOK, 2), slot(Items.BOOK)),
                recipe("y", "kjs/book_2", tagged(Items.ENCHANTED_BOOK, 1), slot(Items.BOOK)));

        assertEquals(List.of("second", "first"), carriedIds(stored, scanned));
    }

    @Test
    void ingredientGainingAlternativesKeepsTheId() {
        assertEquals(List.of("a"), carriedIds(
                List.of(recipe("a", "chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS))),
                List.of(recipe("b", "chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS, Items.BIRCH_PLANKS)))));
    }

    @Test
    void renumberedRecipesWithNewAlternativesKeepTheirIds() {
        List<AggregateRecipe> stored = List.of(
                recipe("planks", "kjs/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("logs", "kjs/chest_2", output(Items.CHEST, 1), slot(Items.OAK_LOG)));
        List<AggregateRecipe> scanned = List.of(
                recipe("x", "kjs/chest", output(Items.CHEST, 1), slot(Items.OAK_LOG, Items.BIRCH_LOG)),
                recipe("y", "kjs/chest_2", output(Items.CHEST, 1), slot(Items.OAK_PLANKS, Items.BIRCH_PLANKS)));

        assertEquals(List.of("logs", "planks"), carriedIds(stored, scanned));
    }

    @Test
    void changedIngredientsAndAmountsKeepTheIdOfTheSameProduct() {
        assertEquals(List.of("a"), carriedIds(
                List.of(recipe("a", "torch", output(Items.TORCH, 4), slot(Items.COAL))),
                List.of(recipe("b", "torch", output(Items.TORCH, 8), slot(Items.CHARCOAL), slot(Items.STICK)))));
    }

    @Test
    void sameRecipeIdWithAnotherProductIsANewRecipe() {
        assertEquals(List.of("b"), carriedIds(
                List.of(recipe("a", "torch", output(Items.TORCH, 4), slot(Items.COAL))),
                List.of(recipe("b", "torch", output(Items.SOUL_TORCH, 4), slot(Items.COAL)))));
    }

    @Test
    void removedRecipeDoesNotPassItsIdToAnUnrelatedOne() {
        assertEquals(List.of("keep", "add"), carriedIds(
                List.of(recipe("keep", "keep", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                        recipe("delete", "delete", output(Items.BARREL, 1), slot(Items.OAK_PLANKS))),
                List.of(recipe("keep", "keep", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                        recipe("add", "add", output(Items.LADDER, 1), slot(Items.OAK_PLANKS)))));
    }

    @Test
    void equalRecipesOfDifferentModsAreNotSwapped() {
        List<AggregateRecipe> stored = List.of(
                recipe("first", "mod_a/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("second", "mod_b/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)));
        List<AggregateRecipe> scanned = List.of(
                recipe("x", "mod_b/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("y", "mod_a/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)));

        assertEquals(List.of("second", "first"), carriedIds(stored, scanned));
        // Without the first one its id stays unused; the second does not move up.
        assertEquals(List.of("second"), carriedIds(stored, scanned.subList(0, 1)));
    }

    @Test
    void newRecipeNeverSharesAnIdThatAnotherRecipeKeeps() {
        // "a" was computed for kjs/chest with planks. That recipe is kjs/chest_2 now and keeps "a",
        // while a new recipe is kjs/chest with planks again and computes "a" once more.
        List<AggregateRecipe> stored = List.of(
                recipe("a", "kjs/chest_2", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("b", "kjs/chest_3", output(Items.CHEST, 1), slot(Items.OAK_LOG)));
        List<AggregateRecipe> scanned = List.of(
                recipe("a", "kjs/chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("b", "kjs/chest_2", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("c", "kjs/chest_3", output(Items.CHEST, 1), slot(Items.OAK_LOG)));

        assertEquals(List.of("c", "a", "b"), carriedIds(stored, scanned));
    }

    @Test
    void repeatedIdsInAScanCannotHangTheServer() {
        List<AggregateRecipe> stored = List.of(
                recipe("a", "one", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("b", "two", output(Items.BARREL, 1), slot(Items.OAK_PLANKS)));
        List<AggregateRecipe> scanned = List.of(
                recipe("b", "one", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)),
                recipe("a", "two", output(Items.BARREL, 1), slot(Items.OAK_PLANKS)),
                recipe("a", "three", output(Items.LADDER, 1), slot(Items.STICK)));

        assertEquals(3, assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> StableRecipeIds.carryOver(stored, scanned)).size());
    }

    @Test
    void firstScanKeepsItsOwnIds() {
        List<AggregateRecipe> scanned = List.of(recipe("a", "chest", output(Items.CHEST, 1), slot(Items.OAK_PLANKS)));

        assertEquals(scanned, StableRecipeIds.carryOver(List.of(), scanned));
    }

    private static List<String> carriedIds(List<AggregateRecipe> stored, List<AggregateRecipe> scanned) {
        return StableRecipeIds.carryOver(stored, scanned).stream().map(AggregateRecipe::patternId).toList();
    }

    private static AggregateRecipe recipe(
            String patternId, String recipePath, GenericStack output, AggregateInputSlot... slots) {
        return new AggregateRecipe(patternId, id(recipePath), AggregatePatternKind.CRAFTING,
                Stream.of(slots).map(AggregateInputSlot::primary).toList(), List.of(slots), List.of(output), 1);
    }

    private static AggregateInputSlot slot(Item... alternatives) {
        return new AggregateInputSlot(
                Stream.of(alternatives).map(item -> stack(item, 1)).toList(), Optional.empty());
    }

    private static GenericStack output(Item item, long amount) {
        return stack(item, amount);
    }

    private static GenericStack tagged(Item item, int value) {
        ItemStack stack = new ItemStack(item);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("random", value));
        return GenericStack.fromItemStack(stack);
    }

    private static GenericStack stack(Item item, long amount) {
        return new GenericStack(AEItemKey.of(item), amount);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("aeallpattern", path);
    }
}
