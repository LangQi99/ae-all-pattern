package io.github.langqi99.aeallpattern.aggregate;

import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterResult;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.DataSlot;

/**
 * Recipe set filter counters mirrored from server to client through container data slots.
 * Every counter travels as two 16-bit slots; the server recomputes them via {@link #update}.
 */
public final class RecipeFilterCounters {
    private static final int REVERSIBLE_PAIRS = 0;
    private static final int DROPPED_REVERSIBLE = 1;
    private static final int MERGED_DUPLICATES = 2;
    private static final int SKIPPED_HIDDEN = 3;
    private static final int CYCLE_GROUPS = 4;
    private static final int RECIPES_IN_CYCLES = 5;
    private static final int COUNT = 6;

    private final int[] values = new int[COUNT];

    /** Data slots to register on the owning menu, in a fixed order shared by both sides. */
    public List<DataSlot> slots() {
        List<DataSlot> slots = new ArrayList<>(COUNT * 2);
        for (int index = 0; index < COUNT; index++) {
            int counter = index;
            slots.add(new DataSlot() {
                @Override
                public int get() {
                    return IntDataSlots.low(values[counter]);
                }

                @Override
                public void set(int value) {
                    values[counter] = IntDataSlots.join(value, IntDataSlots.high(values[counter]));
                }
            });
            slots.add(new DataSlot() {
                @Override
                public int get() {
                    return IntDataSlots.high(values[counter]);
                }

                @Override
                public void set(int value) {
                    values[counter] = IntDataSlots.join(IntDataSlots.low(values[counter]), value);
                }
            });
        }
        return slots;
    }

    public void update(RecipeSetFilterResult result) {
        values[REVERSIBLE_PAIRS] = result.reversiblePairs();
        values[DROPPED_REVERSIBLE] = result.droppedReversible();
        values[MERGED_DUPLICATES] = result.mergedDuplicates();
        values[SKIPPED_HIDDEN] = result.skippedHidden();
        values[CYCLE_GROUPS] = result.cycleGroups();
        values[RECIPES_IN_CYCLES] = result.recipesInCycles();
    }

    public int reversiblePairs() {
        return values[REVERSIBLE_PAIRS];
    }

    public int droppedReversible() {
        return values[DROPPED_REVERSIBLE];
    }

    public int mergedDuplicates() {
        return values[MERGED_DUPLICATES];
    }

    public int skippedHidden() {
        return values[SKIPPED_HIDDEN];
    }

    public int cycleGroups() {
        return values[CYCLE_GROUPS];
    }

    public int recipesInCycles() {
        return values[RECIPES_IN_CYCLES];
    }
}
