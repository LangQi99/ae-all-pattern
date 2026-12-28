package io.github.langqi99.aeallpattern.compat;

import appeng.api.inventories.InternalInventory;
import appeng.util.inv.filter.IAEItemFilter;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import net.minecraft.world.item.ItemStack;

/**
 * Wraps an addon's pattern slot filter (e.g. MEGA Cells' "processing pattern only" filter) so aggregate
 * pattern items are additionally accepted. Every other stack, and extraction, stays with the delegate.
 */
public final class AggregateAcceptingSlotFilter implements IAEItemFilter {
    private final IAEItemFilter delegate;

    public AggregateAcceptingSlotFilter(IAEItemFilter delegate) {
        this.delegate = delegate;
    }

    @Override
    public boolean allowInsert(InternalInventory inventory, int slot, ItemStack stack) {
        return stack.has(ModDataComponents.AGGREGATE_PATTERN.get()) || delegate.allowInsert(inventory, slot, stack);
    }

    @Override
    public boolean allowExtract(InternalInventory inventory, int slot, int amount) {
        return delegate.allowExtract(inventory, slot, amount);
    }
}
