package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.core.definitions.AEItems;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

/**
 * Knows a pattern by what it makes from what, because the id of its recipe can change.
 *
 * <p>KubeJS numbers the recipes of a product anew on every load, and a new version of a modpack can shift the
 * numbers as well. The patterns that a crafting job is saved with still name the ids from before.</p>
 */
public final class RenumberedRecipe {
    /** Where AE2 stores the id of the recipe. */
    private static final String RECIPE = "recipe";
    private static final Set<String> IDS = Set.of(RECIPE, AeAllPattern.MOD_ID);

    private RenumberedRecipe() {
    }

    /**
     * Reads a pattern that AE2 cannot read, under the id its recipe has now.
     *
     * @return null when no recipe makes the stored product from the stored ingredients
     */
    static @Nullable IPatternDetails read(AEItemKey definition, ServerLevel level) {
        ItemStack encoded = definition.toStack();
        CompoundTag tag = encoded.getOrCreateTag();
        Optional<ResourceLocation> recipe;
        try {
            recipe = find(encoded, tag, level);
        } catch (RuntimeException error) {
            // This asks the recipes of other mods while a chunk is loaded.
            AeAllPattern.LOGGER.debug("Could not look for the recipe of {}", tag, error);
            return null;
        }
        if (recipe.isEmpty()) {
            return null;
        }
        tag.putString(RECIPE, recipe.orElseThrow().toString());
        AEItemKey present = AEItemKey.of(encoded);
        // Under the stored id AE2 has just failed.
        return definition.equals(present) ? null : PatternDetailsHelper.decodePattern(present, level);
    }

    /** Whether two patterns of this mod make the same from the same, and with the same settings. */
    public static boolean isSameCraft(AEItemKey first, AEItemKey second) {
        String settings = settings(first);
        return settings != null && settings.equals(settings(second))
                && first.getItem() == second.getItem()
                && withoutIds(first).equals(withoutIds(second));
    }

    private static @Nullable String settings(AEItemKey definition) {
        String id = ModDataComponents.getVirtualPatternId(definition.getReadOnlyStack());
        return id == null ? null : AggregatePatternExpander.settingsOf(id);
    }

    private static Map<String, Tag> withoutIds(AEItemKey definition) {
        CompoundTag tag = Objects.requireNonNull(definition.getTag());
        return tag.getAllKeys().stream().filter(key -> !IDS.contains(key))
                .collect(Collectors.toMap(Function.identity(), tag::get));
    }

    private static Optional<ResourceLocation> find(ItemStack encoded, CompoundTag tag, ServerLevel level) {
        if (AEItems.CRAFTING_PATTERN.isSameAs(encoded)) {
            ListTag inputs = tag.getList("in", Tag.TAG_COMPOUND);
            ItemStack[] grid = new ItemStack[9];
            Arrays.setAll(grid, slot -> ItemStack.of(inputs.getCompound(slot)));
            ItemStack product = ItemStack.of(tag.getCompound("out"));
            return find(RecipeType.CRAFTING, AggregatePatternExpander.craftingContainer(grid), level,
                    made -> isProduct(made, product) && made.getCount() == product.getCount());
        }
        // AE2 stores no amount for the products of the other two.
        if (AEItems.STONECUTTING_PATTERN.isSameAs(encoded)) {
            return find(RecipeType.STONECUTTING, new SimpleContainer(item(tag, "in")), level,
                    made -> isProduct(made, item(tag, "out")));
        }
        if (AEItems.SMITHING_TABLE_PATTERN.isSameAs(encoded)) {
            return find(RecipeType.SMITHING,
                    new SimpleContainer(item(tag, "template"), item(tag, "base"), item(tag, "addition")), level,
                    made -> isProduct(made, item(tag, "out")));
        }
        return Optional.empty();
    }

    private static <C extends Container, R extends Recipe<C>> Optional<ResourceLocation> find(
            RecipeType<R> type, C ingredients, ServerLevel level, Predicate<ItemStack> product) {
        return level.getRecipeManager().getRecipesFor(type, ingredients, level).stream()
                .filter(recipe -> product.test(recipe.assemble(ingredients, level.registryAccess())))
                .map(Recipe::getId)
                .min(Comparator.naturalOrder());
    }

    /** Most patterns leave out the data of their product, while a new tool comes with a damage value. */
    private static boolean isProduct(ItemStack made, ItemStack product) {
        return product.hasTag() ? ItemStack.isSameItemSameTags(made, product) : made.is(product.getItem());
    }

    private static ItemStack item(CompoundTag tag, String key) {
        return Objects.requireNonNull(AEItemKey.fromTag(tag.getCompound(key))).toStack();
    }
}
