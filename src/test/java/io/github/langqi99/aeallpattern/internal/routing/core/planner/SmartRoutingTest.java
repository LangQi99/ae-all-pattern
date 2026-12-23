package io.github.langqi99.aeallpattern.internal.routing.core.planner;

import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.RoutingPatternMetadata;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SmartRoutingTest {
    private static final CraftingRoutePolicy DEFAULT = CraftingRoutePolicy.DEFAULT;
    private record Source(String stableRouteId, boolean isAggregatePattern) implements RoutingPatternMetadata {}

    private static CraftGraph.Builder<String> graph() {
        return CraftGraph.<String>builder().materialRules(key -> switch (key) {
            case "glass", "sand", "ingot" -> 0;
            case "oak", "birch" -> 1;
            default -> 2;
        }, p -> p.source() instanceof Source s && s.isAggregatePattern() && s.stableRouteId().equals("recycle"));
    }

    private static CraftPattern<String> route(String id, String output, long n, String input, long units) {
        return new CraftPattern<>(output, n, List.of(CraftInput.of(input, units)), new Source(id, true));
    }

    @Test
    void stockFitFindsAThreeThreeSplitAmongTwentyOneAlternatives() {
        var choices = IntStream.range(0, 21).mapToObj(i -> CraftInput.of(i, 1)).toList();
        var stock = Map.of(0, 3L, 1, 3L);
        assertEquals(List.of(List.of(CraftInput.of(0, 3), CraftInput.of(1, 3))),
                StockAssignment.fit(List.of(choices), new long[]{6}, stock, 1).orElseThrow());
        assertTrue(StockAssignment.fit(List.of(choices), new long[]{6}, stock, 2).isEmpty());
    }

    @Test
    void flexibleSlotReleasesScarceOakToARequiredSlot() {
        var oak = CraftInput.of("oak", 1);
        var birch = CraftInput.of("birch", 1);
        var slots = List.of(List.of(oak, birch), List.of(oak));
        assertEquals(List.of(List.of(birch), List.of(oak)),
                StockAssignment.fit(slots, new long[]{1, 1}, Map.of("oak", 3L, "birch", 3L), 3).orElseThrow());
        assertTrue(StockAssignment.fit(slots, new long[]{1, 1}, Map.of("oak", 3L), 3).isEmpty());
    }

    @Test
    void fitNeverTreatsPrivateSeedsOrContainersAsOrdinaryMaterials() {
        for (var special : List.of(CraftInput.returned("bucket", 1),
                CraftInput.consumedReturning("bucket", 1, "empty"), CraftInput.finiteUse("bucket", 1, 10))) {
            assertTrue(StockAssignment.fit(List.of(List.of(special)), new long[]{1}, Map.of("bucket", 10L), 1)
                    .isEmpty());
        }
    }

    @Test
    void sufficientPlainGlassBeatsSurplusSpecialGlassAndCanFallBack() {
        var fiber = new Source("fiber", true);
        var builder = graph().stock("special", 600)
                .pattern(new CraftPattern<>("fiber", 3, List.of(CraftInput.of("special", 6)), fiber))
                .pattern(new CraftPattern<>("fiber", 3, List.of(CraftInput.of("glass", 6)), fiber));
        assertEquals(Map.of("special", 6L), CraftPlannerV2.plan(builder.build(), "fiber", 3, DEFAULT).usedStock());
        assertEquals(Map.of("glass", 6L),
                CraftPlannerV2.plan(builder.stock("glass", 6).build(), "fiber", 3, DEFAULT).usedStock());
    }

    @Test
    void moreAbundantWoodBreaksEqualMaterialTies() {
        var table = new Source("table", true);
        var g = graph().stock("oak", 4).stock("birch", 60)
                .pattern(new CraftPattern<>("table", 1, List.of(CraftInput.of("oak", 4)), table))
                .pattern(new CraftPattern<>("table", 1, List.of(CraftInput.of("birch", 4)), table)).build();
        assertEquals(Map.of("birch", 4L), CraftPlannerV2.plan(g, "table", 1, DEFAULT).usedStock());
    }

    @Test
    void readyPanesPreferGlassOverEssenceUnlessUserOverridesThePreference() {
        var g = graph().stock("glass", 6).stock("essence", 640)
                .pattern(route("magic", "pane", 16, "essence", 6))
                .pattern(route("cut", "pane", 16, "glass", 6)).build();
        assertEquals(Map.of("glass", 6L), CraftPlannerV2.plan(g, "pane", 16, DEFAULT).usedStock());
        assertEquals(Map.of("essence", 6L), CraftPlannerV2.plan(g, "pane", 16,
                DEFAULT.withPathPreference(1)).usedStock());
    }

    @Test
    void wholeBatchAndUpstreamWorkComeBeforeExcessCapacity() {
        var builder = graph().stock("essence", 640)
                .pattern(route("magic", "pane", 16, "powder", 6))
                .pattern(route("grind", "powder", 1, "essence", 1))
                .pattern(route("cut", "pane", 16, "glass", 6))
                .pattern(route("smelt", "glass", 1, "sand", 1));
        assertEquals(Map.of("essence", 6L), CraftPlannerV2.plan(builder.build(), "pane", 16, DEFAULT).usedStock());
        var g = builder.stock("glass", 5).stock("sand", 1).build();
        assertEquals(Map.of("glass", 5L, "sand", 1L), CraftPlannerV2.plan(g, "pane", 16, DEFAULT).usedStock());
        assertEquals(Map.of("glass", 6L),
                CraftPlannerV2.plan(builder.stock("glass", 1).build(), "pane", 16, DEFAULT).usedStock());
    }

    @Test
    void handwrittenPatternKeepsPriorityAndAnUnavailableOneCanFallBack() {
        var builder = graph().stock("window", 400)
                .pattern(route("window", "pane", 16, "window", 1))
                .pattern(new CraftPattern<>("pane", 16, List.of(CraftInput.of("glass", 6)), new Source("manual", false)));
        assertEquals(Map.of("window", 1L), CraftPlannerV2.plan(builder.build(), "pane", 16, DEFAULT).usedStock());
        assertEquals(Map.of("glass", 6L),
                CraftPlannerV2.plan(builder.stock("glass", 6).build(), "pane", 16, DEFAULT).usedStock());
    }

    @Test
    void recoveryCannotOrderNewPickaxesEvenWithPartialStock() {
        var builder = graph().stock("ingot", 54).stock("stick", 36).stock("pick", 1)
                .pattern(new CraftPattern<>("pick", 1, List.of(CraftInput.of("ingot", 3), CraftInput.of("stick", 2)),
                        new Source("forgePick", true)))
                .pattern(route("recycle", "nugget", 1, "pick", 1));
        var incomplete = CraftPlannerV2.plan(builder.build(), "nugget", 9, DEFAULT);
        assertTrue(incomplete.supported());
        assertFalse(incomplete.feasible());
        assertFalse(incomplete.usedStock().containsKey("ingot"));
        assertEquals(Map.of("pick", 1L), CraftPlannerV2.plan(builder.build(), "nugget", 1, DEFAULT).usedStock());
        var g = builder.pattern(route("split", "nugget", 9, "ingot", 1)).build();
        assertEquals(Map.of("ingot", 1L), CraftPlannerV2.plan(g, "nugget", 9, DEFAULT).usedStock());
    }

    @Test
    void handwrittenPaneRouteWinsEvenWhenTheWindowIsDeclaredFirst() {
        for (var order : List.of(List.of("acaciaPane", "plainPane"), List.of("plainPane", "acaciaPane"))) {
            var dropper = new Source("dropper", true);
            var builder = graph().stock("glass", 6).stock("osmium", 1).stock("wood", 9)
                    .pattern(new CraftPattern<>("window", 2, List.of(CraftInput.of("glass", 1),
                            CraftInput.of("wood", 3)), new Source("window", true)))
                    .pattern(route("frames", "acaciaPane", 16, "window", 6))
                    .pattern(new CraftPattern<>("plainPane", 16, List.of(CraftInput.of("glass", 6)),
                            new Source("manual", false)));
            for (var pane : order) {
                builder.pattern(new CraftPattern<>("dropper", 1, List.of(CraftInput.of("osmium", 1),
                        CraftInput.of(pane, 5)), dropper));
            }
            assertEquals(Map.of("glass", 6L, "osmium", 1L),
                    CraftPlannerV2.plan(builder.build(), "dropper", 1, DEFAULT).usedStock());
        }
    }

    @Test
    void existingSandDoesNotTriggerTheGravelAndFlintProductionChain() {
        var g = graph().stock("sand", 1).stock("flint", 999)
                .pattern(route("grind", "gravel", 1, "flint", 1))
                .pattern(route("wash", "otherSand", 1, "gravel", 1))
                .pattern(route("smeltAlt", "glass", 1, "otherSand", 1))
                .pattern(route("smelt", "glass", 1, "sand", 1)).build();
        assertEquals(Map.of("sand", 1L), CraftPlannerV2.plan(g, "glass", 1, DEFAULT).usedStock());
    }
}
