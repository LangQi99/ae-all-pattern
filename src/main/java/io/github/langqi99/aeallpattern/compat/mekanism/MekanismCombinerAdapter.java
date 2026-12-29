package io.github.langqi99.aeallpattern.compat.mekanism;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.recipe.RecipeCatalog;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.machine.RecipeSnapshots;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import mekanism.api.Action;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.inventory.IMekanismInventory;
import mekanism.api.recipes.CombinerRecipe;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Mekanism Combiner and combining factories: a main item plus an extra item (usually a stone
 * block) make one output. Both inputs go in as one transaction so a half-filled machine never
 * holds a main item without its extra.
 */
final class MekanismCombinerAdapter extends MekanismItemToItemAdapter {
    private final Supplier<RecipeType<CombinerRecipe>> recipeType;

    MekanismCombinerAdapter(Supplier<RecipeType<CombinerRecipe>> recipeType) {
        super("combining", (SingleInputRecipes<?>) null, "mekanism", "combiner", "combining_factory");
        this.recipeType = recipeType;
    }

    @Override
    public RecipeCatalog discoverRecipes(ServerLevel level, BlockEntity target, long generation) {
        List<RecipeSnapshot> snapshots = new ArrayList<>();
        Set<List<String>> seen = new HashSet<>();
        int filtered = 0;
        List<RecipeHolder<CombinerRecipe>> holders =
                new ArrayList<>(level.getRecipeManager().getAllRecipesFor(recipeType.get()));
        holders.sort(Comparator.comparing(holder -> holder.id().toString()));
        for (RecipeHolder<CombinerRecipe> holder : holders) {
            CombinerRecipe recipe = holder.value();
            List<ItemStack> mains = sortedRepresentations(recipe.getMainInput().getRepresentations());
            List<ItemStack> extras = sortedRepresentations(recipe.getExtraInput().getRepresentations());
            if (mains.isEmpty() || extras.isEmpty() || mains.size() > MAX_INGREDIENT_VARIANTS) {
                filtered++;
                continue;
            }
            // One pattern per main variant; the extra is fixed to its first representation so
            // the pattern count stays linear (extras are interchangeable stone blocks).
            ItemStack extraRepresentation = extras.getFirst();
            long extraNeeded = recipe.getExtraInput().getNeededAmount(extraRepresentation);
            if (extraNeeded < 1 || extraNeeded > extraRepresentation.getMaxStackSize()) {
                filtered++;
                continue;
            }
            ItemStack extra = extraRepresentation.copyWithCount((int) extraNeeded);
            for (ItemStack mainRepresentation : mains) {
                if (snapshots.size() >= MAX_PATTERNS) {
                    filtered++;
                    break;
                }
                long mainNeeded = recipe.getMainInput().getNeededAmount(mainRepresentation);
                if (mainNeeded < 1 || mainNeeded > mainRepresentation.getMaxStackSize()) {
                    filtered++;
                    continue;
                }
                ItemStack main = mainRepresentation.copyWithCount((int) mainNeeded);
                ItemStack output = recipe.getOutput(main, extra).copy();
                if (output.isEmpty() || Objects.equals(AEItemKey.of(main), AEItemKey.of(output))) {
                    filtered++;
                    continue;
                }
                String normalizedInput = normalize(main) + "+" + normalize(extra);
                String normalizedOutput = normalize(output);
                if (!seen.add(List.of(normalizedInput, normalizedOutput))) {
                    filtered++;
                    continue;
                }
                RecipeFingerprint fingerprint = new RecipeFingerprint(
                        id().toString(), holder.id().toString(), normalizedInput, normalizedOutput, schemaVersion());
                snapshots.add(new RecipeSnapshot(holder.id(), List.of(main, extra), output, fingerprint, 200));
            }
        }
        RecipeSnapshots.sortByStableKey(snapshots);
        return new RecipeCatalog(generation, snapshots, filtered);
    }

    /** A combiner recipe always needs both inputs; a lone stack is never a complete recipe. */
    @Override
    public boolean insert(ServerLevel level, BindingRecord binding, ItemStack stack) {
        return false;
    }

    /**
     * Inserts every input into the machine's own input slots (main slots validate main items, the
     * extra slot validates extras) and restores every slot if any input does not fit completely.
     */
    @Override
    public boolean insertRecipe(
            ServerLevel level, BindingRecord binding, RecipeSnapshot recipe, List<ItemStack> inputs) {
        if (inputs.isEmpty()
                || !(level.getBlockEntity(binding.target().pos()) instanceof IMekanismInventory inventory)) {
            return false;
        }
        List<IInventorySlot> slots = inventory.getInventorySlots(null);
        List<ItemStack> before = slots.stream().map(slot -> slot.getStack().copy()).toList();
        for (ItemStack input : inputs) {
            if (!insertIntoInputSlots(inventory, input.copy(), Action.EXECUTE).isEmpty()) {
                for (int index = 0; index < slots.size(); index++) {
                    slots.get(index).setStack(before.get(index));
                }
                return false;
            }
        }
        return true;
    }

    private static List<ItemStack> sortedRepresentations(List<ItemStack> representations) {
        return representations.stream()
                .filter(stack -> !stack.isEmpty())
                .sorted(Comparator.comparing(MekanismItemToItemAdapter::normalize))
                .toList();
    }
}
