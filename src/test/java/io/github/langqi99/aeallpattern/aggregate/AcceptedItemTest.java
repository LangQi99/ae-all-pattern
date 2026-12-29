package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which stored item goes into a stonecutting or smithing pattern. Slots without a tag need no level. */
class AcceptedItemTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static AggregateRecipe slabRecipe(Item... stored) {
        AggregateInputSlot slot = new AggregateInputSlot(
                Stream.of(stored).map(item -> new GenericStack(AEItemKey.of(item), 1)).toList(), Optional.empty());
        return new AggregateRecipe(
                "slab", ResourceLocation.fromNamespaceAndPath("aeallpattern", "slab"), AggregatePatternKind.STONECUTTING,
                List.of(slot.primary()), List.of(slot),
                List.of(new GenericStack(AEItemKey.of(Items.STONE_SLAB), 1)), 0, 1, false);
    }

    private static AEItemKey accepted(AggregateRecipe recipe, Item... items) {
        return AggregatePatternExpander.acceptedItem(
                recipe, stack -> Stream.of(items).anyMatch(stack::is), null);
    }

    @Test
    void theLeadingItemStaysWhileItIsAccepted() {
        assertEquals(AEItemKey.of(Items.COBBLESTONE),
                accepted(slabRecipe(Items.COBBLESTONE, Items.STONE), Items.STONE, Items.COBBLESTONE));
    }

    @Test
    void theNextAcceptedStoredItemTakesOverButNeverTheProduct() {
        assertEquals(AEItemKey.of(Items.STONE), accepted(
                slabRecipe(Items.COBBLESTONE, Items.STONE_SLAB, Items.STONE), Items.STONE_SLAB, Items.STONE));
    }

    @Test
    void nothingAcceptedGivesNothing() {
        assertNull(accepted(slabRecipe(Items.COBBLESTONE, Items.STONE_SLAB), Items.STONE_SLAB));
    }
}
