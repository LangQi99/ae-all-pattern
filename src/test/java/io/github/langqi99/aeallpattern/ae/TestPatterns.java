package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Identity-equal pattern stand-ins for the fallback unit tests. */
final class TestPatterns {
    private static boolean bootstrapped;

    private TestPatterns() {
    }

    static synchronized void bootstrap() {
        if (!bootstrapped) {
            TestMinecraftBootstrap.initialize();
            bootstrapped = true;
        }
    }

    static IPatternDetails pattern(String name, Item input) {
        return new Pattern(name, AEItemKey.of(input));
    }

    static IPatternDetails pattern(String name) {
        return pattern(name, Items.STICK);
    }

    /** Pattern whose input reports a {@code null} entry among its possible inputs, as aggregates can. */
    static IPatternDetails patternWithNullPossibleInput(String name, Item input) {
        return new Pattern(name, AEItemKey.of(input), true);
    }

    static AggregatePatternMarkerDetails marker(IPatternDetails delegate) {
        return new AggregatePatternMarkerDetails(AEItemKey.of(Items.PAPER), delegate);
    }

    static AggregatePatternMarkerDetails placeholder() {
        return new AggregatePatternMarkerDetails(AEItemKey.of(Items.PAPER), pattern("stand-in"), true);
    }

    private record Input(AEKey key, boolean leadingNull) implements IPatternDetails.IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            GenericStack stack = new GenericStack(key, 1);
            return leadingNull ? new GenericStack[]{null, stack} : new GenericStack[]{stack};
        }

        @Override
        public long getMultiplier() {
            return 1;
        }

        @Override
        public boolean isValid(AEKey input, Level level) {
            return key.equals(input);
        }

        @Override
        public AEKey getRemainingKey(AEKey template) {
            return null;
        }
    }

    private static final class Pattern implements IPatternDetails {
        private final String name;
        private final AEKey input;
        private final boolean leadingNull;

        Pattern(String name, AEKey input) {
            this(name, input, false);
        }

        Pattern(String name, AEKey input, boolean leadingNull) {
            this.name = name;
            this.input = input;
            this.leadingNull = leadingNull;
        }

        @Override
        public AEItemKey getDefinition() {
            return AEItemKey.of(Items.PAPER);
        }

        @Override
        public IInput[] getInputs() {
            return new IInput[]{new Input(input, leadingNull)};
        }

        @Override
        public List<GenericStack> getOutputs() {
            return List.of(new GenericStack(AEItemKey.of(Items.STONE), 1));
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
