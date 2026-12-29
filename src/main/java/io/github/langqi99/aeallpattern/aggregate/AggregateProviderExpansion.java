package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Shared helper for addon pattern providers that build their published list by calling
 * {@code PatternDetailsHelper.decodePattern} once per slot.
 *
 * <p>Such hosts only ever see the single marker the aggregate decoder returns, so an aggregate
 * holding thousands of children looks like a one-recipe pattern to them. Hosts inject this helper
 * right before they publish their list so every child gets added as well.</p>
 *
 * <p>Expansion goes through the scheduled path: a cold aggregate is spread across ticks and the
 * host's refresh runs again once the complete list is ready. Callers pass their refresh callback
 * on every run, re-runs included (completion callback, post-reload provider refresh): a re-run
 * that meets a cold cache, e.g. after a recipe reload, must still be refreshed once that new
 * expansion completes. The completion re-run does not reschedule: callbacks only fire later
 * from the server tick, after the result is cached, and a cached (complete) result, empty or
 * not, never registers one.</p>
 */
public final class AggregateProviderExpansion {
    private AggregateProviderExpansion() {
    }

    /**
     * Publishes every child of every aggregate pattern held in {@code inventory}.
     *
     * @param onCompletion re-runs the host refresh when a cold expansion finishes; pass it on
     *                     re-runs too (see the class comment)
     * @param sink         receives every expanded child
     * @return {@code true} when the aggregate is still expanding (the list is incomplete)
     */
    public static boolean expandSlots(InternalInventory inventory,
                                      Level level,
                                      Runnable onCompletion,
                                      Consumer<IPatternDetails> sink) {
        if (inventory == null || level == null) {
            return false;
        }
        boolean pending = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty() || !stack.has(ModDataComponents.AGGREGATE_PATTERN.get())) {
                continue;
            }
            List<IPatternDetails> expanded =
                    AggregatePatternExpander.expandScheduled(stack, level, onCompletion);
            if (expanded.isEmpty()) {
                pending = true;
            }
            for (IPatternDetails pattern : expanded) {
                sink.accept(pattern);
            }
        }
        return pending;
    }
}
