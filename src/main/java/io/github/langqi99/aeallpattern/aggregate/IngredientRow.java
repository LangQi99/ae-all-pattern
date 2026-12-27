package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * One ingredient in the recipe window. Slots that accept the same items form one row.
 *
 * @param slot first input slot of the row
 * @param automatic what leads without a choice, a plain key; the amount is the sum of all slots
 * @param candidates the items to pick from; empty when there is nothing to choose
 * @param recipeChoice the current own choice of the recipe
 * @param patternChoice the current choice of the whole pattern
 */
public record IngredientRow(
        int slot,
        GenericStack automatic,
        List<AEItemKey> candidates,
        @Nullable AEItemKey recipeChoice,
        @Nullable AEItemKey patternChoice) {
    public static final int MAX_ROWS = 30;

    public enum Source { RECIPE, PATTERN, AUTOMATIC }

    public IngredientRow {
        if (slot < 0) {
            throw new IllegalArgumentException("invalid ingredient slot: " + slot);
        }
        Objects.requireNonNull(automatic);
        candidates = List.copyOf(candidates);
    }

    public boolean choosable() {
        return !candidates.isEmpty();
    }

    /** The own choice, else the choice of the pattern, else the automatic item. */
    public AEKey shown() {
        return switch (source()) {
            case RECIPE -> recipeChoice;
            case PATTERN -> patternChoice;
            case AUTOMATIC -> automatic.what();
        };
    }

    public Source source() {
        if (recipeChoice != null) {
            return Source.RECIPE;
        }
        return patternChoice != null ? Source.PATTERN : Source.AUTOMATIC;
    }

    /** A choice for the whole pattern replaces the own one, which would otherwise hide it. */
    public IngredientRow choose(AEItemKey item, boolean wholePattern) {
        return wholePattern ? with(null, item) : with(item, patternChoice);
    }

    public IngredientRow clear(boolean wholePattern) {
        return with(null, wholePattern ? null : patternChoice);
    }

    private IngredientRow with(@Nullable AEItemKey own, @Nullable AEItemKey everywhere) {
        return new IngredientRow(slot, automatic, candidates, own, everywhere);
    }

    /**
     * The rows of one recipe in slot order. When there are too many, the choosable rows come first
     * and the rest is cut.
     *
     * @param recipe a recipe of the view without choices, or with them applied
     */
    static List<IngredientRow> of(
            AggregateRecipe recipe, IngredientChoices choices, Function<ResourceLocation, List<Item>> tagMembers) {
        // Keyed by the accepted items; a slot without a choice by its leading key.
        Map<Object, IngredientRow> rows = new LinkedHashMap<>();
        for (int index = 0; index < recipe.inputSlots().size(); index++) {
            GenericStack primary = recipe.inputSlots().get(index).primary();
            AEKey leading = primary.what() instanceof AEItemKey item ? IngredientChoices.plain(item) : primary.what();
            List<AEItemKey> candidates = PreferredRecipes.choosable(recipe, index, tagMembers);
            rows.merge(
                    candidates.isEmpty() ? leading : Set.copyOf(candidates),
                    new IngredientRow(index, new GenericStack(leading, primary.amount()), candidates,
                            firstPicked(choices.forRecipe(recipe.patternId()), candidates),
                            firstPicked(choices.everywhere(), candidates)),
                    IngredientRow::joined);
        }
        List<IngredientRow> result = new ArrayList<>(rows.values());
        if (result.size() > MAX_ROWS) {
            result.sort(Comparator.comparing((IngredientRow row) -> !row.choosable()));
            result = result.subList(0, MAX_ROWS);
        }
        return List.copyOf(result);
    }

    private IngredientRow joined(IngredientRow later) {
        return new IngredientRow(slot,
                new GenericStack(automatic.what(), automatic.amount() + later.automatic.amount()),
                candidates, recipeChoice, patternChoice);
    }

    /** The latest pick that is one of the candidates. */
    @Nullable
    private static AEItemKey firstPicked(List<AEItemKey> picks, List<AEItemKey> candidates) {
        for (AEItemKey pick : picks) {
            AEItemKey plain = IngredientChoices.plain(pick);
            if (candidates.contains(plain)) {
                return plain;
            }
        }
        return null;
    }
}
