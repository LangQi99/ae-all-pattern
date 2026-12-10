package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.client.JeiHiddenIngredients;
import java.util.List;
import org.junit.jupiter.api.Test;

class AggregateRecipeHiddenTest {
    @Test
    void tagSlotWithOneHiddenAlternativeIsNotHidden() {
        assertFalse(JeiHiddenIngredients.isHidden(List.of(List.of(false, true)), List.of(false)));
    }

    @Test
    void fullyHiddenInputSlotIsHidden() {
        assertTrue(JeiHiddenIngredients.isHidden(List.of(List.of(true)), List.of(false)));
    }

    @Test
    void slotFullyHiddenRequiresNonEmptyAllHidden() {
        assertTrue(JeiHiddenIngredients.slotFullyHidden(List.of(true, true)));
        assertFalse(JeiHiddenIngredients.slotFullyHidden(List.of(true, false)));
        assertFalse(JeiHiddenIngredients.slotFullyHidden(List.of()));
    }

    @Test
    void hiddenOutputIsHidden() {
        assertTrue(JeiHiddenIngredients.isHidden(List.of(List.of(false)), List.of(true)));
    }
}
