package io.github.langqi99.aeallpattern.aggregate.filter;

public record RecipeSetFilterSettings(ReversibleMode reversible, boolean mergeDuplicates, boolean skipHidden) {
    public static final RecipeSetFilterSettings NONE = new RecipeSetFilterSettings(ReversibleMode.OFF, false, false);

    public boolean isActive() {
        return reversible != ReversibleMode.OFF || mergeDuplicates || skipHidden;
    }
}
