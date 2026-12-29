package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Keeps pattern ids stable when a new scan replaces a stored catalog.
 *
 * <p>Pattern items store manual states and per-recipe options by pattern id. A scan computes that
 * id from data that also changes while the recipe stays the same: KubeJS numbers recipes of one
 * product anew on every load, JEI identifies nameless recipes by position, items carry NBT on the
 * client only at times or with random values, and tags gain members when a mod is added. Every
 * scanned recipe therefore takes over the id of the stored recipe it stands for. A new recipe that
 * differs from a removed one only in NBT thus inherits its id, and with it the player's settings.
 */
final class StableRecipeIds {
    /** What makes two recipes the same, strictest first: later ones only see the leftovers. */
    private static final List<Function<AggregateRecipe, Object>> CONTENTS = List.of(
            recipe -> List.of(recipe.kind(), recipe.inputSlots(), recipe.outputs()),
            // Without NBT, which holds random values for some items (Draconic Evolution gear).
            recipe -> List.of(recipe.kind(),
                    recipe.inputSlots().stream().map(slot -> plain(slot.alternatives())).toList(),
                    plain(recipe.outputs())),
            // An input accepts more or fewer items than before.
            recipe -> List.of(recipe.kind(), plain(recipe.inputs()), plain(recipe.outputs())));

    private StableRecipeIds() {
    }

    /**
     * The {@code scanned} recipes in their order, each under the id of the {@code stored} recipe
     * it stands for. Recipes without a stored counterpart keep the id their scan computed.
     */
    static List<AggregateRecipe> carryOver(List<AggregateRecipe> stored, List<AggregateRecipe> scanned) {
        if (stored.isEmpty()) {
            return scanned;
        }
        Map<String, AggregateRecipe> unclaimed = new LinkedHashMap<>();
        stored.forEach(recipe -> unclaimed.putIfAbsent(recipe.patternId(), recipe));
        String[] ids = new String[scanned.size()];
        for (Function<AggregateRecipe, Object> content : CONTENTS) {
            claim(recipe -> List.of(recipe.recipeId(), content.apply(recipe)), unclaimed, scanned, ids);
            // Renumbered, or found at another position.
            claim(content, unclaimed, scanned, ids);
        }
        // Other ingredients or amounts, but still this recipe for this product.
        claim(recipe -> List.of(recipe.recipeId(), recipe.kind(), products(recipe)), unclaimed, scanned, ids);
        resolveNewRecipes(scanned, ids);

        List<AggregateRecipe> result = new ArrayList<>(scanned.size());
        for (int index = 0; index < ids.length; index++) {
            AggregateRecipe recipe = scanned.get(index);
            result.add(ids[index].equals(recipe.patternId()) ? recipe : recipe.withPatternId(ids[index]));
        }
        return List.copyOf(result);
    }

    /** Pairs recipes of equal identity in catalog order and removes the claimed stored ones. */
    private static void claim(
            Function<AggregateRecipe, Object> identity,
            Map<String, AggregateRecipe> unclaimed,
            List<AggregateRecipe> scanned,
            String[] ids) {
        if (unclaimed.isEmpty()) {
            return;
        }
        Map<Object, Deque<String>> storedIds = new HashMap<>();
        unclaimed.values().forEach(recipe -> storedIds
                .computeIfAbsent(identity.apply(recipe), ignored -> new ArrayDeque<>())
                .add(recipe.patternId()));
        for (int index = 0; index < ids.length && !unclaimed.isEmpty(); index++) {
            if (ids[index] != null) {
                continue;
            }
            Deque<String> candidates = storedIds.get(identity.apply(scanned.get(index)));
            if (candidates != null && !candidates.isEmpty()) {
                ids[index] = candidates.poll();
                unclaimed.remove(ids[index]);
            }
        }
    }

    /**
     * A new recipe can compute an id that a changed or renumbered recipe keeps. That holder does
     * not use the id its own scan computed, so the new recipe takes it, following the chain when
     * another recipe keeps that one too. Walking removes the steps, which ends every chain.
     */
    private static void resolveNewRecipes(List<AggregateRecipe> scanned, String[] ids) {
        Map<String, String> computedIdOfHolder = new HashMap<>();
        for (int index = 0; index < ids.length; index++) {
            if (ids[index] != null) {
                computedIdOfHolder.put(ids[index], scanned.get(index).patternId());
            }
        }
        for (int index = 0; index < ids.length; index++) {
            if (ids[index] == null) {
                String id = scanned.get(index).patternId();
                String next;
                while ((next = computedIdOfHolder.remove(id)) != null) {
                    id = next;
                }
                ids[index] = id;
            }
        }
    }

    private static List<GenericStack> plain(List<GenericStack> stacks) {
        return stacks.stream()
                .map(stack -> new GenericStack(stack.what().dropSecondary(), stack.amount())).toList();
    }

    private static List<AEKey> products(AggregateRecipe recipe) {
        return recipe.outputs().stream().map(output -> output.what().dropSecondary()).toList();
    }
}
