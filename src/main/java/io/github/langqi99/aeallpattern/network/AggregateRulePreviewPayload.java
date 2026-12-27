package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Client request for the number of catalog recipes a rule query would match. The query is not
 * validated here: the server answers an invalid query with -1.
 */
public record AggregateRulePreviewPayload(UUID requestId, String query, AggregateSearchMode scope) {
    /** Malformed values decode to null and are dropped; an over-long string throws and disconnects the client. */
    public static final FriendlyStreamCodec<AggregateRulePreviewPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateRulePreviewPayload::encode, AggregateRulePreviewPayload::decode);

    public AggregateRulePreviewPayload {
        if (requestId == null || scope == null) {
            throw new IllegalArgumentException("rule preview needs a request id and a scope");
        }
        query = query == null ? "" : query;
        if (query.length() > RecipeRule.MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("rule preview query too long");
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateRulePreviewPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeUtf(payload.query(), RecipeRule.MAX_QUERY_LENGTH);
        buffer.writeVarInt(payload.scope().ordinal());
    }

    @Nullable
    private static AggregateRulePreviewPayload decode(FriendlyByteBuf buffer) {
        try {
            UUID requestId = buffer.readUUID();
            String query = buffer.readUtf(RecipeRule.MAX_QUERY_LENGTH);
            int scope = buffer.readVarInt();
            AggregateSearchMode[] modes = AggregateSearchMode.values();
            if (scope < 0 || scope >= modes.length) {
                return null;
            }
            return new AggregateRulePreviewPayload(requestId, query, modes[scope]);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
