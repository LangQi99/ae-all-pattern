package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow.Source;
import java.util.List;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IngredientRowTest {
    private static AEItemKey oak;
    private static AEItemKey birch;
    private static AEItemKey spruce;

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
        oak = AEItemKey.of(Items.OAK_PLANKS);
        birch = AEItemKey.of(Items.BIRCH_PLANKS);
        spruce = AEItemKey.of(Items.SPRUCE_PLANKS);
    }

    private static IngredientRow row(AEItemKey recipeChoice, AEItemKey patternChoice) {
        return new IngredientRow(
                0, new GenericStack(oak, 3), List.of(oak, birch, spruce), recipeChoice, patternChoice);
    }

    private static void assertShows(IngredientRow row, AEItemKey shown, Source source) {
        assertEquals(shown, row.shown());
        assertEquals(source, row.source());
    }

    @Test
    void aPickForTheRecipeLeadsTheRow() {
        assertShows(row(null, null), oak, Source.AUTOMATIC);
        assertShows(row(null, spruce).choose(birch, false), birch, Source.RECIPE);
        assertEquals(spruce, row(null, spruce).choose(birch, false).patternChoice());
    }

    @Test
    void aPickForThePatternRemovesTheOwnOne() {
        IngredientRow picked = row(birch, null).choose(spruce, true);
        assertNull(picked.recipeChoice());
        assertShows(picked, spruce, Source.PATTERN);
    }

    @Test
    void clearingTheOwnPickShowsTheOneOfThePatternAgain() {
        assertShows(row(birch, spruce).clear(false), spruce, Source.PATTERN);
    }

    @Test
    void clearingForThePatternRemovesBothPicks() {
        assertShows(row(birch, spruce).clear(true), oak, Source.AUTOMATIC);
    }

    @Test
    void aRowWithoutCandidatesIsNotChoosable() {
        assertTrue(row(null, null).choosable());
        assertFalse(new IngredientRow(0, new GenericStack(oak, 1), List.of(), null, null).choosable());
    }
}
