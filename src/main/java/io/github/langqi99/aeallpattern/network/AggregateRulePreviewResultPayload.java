package io.github.langqi99.aeallpattern.network;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Server answer to a rule preview: catalog recipes matching the query, or -1 for an invalid query. */
public record AggregateRulePreviewResultPayload(UUID requestId, int matchCount) {
    public static final FriendlyStreamCodec<AggregateRulePreviewResultPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateRulePreviewResultPayload::encode, AggregateRulePreviewResultPayload::decode);

    public AggregateRulePreviewResultPayload {
        if (requestId == null || matchCount < -1) {
            throw new IllegalArgumentException("invalid rule preview result");
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateRulePreviewResultPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeVarInt(payload.matchCount() + 1);
    }

    private static AggregateRulePreviewResultPayload decode(FriendlyByteBuf buffer) {
        return new AggregateRulePreviewResultPayload(buffer.readUUID(), buffer.readVarInt() - 1);
    }
}
