package io.github.langqi99.aeallpattern.aggregate.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.Locale;

/** One search-query rule: excludes matching recipes or overrides their crafting options. */
public record RecipeRule(String query, AggregateSearchMode scope, RuleAction action, OptionOverrides overrides) {
    public static final int MAX_QUERY_LENGTH = 64;

    private static final Codec<AggregateSearchMode> SCOPE_CODEC = Codec.STRING.comapFlatMap(
            name -> {
                try {
                    return DataResult.success(AggregateSearchMode.valueOf(name.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(() -> "unknown rule scope: " + name);
                }
            },
            mode -> mode.name().toLowerCase(Locale.ROOT));

    private static final Codec<RuleAction> ACTION_CODEC = Codec.STRING.comapFlatMap(
            name -> {
                try {
                    return DataResult.success(RuleAction.valueOf(name.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(() -> "unknown rule action: " + name);
                }
            },
            action -> action.name().toLowerCase(Locale.ROOT));

    private record Raw(String query, AggregateSearchMode scope, RuleAction action, OptionOverrides overrides) {
    }

    /** Decoding rejects invalid rules with an error result instead of throwing. */
    public static final Codec<RecipeRule> CODEC = RecordCodecBuilder.<Raw>create(instance -> instance.group(
            Codec.STRING.fieldOf("query").forGetter(Raw::query),
            SCOPE_CODEC.fieldOf("scope").forGetter(Raw::scope),
            ACTION_CODEC.fieldOf("action").forGetter(Raw::action),
            StrictFields.optional(OptionOverrides.CODEC, "overrides", OptionOverrides.NONE).forGetter(Raw::overrides)
    ).apply(instance, Raw::new)).flatXmap(
            raw -> {
                try {
                    return DataResult.success(new RecipeRule(raw.query, raw.scope, raw.action, raw.overrides));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(error::getMessage);
                }
            },
            rule -> DataResult.success(new Raw(rule.query, rule.scope, rule.action, rule.overrides)));

    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeRule> STREAM_CODEC = StreamCodec.of(
            (buffer, rule) -> {
                buffer.writeUtf(rule.query, MAX_QUERY_LENGTH);
                buffer.writeEnum(rule.scope);
                buffer.writeEnum(rule.action);
                OptionOverrides.STREAM_CODEC.encode(buffer, rule.overrides);
            },
            buffer -> new RecipeRule(
                    buffer.readUtf(MAX_QUERY_LENGTH),
                    buffer.readEnum(AggregateSearchMode.class),
                    buffer.readEnum(RuleAction.class),
                    OptionOverrides.STREAM_CODEC.decode(buffer)));

    public RecipeRule {
        if (query == null || query.isBlank() || query.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("invalid rule query");
        }
        if (scope == null || action == null) {
            throw new IllegalArgumentException("rule scope and action are required");
        }
        if (overrides == null || action == RuleAction.EXCLUDE) {
            overrides = OptionOverrides.NONE;
        }
    }
}
