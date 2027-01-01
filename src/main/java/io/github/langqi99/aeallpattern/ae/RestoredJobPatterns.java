package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.RenumberedRecipe;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the patterns of a crafting job again after the server was restarted.
 *
 * <p>AE2 saves a task as the encoded pattern and reads it back with its own classes. Providers publish
 * aggregate children and Pattern Linker recipes as classes of this mod, which never equal AE2's, so the
 * job would find no provider and wait forever. The published pattern therefore takes the place of the one
 * AE2 read.</p>
 *
 * <p>Recipes can have other ids after the restart, and then another pattern may offer the craft instead of
 * the own one. It takes over, but only after a while: the own one can be published late, as patterns are
 * expanded across ticks and chunks load later. Whenever that appears, it gets the task back, so a stand-in
 * that cannot work does not hold up the job. The search never ends, because the patterns change once more
 * when a player joins and the recipes are scanned again.</p>
 */
public final class RestoredJobPatterns {
    private static final int SEARCH_INTERVAL = 20;
    /** Half a minute in ticks. */
    private static final int TIME_FOR_OWN_PATTERN = 600;

    private long nextSearch;
    private Map<IPatternDetails, ?> job = Map.of();
    /** For each task with a stand-in: the pattern it had before. */
    private final Map<IPatternDetails, IPatternDetails> ownPatterns = new HashMap<>();
    /** For each task without a provider: when this was noticed. */
    private final Map<IPatternDetails, Long> missingSince = new HashMap<>();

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
        if (job != tasks) {
            job = tasks;
            ownPatterns.clear();
            missingSince.clear();
        }
        // A finished task leaves the job. A later one with the same pattern must not inherit what was noted for it.
        ownPatterns.keySet().retainAll(tasks.keySet());
        missingSince.keySet().retainAll(tasks.keySet());
        for (IPatternDetails task : List.copyOf(tasks.keySet())) {
            boolean provided = hasProvider.test(task);
            if (provided) {
                missingSince.remove(task);
            }
            IPatternDetails own = ownPatterns.getOrDefault(task, task);
            if (provided && own == task || !isVirtual(task)) {
                continue;
            }
            var candidates = craftingFor.apply(RenumberedRecipe.product(task));
            IPatternDetails next = find(own, candidates, tasks.keySet(), RenumberedRecipe::isSamePattern);
            if (next != null) {
                ownPatterns.remove(task);
            } else if (!provided
                    && gameTime - missingSince.computeIfAbsent(task, missing -> gameTime) >= TIME_FOR_OWN_PATTERN) {
                next = find(own, candidates, tasks.keySet(), RenumberedRecipe::isSameCraft);
                if (next != null) {
                    ownPatterns.remove(task);
                    ownPatterns.put(next, own);
                }
            }
            if (next != null) {
                missingSince.remove(task);
                tasks.put(next, tasks.remove(task));
            }
        }
    }

    private static boolean isVirtual(IPatternDetails task) {
        return task.getDefinition().getReadOnlyStack().has(ModDataComponents.VIRTUAL_PATTERN_ID.get());
    }

    /**
     * The first published pattern that is {@code same} as this one, for as many crafts at once.
     *
     * @param taken the patterns of the job: a second task for one of them would replace the first
     */
    private static @Nullable IPatternDetails find(
            IPatternDetails pattern, Collection<IPatternDetails> candidates, Set<IPatternDetails> taken,
            BiPredicate<IPatternDetails, IPatternDetails> same) {
        long multiplier = ModDataComponents.getVirtualPatternMultiplier(pattern.getDefinition().getReadOnlyStack());
        IPatternDetails single = pattern instanceof ScaledAggregatePatternDetails doubled ? doubled.getOriginal() : pattern;
        for (IPatternDetails candidate : candidates) {
            if (!same.test(single, candidate)) {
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
