package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/** Server answer to a rule preview: catalog recipes matching the query, or -1 for an invalid query. */
public record AggregateRulePreviewResultPayload(UUID requestId, int matchCount) implements CustomPacketPayload {
    public static final Type<AggregateRulePreviewResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_rule_preview_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateRulePreviewResultPayload> STREAM_CODEC =
            StreamCodec.of(AggregateRulePreviewResultPayload::encode, AggregateRulePreviewResultPayload::decode);

    public AggregateRulePreviewResultPayload {
        if (requestId == null || matchCount < -1) {
            throw new IllegalArgumentException("invalid rule preview result");
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateRulePreviewResultPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeVarInt(payload.matchCount() + 1);
    }

    private static AggregateRulePreviewResultPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateRulePreviewResultPayload(buffer.readUUID(), buffer.readVarInt() - 1);
    }
}
