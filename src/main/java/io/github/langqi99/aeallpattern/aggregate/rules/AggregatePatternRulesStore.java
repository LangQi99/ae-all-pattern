package io.github.langqi99.aeallpattern.aggregate.rules;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.OptionalInt;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

/**
 * Loads and saves the rules of an aggregate pattern item.
 *
 * <p>Versions before 0.2.11 only read the legacy selection. It is therefore stored next to the rules,
 * with the on/off states they stand for: a player who puts an older JAR back keeps the deselected
 * recipes. A hash of it tells whether such a version changed it in the meantime.</p>
 */
public final class AggregatePatternRulesStore {
    /** The legacy selection repeats ids of the rules; a longer one is left out to keep the item small. */
    public static final int MAX_MIRRORED_IDS = 4096;

    private AggregatePatternRulesStore() {
    }

    /**
     * Returns the reconciled rules of {@code stack} and brings its keys up to date. Without stored
     * rules a legacy selection is migrated. Next to stored rules it only counts when an older
     * version changed it, and then only for the recipes that version switched on or off. It also
     * counts when every recipe is new and only a few were on.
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
        AggregatePatternSelection legacy = ModDataComponents.getAggregatePatternSelection(stack);
        AggregatePatternRules rules;
        if (stored == null) {
            rules = AggregatePatternRules.migrate(legacy, current);
        } else if (changedByOlderVersion(stack, stored, legacy, current)
                || everyRecipeIsNew(stored, legacy, current)) {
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
            clearMirror(stack);
            return;
        }
        if (!rules.equals(ModDataComponents.getAggregatePatternRules(stack))) {
            ModDataComponents.setAggregatePatternRules(stack, rules);
        }
        AggregatePatternSelection mirror = rules.legacySelection(currentIds);
        if (mirror.ids().size() > MAX_MIRRORED_IDS) {
            clearMirror(stack);
            return;
        }
        if (mirror.isAllEnabled()) {
            ModDataComponents.clearAggregatePatternSelection(stack);
        } else if (!mirror.equals(ModDataComponents.getAggregatePatternSelection(stack))) {
            ModDataComponents.setAggregatePatternSelection(stack, mirror);
        }
        OptionalInt hash = OptionalInt.of(hash(mirror));
        if (!hash.equals(ModDataComponents.getAggregatePatternSelectionHash(stack))) {
            ModDataComponents.setAggregatePatternSelectionHash(stack, hash.getAsInt());
        }
    }

    private static void clearMirror(ItemStack stack) {
        ModDataComponents.clearAggregatePatternSelection(stack);
        ModDataComponents.clearAggregatePatternSelectionHash(stack);
    }

    /**
     * Whether an older version changed the legacy selection since {@link #save} wrote it. When that
     * version cannot read the catalog, it switches everything off in a pattern with few recipes on.
     * This does not count while those recipes are still there. Without them it was a rescan, and
     * the older version published nothing.
     */
    private static boolean changedByOlderVersion(ItemStack stack, AggregatePatternRules stored,
            @Nullable AggregatePatternSelection legacy, Collection<String> currentIds) {
        OptionalInt saved = ModDataComponents.getAggregatePatternSelectionHash(stack);
        if (legacy == null || saved.isEmpty() || saved.getAsInt() == hash(legacy)) {
            return false;
        }
        if (!legacy.reconciled(currentIds).isNoneEnabled()) {
            return true;
        }
        AggregatePatternSelection mirror = stored.legacySelection(currentIds);
        return !mirror.inverted() || hash(mirror) != saved.getAsInt();
    }

    /** Without a pin that still fits, a pattern with few recipes on would publish the whole catalog. */
    private static boolean everyRecipeIsNew(
            AggregatePatternRules stored, @Nullable AggregatePatternSelection legacy, Set<String> currentIds) {
        return legacy != null && legacy.inverted() && legacy.ids().stream().noneMatch(currentIds::contains)
                && currentIds.stream().allMatch(id -> stored.manualState(id) == ManualState.FOLLOW);
    }

    /** Stored on items. It does not depend on the order of the ids, because a rescan can change that. */
    private static int hash(AggregatePatternSelection selection) {
        return 31 * selection.ids().stream().sorted().toList().hashCode() + Boolean.hashCode(selection.inverted());
    }
}
