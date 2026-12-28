package io.github.langqi99.aeallpattern.aggregate.filter;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Describes a published aggregate child as a {@link RecipeShape} for {@link RecipeSetFilter}. */
public final class PatternShapes {
    private PatternShapes() {
    }

    /**
     * Shape of one child, or {@code null} when an input amount overflows a {@code long}: such a
     * child is left out of the analysis and therefore always kept.
     */
    public static RecipeShape<AEKey> of(AggregateRecipe recipe, IPatternDetails details) {
        IPatternDetails.IInput[] sourceInputs = details.getInputs();
        List<RecipeShape.Slot<AEKey>> inputs = new ArrayList<>(sourceInputs.length);
        for (IPatternDetails.IInput input : sourceInputs) {
            GenericStack[] possible = input.getPossibleInputs();
            // Insertion order keeps the primary (first possible) input first for the cycle pass.
            Set<AEKey> alternatives = new LinkedHashSet<>();
            GenericStack primary = null;
            for (GenericStack stack : possible) {
                if (stack == null) continue;
                alternatives.add(stack.what());
                if (primary == null) primary = stack;
            }
            long amount;
            try {
                amount = primary == null ? 0 : Math.multiplyExact(primary.amount(), input.getMultiplier());
            } catch (ArithmeticException overflow) {
                return null;
            }
            inputs.add(new RecipeShape.Slot<>(alternatives, amount));
        }
        List<GenericStack> sourceOutputs = details.getOutputs();
        List<RecipeShape.Amount<AEKey>> outputs = new ArrayList<>(sourceOutputs.size());
        for (GenericStack output : sourceOutputs) {
            outputs.add(new RecipeShape.Amount<>(output.what(), output.amount()));
        }
        return new RecipeShape<>(
                recipe.patternId(),
                recipe.recipeId().toString(),
                recipe.kind() != AggregatePatternKind.PROCESSING,
                List.copyOf(inputs),
                List.copyOf(outputs),
                recipe.hiddenIngredients());
    }
}
