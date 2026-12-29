package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the patterns of a crafting job again after the server was restarted.
 *
 * <p>AE2 saves a task as the encoded pattern and reads it back with its own classes. Providers publish
 * aggregate children and Pattern Linker recipes as classes of this mod, which never equal AE2's, so the
 * job would find no provider and wait forever. The published pattern with the same definition therefore
 * takes the place of the one AE2 read. Providers publish some ticks after the job was loaded, and much
 * later when their chunk loads later, so the search repeats until every pattern is found.</p>
 */
public final class RestoredJobPatterns {
    private static final int SEARCH_INTERVAL = 20;

    /** The tasks that need no search any more. Every job has a map of its own. */
    private @Nullable Map<IPatternDetails, ?> settled;
    private long nextSearch;

    /** Must run while nothing iterates over {@code tasks}. */
    public <T> void restore(Map<IPatternDetails, T> tasks, CraftingService network, long gameTime) {
        restore(tasks, network::getCraftingFor,
                pattern -> network.getProviders(pattern).iterator().hasNext(), gameTime);
    }

    <T> void restore(
            Map<IPatternDetails, T> tasks,
            Function<AEKey, Collection<IPatternDetails>> craftingFor,
            Predicate<IPatternDetails> hasProvider,
            long gameTime) {
        if (tasks == settled || gameTime < nextSearch) {
            return;
        }
        boolean complete = true;
        for (IPatternDetails task : List.copyOf(tasks.keySet())) {
            if (!isVirtual(task) || hasProvider.test(task)) {
                continue;
            }
            IPatternDetails published = published(task, craftingFor);
            if (published == null) {
                complete = false;
            } else {
                tasks.put(published, tasks.remove(task));
            }
        }
        if (complete) {
            settled = tasks;
        } else {
            nextSearch = gameTime + SEARCH_INTERVAL;
        }
    }

    private static boolean isVirtual(IPatternDetails task) {
        return task.getDefinition().getReadOnlyStack().has(ModDataComponents.VIRTUAL_PATTERN_ID.get());
    }

    private static @Nullable IPatternDetails published(
            IPatternDetails task, Function<AEKey, Collection<IPatternDetails>> craftingFor) {
        ItemStack encoded = task.getDefinition().toStack();
        long multiplier = ModDataComponents.getVirtualPatternMultiplier(encoded);
        ModDataComponents.clearVirtualPatternMultiplier(encoded);
        AEItemKey definition = AEItemKey.of(encoded);
        for (IPatternDetails candidate : craftingFor.apply(task.getPrimaryOutput().what())) {
            if (definition.equals(candidate.getDefinition())) {
                return multiplier > 1 && candidate instanceof AggregatePatternDetails child
                        ? new ScaledAggregatePatternDetails(child, multiplier)
                        : candidate;
            }
        }
        return null;
    }
}
