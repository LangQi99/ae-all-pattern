package io.github.langqi99.aeallpattern.aggregate.rules;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.item.ItemStack;

/**
 * Loads and saves the rules of an aggregate pattern item.
 *
 * <p>Version 0.2.8 only reads the legacy selection. It is therefore stored next to the rules, with
 * the on/off states they stand for: a player who puts that JAR back keeps the deselected recipes.
 * It drops the rules themselves, so they never stand next to a selection it changed.</p>
 */
public final class AggregatePatternRulesStore {
    /** The legacy selection repeats ids of the rules; a longer one is left out to keep the item small. */
    public static final int MAX_MIRRORED_IDS = 4096;

    private AggregatePatternRulesStore() {
    }

    /**
     * Returns the reconciled rules of {@code stack} and brings its keys up to date. Without stored
     * rules a legacy selection is migrated. Next to stored rules it only counts when every recipe
     * is new and only a few were on.
     *
     * <p>A rules value that cannot be decoded is left untouched (with any legacy key) and loads as
     * empty. Without any current id the catalog is not known: the item stays as it is, stored rules
     * are returned unchanged and a legacy selection waits to be read.</p>
     */
    public static AggregatePatternRules load(ItemStack stack, Collection<String> currentIds) {
        AggregatePatternRules stored = ModDataComponents.getAggregatePatternRules(stack);
        if (stored == null && ModDataComponents.hasAggregatePatternRules(stack)) {
            return AggregatePatternRules.EMPTY;
        }
        if (currentIds.isEmpty()) {
            return stored == null ? AggregatePatternRules.EMPTY : stored;
        }
        // One set for every step below; with a large catalog, building it is what takes the time.
        Set<String> current = currentIds instanceof Set<String> set ? set : new LinkedHashSet<>(currentIds);
        AggregatePatternSelection legacy = stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
        AggregatePatternRules rules;
        if (stored == null) {
            rules = AggregatePatternRules.migrate(legacy, current);
        } else if (everyRecipeIsNew(stored, legacy, current)) {
            rules = stored.withSelection(legacy, current).reconciled(current);
        } else {
            rules = stored.reconciled(current);
        }
        save(stack, rules, current);
        return rules;
    }

    /**
     * Stores reconciled rules together with the legacy selection for older versions, writing only
     * what differs. Empty rules leave no key behind; an unknown catalog changes nothing. The ids
     * have to come in catalog order: older versions list them that way and would rewrite the item.
     */
    public static void save(ItemStack stack, AggregatePatternRules rules, Collection<String> currentIds) {
        if (currentIds.isEmpty()) {
            return;
        }
        if (rules.isEmpty()) {
            ModDataComponents.clearAggregatePatternRules(stack);
            stack.remove(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
            return;
        }
        if (!rules.equals(ModDataComponents.getAggregatePatternRules(stack))) {
            ModDataComponents.setAggregatePatternRules(stack, rules);
        }
        AggregatePatternSelection mirror = rules.legacySelection(currentIds);
        if (mirror.isAllEnabled() || mirror.ids().size() > MAX_MIRRORED_IDS) {
            stack.remove(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
        } else if (!mirror.equals(stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()))) {
            stack.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), mirror);
        }
    }

    /** Without a pin that still fits, a pattern with few recipes on would publish the whole catalog. */
    private static boolean everyRecipeIsNew(
            AggregatePatternRules stored, @Nullable AggregatePatternSelection legacy, Set<String> currentIds) {
        return legacy != null && legacy.inverted() && legacy.ids().stream().noneMatch(currentIds::contains)
                && currentIds.stream().allMatch(id -> stored.manualState(id) == ManualState.FOLLOW);
    }
}
