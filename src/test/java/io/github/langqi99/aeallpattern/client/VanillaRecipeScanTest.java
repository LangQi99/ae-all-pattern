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
import java.util.stream.Stream;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The worker-thread part of the vanilla scan must only read the snapshot taken on the client
 * thread: {@link Ingredient#getItems()} resolves tags lazily and races with {@code /reload}.
 */
class VanillaRecipeScanTest {
    private static final ResourceLocation CATEGORY = new ResourceLocation("minecraft", "crafting");

    /** Ingredient that fails the test if it is read after the snapshot was taken. */
    static final class GuardedIngredient extends Ingredient {
        volatile boolean locked;

        GuardedIngredient(ItemStack... stacks) {
            super(Stream.of(stacks).map(Ingredient.ItemValue::new));
        }

        @Override
        public ItemStack[] getItems() {
            if (locked) {
                throw new AssertionError("Ingredient read after the client-thread snapshot");
            }
            return super.getItems();
        }
    }

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void craftingScanReadsOnlyTheSnapshot() throws Exception {
        GuardedIngredient planks = new GuardedIngredient(
                new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS));
        ShapelessRecipe recipe = new ShapelessRecipe(
                new ResourceLocation("aeallpattern", "sticks"), "", CraftingBookCategory.MISC,
                new ItemStack(Items.STICK, 4), NonNullList.of(Ingredient.EMPTY, planks, planks));

        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.crafting(recipe, RegistryAccess.EMPTY);
        planks.locked = true;

        List<AggregateRecipe> destination = new ArrayList<>();
        Thread worker = new Thread(() -> VanillaRecipeScan.scanCrafting(
                snapshot, CATEGORY, 1024, destination, new HashSet<>()));
        worker.start();
        worker.join();

        assertEquals(1, destination.size());
        AggregateRecipe scanned = destination.get(0);
        assertEquals(AggregatePatternKind.CRAFTING, scanned.kind());
        assertEquals(2, scanned.inputSlots().size());
        assertEquals(2, scanned.inputSlots().get(0).alternatives().size());
        assertEquals(AEItemKey.of(Items.STICK), scanned.outputs().get(0).what());
        assertEquals(4, scanned.outputs().get(0).amount());
    }

    @Test
    void stonecuttingScanReadsOnlyTheSnapshot() {
        GuardedIngredient stone = new GuardedIngredient(new ItemStack(Items.STONE));
        StonecutterRecipe recipe = new StonecutterRecipe(
                new ResourceLocation("aeallpattern", "bricks"), "", stone, new ItemStack(Items.STONE_BRICKS));

        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.stonecutting(recipe, RegistryAccess.EMPTY);
        stone.locked = true;

        List<AggregateRecipe> destination = new ArrayList<>();
        VanillaRecipeScan.scanStonecutting(snapshot, CATEGORY, 1024, destination, new HashSet<>());
        assertEquals(1, destination.size());
        assertEquals(AggregatePatternKind.STONECUTTING, destination.get(0).kind());
    }

    @Test
    void alternativeLimitIsAppliedFromTheSnapshotCaller() {
        GuardedIngredient logs = new GuardedIngredient(
                new ItemStack(Items.OAK_LOG), new ItemStack(Items.BIRCH_LOG), new ItemStack(Items.SPRUCE_LOG));
        ShapelessRecipe recipe = new ShapelessRecipe(
                new ResourceLocation("aeallpattern", "planks"), "", CraftingBookCategory.MISC,
                new ItemStack(Items.OAK_PLANKS, 4), NonNullList.of(Ingredient.EMPTY, logs));
        VanillaRecipeScan.Snapshot snapshot = VanillaRecipeScan.crafting(recipe, RegistryAccess.EMPTY);
        logs.locked = true;

        List<AggregateRecipe> destination = new ArrayList<>();
        VanillaRecipeScan.scanCrafting(snapshot, CATEGORY, 2, destination, new HashSet<>());
        assertEquals(2, destination.get(0).inputSlots().get(0).alternatives().size());
        assertTrue(destination.get(0).inputSlots().get(0).itemTag().isEmpty());
    }
}
