package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/** Client request to set the own crafting options of one recipe; empty overrides clear them. */
public record AggregateRecipeOptionsPayload(String patternId, OptionOverrides overrides) {
    /** Malformed values decode to null and are dropped; an over-long string throws and disconnects the client. */
    public static final FriendlyStreamCodec<AggregateRecipeOptionsPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateRecipeOptionsPayload::encode, AggregateRecipeOptionsPayload::decode);

    public AggregateRecipeOptionsPayload {
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid recipe options pattern id");
        }
        if (overrides == null) {
            throw new IllegalArgumentException("recipe options need overrides");
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateRecipeOptionsPayload payload) {
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
        OptionOverrides.STREAM_CODEC.encode(buffer, payload.overrides());
    }

    @Nullable
    private static AggregateRecipeOptionsPayload decode(FriendlyByteBuf buffer) {
        try {
            String patternId = buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH);
            return new AggregateRecipeOptionsPayload(patternId, OptionOverrides.STREAM_CODEC.decode(buffer));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
