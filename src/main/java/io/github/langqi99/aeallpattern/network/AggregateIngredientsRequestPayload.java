package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/** Client request for the ingredients of one recipe; answered with one packet per ingredient. */
public record AggregateIngredientsRequestPayload(UUID requestId, String patternId) {
    /** Decodes to null for malformed input, which the network layer then drops. */
    public static final FriendlyStreamCodec<AggregateIngredientsRequestPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(
                    AggregateIngredientsRequestPayload::encode, AggregateIngredientsRequestPayload::decode);

    public AggregateIngredientsRequestPayload {
        if (requestId == null) {
            throw new IllegalArgumentException("ingredient request needs a request id");
        }
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid ingredient request pattern id");
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateIngredientsRequestPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
    }

    @Nullable
    private static AggregateIngredientsRequestPayload decode(FriendlyByteBuf buffer) {
        try {
            return new AggregateIngredientsRequestPayload(
                    buffer.readUUID(), buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH));
        } catch (RuntimeException error) {
            return null;
        }
    }
}
