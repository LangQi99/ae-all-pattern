package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.network.AggregateIngredientChoicePayload.Change;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Items;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.connection.ConnectionType;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregateIngredientPayloadsTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static RegistryFriendlyByteBuf newBuffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(),
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), ConnectionType.NEOFORGE);
    }

    /** A decoder that throws makes the connection close; a cut off packet runs out of bytes. */
    private static void assertRejected(Executable decode) {
        Throwable error = assertThrows(Throwable.class, decode);
        assertTrue(error instanceof IllegalArgumentException || error instanceof DecoderException
                || error instanceof IndexOutOfBoundsException, error.toString());
    }

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        return decodeRaw(codec, buffer -> codec.encode(buffer, value));
    }

    private static <T> T decodeRaw(StreamCodec<RegistryFriendlyByteBuf, T> codec, Consumer<RegistryFriendlyByteBuf> writer) {
        RegistryFriendlyByteBuf buffer = newBuffer();
        try {
            writer.accept(buffer);
            return codec.decode(buffer);
        } finally {
            buffer.release();
        }
    }

    /** Decodes what is left of a valid packet without its last byte. */
    private static <T> T decodeCutOff(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        return decodeRaw(codec, buffer -> {
            codec.encode(buffer, value);
            buffer.writerIndex(buffer.writerIndex() - 1);
        });
    }

    private static void writeChoice(RegistryFriendlyByteBuf buffer, String patternId, int... slots) {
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
        assertRejected(() -> decodeRaw(AggregateIngredientsRequestPayload.STREAM_CODEC, buffer -> {
            buffer.writeUUID(UUID.randomUUID());
            buffer.writeUtf(" ", AggregatePatternRules.MAX_ID_LENGTH);
        }));
        assertRejected(() -> decodeCutOff(AggregateIngredientsRequestPayload.STREAM_CODEC, request));
        assertRejected(() -> decodeRaw(AggregateIngredientsRequestPayload.STREAM_CODEC, buffer -> { }));
    }

    @Test
    void theChoiceRoundTripsWithAndWithoutItems() {
        AEItemKey oak = AEItemKey.of(Items.OAK_PLANKS);
        var choice = new AggregateIngredientChoicePayload("minecraft:piston", List.of(
                new Change(0, oak, null), new Change(3, null, oak), new Change(4, null, null)));
        assertEquals(choice, roundTrip(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
        assertRejected(() -> decodeCutOff(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
    }

    /** AE2 sends a tool with its damage value, which would make another key of a plain item. */
    @Test
    void aDamageableItemStaysPlain() {
        AEItemKey pickaxe = AEItemKey.of(Items.IRON_PICKAXE);
        var choice = new AggregateIngredientChoicePayload("minecraft:piston", List.of(new Change(0, pickaxe, null)));
        assertEquals(choice, roundTrip(AggregateIngredientChoicePayload.STREAM_CODEC, choice));
    }

    @Test
    void malformedChoicesAreRejected() {
        var codec = AggregateIngredientChoicePayload.STREAM_CODEC;
        assertRejected(() -> decodeRaw(codec, buffer -> writeChoice(buffer, " ", 0)));
        assertRejected(() -> decodeRaw(codec, buffer -> writeChoice(buffer, "id")));
        assertRejected(() -> decodeRaw(codec, buffer -> writeChoice(buffer, "id", new int[IngredientRow.MAX_ROWS + 1])));
        assertRejected(() -> decodeRaw(codec, buffer -> writeChoice(buffer, "id", -1)));
        assertRejected(() -> decodeRaw(codec, buffer -> { }));
        // An id length no packet may announce.
        assertRejected(() -> decodeRaw(codec, buffer -> buffer.writeVarInt(1_000_000)));
    }
}
