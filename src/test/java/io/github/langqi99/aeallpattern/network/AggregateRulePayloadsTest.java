package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.network.connection.ConnectionType;
import static org.junit.jupiter.api.Assertions.assertTrue;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.Test;

class AggregateRulePayloadsTest {
    private static final RecipeRule RULE = new RecipeRule(
            "@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS, new OptionOverrides(0b101, 0b001));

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
        RegistryFriendlyByteBuf buffer = newBuffer();
        try {
            codec.encode(buffer, value);
            return codec.decode(buffer);
        } finally {
            buffer.release();
        }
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

    @Test
    void ruleEditRoundTripsAndDropsRuleForIndexOps() {
        var add = new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.ADD, -1, RULE);
        assertEquals(add, roundTrip(AggregateRuleEditPayload.STREAM_CODEC, add));
        var move = new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.MOVE_DOWN, 3, RULE);
        assertNull(move.rule());
        assertEquals(move, roundTrip(AggregateRuleEditPayload.STREAM_CODEC, move));
        assertThrows(IllegalArgumentException.class,
                () -> new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.REPLACE, 0, null));
    }

    @Test
    void malformedRuleEditIsRejected() {
        // Blank query: rejected by the RecipeRule constructor.
        assertRejected(() -> decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(AggregateRuleEditPayload.Op.ADD.ordinal());
            buffer.writeVarInt(0);
            buffer.writeBoolean(true);
            buffer.writeUtf("   ", RecipeRule.MAX_QUERY_LENGTH);
            buffer.writeEnum(AggregateSearchMode.OUTPUTS);
            buffer.writeEnum(RuleAction.EXCLUDE);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
        }));
        // Unknown operation.
        assertRejected(() -> decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(99);
            buffer.writeVarInt(0);
            buffer.writeBoolean(false);
        }));
        // Unknown scope ordinal inside the rule.
        assertRejected(() -> decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(AggregateRuleEditPayload.Op.ADD.ordinal());
            buffer.writeVarInt(0);
            buffer.writeBoolean(true);
            buffer.writeUtf("iron", RecipeRule.MAX_QUERY_LENGTH);
            buffer.writeVarInt(42);
            buffer.writeEnum(RuleAction.EXCLUDE);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
        }));
        // ADD without a rule.
        assertRejected(() -> decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(AggregateRuleEditPayload.Op.ADD.ordinal());
            buffer.writeVarInt(0);
            buffer.writeBoolean(false);
        }));
    }

    @Test
    void recipeOptionsRoundTripAndBlankIdIsRejected() {
        var payload = new AggregateRecipeOptionsPayload("minecraft:iron_block", new OptionOverrides(3, 1));
        assertEquals(payload, roundTrip(AggregateRecipeOptionsPayload.STREAM_CODEC, payload));
        assertRejected(() -> decodeRaw(AggregateRecipeOptionsPayload.STREAM_CODEC, buffer -> {
            buffer.writeUtf(" ", AggregatePatternRules.MAX_ID_LENGTH);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
        }));
    }

    @Test
    void previewAcceptsBlankQueryAndResultCarriesMinusOne() {
        var request = new AggregateRulePreviewPayload(UUID.randomUUID(), "", AggregateSearchMode.ALL);
        assertEquals(request, roundTrip(AggregateRulePreviewPayload.STREAM_CODEC, request));
        assertRejected(() -> decodeRaw(AggregateRulePreviewPayload.STREAM_CODEC, buffer -> {
            buffer.writeUUID(UUID.randomUUID());
            buffer.writeUtf("iron", RecipeRule.MAX_QUERY_LENGTH);
            buffer.writeVarInt(-5);
        }));
        var result = new AggregateRulePreviewResultPayload(UUID.randomUUID(), -1);
        assertEquals(result, roundTrip(AggregateRulePreviewResultPayload.STREAM_CODEC, result));
    }

    @Test
    void rulesSyncRoundTripsAndIsCappedAtMaxRules() {
        var sync = new AggregateRulesSyncPayload(List.of(RULE, RULE), List.of(7, 0));
        assertEquals(sync, roundTrip(AggregateRulesSyncPayload.STREAM_CODEC, sync));
        List<RecipeRule> tooMany = new ArrayList<>(Collections.nCopies(AggregatePatternRules.MAX_RULES + 1, RULE));
        assertThrows(IllegalArgumentException.class, () -> new AggregateRulesSyncPayload(
                tooMany, Collections.nCopies(tooMany.size(), 0)));
        assertThrows(IllegalArgumentException.class,
                () -> new AggregateRulesSyncPayload(List.of(RULE), List.of()));
    }

    @Test
    void tileClickRoundTripsLargeIndicesAndRejectsInvalidOnes() {
        for (int index : new int[] {-1, 0, 200, 300, 100_000}) {
            var click = new AggregateTileClickPayload(index);
            assertEquals(click, roundTrip(AggregateTileClickPayload.STREAM_CODEC, click));
        }
        assertThrows(IllegalArgumentException.class, () -> new AggregateTileClickPayload(-2));
        assertRejected(() -> decodeRaw(AggregateTileClickPayload.STREAM_CODEC, buffer -> buffer.writeVarInt(-7)));
        assertRejected(() -> decodeRaw(AggregateTileClickPayload.STREAM_CODEC, buffer -> { }));
    }
}
