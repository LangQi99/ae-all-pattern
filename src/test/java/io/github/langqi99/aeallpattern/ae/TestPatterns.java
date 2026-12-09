package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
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

    static AggregatePatternMarkerDetails marker(IPatternDetails delegate) {
        return new AggregatePatternMarkerDetails(AEItemKey.of(Items.PAPER), delegate);
    }

    static AggregatePatternMarkerDetails placeholder() {
        return new AggregatePatternMarkerDetails(AEItemKey.of(Items.PAPER), pattern("stand-in"), true);
    }

    private record Input(AEKey key) implements IPatternDetails.IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            return new GenericStack[]{new GenericStack(key, 1)};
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

        Pattern(String name, AEKey input) {
            this.name = name;
            this.input = input;
        }

        @Override
        public AEItemKey getDefinition() {
            return AEItemKey.of(Items.PAPER);
        }

        @Override
        public IInput[] getInputs() {
            return new IInput[]{new Input(input)};
        }

        @Override
        public GenericStack[] getOutputs() {
            return new GenericStack[]{new GenericStack(AEItemKey.of(Items.STONE), 1)};
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
