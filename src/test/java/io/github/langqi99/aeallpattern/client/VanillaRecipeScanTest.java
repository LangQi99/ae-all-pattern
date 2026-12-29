package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import appeng.api.stacks.GenericStack;
import java.util.Arrays;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The worker-thread part of the vanilla scan must only read the snapshot taken on the client
 * thread: {@link Ingredient#getItems()} resolves tags lazily and races with {@code /reload}.
 * Ingredient is final, so a read after the snapshot is made visible by overwriting its items.
 */
class VanillaRecipeScanTest {
    private static final ResourceLocation CATEGORY = ResourceLocation.fromNamespaceAndPath("minecraft", "crafting");

    private static <T extends Recipe<?>> RecipeHolder<T> holder(String path, T recipe) {
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("aeallpattern", path), recipe);
    }

    /** Makes every later read of the ingredient, or of an array shared with it, show dirt. */
    private static void poison(Ingredient ingredient) {
        Arrays.fill(ingredient.getItems(), new ItemStack(Items.DIRT));
    }

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void craftingScanReadsOnlyTheSnapshot() throws Exception {
        Ingredient planks = Ingredient.of(
                new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS));
        ShapelessRecipe recipe = new ShapelessRecipe(
                "", CraftingBookCategory.MISC,
                new ItemStack(Items.STICK, 4), NonNullList.of(Ingredient.EMPTY, planks, planks));

        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.crafting(
                holder("sticks", recipe), RegistryAccess.EMPTY);
        poison(planks);

        List<AggregateRecipe> destination = new ArrayList<>();
        Thread worker = new Thread(() -> VanillaRecipeScan.scanCrafting(
                snapshot, CATEGORY, 1024, destination, new HashSet<>()));
        worker.start();
        worker.join();

        assertEquals(1, destination.size());
        AggregateRecipe scanned = destination.getFirst();
        assertEquals(AggregatePatternKind.CRAFTING, scanned.kind());
        assertEquals(2, scanned.inputSlots().size());
        assertEquals(List.of(AEItemKey.of(Items.OAK_PLANKS), AEItemKey.of(Items.BIRCH_PLANKS)),
                scanned.inputSlots().getFirst().alternatives().stream().map(GenericStack::what).toList());
        assertEquals(AEItemKey.of(Items.STICK), scanned.outputs().getFirst().what());
        assertEquals(4, scanned.outputs().getFirst().amount());
    }

    @Test
    void stonecuttingScanReadsOnlyTheSnapshot() {
        Ingredient stone = Ingredient.of(new ItemStack(Items.STONE));
        StonecutterRecipe recipe = new StonecutterRecipe(
                "", stone, new ItemStack(Items.STONE_BRICKS));

        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.stonecutting(
                holder("bricks", recipe), RegistryAccess.EMPTY);
        poison(stone);

        List<AggregateRecipe> destination = new ArrayList<>();
        VanillaRecipeScan.scanStonecutting(snapshot, CATEGORY, 1024, destination, new HashSet<>());
        assertEquals(1, destination.size());
        assertEquals(AggregatePatternKind.STONECUTTING, destination.getFirst().kind());
        assertEquals(AEItemKey.of(Items.STONE), destination.getFirst().inputSlots().getFirst().primary().what());
    }

    @Test
    void alternativeLimitIsAppliedFromTheSnapshotCaller() {
        Ingredient logs = Ingredient.of(
                new ItemStack(Items.OAK_LOG), new ItemStack(Items.BIRCH_LOG), new ItemStack(Items.SPRUCE_LOG));
        ShapelessRecipe recipe = new ShapelessRecipe(
                "", CraftingBookCategory.MISC,
                new ItemStack(Items.OAK_PLANKS, 4), NonNullList.of(Ingredient.EMPTY, logs));
        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.crafting(
                holder("planks", recipe), RegistryAccess.EMPTY);
        poison(logs);

        List<AggregateRecipe> destination = new ArrayList<>();
        VanillaRecipeScan.scanCrafting(snapshot, CATEGORY, 2, destination, new HashSet<>());
        assertEquals(2, destination.getFirst().inputSlots().getFirst().alternatives().size());
        assertTrue(destination.getFirst().inputSlots().getFirst().itemTag().isEmpty());
    }
}
