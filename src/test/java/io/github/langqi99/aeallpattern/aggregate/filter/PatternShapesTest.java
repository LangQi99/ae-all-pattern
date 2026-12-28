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
            public List<GenericStack> getOutputs() {
                return List.of(new GenericStack(AEItemKey.of(Items.IRON_BLOCK), 1));
            }
        };
    }

    private static AggregateRecipe recipe() {
        return new AggregateRecipe("shape-test", ResourceLocation.fromNamespaceAndPath("aeallpattern", "shape_test"),
                AggregatePatternKind.PROCESSING, List.of(new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)), List.of(),
                List.of(new GenericStack(AEItemKey.of(Items.IRON_BLOCK), 1)), 0, 1, false);
    }

    @Test
    void nullPossibleInputIsSkippedInShape() {
        var nullLeading = new IPatternDetails() {
            @Override
            public AEItemKey getDefinition() {
                return AEItemKey.of(Items.PAPER);
            }

            @Override
            public IInput[] getInputs() {
                IInput input = new IInput() {
                    @Override
                    public GenericStack[] getPossibleInputs() {
                        return new GenericStack[]{null, new GenericStack(AEItemKey.of(Items.IRON_INGOT), 2)};
                    }

                    @Override
                    public long getMultiplier() {
                        return 1;
                    }

                    @Override
                    public boolean isValid(AEKey input, Level level) {
                        return false;
                    }

                    @Override
                    public AEKey getRemainingKey(AEKey template) {
                        return null;
                    }
                };
                return new IInput[]{input};
            }

            @Override
            public List<GenericStack> getOutputs() {
                return List.of(new GenericStack(AEItemKey.of(Items.IRON_BLOCK), 1));
            }
        };

        RecipeShape<AEKey> shape = PatternShapes.of(recipe(), nullLeading);
        assertEquals(2, shape.inputs().getFirst().amount());
        assertEquals(java.util.Set.of(AEItemKey.of(Items.IRON_INGOT)), shape.inputs().getFirst().alternatives());
    }

    @Test
    void amountIsStackAmountTimesMultiplier() {
        RecipeShape<AEKey> shape = PatternShapes.of(recipe(), details(3, 3));
        assertEquals(9, shape.inputs().getFirst().amount());
    }

    @Test
    void overflowingAmountIsNotAnalysed() {
        assertNull(PatternShapes.of(recipe(), details(Long.MAX_VALUE / 2 + 1, 3)));
    }
}
