package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/** Client request to set the own crafting options of one recipe; empty overrides clear them. */
public record AggregateRecipeOptionsPayload(String patternId, OptionOverrides overrides)
        implements CustomPacketPayload {
    public static final Type<AggregateRecipeOptionsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_recipe_options"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateRecipeOptionsPayload> STREAM_CODEC =
            StreamCodec.of(AggregateRecipeOptionsPayload::encode, AggregateRecipeOptionsPayload::decode);

    public AggregateRecipeOptionsPayload {
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid recipe options pattern id");
        }
        if (overrides == null) {
            throw new IllegalArgumentException("recipe options need overrides");
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateRecipeOptionsPayload payload) {
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
        OptionOverrides.STREAM_CODEC.encode(buffer, payload.overrides());
    }

    private static AggregateRecipeOptionsPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateRecipeOptionsPayload(
                buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH), OptionOverrides.STREAM_CODEC.decode(buffer));
    }
}
