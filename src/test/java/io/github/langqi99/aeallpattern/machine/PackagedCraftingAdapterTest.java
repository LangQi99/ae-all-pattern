package io.github.langqi99.aeallpattern.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PackagedCraftingAdapterTest {
    @Test
    void higherTierCrafterSupportsItsOwnAndLowerTierRecipes() {
        assertTrue(PackagedCraftingAdapter.supportsTier(3, 1));
        assertTrue(PackagedCraftingAdapter.supportsTier(3, 2));
        assertTrue(PackagedCraftingAdapter.supportsTier(3, 3));
        assertFalse(PackagedCraftingAdapter.supportsTier(3, 4));
    }

    private record Item(int index, RecipeFingerprint fingerprint) {
    }

    @Test
    void sortByStableKeyMatchesComparatorOrder() {
        Random random = new Random(42);
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            int id = random.nextInt(150); // some duplicate fingerprints exercise stability
            items.add(new Item(i, new RecipeFingerprint("a", "recipe" + id, "in", "out", 1)));
        }
        List<Item> expected = new ArrayList<>(items);
        expected.sort(Comparator.comparing(item -> item.fingerprint().stableKey()));

        long before = RecipeFingerprint.stableKeyComputations();
        RecipeSnapshots.sortByStableKey(items, Item::fingerprint);
        long computed = RecipeFingerprint.stableKeyComputations() - before;

        assertEquals(expected, items);
        assertEquals(items.size(), computed);
    }
}
