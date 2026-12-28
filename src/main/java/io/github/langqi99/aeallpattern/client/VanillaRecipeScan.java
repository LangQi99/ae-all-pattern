package io.github.langqi99.aeallpattern.client;

import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateInputSlot;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.StonecutterRecipe;

/**
 * Vanilla crafting/stonecutting scan, split in two: {@link #snapshotAll} copies the recipe list
 * and every {@link Ingredient#getItems()} on the client thread (tags resolve lazily there and
 * {@code /reload} replaces them on that thread), and {@code scan*} turns the immutable snapshots
 * into aggregate recipes on a worker thread without touching game state.
 */
final class VanillaRecipeScan {
    /** Immutable copy of one recipe: id, the items of each non-empty input, and the output. */
    record Snapshot(ResourceLocation id, List<ItemStack[]> inputs, ItemStack output) {
    }

    private VanillaRecipeScan() {
    }

    /** Client thread only. Recipes whose snapshot fails are skipped, as the scan would. */
    static List<Snapshot> snapshotAll(
            AggregatePatternKind kind, RecipeManager manager, RegistryAccess registryAccess) {
        List<Snapshot> snapshots = new ArrayList<>();
        if (kind == AggregatePatternKind.CRAFTING) {
            for (RecipeHolder<CraftingRecipe> recipe : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
                try {
                    snapshots.add(crafting(recipe, registryAccess));
                } catch (RuntimeException error) {
                    AeAllPattern.LOGGER.debug("vanilla crafting scan skipped {}", recipe.id(), error);
                }
            }
        } else {
            for (RecipeHolder<StonecutterRecipe> recipe : manager.getAllRecipesFor(RecipeType.STONECUTTING)) {
                try {
                    snapshots.add(stonecutting(recipe, registryAccess));
                } catch (RuntimeException error) {
                    AeAllPattern.LOGGER.debug("vanilla stonecutting scan skipped {}", recipe.id(), error);
                }
            }
        }
        return List.copyOf(snapshots);
    }

    static Snapshot crafting(RecipeHolder<CraftingRecipe> holder, RegistryAccess registryAccess) {
        CraftingRecipe recipe = holder.value();
        List<ItemStack[]> inputs = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (!ingredient.isEmpty()) {
                inputs.add(ingredient.getItems().clone());
            }
        }
        return new Snapshot(holder.id(), List.copyOf(inputs), recipe.getResultItem(registryAccess).copy());
    }

    static Snapshot stonecutting(RecipeHolder<StonecutterRecipe> holder, RegistryAccess registryAccess) {
        StonecutterRecipe recipe = holder.value();
        var ingredients = recipe.getIngredients();
        Ingredient ingredient = ingredients.isEmpty() ? Ingredient.EMPTY : ingredients.getFirst();
        return new Snapshot(holder.id(), List.<ItemStack[]>of(ingredient.getItems().clone()),
                recipe.getResultItem(registryAccess).copy());
    }

    static void scanCrafting(
            Snapshot recipe,
            ResourceLocation categoryId,
            int alternativeLimit,
            List<AggregateRecipe> destination,
            Set<String> seen) {
        try {
            List<AggregateInputSlot> inputSlots = new ArrayList<>();
            for (ItemStack[] items : recipe.inputs()) {
                List<GenericStack> candidates = candidates(items, alternativeLimit);
                if (candidates.isEmpty()) {
                    return;
                }
                inputSlots.add(new AggregateInputSlot(candidates, Optional.empty()));
            }
            ItemStack output = recipe.output();
            if (inputSlots.isEmpty() || inputSlots.size() > AggregateRecipe.MAX_INPUTS || output.isEmpty()) {
                return;
            }
            GenericStack out = GenericStack.fromItemStack(output);
            if (out == null || out.what() == null || out.amount() <= 0) {
                return;
            }
            String normalizedInputs = inputSlots.stream().map(ClientJeiAggregateScanner::normalizeSlot).sorted()
                    .reduce("", (left, right) -> left + "|" + right);
            String normalizedOutputs = ClientJeiAggregateScanner.normalize(out);
            RecipeFingerprint fingerprint = new RecipeFingerprint(
                    "jei:" + AggregatePatternKind.CRAFTING.serializedName() + ":" + categoryId,
                    recipe.id().toString(), normalizedInputs, normalizedOutputs, 1);
            String patternId = fingerprint.stableKey();
            if (seen.add(patternId)) {
                destination.add(new AggregateRecipe(
                        patternId, recipe.id(), AggregatePatternKind.CRAFTING,
                        inputSlots.stream().map(AggregateInputSlot::primary).toList(),
                        inputSlots, List.of(out), 0, 200));
            }
        } catch (RuntimeException error) {
            AeAllPattern.LOGGER.debug("vanilla crafting scan skipped {}", recipe.id(), error);
        }
    }

    static void scanStonecutting(
            Snapshot recipe,
            ResourceLocation categoryId,
            int alternativeLimit,
            List<AggregateRecipe> destination,
            Set<String> seen) {
        try {
            List<GenericStack> candidates = recipe.inputs().isEmpty()
                    ? List.of() : candidates(recipe.inputs().getFirst(), alternativeLimit);
            if (candidates.isEmpty()) {
                return;
            }
            ItemStack output = recipe.output();
            if (output.isEmpty()) {
                return;
            }
            GenericStack out = GenericStack.fromItemStack(output);
            if (out == null || out.what() == null || out.amount() <= 0) {
                return;
            }
            AggregateInputSlot input = new AggregateInputSlot(candidates, Optional.empty());
            String normalizedInputs = ClientJeiAggregateScanner.normalizeSlot(input);
            String normalizedOutputs = ClientJeiAggregateScanner.normalize(out);
            RecipeFingerprint fingerprint = new RecipeFingerprint(
                    "jei:" + AggregatePatternKind.STONECUTTING.serializedName() + ":" + categoryId,
                    recipe.id().toString(), normalizedInputs, normalizedOutputs, 1);
            String patternId = fingerprint.stableKey();
            if (seen.add(patternId)) {
                destination.add(new AggregateRecipe(
                        patternId, recipe.id(), AggregatePatternKind.STONECUTTING,
                        List.of(input.primary()),
                        List.of(input), List.of(out), 0, 200));
            }
        } catch (RuntimeException error) {
            AeAllPattern.LOGGER.debug("vanilla stonecutting scan skipped {}", recipe.id(), error);
        }
    }

    /** De-duplicated stacks of one ingredient snapshot, capped at the slot alternative limit. */
    private static List<GenericStack> candidates(ItemStack[] items, int alternativeLimit) {
        LinkedHashMap<String, GenericStack> unique = new LinkedHashMap<>();
        for (ItemStack stack : items) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            GenericStack generic = GenericStack.fromItemStack(stack);
            if (generic == null || generic.what() == null || generic.amount() <= 0) {
                continue;
            }
            unique.putIfAbsent(ClientJeiAggregateScanner.normalize(generic), generic);
            if (unique.size() >= alternativeLimit) {
                break;
            }
        }
        return List.copyOf(unique.values());
    }
}
