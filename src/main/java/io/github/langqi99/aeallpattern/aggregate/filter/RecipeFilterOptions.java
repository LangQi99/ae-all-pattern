package io.github.langqi99.aeallpattern.aggregate.filter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Persisted recipe set filter rules stored on an aggregate pattern. */
public record RecipeFilterOptions(ReversibleMode reversible, boolean mergeDuplicates, boolean skipHidden) {
    public static final RecipeFilterOptions NONE = new RecipeFilterOptions(ReversibleMode.OFF, false, false);

    private static final Codec<ReversibleMode> MODE_CODEC = Codec.STRING.comapFlatMap(
            name -> switch (name) {
                case "off" -> DataResult.success(ReversibleMode.OFF);
                case "keep_compressing" -> DataResult.success(ReversibleMode.KEEP_COMPRESSING);
                case "drop_both" -> DataResult.success(ReversibleMode.DROP_BOTH);
                default -> DataResult.error(() -> "Unknown reversible mode: " + name);
            },
            mode -> switch (mode) {
                case OFF -> "off";
                case KEEP_COMPRESSING -> "keep_compressing";
                case DROP_BOTH -> "drop_both";
            });

    public static final Codec<RecipeFilterOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            MODE_CODEC.optionalFieldOf("reversible", ReversibleMode.OFF)
                    .forGetter(RecipeFilterOptions::reversible),
            Codec.BOOL.optionalFieldOf("merge_duplicates", false)
                    .forGetter(RecipeFilterOptions::mergeDuplicates),
            Codec.BOOL.optionalFieldOf("skip_hidden", false)
                    .forGetter(RecipeFilterOptions::skipHidden)
    ).apply(instance, RecipeFilterOptions::new));

    public RecipeSetFilterSettings toSettings() {
        return new RecipeSetFilterSettings(reversible, mergeDuplicates, skipHidden);
    }
}
