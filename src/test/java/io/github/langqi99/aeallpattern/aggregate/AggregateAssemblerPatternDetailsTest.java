package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregateAssemblerPatternDetailsTest {
    // The inputs come in an array of the pattern's own input type, as AE2's crafting patterns do.
    private static GenericStack oak;
    private static GenericStack birch;

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
        oak = new GenericStack(AEItemKey.of(Items.OAK_LOG), 1);
        birch = new GenericStack(AEItemKey.of(Items.BIRCH_LOG), 1);
    }

    /** AE2 reports a null candidate for an ingredient that lists an empty stack, and then crashes on it. */
    @Test
    void candidatesHaveNoNull() {
        Input listed = new Input(new GenericStack[]{oak, null, birch});
        Input complete = new Input(new GenericStack[]{oak, birch});
        var details = new AggregateAssemblerPatternDetails(
                "id", AEItemKey.of(Items.PAPER), new Assembler(new Input[]{listed, complete}), 1);
        var marker = new AggregatePatternMarkerDetails(AEItemKey.of(Items.PAPER), details);

        for (IPatternDetails pattern : new IPatternDetails[]{details, marker}) {
            IPatternDetails.IInput cleaned = pattern.getInputs()[0];
            assertArrayEquals(new GenericStack[]{oak, birch}, cleaned.getPossibleInputs());
            assertEquals(3, cleaned.getMultiplier());
            assertTrue(cleaned.isValid(birch.what(), null));
            assertFalse(cleaned.isValid(AEItemKey.of(Items.STONE), null));
            assertEquals(AEItemKey.of(Items.BUCKET), cleaned.getRemainingKey(oak.what()));
            assertSame(complete, pattern.getInputs()[1]);
        }
    }

    private record Input(GenericStack[] possible) implements IPatternDetails.IInput {
        @Override
        public GenericStack[] getPossibleInputs() {
            return possible;
        }

        @Override
        public long getMultiplier() {
            return 3;
        }

        @Override
        public boolean isValid(AEKey input, Level level) {
            return input.equals(AEItemKey.of(Items.BIRCH_LOG));
        }

        @Override
        public AEKey getRemainingKey(AEKey template) {
            return AEItemKey.of(Items.BUCKET);
        }
    }

    private static final class Assembler implements IMolecularAssemblerSupportedPattern {
        private final IInput[] inputs;

        Assembler(IInput... inputs) {
            this.inputs = inputs;
        }

        @Override
        public AEItemKey getDefinition() {
            return AEItemKey.of(Items.PAPER);
        }

        @Override
        public IInput[] getInputs() {
            return inputs;
        }

        @Override
        public GenericStack[] getOutputs() {
            return new GenericStack[]{oak};
        }

        @Override
        public ItemStack assemble(Container input, Level level) {
            return ItemStack.EMPTY;
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
            return NonNullList.create();
        }

        @Override
        public boolean isItemValid(int slot, AEItemKey item, Level level) {
            return false;
        }

        @Override
        public boolean isSlotEnabled(int slot) {
            return false;
        }

        @Override
        public void fillCraftingGrid(KeyCounter[] inputHolders, CraftingGridAccessor grid) {
        }
    }
}
