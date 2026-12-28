package io.github.langqi99.aeallpattern.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternData;
import io.github.langqi99.aeallpattern.aggregate.IngredientPreference;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;

class AeAllPatternCommonConfigTest {
    @Test
    void aggregateRecipeLimitHasRequestedRangeAndDefault() {
        assertEquals(1_048_576, AggregatePatternData.MAX_RECIPES);
        assertEquals(1_048_576, AeAllPatternCommonConfig.AGGREGATE_RECIPE_LIMIT.getDefault());
        assertTrue(AeAllPatternCommonConfig.AGGREGATE_RECIPE_LIMIT.getSpec().test(1));
        assertTrue(AeAllPatternCommonConfig.AGGREGATE_RECIPE_LIMIT.getSpec().test(1_048_576));
        assertFalse(AeAllPatternCommonConfig.AGGREGATE_RECIPE_LIMIT.getSpec().test(1_048_577));
        assertFalse(AeAllPatternCommonConfig.AGGREGATE_RECIPE_LIMIT.getSpec().test(0));
    }

    @Test
    void expansionCacheEntriesHasRequestedRangeAndDefault() {
        assertEquals(1024, AeAllPatternCommonConfig.AGGREGATE_EXPANSION_CACHE_ENTRIES.getDefault());
        // The config is not loaded in unit tests; callers fall back to the default.
        assertEquals(1024, AeAllPatternCommonConfig.aggregateExpansionCacheEntries());
        ModConfigSpec.ValueSpec spec = AeAllPatternCommonConfig.SPEC.getSpec()
                .get("aggregatePattern.aggregateExpansionCacheEntries");
        assertTrue(spec.test(64));
        assertTrue(spec.test(16384));
        assertFalse(spec.test(63));
        assertFalse(spec.test(16385));
    }

    @Test
    void ingredientPreferenceDefaultsToVanillaAndAllowsAnEmptyList() {
        assertEquals(List.of("minecraft"), AeAllPatternCommonConfig.INGREDIENT_PREFERENCE.getDefault());
        // The config is not loaded in unit tests; callers fall back to the default.
        assertEquals(IngredientPreference.of(List.of("minecraft")), AeAllPatternCommonConfig.ingredientPreference());
        ModConfigSpec.ValueSpec spec = AeAllPatternCommonConfig.SPEC.getSpec()
                .get("aggregatePattern.ingredientPreference");
        assertTrue(spec.test(List.of()));
        assertTrue(spec.test(List.of("ae2", "minecraft:glass")));
        assertFalse(spec.test(List.of("not valid!")));
    }
}
