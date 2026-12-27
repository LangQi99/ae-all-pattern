package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/** Client request to change the rule list of the open aggregate pattern menu. */
public record AggregateRuleEditPayload(Op op, int index, @Nullable RecipeRule rule) {
    public enum Op {
        ADD,
        REPLACE,
        DELETE,
        MOVE_UP,
        MOVE_DOWN
    }

    /** Malformed values decode to null and are dropped; an over-long string throws and disconnects the client. */
    public static final FriendlyStreamCodec<AggregateRuleEditPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateRuleEditPayload::encode, AggregateRuleEditPayload::decode);

    public AggregateRuleEditPayload {
        if (op == null) {
            throw new IllegalArgumentException("rule edit needs an operation");
        }
        if (op == Op.ADD || op == Op.REPLACE) {
            if (rule == null) {
                throw new IllegalArgumentException(op + " needs a rule");
            }
        } else {
            rule = null;
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateRuleEditPayload payload) {
        buffer.writeVarInt(payload.op().ordinal());
        buffer.writeVarInt(payload.index());
        buffer.writeBoolean(payload.rule() != null);
        if (payload.rule() != null) {
            RecipeRule.STREAM_CODEC.encode(buffer, payload.rule());
        }
    }

    @Nullable
    private static AggregateRuleEditPayload decode(FriendlyByteBuf buffer) {
        try {
            int opIndex = buffer.readVarInt();
            int index = buffer.readVarInt();
            RecipeRule rule = buffer.readBoolean() ? RecipeRule.STREAM_CODEC.decode(buffer) : null;
            Op[] ops = Op.values();
            if (opIndex < 0 || opIndex >= ops.length) {
                return null;
            }
            return new AggregateRuleEditPayload(ops[opIndex], index, rule);
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
            return null;
        }
    }
}
