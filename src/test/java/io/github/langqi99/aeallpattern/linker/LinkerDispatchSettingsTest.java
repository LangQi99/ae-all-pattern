package io.github.langqi99.aeallpattern.linker;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class LinkerDispatchSettingsTest {
    @Test void defaultsKeepTodaysBehaviour() {
        assertEquals(64, LinkerDispatchSettings.DEFAULT.batchLimit());
        assertEquals(1, LinkerDispatchSettings.DEFAULT.dispatchInterval());
    }

    @Test void batchLimitStepsThroughPowersOfTwoAndClamps() {
        var settings = new LinkerDispatchSettings(1, 1);
        int[] up = {2, 4, 8, 16, 32, 64, 64};
        for (int expected : up) {
            settings = settings.stepBatchLimit(true);
            assertEquals(expected, settings.batchLimit());
        }
        int[] down = {32, 16, 8, 4, 2, 1, 1};
        for (int expected : down) {
            settings = settings.stepBatchLimit(false);
            assertEquals(expected, settings.batchLimit());
        }
    }

    @Test void intervalStepsThroughAllowedValuesAndClamps() {
        var settings = LinkerDispatchSettings.DEFAULT;
        int[] up = {2, 5, 10, 20, 40, 40};
        for (int expected : up) {
            settings = settings.stepDispatchInterval(true);
            assertEquals(expected, settings.dispatchInterval());
        }
        settings = settings.stepDispatchInterval(false);
        assertEquals(20, settings.dispatchInterval());
    }

    @Test void invalidValuesSnapToTheNearestAllowedValue() {
        var settings = new LinkerDispatchSettings(0, 0);
        assertEquals(1, settings.batchLimit());
        assertEquals(1, settings.dispatchInterval());
        settings = new LinkerDispatchSettings(1000, 1000);
        assertEquals(64, settings.batchLimit());
        assertEquals(40, settings.dispatchInterval());
        assertEquals(16, new LinkerDispatchSettings(12, 1).batchLimit());
        assertEquals(5, new LinkerDispatchSettings(1, 4).dispatchInterval());
    }

    @Test void packedSyncValueRoundTrips() {
        for (int limit : new int[]{1, 2, 4, 8, 16, 32, 64}) {
            for (int interval : new int[]{1, 2, 5, 10, 20, 40}) {
                var settings = new LinkerDispatchSettings(limit, interval);
                assertEquals(settings, LinkerDispatchSettings.unpack(settings.pack()));
            }
        }
        assertEquals(LinkerDispatchSettings.DEFAULT, LinkerDispatchSettings.unpack(-1));
    }

    @Test void nbtRoundTripAndMissingTagsUseDefaults() {
        var tag = new CompoundTag();
        assertEquals(LinkerDispatchSettings.DEFAULT, LinkerDispatchSettings.load(tag));
        new LinkerDispatchSettings(8, 10).save(tag);
        assertEquals(new LinkerDispatchSettings(8, 10), LinkerDispatchSettings.load(tag));
    }

    @Test void dispatchRunsOnlyOnIntervalTicks() {
        var everyTick = LinkerDispatchSettings.DEFAULT;
        var everyTen = new LinkerDispatchSettings(64, 10);
        for (long tick = 0; tick < 40; tick++) {
            assertTrue(everyTick.dispatchesOn(tick));
            assertEquals(tick % 10 == 0, everyTen.dispatchesOn(tick));
        }
    }

    @Test void budgetNeverExceedsTheCap() {
        var budget = new AdaptiveDispatchBudget();
        for (int expected : new int[]{1, 2, 4, 4, 4}) {
            assertEquals(expected, budget.limit("a", true, 4));
            budget.completed("a", expected, false, true, 4);
        }
        // Lowering the cap mid-run clamps the current ramp at once.
        assertEquals(2, budget.limit("a", true, 2));
        budget.completed("a", 0, true, true, 2);
        assertEquals(1, budget.limit("a", true, 2));
    }
}
