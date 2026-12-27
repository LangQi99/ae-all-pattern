package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/** Server copy of the rule list with the number of catalog recipes each rule's query matches. */
public record AggregateRulesSyncPayload(List<RecipeRule> rules, List<Integer> matchCounts) {
    public static final FriendlyStreamCodec<AggregateRulesSyncPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateRulesSyncPayload::encode, AggregateRulesSyncPayload::decode);

    public AggregateRulesSyncPayload {
        rules = List.copyOf(rules);
        matchCounts = List.copyOf(matchCounts);
        if (rules.size() > AggregatePatternRules.MAX_RULES || matchCounts.size() != rules.size()
                || matchCounts.stream().anyMatch(count -> count < -1)) {
            throw new IllegalArgumentException("invalid aggregate rules sync");
        }
    }

    private static void encode(FriendlyByteBuf buffer, AggregateRulesSyncPayload payload) {
        buffer.writeVarInt(payload.rules().size());
        for (int index = 0; index < payload.rules().size(); index++) {
            RecipeRule.STREAM_CODEC.encode(buffer, payload.rules().get(index));
            buffer.writeVarInt(payload.matchCounts().get(index) + 1);
        }
    }

    private static AggregateRulesSyncPayload decode(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > AggregatePatternRules.MAX_RULES) {
            throw new IllegalArgumentException("invalid aggregate rule count: " + count);
        }
        List<RecipeRule> rules = new ArrayList<>(count);
        List<Integer> matchCounts = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            rules.add(RecipeRule.STREAM_CODEC.decode(buffer));
            matchCounts.add(buffer.readVarInt() - 1);
        }
        return new AggregateRulesSyncPayload(rules, matchCounts);
    }
}
