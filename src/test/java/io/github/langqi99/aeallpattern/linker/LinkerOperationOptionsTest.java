package io.github.langqi99.aeallpattern.linker;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LinkerOperationOptionsTest {
    @Test void defaultsAndFlags() {
        assertFalse(LinkerOperationOptions.DEFAULT.blocking());
        assertTrue(LinkerOperationOptions.DEFAULT.smartBatching());
        assertTrue(LinkerOperationOptions.DEFAULT.autoReturn());
        for (int flags = 0; flags < 8; flags++) {
            var options = LinkerOperationOptions.fromFlags(flags);
            assertEquals(flags, options.flags());
            assertEquals(!options.blocking(), options.allowsParallelQueue());
        }
    }

    @Test void rampIsBoundedAndBacksOffOnRejection() {
        var budget = new AdaptiveDispatchBudget();
        for (int expected : new int[]{1, 2, 4, 8, 16, 32, 64, 64}) {
            assertEquals(expected, budget.limit("a", true));
            budget.completed("a", expected, false, true);
        }
        budget.completed("a", 0, true, true);
        assertEquals(32, budget.limit("a", true));
        for (int i = 0; i < 10; i++) budget.completed("a", 0, true, true);
        assertEquals(1, budget.limit("a", true));
    }

    @Test void scarcitySwitchOffAndNewRecipesStartLow() {
        var budget = new AdaptiveDispatchBudget();
        budget.limit("a", true);
        budget.completed("a", 1, false, true);
        budget.completed("a", 1, false, true);
        assertEquals(2, budget.limit("a", true));
        assertEquals(1, budget.limit("b", true));
        budget.completed("b", 1, false, true);
        assertEquals(1, budget.limit("b", false));
        budget.completed("b", 64, false, false);
        assertEquals(1, budget.limit("b", true));
        assertEquals(2, budget.limit("a", true), "another recipe must not reset this recipe's ramp");
    }

    @Test void alternatingRecipesKeepRampingIndependently() {
        var budget = new AdaptiveDispatchBudget();
        for (int expected : new int[]{1, 2, 4, 8, 16}) {
            for (String key : new String[]{"a", "b"}) {
                assertEquals(expected, budget.limit(key, true), "ramp of " + key);
                budget.completed(key, expected, false, true);
            }
        }
    }

    @Test void blockedRecipeHalvesOnlyItsOwnRamp() {
        var budget = new AdaptiveDispatchBudget();
        for (int i = 0; i < 3; i++) {
            budget.completed("a", budget.limit("a", true), false, true);
            budget.completed("b", budget.limit("b", true), false, true);
        }
        budget.completed("a", 0, true, true);
        assertEquals(4, budget.limit("a", true));
        assertEquals(8, budget.limit("b", true));
    }

    @Test void rampStateIsBoundedPerBinding() {
        var budget = new AdaptiveDispatchBudget();
        budget.completed("old", budget.limit("old", true), false, true);
        assertEquals(2, budget.limit("old", true));
        for (int i = 0; i < AdaptiveDispatchBudget.MAX_TRACKED_PATTERNS; i++) {
            budget.completed("k" + i, budget.limit("k" + i, true), false, true);
        }
        assertEquals(AdaptiveDispatchBudget.MAX_TRACKED_PATTERNS, budget.trackedPatterns());
        assertEquals(1, budget.limit("old", true), "least recently used recipe is evicted");
    }
}
