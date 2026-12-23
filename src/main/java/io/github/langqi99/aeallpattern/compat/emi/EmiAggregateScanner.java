package io.github.langqi99.aeallpattern.compat.emi;

import appeng.api.stacks.GenericStack;
import appeng.api.integrations.emi.EmiStackConverters;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.nolij.toomanyrecipeviewers.impl.ingredient.TMRVStack;
import io.github.langqi99.aeallpattern.aggregate.*;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.client.ClientRecipeMachineResolver;
import io.github.langqi99.aeallpattern.client.ClientJeiAggregateScanner;
import io.github.langqi99.aeallpattern.compat.mekanism.RotaryCondensentratorSupport;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;

public final class EmiAggregateScanner {
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private EmiAggregateScanner() {}

    public static boolean isBusy() {
        return RUNNING.get();
    }

    public static boolean scan(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return true;
        BlockPos machinePos = ClientRecipeMachineResolver.resolvePosition(minecraft.level, pos);
        Block block = minecraft.level.getBlockState(machinePos).getBlock();
        // Let the JEI/TMRV bridge use MM's structure membership, not EMI workstation icons.
        if (!io.github.langqi99.aeallpattern.compat.masterful.MasterfulMachineryBridge
                .structuresForController(BuiltInRegistries.BLOCK.getKey(block)).isEmpty()) return false;
        ItemStack machine = ClientRecipeMachineResolver.recipeViewerCatalyst(minecraft.level, machinePos);
        if (machine.isEmpty()) return false;
        EmiRecipeManager manager = EmiApi.getRecipeManager();
        EmiStack machineStack = EmiStack.of(machine);
        List<EmiRecipeCategory> categories = manager.getCategories().stream()
                .filter(category -> isCraftingMachine(machine, category)
                        || manager.getWorkstations(category).stream().flatMap(i -> i.getEmiStacks().stream())
                        .anyMatch(stack -> stack.isEqual(machineStack))).toList();
        if (categories.isEmpty()) return false;
        ResourceLocation catalystItemId = BuiltInRegistries.ITEM.getKey(machine.getItem());
        Boolean rotary = RotaryCondensentratorSupport.condensentrating(
                minecraft.level, machinePos, catalystItemId);
        List<EmiRecipeCategory> selected = selectCategories(categories, machine, catalystItemId, rotary);
        if (selected.isEmpty()) return false;
        List<EmiRecipe> candidates = selected.stream()
                .flatMap(category -> manager.getRecipes(category).stream())
                .toList();
        if (candidates.isEmpty() || !RUNNING.compareAndSet(false, true)) return false;
        var connection = minecraft.getConnection();
        if (connection == null) { RUNNING.set(false); return true; }
        ResourceLocation catalystId = BuiltInRegistries.BLOCK.getKey(block);
        long generation = AggregateMetadataView.generation();
        CompletableFuture.runAsync(() -> buildAndSend(machinePos, catalystId, block.getDescriptionId(), null,
                candidates, connection.registryAccess(), connection.getConnectionType(), generation))
                .whenComplete((ignored, error) -> RUNNING.set(false));
        return true;
    }

    public static boolean refresh(AggregateMetadataView.Entry entry) {
        if (!io.github.langqi99.aeallpattern.compat.masterful.MasterfulMachineryBridge
                .structuresForController(entry.catalystId()).isEmpty()) {
            return ClientJeiAggregateScanner.startRefresh(entry);
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.getConnection() == null
                || entry.batchCount() != 1) {
            return false;
        }
        if (RotaryCondensentratorSupport.isRotaryCondensentrator(entry.catalystId())) {
            // The rotary direction is live machine state; a position-less refresh cannot read it.
            // Leaving the catalog untouched keeps the direction chosen when it was generated.
            return true;
        }
        if (!entry.variant().isEmpty()) {
            // A machine-state variant (for example a selectable operating mode) cannot be read by a
            // position-less refresh, so the catalog keeps the state it was generated with.
            return true;
        }
        if (!RUNNING.compareAndSet(false, true)) {
            return false;
        }
        try {
            Block block = BuiltInRegistries.BLOCK.get(entry.catalystId());
            ItemStack machine = block == null ? ItemStack.EMPTY : block.asItem().getDefaultInstance();
            if (machine.isEmpty()
                    || (block == Blocks.AIR
                            && !entry.catalystId().equals(BuiltInRegistries.BLOCK.getKey(Blocks.AIR)))) {
                ClientJeiAggregateScanner.uploadRefresh(List.of(), entry);
                RUNNING.set(false);
                return true;
            }
            EmiRecipeManager manager = EmiApi.getRecipeManager();
            EmiStack machineStack = EmiStack.of(machine);
            List<EmiRecipeCategory> categories = manager.getCategories().stream()
                    .filter(category -> isCraftingMachine(machine, category)
                            || manager.getWorkstations(category).stream()
                                    .flatMap(i -> i.getEmiStacks().stream())
                                    .anyMatch(stack -> stack.isEqual(machineStack)))
                    .toList();
            ResourceLocation catalystItemId = BuiltInRegistries.ITEM.getKey(machine.getItem());
            List<EmiRecipeCategory> selected = selectCategories(categories, machine, catalystItemId, null);
            if (selected.isEmpty()) {
                // The EMI workstations could not map this machine to a category. Never destroy the
                // existing catalog from an ambiguous scan; the caller retries through the JEI path.
                RUNNING.set(false);
                return false;
            }
            List<EmiRecipe> candidates = selected.stream()
                    .flatMap(category -> manager.getRecipes(category).stream())
                    .toList();
            if (candidates.isEmpty()) {
                RUNNING.set(false);
                return false;
            }
            var connection = minecraft.getConnection();
            long generation = AggregateMetadataView.generation();
            CompletableFuture.runAsync(() -> buildAndSend(
                    BlockPos.ZERO, entry.catalystId(), entry.machineTranslationKey(), entry.libraryId(),
                    candidates, connection.registryAccess(), connection.getConnectionType(), generation))
                    .whenComplete((ignored, error) -> RUNNING.set(false));
            return true;
        } catch (RuntimeException error) {
            RUNNING.set(false);
            AeAllPattern.LOGGER.debug("Could not start EMI aggregate refresh for {}", entry.libraryId(), error);
            return false;
        }
    }

    private static void buildAndSend(
            BlockPos pos, ResourceLocation catalystId, String machineName, UUID replacementLibraryId,
            List<EmiRecipe> candidates, RegistryAccess registries, ConnectionType connectionType, long generation) {
        List<AggregateRecipe> recipes = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        int rejected = 0;
        int encodingFailed = 0;
        RuntimeException firstError = null;
        for (EmiRecipe recipe : candidates) {
            try {
                Optional<AggregateRecipe> converted = toAggregate(recipe, ids, registries);
                if (converted.isEmpty()) {
                    rejected++;
                } else if (canEncode(converted.orElseThrow(), registries, connectionType)) {
                    recipes.add(converted.orElseThrow());
                } else {
                    encodingFailed++;
                }
            } catch (RuntimeException error) {
                rejected++;
                if (firstError == null) firstError = error;
            }
        }
        AeAllPattern.LOGGER.info(
                "EMI aggregate scan {}: candidates={}, accepted={}, rejected={}, encodingFailed={}",
                catalystId, candidates.size(), recipes.size(), rejected, encodingFailed, firstError);
        if (replacementLibraryId != null && (firstError != null || encodingFailed > 0)
                && recipes.size() < AggregateMetadataView.find(replacementLibraryId)
                        .map(AggregateMetadataView.Entry::recipeCount).orElse(0)) {
            Minecraft.getInstance().execute(() ->
                    ClientJeiAggregateScanner.incompleteRefresh(replacementLibraryId, generation));
            return;
        }
        if (recipes.isEmpty()) {
            Minecraft.getInstance().execute(() -> {
                if (replacementLibraryId == null) {
                    show("message.aeallpattern.generator.no_item_recipes");
                } else {
                    ClientJeiAggregateScanner.uploadRefresh(
                            List.of(), replacementLibraryId, catalystId, machineName, generation);
                }
            });
            return;
        }
        Minecraft.getInstance().execute(() -> {
            if (replacementLibraryId == null) {
                ClientJeiAggregateScanner.upload(recipes, pos, machineName, catalystId, generation);
            } else {
                ClientJeiAggregateScanner.uploadRefresh(
                        recipes, replacementLibraryId, catalystId, machineName, generation);
            }
        });
    }

    private static boolean canEncode(AggregateRecipe recipe, RegistryAccess registries, ConnectionType type) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, type);
        try { AggregateRecipe.STREAM_CODEC.encode(buffer, recipe); return true; }
        catch (RuntimeException ignored) { return false; }
        finally { buffer.release(); }
    }

    /**
     * Every category this machine actually runs, instead of one guessed category.
     *
     * <p>A machine is often registered as a workstation by several categories at once. The
     * GoldenTweaks advanced chemical reactor, for example, is a catalyst for both the basic and the
     * advanced reaction page because it can run both recipe sets; choosing one category silently
     * drops the other. Rotary condensentrators are the only exception: their two categories are
     * directions of one machine state, so only the current direction is scanned.</p>
     */
    private static List<EmiRecipeCategory> selectCategories(
            List<EmiRecipeCategory> categories, ItemStack machine,
            ResourceLocation catalystItemId, Boolean rotaryCondensentrating) {
        if (machine.is(Blocks.CRAFTING_TABLE.asItem()) || isMolecularAssembler(machine)) {
            return categories.stream().filter(category -> isCraftingMachine(machine, category)).toList();
        }
        List<ResourceLocation> categoryIds = categories.stream().map(EmiRecipeCategory::getId).toList();
        List<ResourceLocation> selectedIds = selectCategoryIds(categoryIds, catalystItemId, rotaryCondensentrating);
        if (RotaryCondensentratorSupport.isRotaryCondensentrator(catalystItemId)) {
            AeAllPattern.LOGGER.info(
                    "EMI rotary candidates {} -> chosen {} (direction {})",
                    categoryIds, selectedIds, rotaryCondensentrating);
        }
        return categories.stream().filter(category -> selectedIds.contains(category.getId())).toList();
    }

    /**
     * Category ids to scan. Every allowed category is kept so each recipe set the machine can run
     * is encoded; the rotary condensentrator remains the sole state-dependent exception.
     */
    static List<ResourceLocation> selectCategoryIds(
            List<ResourceLocation> categoryIds, ResourceLocation catalystItemId,
            Boolean rotaryCondensentrating) {
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        if (RotaryCondensentratorSupport.isRotaryCondensentrator(catalystItemId)) {
            ResourceLocation directed = ClientJeiAggregateScanner.pickCategoryId(
                    categoryIds, catalystItemId, rotaryCondensentrating);
            return directed == null ? List.of() : List.of(directed);
        }
        return categoryIds.stream()
                .filter(id -> ClientJeiAggregateScanner.allowsCategory(catalystItemId, id))
                .distinct()
                .toList();
    }

    private static boolean isMolecularAssembler(ItemStack machine) {
        return BuiltInRegistries.ITEM.getKey(machine.getItem()).toString().equals("ae2:molecular_assembler");
    }

    private static boolean isCraftingMachine(ItemStack machine, EmiRecipeCategory category) {
        return category == VanillaEmiRecipeCategories.CRAFTING
                && (machine.is(Blocks.CRAFTING_TABLE.asItem()) || isMolecularAssembler(machine));
    }

    private static Optional<AggregateRecipe> toAggregate(EmiRecipe recipe, Set<String> ids, RegistryAccess registries) {
        List<EmiIngredient> recipeInputs = recipe.getInputs().stream()
                .filter(ingredient -> !ingredient.isEmpty())
                .toList();
        if (recipeInputs.isEmpty() || recipeInputs.size() > AggregateRecipe.MAX_INPUTS
                || recipe.getOutputs().isEmpty()) return Optional.empty();
        int limit = AggregateInputSlot.configuredAlternativeLimit();
        List<AggregateInputSlot> inputs = recipeInputs.stream()
                .map(i -> input(i, limit)).flatMap(Optional::stream).toList();
        List<ScannedOutput> scannedOutputs = recipe.getOutputs().stream()
                .map(EmiAggregateScanner::output).flatMap(Optional::stream)
                .limit(AggregateRecipe.MAX_OUTPUTS).toList();
        List<GenericStack> outputs = scannedOutputs.stream().map(ScannedOutput::stack).toList();
        if (inputs.size() != recipeInputs.size() || outputs.isEmpty()) return Optional.empty();
        RecipeHolder<?> backing = recipe.getBackingRecipe();
        if (backing != null && backing.value() instanceof CraftingRecipe && backing.value().isSpecial()) {
            return Optional.empty();
        }
        ResourceLocation id = backing == null ? recipe.getId() : backing.id();
        if (id == null) return Optional.empty();
        if (kind(backing) == AggregatePatternKind.PROCESSING) {
            // getCatalysts may contain workstation icons. Never append them to inputs.
            List<AggregateInputSlot> catalysts = recipe.getCatalysts().stream()
                    .map(i -> input(i, AggregateInputSlot.MAX_ALTERNATIVES)
                            .filter(slot -> slot.alternatives().size() == i.getEmiStacks().size()))
                    .flatMap(Optional::stream).toList();
            List<AggregateInputSlot> marked = new ArrayList<>();
            for (int index = 0; index < inputs.size(); index++) {
                boolean complete = inputs.get(index).alternatives().size()
                        == recipeInputs.get(index).getEmiStacks().size();
                marked.add(ViewerCatalystSlots.mark(inputs.get(index), complete ? catalysts : List.of(), outputs,
                        hasExactViewerRemainder(recipeInputs.get(index))));
            }
            inputs = List.copyOf(marked);
        }
        // A viewer id alone cannot distinguish an edited recipe from its old contents.
        String rawId = recipe.getCategory().getId() + "/" + id;
        String signature = inputs.stream().map(slot -> slot.alternatives().stream()
                        .map(stack -> GenericStack.writeTag(registries, stack).toString()).sorted().toList().toString())
                .toList().toString();
        String result = outputs.stream().map(stack -> GenericStack.writeTag(registries, stack).toString())
                .toList().toString();
        String patternId = patternId(rawId + "/" + new RecipeFingerprint("emi:" + kind(backing).serializedName(),
                rawId, signature, result, 1).stableKey());
        if (!ids.add(patternId)) return Optional.empty();
        return Optional.of(new AggregateRecipe(patternId, id, kind(backing),
                inputs.stream().map(AggregateInputSlot::primary).toList(), inputs, outputs,
                probabilisticOutputMask(scannedOutputs), 1));
    }

    static String patternId(String rawId) {
        if (rawId.length() <= AggregatePatternSelection.MAX_ID_LENGTH) return rawId;
        String hash = new RecipeFingerprint("emi", rawId, "", "", 1).stableKey();
        return rawId.substring(0, AggregatePatternSelection.MAX_ID_LENGTH - hash.length() - 1) + ":" + hash;
    }

    private static Optional<ScannedOutput> output(EmiStack output) {
        return stack(output).map(stack -> new ScannedOutput(stack, output.getChance() < 0.999_999F));
    }

    private static int probabilisticOutputMask(List<ScannedOutput> outputs) {
        int mask = 0;
        for (int index = 0; index < outputs.size(); index++) {
            if (outputs.get(index).probabilistic()) mask |= 1 << index;
        }
        return mask;
    }

    private static Optional<AggregateInputSlot> input(EmiIngredient ingredient, int limit) {
        var stacks = ingredient.getEmiStacks();
        var candidates = stacks.stream().map(s -> stack(s.copy().setAmount(ingredient.getAmount())))
                .flatMap(Optional::stream);
        if (stacks.size() > limit) candidates = candidates.sorted(Comparator.comparingInt(MaterialPreference::stackRank));
        List<GenericStack> alternatives = candidates.limit(limit).toList();
        return alternatives.isEmpty() ? Optional.empty() : Optional.of(new AggregateInputSlot(alternatives, Optional.empty()));
    }

    private static boolean hasExactViewerRemainder(EmiIngredient ingredient) {
        if (ingredient.getEmiStacks().isEmpty()) return false;
        return ingredient.getEmiStacks().stream().allMatch(candidate -> {
            EmiStack remainder = candidate.getRemainder();
            if (remainder.isEmpty() || candidate.getChance() != 1F) return false;
            GenericStack before = stack(candidate.copy().setAmount(ingredient.getAmount())).orElse(null);
            GenericStack after = stack(remainder).orElse(null);
            return before != null && before.what() instanceof appeng.api.stacks.AEItemKey
                    && ViewerCatalystEvidence.exactRemainder(before, after,
                            ingredient.getChance(), remainder.getChance());
        });
    }

    private static Optional<GenericStack> stack(EmiStack stack) {
        if (stack.isEmpty() || stack.getAmount() <= 0) return Optional.empty();
        for (var converter : EmiStackConverters.getConverters()) {
            try {
                GenericStack converted = converter.toGenericStack(stack);
                if (converted != null) return Optional.of(converted);
            } catch (RuntimeException ignored) {}
        }
        ItemStack item = stack.getItemStack();
        if (!item.isEmpty()) { item.setCount((int) Math.min(Integer.MAX_VALUE, stack.getAmount())); return Optional.ofNullable(GenericStack.fromItemStack(item)); }
        if (stack.getKey() instanceof Fluid fluid) return Optional.ofNullable(GenericStack.fromFluidStack(
                new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, stack.getAmount()))));
        if (stack.getClass().getName().equals("mekanism.client.recipe_viewer.emi.ChemicalEmiStack")) {
            return mekanismChemical(stack);
        }
        return stack instanceof TMRVStack<?> tmrv ? registered(tmrv) : Optional.empty();
    }

    private static Optional<GenericStack> mekanismChemical(EmiStack stack) {
        try {
            Object chemicalStack = stack.getClass().getMethod("getStack").invoke(stack);
            Class<?> chemicalStackType = Class.forName("mekanism.api.chemical.ChemicalStack");
            Object key = Class.forName("me.ramidzkh.mekae2.ae2.MekanismKey")
                    .getMethod("of", chemicalStackType).invoke(null, chemicalStack);
            return Optional.of(new GenericStack((appeng.api.stacks.AEKey) key, stack.getAmount()));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return Optional.empty();
        }
    }

    private static Optional<GenericStack> registered(TMRVStack<?> stack) {
        try {
            Class<?> converters = Class.forName("tamaized.ae2jeiintegration.api.integrations.jei.IngredientConverters");
            Object converter = converters.getMethod("getConverter", mezz.jei.api.ingredients.IIngredientType.class).invoke(null, stack.type);
            if (converter == null) return Optional.empty();
            Method convert = Class.forName("tamaized.ae2jeiintegration.api.integrations.jei.IngredientConverter")
                    .getMethod("getStackFromIngredient", Object.class);
            GenericStack result = (GenericStack) convert.invoke(converter, stack.ingredient);
            return result == null ? Optional.empty() : Optional.of(new GenericStack(result.what(), stack.getAmount()));
        } catch (ReflectiveOperationException | RuntimeException ignored) { return Optional.empty(); }
    }

    private static AggregatePatternKind kind(RecipeHolder<?> recipe) {
        if (recipe != null && recipe.value() instanceof CraftingRecipe) return AggregatePatternKind.CRAFTING;
        if (recipe != null && recipe.value() instanceof StonecutterRecipe) return AggregatePatternKind.STONECUTTING;
        if (recipe != null && recipe.value() instanceof SmithingRecipe) return AggregatePatternKind.SMITHING;
        return AggregatePatternKind.PROCESSING;
    }

    private static void show(String key) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(key), true);
    }

    private record ScannedOutput(GenericStack stack, boolean probabilistic) {}
}
