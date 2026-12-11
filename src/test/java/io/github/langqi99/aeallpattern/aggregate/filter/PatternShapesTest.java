package io.github.langqi99.aeallpattern.aggregate.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PatternShapesTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private record Input(AEKey key, long amount, long multiplier) implements IPatternDetails.IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            return new GenericStack[]{new GenericStack(key, amount)};
        }

        @Override
        public long getMultiplier() {
            return multiplier;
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

    private static IPatternDetails details(long amount, long multiplier) {
        return new IPatternDetails() {
            @Override
            public AEItemKey getDefinition() {
                return AEItemKey.of(Items.PAPER);
            }

            @Override
            public IInput[] getInputs() {
                return new IInput[]{new Input(AEItemKey.of(Items.IRON_INGOT), amount, multiplier)};
            }

            @Override
            public GenericStack[] getOutputs() {
                return new GenericStack[]{new GenericStack(AEItemKey.of(Items.IRON_BLOCK), 1)};
            }
        };
    }

    private static AggregateRecipe recipe() {
        return new AggregateRecipe("shape-test", new ResourceLocation("aeallpattern", "shape_test"),
                AggregatePatternKind.PROCESSING, List.of(new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)), List.of(),
                List.of(new GenericStack(AEItemKey.of(Items.IRON_BLOCK), 1)), 0, 1, false);
    }

    @Test
    void amountIsStackAmountTimesMultiplier() {
        RecipeShape<AEKey> shape = PatternShapes.of(recipe(), details(3, 3));
        assertEquals(9, shape.inputs().get(0).amount());
    }

    @Test
    void overflowingAmountIsNotAnalysed() {
        assertNull(PatternShapes.of(recipe(), details(Long.MAX_VALUE / 2 + 1, 3)));
    }
}
