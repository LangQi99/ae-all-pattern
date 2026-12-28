package io.github.langqi99.aeallpattern.compat.mekanism;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.machine.MachineAdapter;
import io.github.langqi99.aeallpattern.machine.ItemHandlerTransfer;
import io.github.langqi99.aeallpattern.machine.RecipeSnapshots;
import io.github.langqi99.aeallpattern.recipe.RecipeCatalog;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.inventory.IMekanismInventory;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.recipes.ItemStackToItemStackRecipe;
import mekanism.api.recipes.ingredients.ItemStackIngredient;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Deterministic Mekanism one-item-input adapter using public recipe and capability APIs. */
class MekanismItemToItemAdapter implements MachineAdapter {
    static final int MAX_INGREDIENT_VARIANTS = 64;
    static final int MAX_PATTERNS = 4096;
    static final String INPUT_SLOT = "mekanism.common.inventory.slot.InputInventorySlot";
    static final String OUTPUT_SLOT = "mekanism.common.inventory.slot.OutputInventorySlot";
    private final ResourceLocation id;
    private final SingleInputRecipes<?> recipes;
    private final boolean vanillaSmelting;
    private final String machineNamespace;
    private final String singleMachinePath;
    private final String factorySuffix;

    MekanismItemToItemAdapter(
            String idPath,
            Supplier<RecipeType<ItemStackToItemStackRecipe>> recipeType,
            String singleMachinePath,
            String factorySuffix) {
        this(idPath, SingleInputRecipes.itemToItem(recipeType), "mekanism", singleMachinePath, factorySuffix);
    }

    MekanismItemToItemAdapter(String idPath, String singleMachinePath, String factorySuffix) {
        this.id = ResourceLocation.fromNamespaceAndPath("mekanism", idPath);
        this.recipes = null;
        this.vanillaSmelting = true;
        this.machineNamespace = "mekanism";
        this.singleMachinePath = singleMachinePath;
        this.factorySuffix = factorySuffix;
    }

    MekanismItemToItemAdapter(
            String idPath,
            Supplier<RecipeType<ItemStackToItemStackRecipe>> recipeType,
            String machineNamespace,
            String singleMachinePath,
            String factorySuffix) {
        this(idPath, SingleInputRecipes.itemToItem(recipeType), machineNamespace, singleMachinePath, factorySuffix);
    }

    /** {@code recipes} may be null for subclasses that discover their own recipes. */
    MekanismItemToItemAdapter(
            String idPath,
            SingleInputRecipes<?> recipes,
            String machineNamespace,
            String singleMachinePath,
            String factorySuffix) {
        this.id = ResourceLocation.fromNamespaceAndPath("mekanism", idPath);
        this.recipes = recipes;
        this.vanillaSmelting = false;
        this.machineNamespace = machineNamespace;
        this.singleMachinePath = singleMachinePath;
        this.factorySuffix = factorySuffix;
    }

    @Override
    public ResourceLocation id() {
        return id;
    }

    @Override
    public int schemaVersion() {
        return 1;
    }

    @Override
    public boolean supports(ServerLevel level, BlockEntity target) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(target.getBlockState().getBlock());
        return MekanismMachineIds.matches(blockId, machineNamespace, singleMachinePath, factorySuffix);
    }

    @Override
    public RecipeCatalog discoverRecipes(ServerLevel level, BlockEntity target, long generation) {
        if (vanillaSmelting) {
            return discoverVanillaSmelting(level, generation);
        }
        return discoverSingleInput(level, generation, recipes);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private <R extends Recipe<?>> RecipeCatalog discoverSingleInput(
            ServerLevel level, long generation, SingleInputRecipes<R> reader) {
        List<RecipeSnapshot> snapshots = new ArrayList<>();
        Set<List<String>> seen = new HashSet<>();
        int filtered = 0;
        // RecipeManager wants the exact recipe class of each Mekanism recipe type.
        List<RecipeHolder<R>> holders = new ArrayList<>(
                level.getRecipeManager().getAllRecipesFor((RecipeType) reader.type().get()));
        holders.sort(Comparator.comparing(holder -> holder.id().toString()));
        for (RecipeHolder<R> holder : holders) {
            R recipe = holder.value();
            ItemStackIngredient ingredient = reader.input().apply(recipe);
            List<ItemStack> variants = ingredient.getRepresentations().stream()
                    .sorted(Comparator.comparing(MekanismItemToItemAdapter::normalize))
                    .toList();
            if (variants.isEmpty() || variants.size() > MAX_INGREDIENT_VARIANTS) {
                filtered++;
                continue;
            }
            for (ItemStack representation : variants) {
                if (snapshots.size() >= MAX_PATTERNS) {
                    filtered++;
                    break;
                }
                long needed = ingredient.getNeededAmount(representation);
                if (needed < 1 || needed > representation.getMaxStackSize()) {
                    filtered++;
                    continue;
                }
                ItemStack input = representation.copyWithCount((int) needed);
                ItemStack output = reader.output().apply(recipe, input).copy();
                if (output.isEmpty()) {
                    filtered++;
                    continue;
                }
                String normalizedInput = normalize(input);
                String normalizedOutput = normalize(output);
                if (Objects.equals(AEItemKey.of(input), AEItemKey.of(output))
                        || !seen.add(List.of(normalizedInput, normalizedOutput))) {
                    filtered++;
                    continue;
                }
                RecipeFingerprint fingerprint = new RecipeFingerprint(
                        id.toString(), holder.id().toString(), normalizedInput, normalizedOutput, schemaVersion());
                snapshots.add(new RecipeSnapshot(holder.id(), input, output, fingerprint, 200));
            }
        }
        RecipeSnapshots.sortByStableKey(snapshots);
        return new RecipeCatalog(generation, snapshots, filtered);
    }

    private RecipeCatalog discoverVanillaSmelting(ServerLevel level, long generation) {
        List<RecipeSnapshot> snapshots = new ArrayList<>();
        Set<List<String>> seen = new HashSet<>();
        int filtered = 0;
        var holders = new ArrayList<>(level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING));
        holders.sort(Comparator.comparing(holder -> holder.id().toString()));
        for (RecipeHolder<net.minecraft.world.item.crafting.SmeltingRecipe> holder : holders) {
            List<ItemStack> variants = java.util.Arrays.stream(
                            holder.value().getIngredients().getFirst().getItems())
                    .sorted(Comparator.comparing(MekanismItemToItemAdapter::normalize))
                    .toList();
            if (variants.isEmpty() || variants.size() > MAX_INGREDIENT_VARIANTS) {
                filtered++;
                continue;
            }
            for (ItemStack variant : variants) {
                if (snapshots.size() >= MAX_PATTERNS) {
                    filtered++;
                    break;
                }
                ItemStack input = variant.copyWithCount(Math.max(1, variant.getCount()));
                ItemStack output = holder.value()
                        .assemble(new SingleRecipeInput(input), level.registryAccess())
                        .copy();
                if (output.isEmpty()) {
                    filtered++;
                    continue;
                }
                String normalizedInput = normalize(input);
                String normalizedOutput = normalize(output);
                if (AEItemKey.of(input).equals(AEItemKey.of(output))
                        || !seen.add(List.of(normalizedInput, normalizedOutput))) {
                    filtered++;
                    continue;
                }
                RecipeFingerprint fingerprint = new RecipeFingerprint(
                        id.toString(), holder.id().toString(), normalizedInput, normalizedOutput, schemaVersion());
                snapshots.add(new RecipeSnapshot(
                        holder.id(), input, output, fingerprint, holder.value().getCookingTime()));
            }
        }
        RecipeSnapshots.sortByStableKey(snapshots);
        return new RecipeCatalog(generation, snapshots, filtered);
    }

    @Override
    public boolean insert(ServerLevel level, BindingRecord binding, ItemStack stack) {
        // Balanced direct insert first: item handlers fill the first matching slot to 64, which
        // left every other process slot of a factory idle.
        if (forceInsertIntoMekanismInput(level, binding, stack)) {
            return true;
        }
        for (Direction side : preferredFirst(binding.clickedSide())) {
            var handler = level.getCapability(
                    Capabilities.ItemHandler.BLOCK, binding.target().pos(), side);
            if (ItemHandlerTransfer.insertFully(handler, stack)) {
                return true;
            }
        }
        // Setblock-created machines and some packs intentionally expose no configured side.
        // Mekanism's unsided automation handler still enforces per-slot insertion rules.
        if (ItemHandlerTransfer.insertFully(level.getCapability(
                Capabilities.ItemHandler.BLOCK, binding.target().pos(), null), stack)) {
            return true;
        }
        return false;
    }

    @Override
    public ItemStack extractAnyOutput(
            ServerLevel level, BindingRecord binding, boolean simulate) {
        for (Direction side : preferredFirst(binding.clickedSide())) {
            var handler = level.getCapability(
                    Capabilities.ItemHandler.BLOCK, binding.target().pos(), side);
            ItemStack extracted = ItemHandlerTransfer.extractAny(handler, simulate);
            if (!extracted.isEmpty()) {
                return extracted;
            }
        }
        // The unsided handler keeps input slots non-extractable and exposes completed outputs.
        ItemStack extracted = ItemHandlerTransfer.extractAny(level.getCapability(
                Capabilities.ItemHandler.BLOCK, binding.target().pos(), null), simulate);
        if (!extracted.isEmpty()) {
            return extracted;
        }
        return forceExtractMekanismOutput(level, binding, simulate);
    }

    /** Checks recipe inputs only; energy and output slots do not trigger blocking. */
    @Override
    public boolean isInputBlocked(ServerLevel level, BindingRecord binding) {
        if (!(level.getBlockEntity(binding.target().pos()) instanceof IMekanismInventory inventory)) return true;
        boolean found = false;
        for (IInventorySlot slot : inventory.getInventorySlots(null)) {
            if (isSlotType(slot, INPUT_SLOT)) {
                found = true;
                if (!slot.isEmpty()) return true;
            }
        }
        return found ? false : MachineAdapter.super.isInputBlocked(level, binding);
    }

    /**
     * Deliberately bypasses Mekanism's side configuration while retaining the machine's own
     * input-slot recipe validation. This is the Linker's "force input" contract.
     */
    private static boolean forceInsertIntoMekanismInput(
            ServerLevel level, BindingRecord binding, ItemStack stack) {
        BlockEntity target = level.getBlockEntity(binding.target().pos());
        if (!(target instanceof IMekanismInventory inventory)) {
            return false;
        }
        ItemStack simulatedRemainder = insertIntoInputSlots(
                inventory, stack.copy(), Action.SIMULATE);
        if (!simulatedRemainder.isEmpty()) {
            return false;
        }
        return insertIntoInputSlots(inventory, stack.copy(), Action.EXECUTE).isEmpty();
    }

    /**
     * Inserts into the machine's input slots, spreading over a factory's process slots: the least
     * filled input slot that accepts the item is tried first (stable, so SIMULATE and EXECUTE pick
     * the same slots). Other non-output slots follow, as before.
     */
    static ItemStack insertIntoInputSlots(
            IMekanismInventory inventory, ItemStack stack, Action action) {
        List<IInventorySlot> inputs = new ArrayList<>();
        List<IInventorySlot> others = new ArrayList<>();
        for (IInventorySlot slot : inventory.getInventorySlots(null)) {
            if (isSlotType(slot, INPUT_SLOT)) {
                inputs.add(slot);
            } else if (!isSlotType(slot, OUTPUT_SLOT)) {
                others.add(slot);
            }
        }
        inputs.sort(Comparator.comparingInt(IInventorySlot::getCount));
        ItemStack remainder = stack;
        for (List<IInventorySlot> group : List.of(inputs, others)) {
            for (IInventorySlot slot : group) {
                if (remainder.isEmpty()) {
                    return remainder;
                }
                remainder = slot.insertItem(remainder, action, AutomationType.MANUAL);
            }
        }
        return remainder;
    }

    /** Drains only real Mekanism output slots, independent of configured output faces. */
    private static ItemStack forceExtractMekanismOutput(
            ServerLevel level, BindingRecord binding, boolean simulate) {
        BlockEntity target = level.getBlockEntity(binding.target().pos());
        if (!(target instanceof IMekanismInventory inventory)) {
            return ItemStack.EMPTY;
        }
        for (IInventorySlot slot : inventory.getInventorySlots(null)) {
            if (isSlotType(slot, OUTPUT_SLOT) && !slot.isEmpty()) {
                ItemStack extracted = slot.extractItem(
                        slot.getCount(), simulate ? Action.SIMULATE : Action.EXECUTE, AutomationType.MANUAL);
                if (!extracted.isEmpty()) {
                    return extracted;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    static boolean isSlotType(IInventorySlot slot, String className) {
        for (Class<?> type = slot.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(className)) {
                return true;
            }
        }
        return false;
    }

    private static List<Direction> preferredFirst(Direction preferred) {
        List<Direction> directions = new ArrayList<>(Direction.values().length);
        directions.add(preferred);
        for (Direction side : Direction.values()) {
            if (side != preferred) {
                directions.add(side);
            }
        }
        return directions;
    }

    /**
     * How to read one Mekanism recipe type whose only item input is a single ingredient, so the
     * crusher's {@code ItemStackToItemStackRecipe} and the sawmill's {@code SawmillRecipe} share
     * one discovery loop.
     */
    record SingleInputRecipes<R extends Recipe<?>>(
            Supplier<RecipeType<R>> type,
            Function<R, ItemStackIngredient> input,
            BiFunction<R, ItemStack, ItemStack> output) {
        static SingleInputRecipes<ItemStackToItemStackRecipe> itemToItem(
                Supplier<RecipeType<ItemStackToItemStackRecipe>> type) {
            return new SingleInputRecipes<>(type, ItemStackToItemStackRecipe::getInput,
                    ItemStackToItemStackRecipe::getOutput);
        }
    }

    static String normalize(ItemStack stack) {
        return AEItemKey.of(stack) + "*" + stack.getCount();
    }
}
