package io.github.langqi99.aeallpattern.aggregate.filter;

import java.util.Map;

public record RecipeSetFilterResult(
        Map<String, ExclusionReason> excluded,
        int reversiblePairs,
        int droppedReversible,
        int mergedDuplicates,
        int skippedHidden,
        int cycleGroups,
        int recipesInCycles) {

    public static final RecipeSetFilterResult EMPTY = new RecipeSetFilterResult(Map.of(), 0, 0, 0, 0, 0, 0);

    public boolean isExcluded(String patternId) {
        return excluded.containsKey(patternId);
    }

    /** Returns the exclusion reason, or null if the pattern is kept. */
    public ExclusionReason reason(String patternId) {
        return excluded.get(patternId);
    }
}
