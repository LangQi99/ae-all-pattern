package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.RenumberedRecipe;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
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
 * takes the place of the one AE2 read.</p>
 *
 * <p>Recipes can have other ids after the restart, and then no definition is the same. Another pattern
 * that makes the same from the same takes over instead, but only after a while: the right one can be
 * published late, as patterns are expanded across ticks and chunks load later. The search never ends,
 * because the definitions change once more when a player joins and the recipes are scanned again.</p>
 */
public final class RestoredJobPatterns {
    private static final int SEARCH_INTERVAL = 20;
    /** Every how many failed searches in a row, half a minute, other patterns are looked at as well. */
    private static final int SEARCHES_BEFORE_OTHERS = 30;

    private long nextSearch;
    private int failedSearches;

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
        if (gameTime < nextSearch) {
            return;
        }
        nextSearch = gameTime + SEARCH_INTERVAL;
        boolean others = failedSearches > 0 && failedSearches % SEARCHES_BEFORE_OTHERS == 0;
        boolean complete = true;
        for (IPatternDetails task : List.copyOf(tasks.keySet())) {
            if (hasProvider.test(task) || !isVirtual(task)) {
                continue;
            }
            var candidates = craftingFor.apply(task.getPrimaryOutput().what());
            IPatternDetails published = published(task, candidates, AEItemKey::equals, tasks.keySet());
            if (published == null && others) {
                published = published(task, candidates, RenumberedRecipe::isSameCraft, tasks.keySet());
            }
            if (published == null) {
                complete = false;
            } else {
                tasks.put(published, tasks.remove(task));
            }
        }
        failedSearches = complete ? 0 : failedSearches + 1;
    }

    private static boolean isVirtual(IPatternDetails task) {
        return task.getDefinition().getReadOnlyStack().has(ModDataComponents.VIRTUAL_PATTERN_ID.get());
    }

    /** @param taken the patterns of the job: a second task for one of them would replace the first */
    private static @Nullable IPatternDetails published(
            IPatternDetails task,
            Collection<IPatternDetails> candidates,
            BiPredicate<AEItemKey, AEItemKey> same,
            Set<IPatternDetails> taken) {
        ItemStack encoded = task.getDefinition().toStack();
        long multiplier = ModDataComponents.getVirtualPatternMultiplier(encoded);
        ModDataComponents.clearVirtualPatternMultiplier(encoded);
        AEItemKey definition = AEItemKey.of(encoded);
        for (IPatternDetails candidate : candidates) {
            if (!same.test(definition, candidate.getDefinition())) {
                continue;
            }
            IPatternDetails published = multiplied(candidate, multiplier);
            if (published != null && !taken.contains(published)) {
                return published;
            }
        }
        return null;
    }

    /** Only aggregate children can stand for several crafts at once. */
    private static @Nullable IPatternDetails multiplied(IPatternDetails pattern, long multiplier) {
        if (multiplier <= 1) {
            return pattern;
        }
        return pattern instanceof AggregatePatternDetails child
                ? new ScaledAggregatePatternDetails(child, multiplier)
                : null;
    }
}
