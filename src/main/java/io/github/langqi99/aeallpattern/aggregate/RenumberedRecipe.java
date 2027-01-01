package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.pattern.AEStonecuttingPattern;
import appeng.crafting.pattern.EncodedCraftingPattern;
import appeng.crafting.pattern.EncodedSmithingTablePattern;
import appeng.crafting.pattern.EncodedStonecuttingPattern;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import org.jetbrains.annotations.Nullable;

/**
 * Knows a pattern by what it makes from what, because the id of its recipe can change.
 *
 * <p>KubeJS numbers the recipes of a product anew on every load, and a new version of a modpack can shift the
 * numbers as well. The patterns that a crafting job is saved with still name the ids from before.</p>
 */
public final class RenumberedRecipe {
    private static final ResourceLocation ANY = ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "any");

    private RenumberedRecipe() {
    }

    /**
     * Reads a pattern that AE2 cannot read, under the id its recipe has now.
     *
     * @return null when no recipe makes the stored product from the stored ingredients
     */
    static @Nullable IPatternDetails read(AEItemKey definition, ServerLevel level) {
        Optional<ResourceLocation> recipe;
        try {
            recipe = find(definition, level);
        } catch (RuntimeException error) {
            // This asks the recipes of other mods while a chunk is loaded.
            AeAllPattern.LOGGER.debug("Could not look for the recipe of {}", definition, error);
            return null;
        }
        if (recipe.isEmpty()) {
            return null;
        }
        AEItemKey present = AEItemKey.of(withRecipe(definition, recipe.orElseThrow()));
        // Under the stored id AE2 has just failed.
        return definition.equals(present) ? null : PatternDetailsHelper.decodePattern(present, level);
    }

    /**
     * What the pattern made when it was saved. AE2 reads a stonecutting pattern by its recipe id alone, so after ids
     * have shifted it can show another product than the stored one. Must not throw: a crafting CPU asks in its tick.
     */
    public static AEKey product(IPatternDetails pattern) {
        AEKey made = pattern.getPrimaryOutput().what();
        if (pattern instanceof AEStonecuttingPattern) {
            var encoded = pattern.getDefinition().get(AEComponents.ENCODED_STONECUTTING_PATTERN);
            AEItemKey stored = encoded == null ? null : AEItemKey.of(encoded.output());
            if (stored != null && !(made instanceof AEItemKey item && item.getItem() == stored.getItem())) {
                return stored;
            }
        }
        return made;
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
                && first.getOutputs().equals(second.getOutputs());
    }

    private static @Nullable String id(IPatternDetails pattern) {
        return pattern.getDefinition().get(ModDataComponents.VIRTUAL_PATTERN_ID.get());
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
                && pattern.getDefinition().get(AEComponents.ENCODED_PROCESSING_PATTERN) != null;
        return aggregateMachine ? AggregatePatternExpander.withoutHash(id) : AggregatePatternExpander.settingsOf(id);
    }

    private static boolean haveSameContent(IPatternDetails first, IPatternDetails second) {
        return ItemStack.isSameItemSameComponents(content(first), content(second));
    }

    private static ItemStack content(IPatternDetails pattern) {
        ItemStack encoded = withRecipe(pattern.getDefinition(), ANY);
        encoded.remove(ModDataComponents.VIRTUAL_PATTERN_ID.get());
        ModDataComponents.clearVirtualPatternMultiplier(encoded);
        return encoded;
    }

    /** Processing patterns have no recipe and stay as they are. */
    private static ItemStack withRecipe(AEItemKey definition, ResourceLocation id) {
        ItemStack encoded = definition.toStack();
        EncodedCraftingPattern crafting = encoded.get(AEComponents.ENCODED_CRAFTING_PATTERN);
        if (crafting != null) {
            encoded.set(AEComponents.ENCODED_CRAFTING_PATTERN, new EncodedCraftingPattern(
                    crafting.inputs(), crafting.result(), id, crafting.canSubstitute(), crafting.canSubstituteFluids()));
        }
        EncodedStonecuttingPattern stonecutting = encoded.get(AEComponents.ENCODED_STONECUTTING_PATTERN);
        if (stonecutting != null) {
            encoded.set(AEComponents.ENCODED_STONECUTTING_PATTERN, new EncodedStonecuttingPattern(
                    stonecutting.input(), stonecutting.output(), stonecutting.canSubstitute(), id));
        }
        EncodedSmithingTablePattern smithing = encoded.get(AEComponents.ENCODED_SMITHING_TABLE_PATTERN);
        if (smithing != null) {
            encoded.set(AEComponents.ENCODED_SMITHING_TABLE_PATTERN, new EncodedSmithingTablePattern(
                    smithing.template(), smithing.base(), smithing.addition(), smithing.resultItem(),
                    smithing.canSubstitute(), id));
        }
        return encoded;
    }

    private static Optional<ResourceLocation> find(AEItemKey definition, ServerLevel level) {
        EncodedCraftingPattern crafting = definition.get(AEComponents.ENCODED_CRAFTING_PATTERN);
        if (crafting != null) {
            ItemStack product = crafting.result();
            return find(RecipeType.CRAFTING, CraftingInput.of(3, 3, crafting.inputs()), level,
                    made -> isProduct(made, product) && made.getCount() == product.getCount());
        }
        // AE2 stores no amount for the products of the other two.
        EncodedStonecuttingPattern stonecutting = definition.get(AEComponents.ENCODED_STONECUTTING_PATTERN);
        if (stonecutting != null) {
            return find(RecipeType.STONECUTTING, new SingleRecipeInput(stonecutting.input()), level,
                    made -> isProduct(made, stonecutting.output()));
        }
        EncodedSmithingTablePattern smithing = definition.get(AEComponents.ENCODED_SMITHING_TABLE_PATTERN);
        if (smithing != null) {
            return find(RecipeType.SMITHING,
                    new SmithingRecipeInput(smithing.template(), smithing.base(), smithing.addition()), level,
                    made -> isProduct(made, smithing.resultItem()));
        }
        return Optional.empty();
    }

    private static <I extends RecipeInput, R extends Recipe<I>> Optional<ResourceLocation> find(
            RecipeType<R> type, I ingredients, ServerLevel level, Predicate<ItemStack> product) {
        return level.getRecipeManager().getRecipesFor(type, ingredients, level).stream()
                .filter(recipe -> product.test(recipe.value().assemble(ingredients, level.registryAccess())))
                .map(RecipeHolder::id)
                .min(Comparator.naturalOrder());
    }

    /** Most patterns leave out the data of their product, although the recipe gives it some. */
    private static boolean isProduct(ItemStack made, ItemStack product) {
        return product.getComponentsPatch().isEmpty()
                ? made.is(product.getItem())
                : ItemStack.isSameItemSameComponents(made, product);
    }
}
