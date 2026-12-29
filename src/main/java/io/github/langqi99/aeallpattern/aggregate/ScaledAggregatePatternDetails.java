package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * An aggregate child scaled by Smart Doubling: one craft consumes and produces {@code multiplier}
 * times the original amounts. Mirrors ExtendedAE Plus's ScaledProcessingPattern, which cannot wrap
 * an {@link AggregatePatternDetails}. It only lives in crafting plans and jobs; providers always hold the
 * original, so provider lookup and {@code pushPattern} unwrap it to {@link #getOriginal()}.
 */
public final class ScaledAggregatePatternDetails implements IPatternDetails {
    private final AggregatePatternDetails original;
    private final long multiplier;
    private final AEItemKey definition;

    public ScaledAggregatePatternDetails(AggregatePatternDetails original, long multiplier) {
        if (multiplier <= 0) {
            throw new IllegalArgumentException("multiplier must be > 0");
        }
        this.original = Objects.requireNonNull(original, "original");
        this.multiplier = multiplier;
        ItemStack encoded = original.getDefinition().toStack();
        ModDataComponents.setVirtualPatternMultiplier(encoded, multiplier);
        this.definition = AEItemKey.of(encoded);
    }

    public AggregatePatternDetails getOriginal() {
        return original;
    }

    public long getMultiplier() {
        return multiplier;
    }

    /** Holds the multiplier too, because the definition is all that a saved crafting job keeps of a pattern. */
    @Override
    public AEItemKey getDefinition() {
        return definition;
    }

    @Override
    public IInput[] getInputs() {
        IInput[] base = original.getInputs();
        IInput[] scaled = new IInput[base.length];
        for (int i = 0; i < base.length; i++) {
            scaled[i] = new ScaledInput(base[i], multiplier);
        }
        return scaled;
    }

    @Override
    public GenericStack[] getOutputs() {
        GenericStack[] base = original.getOutputs();
        GenericStack[] scaled = new GenericStack[base.length];
        for (int i = 0; i < base.length; i++) {
            if (base[i] != null) {
                scaled[i] = new GenericStack(base[i].what(), base[i].amount() * multiplier);
            }
        }
        return scaled;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ScaledAggregatePatternDetails scaled
                && multiplier == scaled.multiplier && original.equals(scaled.original);
    }

    @Override
    public int hashCode() {
        return 31 * original.hashCode() + Long.hashCode(multiplier);
    }

    @Override
    public String toString() {
        return "ScaledAggregate[x" + multiplier + "] " + original.getDefinition();
    }

    private record ScaledInput(IInput original, long multiplier) implements IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            return original.getPossibleInputs();
        }

        @Override
        public long getMultiplier() {
            return original.getMultiplier() * multiplier;
        }

        @Override
        public boolean isValid(AEKey input, Level level) {
            return original.isValid(input, level);
        }

        @Override
        @Nullable
        public AEKey getRemainingKey(AEKey template) {
            return original.getRemainingKey(template);
        }
    }
}
