package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * Per-catalog identity history, independent of player choices. A pattern ID describes the exact
 * ingredients, so a tag edit can change it. Only follow an unambiguous recipe with the same
 * kind, registry id and output keys. Never match on a display name, slot index or output alone.
 */
final class CatalogSelectionHistory {
    private final Map<String, String> retired = new HashMap<>();
    private Map<String, String> aliases;

    void replace(HolderLookup.Provider registries, List<AggregateRecipe> before, List<AggregateRecipe> after) {
        aliases = null;
        Set<String> live = new HashSet<>();
        for (var recipe : after) live.add(recipe.patternId());
        retired.keySet().removeAll(live);
        if (before.stream().allMatch(recipe -> live.contains(recipe.patternId()))) return;

        var oldKeys = uniqueKeys(registries, before);
        oldKeys.forEach((key, id) -> {
            if (!id.isEmpty() && !live.contains(id)) retired.put(id, key);
        });
    }

    AggregatePatternSelection resolve(HolderLookup.Provider registries, List<AggregateRecipe> recipes,
            AggregatePatternSelection selection) {
        if (retired.isEmpty() || recipes.isEmpty() || selection.ids().stream().noneMatch(retired::containsKey)) {
            return selection;
        }
        if (aliases == null) aliases = uniqueKeys(registries, recipes);
        var ids = selection.ids().stream().map(id -> {
            String target = aliases.get(retired.get(id));
            return target == null || target.isEmpty() ? id : target;
        }).toList();
        return selection.ids().equals(ids) ? selection : new AggregatePatternSelection(selection.inverted(), ids);
    }

    private static Map<String, String> uniqueKeys(HolderLookup.Provider registries, List<AggregateRecipe> recipes) {
        Map<String, String> keys = new HashMap<>();
        for (var recipe : recipes) {
            String outputs = recipe.outputs().stream()
                    .map(output -> GenericStack.writeTag(registries, new GenericStack(output.what(), 1)).toString())
                    .sorted().collect(Collectors.joining("\n"));
            String key = new RecipeFingerprint(recipe.kind().serializedName(), recipe.recipeId().toString(),
                    "", outputs, 1).stableKey();
            keys.merge(key, recipe.patternId(), (first, second) -> "");
        }
        return keys;
    }

    void save(CompoundTag entry) {
        if (retired.isEmpty()) return;
        CompoundTag history = new CompoundTag();
        retired.forEach(history::putString);
        entry.put("SelectionHistory", history);
    }

    static CatalogSelectionHistory load(CompoundTag entry) {
        var result = new CatalogSelectionHistory();
        var history = entry.getCompound("SelectionHistory");
        for (String id : history.getAllKeys()) {
            String key = history.getString(id);
            if (!id.isBlank() && id.length() <= AggregatePatternSelection.MAX_ID_LENGTH && key.length() == 64) {
                result.retired.put(id, key);
            }
        }
        return result;
    }
}
