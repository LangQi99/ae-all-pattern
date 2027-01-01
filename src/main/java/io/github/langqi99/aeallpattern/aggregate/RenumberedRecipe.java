package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import appeng.crafting.pattern.AEStonecuttingPattern;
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
    /** What says nothing about the craft. Only UELM's build of AE2 stores an author. */
    private static final Set<String> NO_CONTENT = Set.of(RECIPE, "author", AeAllPattern.MOD_ID);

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

    /** Whether both are one pattern of this mod, also when its recipe has got another id in the meantime. */
    public static boolean isSamePattern(IPatternDetails first, IPatternDetails second) {
        String id = ownId(first);
        return id != null && id.equals(ownId(second)) && haveSameContent(first, second);
    }

    /**
     * Whether one pattern of this mod can stand in for the other: they make the same from the same, with the same
     * settings. A machine recipe of an aggregate pattern has only itself under another selection or other rules,
     * because another machine may make the product only by chance.
     */
    public static boolean isSameCraft(IPatternDetails first, IPatternDetails second) {
        String id = craftId(first);
        return id != null && id.equals(craftId(second)) && haveSameContent(first, second)
                // Stonecutting and smithing patterns do not store how much they make.
                && Arrays.equals(first.getOutputs(), second.getOutputs());
    }

    /**
     * What the pattern made when it was saved. AE2 reads a stonecutting pattern by the id of its recipe alone, so
     * after a shift of the ids it can make something else. This runs in the tick of a crafting CPU and must not throw.
     */
    public static AEKey product(IPatternDetails pattern) {
        AEKey made = pattern.getPrimaryOutput().what();
        if (pattern instanceof AEStonecuttingPattern) {
            CompoundTag tag = pattern.getDefinition().getTag();
            AEItemKey stored = tag == null ? null : AEItemKey.fromTag(tag.getCompound("out"));
            if (stored != null && !(made instanceof AEItemKey item && item.getItem() == stored.getItem())) {
                return stored;
            }
        }
        return made;
    }

    private static @Nullable String id(IPatternDetails pattern) {
        return ModDataComponents.getVirtualPatternId(pattern.getDefinition().getReadOnlyStack());
    }

    /** An aggregate child keeps its id when its recipe gets another one. A Pattern Linker recipe keeps its machine. */
    private static @Nullable String ownId(IPatternDetails pattern) {
        String id = id(pattern);
        return id != null && id.startsWith(AggregatePatternExpander.LINKER)
                ? AggregatePatternExpander.withoutHash(id)
                : id;
    }

    /** What a stand-in must have in its id as well. */
    private static @Nullable String craftId(IPatternDetails pattern) {
        String id = id(pattern);
        if (id == null) {
            return null;
        }
        boolean aggregateMachine = !id.startsWith(AggregatePatternExpander.LINKER)
                && !Objects.requireNonNull(pattern.getDefinition().getTag()).contains(RECIPE);
        return aggregateMachine ? AggregatePatternExpander.withoutHash(id) : AggregatePatternExpander.settingsOf(id);
    }

    private static boolean haveSameContent(IPatternDetails first, IPatternDetails second) {
        return first.getDefinition().getItem() == second.getDefinition().getItem()
                && content(first).equals(content(second));
    }

    private static Map<String, Tag> content(IPatternDetails pattern) {
        CompoundTag tag = Objects.requireNonNull(pattern.getDefinition().getTag());
        return tag.getAllKeys().stream().filter(key -> !NO_CONTENT.contains(key))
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
