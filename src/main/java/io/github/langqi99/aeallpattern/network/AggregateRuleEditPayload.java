package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Client request to change the rule list of the open aggregate pattern menu. */
public record AggregateRuleEditPayload(Op op, int index, @Nullable RecipeRule rule) implements CustomPacketPayload {
    public enum Op {
        ADD,
        REPLACE,
        DELETE,
        MOVE_UP,
        MOVE_DOWN
    }

    public static final Type<AggregateRuleEditPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_rule_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateRuleEditPayload> STREAM_CODEC =
            StreamCodec.of(AggregateRuleEditPayload::encode, AggregateRuleEditPayload::decode);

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

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateRuleEditPayload payload) {
        buffer.writeEnum(payload.op());
        buffer.writeVarInt(payload.index());
        buffer.writeBoolean(payload.rule() != null);
        if (payload.rule() != null) {
            RecipeRule.STREAM_CODEC.encode(buffer, payload.rule());
        }
    }

    private static AggregateRuleEditPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateRuleEditPayload(buffer.readEnum(Op.class), buffer.readVarInt(),
                buffer.readBoolean() ? RecipeRule.STREAM_CODEC.decode(buffer) : null);
    }
}
