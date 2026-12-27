package io.github.langqi99.aeallpattern.aggregate.rules;

import appeng.api.stacks.AEItemKey;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

/**
 * The items a player picked as ingredients of one aggregate pattern.
 *
 * <p>{@code everywhere} applies to every recipe of the pattern, {@code byRecipe} to one recipe id.
 * Both list the latest pick first and are immutable copies.</p>
 */
public record IngredientChoices(List<AEItemKey> everywhere, Map<String, List<AEItemKey>> byRecipe) {
    public static final int MAX_ITEMS = 256;
    public static final IngredientChoices EMPTY = new IngredientChoices(List.of(), Map.of());

    public IngredientChoices {
        everywhere = limited(everywhere);
        Map<String, List<AEItemKey>> copy = new LinkedHashMap<>();
        byRecipe.forEach((id, items) -> {
            AggregatePatternRules.requireValidId(id);
            if (!items.isEmpty()) {
                copy.put(id, limited(items));
            }
        });
        byRecipe = Collections.unmodifiableMap(copy);
    }

    private static List<AEItemKey> limited(List<AEItemKey> items) {
        return List.copyOf(items.size() > MAX_ITEMS ? items.subList(0, MAX_ITEMS) : items);
    }

    public boolean isEmpty() {
        return everywhere.isEmpty() && byRecipe.isEmpty();
    }

    /** Items picked for this recipe alone, latest first; empty when there are none. */
    public List<AEItemKey> forRecipe(String recipeId) {
        return byRecipe.getOrDefault(recipeId, List.of());
    }

    /**
     * Replaces the item of one ingredient of one recipe; {@code accepted} tells which items it allows,
     * null clears.
     */
    public IngredientChoices withRecipeChoice(
            String recipeId, @Nullable AEItemKey item, Predicate<AEItemKey> accepted) {
        List<AEItemKey> current = forRecipe(recipeId);
        List<AEItemKey> updated = picked(current, item, accepted);
        if (updated.equals(current)) {
            return this;
        }
        Map<String, List<AEItemKey>> recipes = new LinkedHashMap<>(byRecipe);
        recipes.put(recipeId, updated);
        return new IngredientChoices(everywhere, recipes);
    }

    /**
     * Picks for every recipe of the pattern. Older picks stay, because other recipes accept other
     * items; the latest accepted one leads. Null clears every item {@code accepted} allows.
     */
    public IngredientChoices withPatternChoice(@Nullable AEItemKey item, Predicate<AEItemKey> accepted) {
        // For one item only that item itself gives way; it moves to the front.
        List<AEItemKey> updated = picked(everywhere, item, item == null ? accepted : plain(item)::equals);
        return updated.equals(everywhere) ? this : new IngredientChoices(updated, byRecipe);
    }

    private static List<AEItemKey> picked(
            List<AEItemKey> current, @Nullable AEItemKey item, Predicate<AEItemKey> removed) {
        List<AEItemKey> updated = new ArrayList<>(current);
        updated.removeIf(removed);
        if (item != null) {
            updated.add(0, plain(item));
        }
        return limited(updated);
    }

    /** Drops the choices of recipe ids that are no longer present; returns this when nothing was dropped. */
    public IngredientChoices reconciled(Collection<String> currentIds) {
        Set<?> current = currentIds instanceof Set<?> set ? set : new HashSet<>(currentIds);
        Map<String, List<AEItemKey>> kept = new LinkedHashMap<>(byRecipe);
        return kept.keySet().retainAll(current) ? new IngredientChoices(everywhere, kept) : this;
    }

    /** The bare item when the key is that of a new stack, which can carry data such as {@code Damage: 0}. */
    public static AEItemKey plain(AEItemKey item) {
        // The whole key is compared because some mods also give every new stack Forge capabilities.
        return item.equals(AEItemKey.of(new ItemStack(item.getItem()))) ? AEItemKey.of(item.getItem()) : item;
    }
}
