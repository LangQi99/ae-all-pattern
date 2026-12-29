package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/** Client request for the ingredients of one recipe; answered with one packet per ingredient. */
public record AggregateIngredientsRequestPayload(UUID requestId, String patternId) implements CustomPacketPayload {
    public static final Type<AggregateIngredientsRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_ingredients_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateIngredientsRequestPayload> STREAM_CODEC =
            StreamCodec.of(
                    AggregateIngredientsRequestPayload::encode, AggregateIngredientsRequestPayload::decode);

    public AggregateIngredientsRequestPayload {
        if (requestId == null) {
            throw new IllegalArgumentException("ingredient request needs a request id");
        }
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid ingredient request pattern id");
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateIngredientsRequestPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
    }

    private static AggregateIngredientsRequestPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateIngredientsRequestPayload(
                buffer.readUUID(), buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH));
    }
}
