package io.github.langqi99.aeallpattern.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.inventories.InternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregateAcceptingSlotFilterTest {
    private static final InternalInventory INV = InternalInventory.empty();
    /** Stand-in for MEGA's AEItemDefinitionFilter(PROCESSING_PATTERN): accepts paper only. */
    private static final IAEItemFilter PAPER_ONLY = new IAEItemFilter() {
        @Override
        public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return stack.is(Items.PAPER);
        }

        @Override
        public boolean allowExtract(InternalInventory inv, int slot, int amount) {
            return false;
        }
    };

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static ItemStack aggregate() {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(ModDataComponents.AGGREGATE_PATTERN.get(), new AggregatePatternRef(
                UUID.randomUUID(), ResourceLocation.withDefaultNamespace("crafting_table")));
        return stack;
    }

    @Test
    void acceptsAggregateRejectedByDelegate() {
        IAEItemFilter filter = new AggregateAcceptingSlotFilter(PAPER_ONLY);
        assertTrue(filter.allowInsert(INV, 0, aggregate()));
    }

    @Test
    void keepsDelegateDecisionForOtherStacks() {
        IAEItemFilter filter = new AggregateAcceptingSlotFilter(PAPER_ONLY);
        assertTrue(filter.allowInsert(INV, 0, new ItemStack(Items.PAPER)));
        assertFalse(filter.allowInsert(INV, 0, new ItemStack(Items.STICK)));
    }

    @Test
    void extractionStaysWithDelegate() {
        IAEItemFilter filter = new AggregateAcceptingSlotFilter(PAPER_ONLY);
        assertEquals(false, filter.allowExtract(INV, 0, 1));
    }
}
