package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregatePatternSearchQueryTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        TestMinecraftBootstrap.initialize();
    }

    /** Verbatim copy of the pre-optimisation matcher, used as the oracle. */
    private static boolean legacyMatchesStack(AEKey key, String query) {
        String[] tokens = query.toLowerCase(Locale.ROOT).split("\\s+");
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            boolean negate = token.charAt(0) == '!';
            String term = negate ? token.substring(1) : token;
            boolean matched;
            if (term.startsWith("@")) {
                matched = legacyModMatches(key, term.substring(1));
            } else if (term.startsWith("$")) {
                matched = legacyTagMatches(key, term.substring(1));
            } else if (term.startsWith("=") || term.startsWith("#")) {
                matched = legacyRegistryId(key).toString().contains(term.substring(1));
            } else {
                matched = key.getDisplayName().getString().toLowerCase(Locale.ROOT).contains(term);
            }
            if (negate == matched) {
                return false;
            }
        }
        return true;
    }

    private static boolean legacyModMatches(AEKey key, String term) {
        // ModList is not available in plain JUnit; only the namespace check is exercised.
        return legacyRegistryId(key).getNamespace().contains(term);
    }

    @SuppressWarnings("deprecation")
    private static boolean legacyTagMatches(AEKey key, String term) {
        if (key instanceof AEItemKey itemKey) {
            return itemKey.getItem().builtInRegistryHolder().tags()
                    .anyMatch(tag -> tag.location().toString().contains(term));
        }
        if (key instanceof AEFluidKey fluidKey) {
            return fluidKey.getFluid().builtInRegistryHolder().tags()
                    .anyMatch(tag -> tag.location().toString().contains(term));
        }
        return false;
    }

    private static ResourceLocation legacyRegistryId(AEKey key) {
        if (key instanceof AEItemKey itemKey) {
            return BuiltInRegistries.ITEM.getKey(itemKey.getItem());
        }
        if (key instanceof AEFluidKey fluidKey) {
            return BuiltInRegistries.FLUID.getKey(fluidKey.getFluid());
        }
        return key.getId();
    }

    @Test
    void parsedQueryMatchesLegacyMatcher() {
        List<AEKey> keys = List.of(
                AEItemKey.of(Items.IRON_INGOT),
                AEItemKey.of(Items.GOLD_INGOT),
                AEItemKey.of(Items.OAK_PLANKS),
                AEItemKey.of(Items.STICK),
                AEItemKey.of(Items.WATER_BUCKET));
        List<String> queries = List.of(
                "", "   ", "\t", "iron", "IRON", "  Iron   Ingot ", "iNgOt", "ingot iron", "!iron",
                "! iron", "!", "!!iron", "ingot !iron", "@minecraft", "@MINECRAFT", "!@minecraft",
                "$planks", "$minecraft:planks", "!$planks", "$", "=iron_ingot", "=minecraft:",
                "#gold", "#", "=", "!=gold", "ingot =iron", "water", "!water @minecraft", "lava  $fluid",
                "plank !stick $planks", "zzz", "i n");
        for (String query : queries) {
            AggregatePatternSearch.SearchQuery parsed = AggregatePatternSearch.SearchQuery.parse(query);
            Map<AEKey, String> nameCache = new HashMap<>();
            for (AEKey key : keys) {
                boolean expected = legacyMatchesStack(key, query);
                assertEquals(expected, parsed.matches(key, k -> nameCache.computeIfAbsent(k,
                        x -> x.getDisplayName().getString().toLowerCase(Locale.ROOT))),
                        "query '" + query + "' key " + key);
                assertEquals(expected, AggregatePatternSearch.matchesStack(key, query),
                        "wrapper query '" + query + "' key " + key);
            }
        }
    }

    @Test
    void globIsAnchored() {
        assertTrue(AggregatePatternSearch.globMatches("*/copper", "forge:ingots/copper"));
        assertFalse(AggregatePatternSearch.globMatches("*/copper", "forge:ingots/copper_alloy"));
        assertTrue(AggregatePatternSearch.globMatches("forge:*/iron", "forge:nuggets/iron"));
        assertFalse(AggregatePatternSearch.globMatches("forge:*/iron", "c:nuggets/iron"));
    }

    /** The guide names it as the query of a rule for the whole pattern. */
    @Test
    void loneEqualsSignMatchesEverything() {
        assertTrue(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "="));
        assertTrue(AggregatePatternSearch.matchesStack(AEFluidKey.of(Fluids.WATER), "="));
    }

    @Test
    void negatedOnlyQueryMatches() {
        assertTrue(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "!@mekanism"));
    }
}
