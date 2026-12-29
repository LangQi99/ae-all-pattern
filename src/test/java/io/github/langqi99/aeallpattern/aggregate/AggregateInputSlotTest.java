package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregateInputSlotTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    /** A method, because Items must not load before the bootstrap. */
    private static List<Item> planks() {
        return List.of(Items.WARPED_PLANKS, Items.ACACIA_PLANKS, Items.BIRCH_PLANKS);
    }

    private static AggregateInputSlot slot(boolean chosen) {
        return new AggregateInputSlot(
                List.of(new GenericStack(AEItemKey.of(Items.BIRCH_PLANKS), 3),
                        new GenericStack(AEItemKey.of(Items.OAK_PLANKS), 3)),
                Optional.of(ResourceLocation.fromNamespaceAndPath("minecraft", "planks")), true, chosen);
    }

    @Test
    void onlyAChosenSlotIsNarrowed() {
        AggregateInputSlot automatic = slot(false);
        assertSame(automatic, automatic.onlyChosen());
        assertEquals(new AggregateInputSlot(
                        List.of(new GenericStack(AEItemKey.of(Items.BIRCH_PLANKS), 3)), Optional.empty(), true, true),
                slot(true).onlyChosen());
        assertEquals(slot(true), slot(true).withViewerCatalyst(true));
    }

    @Test
    void theChoiceIsNotSaved() {
        // Reading a stack needs the AE2 key registry, which plain JUnit lacks; the written data is enough.
        var saved = AggregateInputSlot.CODEC.encodeStart(NbtOps.INSTANCE, slot(true)).result().orElseThrow();
        assertEquals(AggregateInputSlot.CODEC.encodeStart(NbtOps.INSTANCE, slot(false)).result().orElseThrow(), saved);
    }

    @Test
    void aCountInAPacketReservesNoMemory() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeVarInt(AggregateInputSlot.MAX_ALTERNATIVES);
            assertThrows(IndexOutOfBoundsException.class, () -> AggregateInputSlot.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void preferredItemSurvivesTheTagLimit() {
        assertEquals(List.of(Items.WARPED_PLANKS), AggregateInputSlot.orderedMembers(
                planks(), Items.WARPED_PLANKS, IngredientPreference.of(List.of("minecraft:warped_planks")), 1));
        assertEquals(List.of(Items.WARPED_PLANKS), AggregateInputSlot.orderedMembers(
                planks(), Items.WARPED_PLANKS, IngredientPreference.of(List.of()), 1));
    }

    @Test
    void theLeadingCandidateOfTheSlotStaysAhead() {
        // The catalog view keeps acacia ahead here, for example because the recipe returns it.
        assertEquals(List.of(Items.ACACIA_PLANKS, Items.BIRCH_PLANKS, Items.WARPED_PLANKS),
                AggregateInputSlot.orderedMembers(planks(), Items.ACACIA_PLANKS,
                        IngredientPreference.of(List.of("minecraft:birch_planks")), 1024));
    }

    @Test
    void theLeadingCandidateOfTheSlotIsFirstEvenWhenUnlisted() {
        assertEquals(List.of(Items.WARPED_PLANKS, Items.ACACIA_PLANKS, Items.BIRCH_PLANKS),
                AggregateInputSlot.orderedMembers(planks(), Items.WARPED_PLANKS,
                        IngredientPreference.of(List.of("botania")), 1024));
    }
}
