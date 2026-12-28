package io.github.langqi99.aeallpattern.compat.mekanism;

import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import mekanism.api.recipes.MekanismRecipeTypes;
import mekanism.api.recipes.SawmillRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.fml.ModList;

/** Loaded only when Mekanism is present. */
public final class MekanismAdapters {
    private MekanismAdapters() {
    }

    public static void registerAll() {
        MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                "smelting", "energized_smelter", "smelting_factory"));
        MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                "crushing", MekanismRecipeTypes.TYPE_CRUSHING,
                "crusher", "crushing_factory"));
        MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                "enriching", MekanismRecipeTypes.TYPE_ENRICHING,
                "enrichment_chamber", "enriching_factory"));
        // The sawmill's secondary output is a chance roll; the pattern lists only the main
        // output and the Linker's auto-return sends any extra planks/sawdust to the network.
        MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                "sawing",
                new MekanismItemToItemAdapter.SingleInputRecipes<SawmillRecipe>(
                        () -> recipeType("sawing"), SawmillRecipe::getInput,
                        (recipe, input) -> recipe.getOutput(input).getMainOutput()),
                "mekanism", "precision_sawmill", "sawing_factory"));
        MachineAdapterRegistry.register(new MekanismCombinerAdapter(() -> recipeType("combining")));
        if (ModList.get().isLoaded("mekmm")) {
            MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                    "lathing", () -> recipeType("lathing"),
                    "mekmm", "cnc_lathe", "lathing_factory"));
            MachineAdapterRegistry.register(new MekanismItemToItemAdapter(
                    "rolling_mill", () -> recipeType("rolling_mill"),
                    "mekmm", "cnc_rolling_mill", "rolling_mill_factory"));
        }
    }

    @SuppressWarnings({"unchecked"})
    private static <R extends Recipe<?>> RecipeType<R> recipeType(String path) {
        return (RecipeType<R>) BuiltInRegistries.RECIPE_TYPE.get(
                ResourceLocation.fromNamespaceAndPath("mekanism", path));
    }
}
