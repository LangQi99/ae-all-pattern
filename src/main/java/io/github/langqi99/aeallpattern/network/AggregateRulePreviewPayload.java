package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * Client request for the number of catalog recipes a rule query would match. The query is not
 * validated here: the server answers an invalid query with -1.
 */
public record AggregateRulePreviewPayload(UUID requestId, String query, AggregateSearchMode scope)
        implements CustomPacketPayload {
    public static final Type<AggregateRulePreviewPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_rule_preview"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateRulePreviewPayload> STREAM_CODEC =
            StreamCodec.of(AggregateRulePreviewPayload::encode, AggregateRulePreviewPayload::decode);

    public AggregateRulePreviewPayload {
        if (requestId == null || scope == null) {
            throw new IllegalArgumentException("rule preview needs a request id and a scope");
        }
        query = query == null ? "" : query;
        if (query.length() > RecipeRule.MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("rule preview query too long");
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateRulePreviewPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeUtf(payload.query(), RecipeRule.MAX_QUERY_LENGTH);
        buffer.writeEnum(payload.scope());
    }

    private static AggregateRulePreviewPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateRulePreviewPayload(
                buffer.readUUID(), buffer.readUtf(RecipeRule.MAX_QUERY_LENGTH), buffer.readEnum(AggregateSearchMode.class));
    }
}
