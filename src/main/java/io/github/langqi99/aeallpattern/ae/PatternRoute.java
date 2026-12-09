package io.github.langqi99.aeallpattern.ae;

import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.linker.IncomingBuffer;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Binding and recipe a virtual pattern routes to, with the recipe's stable key hashed once. */
final class PatternRoute {
    final BindingRecord binding;
    private final RecipeSnapshot recipe;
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

    /**
     * Queues a craft for this route. The recipe stays private so hot paths can only read the cached
     * {@link #stableKey()} and never re-hash through {@code recipe.fingerprint()}.
     */
    void enqueue(IncomingBuffer buffer, List<ItemStack> inputs, boolean parallel) {
        buffer.enqueue(binding, stableKey, recipe, inputs, recipe.output(), recipe.processingTicks(), parallel);
    }
}
