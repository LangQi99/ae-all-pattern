package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class IngredientPreferenceTest {
    private static final List<String> GLASS = List.of(
            "minecraft:glass", "minecraft:white_stained_glass", "minecraft:black_stained_glass",
            "botania:bifrost_perm", "ae2:quartz_glass");

    private static List<String> order(List<String> entries, List<String> declared) {
        return IngredientPreference.of(entries)
                .order(declared, ResourceLocation::parse, Comparator.naturalOrder());
    }

    @Test
    void emptyListKeepsTheOldAlphabeticalOrder() {
        assertEquals("ae2:quartz_glass", order(List.of(), GLASS).getFirst());
        assertTrue(IngredientPreference.of(List.of()).isEmpty());
    }

    @Test
    void modEntryLeadsInDeclaredOrderAndTheRestStaysSorted() {
        assertEquals(List.of(
                "minecraft:glass", "minecraft:white_stained_glass", "minecraft:black_stained_glass",
                "ae2:quartz_glass", "botania:bifrost_perm"), order(List.of("minecraft"), GLASS));
    }

    @Test
    void exactIdBeatsItsModWhereverItStands() {
        List<String> planks = List.of("minecraft:oak_planks", "minecraft:birch_planks");
        assertEquals("minecraft:birch_planks",
                order(List.of("minecraft", "minecraft:birch_planks"), planks).getFirst());
    }

    @Test
    void earlierEntryWinsWithinAGroup() {
        assertEquals("ae2:quartz_glass", order(List.of("ae2", "minecraft"), GLASS).getFirst());
        assertEquals("botania:bifrost_perm",
                order(List.of("botania:bifrost_perm", "minecraft:glass"), GLASS).getFirst());
    }

    @Test
    void sloppyEntriesAreNormalizedAndInvalidOnesIgnored() {
        assertEquals(IngredientPreference.of(List.of("minecraft")),
                IngredientPreference.of(List.of(" Minecraft ", "", "not valid!", "a:b:c")));
        assertTrue(IngredientPreference.isValidEntry(" Minecraft:Glass "));
        assertFalse(IngredientPreference.isValidEntry("not valid!"));
        assertFalse(IngredientPreference.isValidEntry(""));
        assertFalse(IngredientPreference.isValidEntry(":glass"));
        assertFalse(IngredientPreference.isValidEntry("minecraft:"));
        assertFalse(IngredientPreference.isValidEntry(7));
    }

    @Test
    void leadingSkipsExcludedAndUnlistedCandidates() {
        IngredientPreference preference = IngredientPreference.of(List.of("ae2", "minecraft"));
        assertEquals(Optional.of("ae2:quartz_glass"),
                preference.leading(GLASS, ResourceLocation::parse, id -> false));
        assertEquals(Optional.of("minecraft:glass"),
                preference.leading(GLASS, ResourceLocation::parse, id -> id.getNamespace().equals("ae2")));
        assertEquals(Optional.empty(), IngredientPreference.of(List.of("mekanism"))
                .leading(GLASS, ResourceLocation::parse, id -> false));
        assertEquals(Optional.empty(), IngredientPreference.of(List.of())
                .leading(GLASS, ResourceLocation::parse, id -> false));
    }

    @Test
    void automaticPicksListedThenFirstIdAndSkipsProducts() {
        List<String> declared = List.of("minecraft:glass", "botania:bifrost_perm", "ae2:quartz_glass");
        assertAutomatic("minecraft:glass", List.of("minecraft"), declared);
        assertAutomatic("ae2:quartz_glass", List.of("thermal"), declared);
        assertAutomatic("botania:bifrost_perm", List.of("thermal"), declared, "ae2:quartz_glass");
        assertAutomatic("ae2:quartz_glass", List.of("minecraft"), declared, "minecraft:glass");
        assertAutomatic("ae2:quartz_glass", List.of("minecraft"), declared, declared.toArray(String[]::new));
        assertAutomatic("ae2:quartz_glass", List.of(), declared, "ae2:quartz_glass");
    }

    private static void assertAutomatic(
            String expected, List<String> entries, List<String> declared, String... products) {
        Set<String> excluded = Set.of(products);
        assertEquals(Optional.of(expected), IngredientPreference.of(entries).automatic(
                declared, ResourceLocation::parse, Comparator.naturalOrder(), id -> excluded.contains(id.toString())));
    }

    @Test
    void withoutARestComparatorTheGivenOrderIsKept() {
        assertEquals(List.of("ae2:b", "ae2:a"), IngredientPreference.of(List.of("minecraft"))
                .order(List.of("ae2:b", "ae2:a"), ResourceLocation::parse, null));
    }
}
