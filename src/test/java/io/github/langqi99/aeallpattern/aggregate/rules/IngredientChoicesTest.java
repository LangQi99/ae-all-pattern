package io.github.langqi99.aeallpattern.aggregate.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IngredientChoicesTest {
    private static AEItemKey oak;
    private static AEItemKey birch;
    private static AEItemKey glass;
    private static Predicate<AEItemKey> planks;

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
        oak = AEItemKey.of(Items.OAK_PLANKS);
        birch = AEItemKey.of(Items.BIRCH_PLANKS);
        glass = AEItemKey.of(Items.GLASS);
        planks = List.of(oak, birch, AEItemKey.of(Items.SPRUCE_PLANKS))::contains;
    }

    private static IngredientChoices everywhere(AEItemKey... items) {
        return new IngredientChoices(List.of(items), Map.of());
    }

    @Test
    void aPickForThePatternKeepsOlderPicksOfTheSameIngredient() {
        var picked = everywhere(oak, glass).withPatternChoice(birch, planks);
        assertEquals(List.of(birch, oak, glass), picked.everywhere());
    }

    @Test
    void pickingAnOlderItemAgainMovesItToTheFront() {
        var picked = everywhere(birch, glass, oak).withPatternChoice(oak, planks);
        assertEquals(List.of(oak, birch, glass), picked.everywhere());
    }

    @Test
    void aPickForOneRecipeReplacesTheItemOfTheSameIngredient() {
        var picked = IngredientChoices.EMPTY.withRecipeChoice("a", oak, planks).withRecipeChoice("a", birch, planks);
        assertEquals(List.of(birch), picked.forRecipe("a"));
    }

    @Test
    void clearingRemovesEveryItemOfTheIngredient() {
        var cleared = everywhere(oak, glass, birch).withPatternChoice(null, planks);
        assertEquals(List.of(glass), cleared.everywhere());
    }

    @Test
    void recipesHaveTheirOwnItems() {
        var picked = IngredientChoices.EMPTY.withRecipeChoice("a", birch, planks);
        assertEquals(List.of(birch), picked.forRecipe("a"));
        assertEquals(List.of(), picked.forRecipe("b"));
        assertEquals(List.of(), picked.everywhere());
        assertFalse(picked.isEmpty());
    }

    @Test
    void theLastClearedItemLeavesNothingBehind() {
        var picked = IngredientChoices.EMPTY.withRecipeChoice("a", birch, planks);
        assertEquals(IngredientChoices.EMPTY, picked.withRecipeChoice("a", null, planks));
    }

    @Test
    void anUnchangedPickReturnsTheSameObject() {
        var picked = everywhere(birch);
        assertSame(picked, picked.withPatternChoice(birch, planks));
    }

    @Test
    void aFreshToolIsStoredWithoutData() {
        var fresh = AEItemKey.of(new ItemStack(Items.IRON_PICKAXE));
        var picked = IngredientChoices.EMPTY.withPatternChoice(fresh, fresh::equals);
        assertEquals(List.of(AEItemKey.of(Items.IRON_PICKAXE)), picked.everywhere());

        var used = new ItemStack(Items.IRON_PICKAXE);
        used.setDamageValue(5);
        var worn = AEItemKey.of(used);
        assertEquals(List.of(worn), IngredientChoices.EMPTY.withPatternChoice(worn, worn::equals).everywhere());
    }

    @Test
    void theOldestItemsLeaveAtTheLimit() {
        List<AEItemKey> items = BuiltInRegistries.ITEM.stream()
                .filter((Item item) -> item != Items.AIR)
                .limit(IngredientChoices.MAX_ITEMS + 1)
                .map(AEItemKey::of)
                .toList();
        var picked = IngredientChoices.EMPTY;
        for (AEItemKey item : items) {
            picked = picked.withPatternChoice(item, item::equals);
        }
        assertEquals(IngredientChoices.MAX_ITEMS, picked.everywhere().size());
        assertEquals(items.get(items.size() - 1), picked.everywhere().getFirst());
        assertFalse(picked.everywhere().contains(items.getFirst()));
    }
}
