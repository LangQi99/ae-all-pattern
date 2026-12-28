package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsTooltip;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.RoutingPatternMetadata;
import io.github.langqi99.aeallpattern.util.PossibleInputs;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;

/** Keeps AE2's molecular-assembler behavior while giving an aggregate child a unique definition. */
public final class AggregateAssemblerPatternDetails
        implements IMolecularAssemblerSupportedPattern, RoutingPatternMetadata {
    private final String patternId;
    private final AEItemKey definition;
    private final IMolecularAssemblerSupportedPattern delegate;
    private final int processingTicks;
    private final IPatternDetails.IInput[] inputs;

    public AggregateAssemblerPatternDetails(
            String patternId,
            AEItemKey definition,
            IMolecularAssemblerSupportedPattern delegate,
            int processingTicks) {
        this.patternId = Objects.requireNonNull(patternId, "patternId");
        this.definition = Objects.requireNonNull(definition, "definition");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.processingTicks = Math.max(1, processingTicks);
        this.inputs = withoutNullCandidates(delegate.getInputs());
    }

    /** AE2 and add-on hosts loop over the candidates without a check; see {@link PossibleInputs}. */
    private static IPatternDetails.IInput[] withoutNullCandidates(IPatternDetails.IInput[] inputs) {
        // Not clone(): AE2 returns an array of its own input type, which cannot hold the wrapper.
        IPatternDetails.IInput[] cleaned = Arrays.copyOf(inputs, inputs.length, IPatternDetails.IInput[].class);
        for (int index = 0; index < cleaned.length; index++) {
            GenericStack[] possible = inputs[index].getPossibleInputs();
            GenericStack[] real = PossibleInputs.nonNull(possible);
            if (real != possible) {
                cleaned[index] = new CleanedInput(inputs[index], real);
            }
        }
        return cleaned;
    }

    private record CleanedInput(IPatternDetails.IInput delegate, GenericStack[] possible)
            implements IPatternDetails.IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            return possible;
        }

        @Override
        public long getMultiplier() {
            return delegate.getMultiplier();
        }

        @Override
        public boolean isValid(AEKey input, Level level) {
            return delegate.isValid(input, level);
        }

        @Override
        public AEKey getRemainingKey(AEKey template) {
            return delegate.getRemainingKey(template);
        }
    }

    @Override
    public AEItemKey getDefinition() {
        return definition;
    }

    @Override
    public IPatternDetails.IInput[] getInputs() {
        return inputs;
    }

    @Override
    public List<GenericStack> getOutputs() {
        return delegate.getOutputs();
    }

    @Override
    public ItemStack assemble(CraftingInput input, Level level) {
        return delegate.assemble(input, level);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return delegate.getRemainingItems(input);
    }

    @Override
    public boolean isItemValid(int slot, AEItemKey item, Level level) {
        return delegate.isItemValid(slot, item, level);
    }

    @Override
    public boolean isSlotEnabled(int slot) {
        return delegate.isSlotEnabled(slot);
    }

    @Override
    public void fillCraftingGrid(KeyCounter[] inputHolders, CraftingGridAccessor grid) {
        delegate.fillCraftingGrid(inputHolders, grid);
    }

    @Override
    public PatternDetailsTooltip getTooltip(Level level, TooltipFlag flags) {
        return delegate.getTooltip(level, flags);
    }

    @Override
    public boolean isAggregatePattern() {
        return true;
    }

    @Override
    public int processingTicks() {
        return processingTicks;
    }

    @Override
    public String stableRouteId() {
        return patternId;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof AggregateAssemblerPatternDetails pattern
                && definition.equals(pattern.definition)
                && patternId.equals(pattern.patternId);
    }

    @Override
    public int hashCode() {
        return 31 * definition.hashCode() + patternId.hashCode();
    }
}
