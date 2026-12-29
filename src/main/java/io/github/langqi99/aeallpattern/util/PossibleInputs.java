package io.github.langqi99.aeallpattern.util;

import appeng.api.stacks.GenericStack;
import java.util.Arrays;
import java.util.Objects;

/**
 * Candidate lists without {@code null}. AE2 reports one for every empty stack an ingredient lists,
 * and its own provider and crafting CPU loops dereference it.
 */
public final class PossibleInputs {
    private PossibleInputs() {
    }

    /** The candidates in their order; the same array when none is null. */
    public static GenericStack[] nonNull(GenericStack[] possible) {
        for (GenericStack stack : possible) {
            if (stack == null) {
                return Arrays.stream(possible).filter(Objects::nonNull).toArray(GenericStack[]::new);
            }
        }
        return possible;
    }
}
