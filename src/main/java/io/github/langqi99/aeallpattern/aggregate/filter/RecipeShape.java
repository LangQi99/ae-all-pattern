package io.github.langqi99.aeallpattern.aggregate.filter;

import java.util.List;
import java.util.Set;

/** Minecraft-independent description of a recipe, generic over the key type. */
public record RecipeShape<K>(
        String patternId,
        String recipeId,
        boolean orderedInputs,
        List<Slot<K>> inputs,
        List<Amount<K>> outputs,
        boolean hidden) {

    public record Slot<K>(Set<K> alternatives, long amount) {}

    public record Amount<K>(K key, long amount) {}
}
