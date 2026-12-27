package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.network.AggregateIngredientChoicePayload.Change;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregateIngredientPayloadsTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static <T> T roundTrip(FriendlyStreamCodec<T> codec, T value) {
        return decodeRaw(codec, buffer -> codec.encode(buffer, value));
    }

    private static <T> T decodeRaw(FriendlyStreamCodec<T> codec, Consumer<FriendlyByteBuf> writer) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writer.accept(buffer);
            return codec.decode(buffer);
        } finally {
            buffer.release();
        }
    }

    /** Decodes what is left of a valid packet without its last byte. */
    private static <T> T decodeCutOff(FriendlyStreamCodec<T> codec, T value) {
        return decodeRaw(codec, buffer -> {
            codec.encode(buffer, value);
            buffer.writerIndex(buffer.writerIndex() - 1);
        });
    }

    private static void writeChoice(FriendlyByteBuf buffer, String patternId, int... slots) {
        buffer.writeUtf(patternId, AggregatePatternRules.MAX_ID_LENGTH);
        buffer.writeVarInt(slots.length);
        for (int slot : slots) {
            buffer.writeVarInt(slot);
            buffer.writeBoolean(false);
            buffer.writeBoolean(false);
        }
    }

    @Test
    void theRequestRoundTrips() {
        var request = new AggregateIngredientsRequestPayload(UUID.randomUUID(), "minecraft:piston");
        assertEquals(request, roundTrip(AggregateIngredientsRequestPayload.STREAM_CODEC, request));
        assertNull(decodeRaw(AggregateIngredientsRequestPayload.STREAM_CODEC, buffer -> {
            buffer.writeUUID(UUID.randomUUID());
            buffer.writeUtf(" ", AggregatePatternRules.MAX_ID_LENGTH);
        }));
        assertNull(decodeCutOff(AggregateIngredientsRequestPayload.STREAM_CODEC, request));
        assertNull(decodeRaw(AggregateIngredientsRequestPayload.STREAM_CODEC, buffer -> { }));
    }

    @Test
    void theChoiceRoundTripsWithAndWithoutItems() {
        AEItemKey oak = AEItemKey.of(Items.OAK_PLANKS);
        var choice = new AggregateIngredientChoicePayload("minecraft:piston", List.of(
                new Change(0, oak, null), new Change(3, null, oak), new Change(4, null, null)));
        assertEquals(choice, roundTrip(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
        assertNull(decodeCutOff(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
    }

    /** AE2 sends a tool with its damage value, which would make another key of a plain item. */
    @Test
    void aDamageableItemStaysPlain() {
        AEItemKey pickaxe = AEItemKey.of(Items.IRON_PICKAXE);
        var choice = new AggregateIngredientChoicePayload("minecraft:piston", List.of(new Change(0, pickaxe, null)));
        assertEquals(choice, roundTrip(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
    }

    @Test
    void malformedChoicesDecodeToNull() {
        var codec = AggregateIngredientChoicePayload.STREAM_CODEC;
        assertNull(decodeRaw(codec, buffer -> writeChoice(buffer, " ", 0)));
        assertNull(decodeRaw(codec, buffer -> writeChoice(buffer, "id")));
        assertNull(decodeRaw(codec, buffer -> writeChoice(buffer, "id", new int[IngredientRow.MAX_ROWS + 1])));
        assertNull(decodeRaw(codec, buffer -> writeChoice(buffer, "id", -1)));
        assertNull(decodeRaw(codec, buffer -> { }));
        // An id length no packet may announce.
        assertNull(decodeRaw(codec, buffer -> buffer.writeVarInt(1_000_000)));
    }
}
