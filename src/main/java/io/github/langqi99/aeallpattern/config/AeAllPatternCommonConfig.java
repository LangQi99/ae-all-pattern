package io.github.langqi99.aeallpattern.config;

import io.github.langqi99.aeallpattern.aggregate.IngredientPreference;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

public final class AeAllPatternCommonConfig {
    public static final int MIN_AGGREGATE_RECIPE_LIMIT = 1;
    public static final int MAX_AGGREGATE_RECIPE_LIMIT = 1_048_576;
    public static final int DEFAULT_EXPANSION_CACHE_ENTRIES = 1024;
    public static final int MIN_EXPANSION_CACHE_ENTRIES = 64;
    public static final int MAX_EXPANSION_CACHE_ENTRIES = 16384;
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue LINKER_MAX_BINDING_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue LINKER_ALLOW_CROSS_DIMENSION;
    public static final ForgeConfigSpec.DoubleValue LINKER_THROTTLE_MIN_TPS;
    public static final ForgeConfigSpec.IntValue LINKER_THROTTLE_WINDOW_SECONDS;
    public static final ForgeConfigSpec.IntValue SELECTION_DISPLAY_LIMIT;
    public static final ForgeConfigSpec.IntValue AGGREGATE_RECIPE_LIMIT;
    public static final ForgeConfigSpec.IntValue TAG_EXPANSION_LIMIT;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INGREDIENT_PREFERENCE;
    public static final ForgeConfigSpec.BooleanValue UNIVERSAL_PROVIDER_FALLBACK;
    public static final ForgeConfigSpec.IntValue AGGREGATE_EXPANSION_CACHE_ENTRIES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("patternLinker");
        LINKER_MAX_BINDING_DISTANCE = builder
                .comment("Maximum same-dimension distance in blocks between a linker and a bound machine. 0 is unlimited.")
                .defineInRange("maxBindingDistance", 0, 0, 30_000_000);
        LINKER_ALLOW_CROSS_DIMENSION = builder
                .comment("Whether a linker may bind machines in another dimension. Cross-dimension bindings ignore distance.")
                .define("allowCrossDimension", true);
        LINKER_THROTTLE_MIN_TPS = builder
                .comment("Linkers feed every bound machine without a per-tick limit while the server keeps up.",
                        "When the TPS stays below this value for throttleWindowSeconds, linker work per tick halves",
                        "(again after each further low window, down to a floor). It doubles back once the TPS has been",
                        "at least this value + 1 for a window. 0 disables throttling.")
                .defineInRange("throttleMinTps", 18.0, 0.0, 20.0);
        LINKER_THROTTLE_WINDOW_SECONDS = builder
                .comment("How long the TPS must stay low (or recovered) before the linker throttle changes one step.")
                .defineInRange("throttleWindowSeconds", 10, 1, 600);
        builder.pop();
        builder.push("patternSelection");
        SELECTION_DISPLAY_LIMIT = builder.defineInRange("displayLimit", 1024, 1, 16384);
        builder.pop();
        builder.push("aggregatePattern");
        AGGREGATE_RECIPE_LIMIT = builder
                .comment("Maximum number of recipes stored in a newly generated aggregate pattern.")
                // This key intentionally differs from the old per-part limit. Existing 0.2.1
                // configs must receive the new single-item default instead of retaining 16384.
                .defineInRange(
                        "singlePatternRecipeLimit",
                        MAX_AGGREGATE_RECIPE_LIMIT,
                        MIN_AGGREGATE_RECIPE_LIMIT,
                        MAX_AGGREGATE_RECIPE_LIMIT);
        TAG_EXPANSION_LIMIT = builder
                .comment("Maximum number of item alternatives expanded from one recipe ingredient tag.")
                .defineInRange("tagExpansionLimit", 1024, 1, Integer.MAX_VALUE);
        INGREDIENT_PREFERENCE = builder
                .comment("Which item leads when a recipe accepts several, for example any glass.",
                        "Entries are mod ids (minecraft) or item/fluid ids (minecraft:birch_planks).",
                        "Exact ids beat mod ids, then the earlier entry wins. If no entry matches or the list is",
                        "empty, crafting recipes and item tags use the alphabetically first id, as before 0.2.11,",
                        "and other recipes the first item they list.",
                        "Finish running crafting jobs before changing this: affected patterns get a new definition.")
                // This overload also exists on the oldest supported Forge (47.1.25).
                .defineListAllowEmpty(
                        List.of("ingredientPreference"),
                        () -> IngredientPreference.DEFAULT_ENTRIES,
                        IngredientPreference::isValidEntry);
        UNIVERSAL_PROVIDER_FALLBACK = builder
                .comment("Expand aggregate patterns in pattern providers of addons without a dedicated compat layer.",
                        "Children are only published when they can be written into the provider's own pattern list;",
                        "otherwise the provider keeps the single aggregate pattern and is listed by /aeallpattern status.")
                .define("universalProviderFallback", true);
        AGGREGATE_EXPANSION_CACHE_ENTRIES = builder
                .comment("How many expanded aggregate patterns the server keeps in memory (least recently used are dropped).",
                        "Raise it for bases with many aggregate patterns; an evicted aggregate is expanded again on its next use.",
                        "Takes effect on the next world load / server start.")
                .defineInRange("aggregateExpansionCacheEntries", DEFAULT_EXPANSION_CACHE_ENTRIES,
                        MIN_EXPANSION_CACHE_ENTRIES, MAX_EXPANSION_CACHE_ENTRIES);
        builder.pop();
        SPEC = builder.build();
    }

    private AeAllPatternCommonConfig() {
    }

    public static double maxBindingDistanceSquared() {
        double distance = LINKER_MAX_BINDING_DISTANCE.get();
        return distance == 0 ? Double.POSITIVE_INFINITY : distance * distance;
    }

    /** Configured expansion cache size, or the default while the config is not loaded (unit tests). */
    public static int aggregateExpansionCacheEntries() {
        try {
            return AGGREGATE_EXPANSION_CACHE_ENTRIES.get();
        } catch (IllegalStateException notLoaded) {
            return AGGREGATE_EXPANSION_CACHE_ENTRIES.getDefault();
        }
    }

    /** Configured ingredient preference, or the default while the config is not loaded (unit tests). */
    public static IngredientPreference ingredientPreference() {
        try {
            return IngredientPreference.of(INGREDIENT_PREFERENCE.get());
        } catch (IllegalStateException notLoaded) {
            return IngredientPreference.of(INGREDIENT_PREFERENCE.getDefault());
        }
    }

    /** Feeds the linker throttle once per server tick; no-op while the config is not loaded. */
    public static void tickLinkerThrottle(double averageTickMillis, long tick) {
        double minTps;
        int windowSeconds;
        try {
            minTps = LINKER_THROTTLE_MIN_TPS.get();
            windowSeconds = LINKER_THROTTLE_WINDOW_SECONDS.get();
        } catch (IllegalStateException notLoaded) {
            return;
        }
        // 0 TPS threshold: never low, so the governor stays unbounded.
        io.github.langqi99.aeallpattern.linker.LinkerThroughputGovernor.tickServer(
                minTps <= 0 ? 0 : averageTickMillis, tick, Math.max(1.0, minTps), windowSeconds * 20L);
    }

    public static boolean isAggregateRecipeLimitValid(int value) {
        return value >= MIN_AGGREGATE_RECIPE_LIMIT && value <= MAX_AGGREGATE_RECIPE_LIMIT;
    }
}
