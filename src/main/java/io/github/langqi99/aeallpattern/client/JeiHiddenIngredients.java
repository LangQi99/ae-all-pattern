package io.github.langqi99.aeallpattern.client;

import java.util.List;

/** Pure rule deciding whether a JEI recipe depends on ingredients hidden in JEI. Free of JEI types. */
public final class JeiHiddenIngredients {
    private JeiHiddenIngredients() {
    }

    /**
     * @param inputSlotAlternativesHidden per input slot, whether each displayed alternative is hidden
     * @param outputsHidden whether each output is hidden
     * @return true if any output is hidden, or any non-empty input slot has only hidden alternatives
     */
    public static boolean isHidden(List<List<Boolean>> inputSlotAlternativesHidden, List<Boolean> outputsHidden) {
        if (outputsHidden.stream().anyMatch(Boolean::booleanValue)) {
            return true;
        }
        return inputSlotAlternativesHidden.stream()
                .anyMatch(slot -> !slot.isEmpty() && slot.stream().allMatch(Boolean::booleanValue));
    }
}
