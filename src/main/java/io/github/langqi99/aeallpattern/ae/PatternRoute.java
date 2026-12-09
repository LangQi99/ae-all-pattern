package io.github.langqi99.aeallpattern.ae;

import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;

/** Binding and recipe a virtual pattern routes to, with the recipe's stable key hashed once. */
final class PatternRoute {
    final BindingRecord binding;
    final RecipeSnapshot recipe;
    private final String stableKey;

    PatternRoute(BindingRecord binding, RecipeSnapshot recipe) {
        this(binding, recipe, recipe.fingerprint());
    }

    PatternRoute(BindingRecord binding, RecipeSnapshot recipe, RecipeFingerprint fingerprint) {
        this.binding = binding;
        this.recipe = recipe;
        this.stableKey = fingerprint.stableKey();
    }

    String stableKey() {
        return stableKey;
    }
}
