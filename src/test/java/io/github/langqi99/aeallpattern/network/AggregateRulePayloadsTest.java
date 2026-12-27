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
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class AggregateRulePayloadsTest {
    private static final RecipeRule RULE = new RecipeRule(
            "@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS, new OptionOverrides(0b101, 0b001));

    private static <T> T roundTrip(FriendlyStreamCodec<T> codec, T value) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            codec.encode(buffer, value);
            return codec.decode(buffer);
        } finally {
            buffer.release();
        }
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
    void malformedRuleEditDecodesToNull() {
        // Blank query: rejected by the RecipeRule constructor, the packet is dropped.
        assertNull(decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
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
        assertNull(decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(99);
            buffer.writeVarInt(0);
            buffer.writeBoolean(false);
        }));
        // Unknown scope ordinal inside the rule.
        assertNull(decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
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
        assertNull(decodeRaw(AggregateRuleEditPayload.STREAM_CODEC, buffer -> {
            buffer.writeVarInt(AggregateRuleEditPayload.Op.ADD.ordinal());
            buffer.writeVarInt(0);
            buffer.writeBoolean(false);
        }));
    }

    @Test
    void recipeOptionsRoundTripAndBlankIdDecodesToNull() {
        var payload = new AggregateRecipeOptionsPayload("minecraft:iron_block", new OptionOverrides(3, 1));
        assertEquals(payload, roundTrip(AggregateRecipeOptionsPayload.STREAM_CODEC, payload));
        assertNull(decodeRaw(AggregateRecipeOptionsPayload.STREAM_CODEC, buffer -> {
            buffer.writeUtf(" ", AggregatePatternRules.MAX_ID_LENGTH);
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
        }));
    }

    @Test
    void previewAcceptsBlankQueryAndResultCarriesMinusOne() {
        var request = new AggregateRulePreviewPayload(UUID.randomUUID(), "", AggregateSearchMode.ALL);
        assertEquals(request, roundTrip(AggregateRulePreviewPayload.STREAM_CODEC, request));
        assertNull(decodeRaw(AggregateRulePreviewPayload.STREAM_CODEC, buffer -> {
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
        assertNull(decodeRaw(AggregateTileClickPayload.STREAM_CODEC, buffer -> buffer.writeVarInt(-7)));
        assertNull(decodeRaw(AggregateTileClickPayload.STREAM_CODEC, buffer -> { }));
    }
}
