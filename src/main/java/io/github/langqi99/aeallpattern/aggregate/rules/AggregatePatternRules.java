package io.github.langqi99.aeallpattern.aggregate.rules;

import appeng.api.stacks.AEItemKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;

/**
 * Rules, manual tile states, per-recipe options and ingredient choices of one aggregate pattern.
 *
 * <p>{@code manual} maps recipe id to {@code true} (forced on) or {@code false} (forced off).
 * {@code baselineOff} holds {@link String#hashCode()} values of recipes that migrating an inverted
 * legacy selection forced off; it keeps such migrations small (one int per recipe instead of its
 * id). The effective state of an id is its {@code manual} entry, else forced off when its hash is
 * in {@code baselineOff}, else it follows the rules. All collections are immutable copies.</p>
 */
public record AggregatePatternRules(
        List<RecipeRule> rules,
        Map<String, Boolean> manual,
        Map<String, OptionOverrides> recipeOptions,
        Set<Integer> baselineOff,
        IngredientChoices ingredients) {
    public static final int MAX_RULES = 32;
    public static final int MAX_ID_LENGTH = AggregatePatternSelection.MAX_ID_LENGTH;

    public static final AggregatePatternRules EMPTY =
            new AggregatePatternRules(List.of(), Map.of(), Map.of(), Set.of());

    private record OptionsEntry(String id, OptionOverrides overrides) {
    }

    private static final Codec<OptionsEntry> OPTIONS_ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(OptionsEntry::id),
            OptionOverrides.CODEC.fieldOf("overrides").forGetter(OptionsEntry::overrides)
    ).apply(instance, OptionsEntry::new));

    private record ChoiceEntry(String id, List<CompoundTag> items) {
    }

    private static final Codec<ChoiceEntry> CHOICE_ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(ChoiceEntry::id),
            CompoundTag.CODEC.listOf().fieldOf("items").forGetter(ChoiceEntry::items)
    ).apply(instance, ChoiceEntry::new));

    /** Stored as an NBT int array. */
    private static final Codec<int[]> INT_ARRAY_CODEC =
            Codec.INT_STREAM.xmap(stream -> stream.toArray(), Arrays::stream);

    private record Raw(List<RecipeRule> rules, List<String> forcedOn, List<String> forcedOff,
            int[] baselineOff, List<OptionsEntry> options,
            List<CompoundTag> ingredients, List<ChoiceEntry> recipeIngredients) {
    }

    /** Decoding rejects invalid data with an error result instead of throwing. */
    public static final Codec<AggregatePatternRules> CODEC = RecordCodecBuilder.<Raw>create(instance -> instance.group(
            StrictFields.optional(RecipeRule.CODEC.listOf(), "rules", List.of()).forGetter(Raw::rules),
            StrictFields.optional(Codec.STRING.listOf(), "forced_on", List.of()).forGetter(Raw::forcedOn),
            StrictFields.optional(Codec.STRING.listOf(), "forced_off", List.of()).forGetter(Raw::forcedOff),
            StrictFields.optional(INT_ARRAY_CODEC, "baseline_off", new int[0]).forGetter(Raw::baselineOff),
            StrictFields.optional(OPTIONS_ENTRY_CODEC.listOf(), "recipe_options", List.of()).forGetter(Raw::options),
            StrictFields.optional(CompoundTag.CODEC.listOf(), "ingredients", List.of()).forGetter(Raw::ingredients),
            StrictFields.optional(CHOICE_ENTRY_CODEC.listOf(), "recipe_ingredients", List.of())
                    .forGetter(Raw::recipeIngredients)
    ).apply(instance, Raw::new)).flatXmap(
            raw -> {
                try {
                    Map<String, Boolean> manual = new LinkedHashMap<>();
                    raw.forcedOn.forEach(id -> manual.put(id, true));
                    raw.forcedOff.forEach(id -> manual.put(id, false));
                    Set<Integer> baseline = new HashSet<>();
                    Arrays.stream(raw.baselineOff).forEach(baseline::add);
                    Map<String, OptionOverrides> options = new LinkedHashMap<>();
                    raw.options.forEach(entry -> options.put(entry.id, entry.overrides));
                    Map<String, List<AEItemKey>> byRecipe = new LinkedHashMap<>();
                    raw.recipeIngredients.forEach(entry -> byRecipe.put(entry.id, keys(entry.items)));
                    IngredientChoices ingredients = new IngredientChoices(keys(raw.ingredients), byRecipe);
                    return DataResult.success(
                            new AggregatePatternRules(raw.rules, manual, options, baseline, ingredients));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(error::getMessage);
                }
            },
            rules -> {
                List<String> forcedOn = new ArrayList<>();
                List<String> forcedOff = new ArrayList<>();
                rules.manual.forEach((id, on) -> (on ? forcedOn : forcedOff).add(id));
                // Sorted, so equal values always encode to equal tags.
                int[] baseline = rules.baselineOff.stream().mapToInt(Integer::intValue).sorted().toArray();
                List<OptionsEntry> options = new ArrayList<>();
                rules.recipeOptions.forEach((id, overrides) -> options.add(new OptionsEntry(id, overrides)));
                List<ChoiceEntry> recipeIngredients = new ArrayList<>();
                rules.ingredients.byRecipe()
                        .forEach((id, items) -> recipeIngredients.add(new ChoiceEntry(id, tags(items))));
                return DataResult.success(new Raw(rules.rules, forcedOn, forcedOff, baseline, options,
                        tags(rules.ingredients.everywhere()), recipeIngredients));
            });

    /** Skips items of mods that are gone, so the rest of the value stays usable. */
    private static List<AEItemKey> keys(List<CompoundTag> tags) {
        return tags.stream().map(AEItemKey::fromTag).filter(Objects::nonNull).toList();
    }

    private static List<CompoundTag> tags(List<AEItemKey> keys) {
        return keys.stream().map(AEItemKey::toTag).toList();
    }

    /** Rules without a migration baseline and without ingredient choices. */
    public AggregatePatternRules(
            List<RecipeRule> rules, Map<String, Boolean> manual, Map<String, OptionOverrides> recipeOptions) {
        this(rules, manual, recipeOptions, Set.of());
    }

    /** Rules without ingredient choices. */
    public AggregatePatternRules(List<RecipeRule> rules, Map<String, Boolean> manual,
            Map<String, OptionOverrides> recipeOptions, Set<Integer> baselineOff) {
        this(rules, manual, recipeOptions, baselineOff, IngredientChoices.EMPTY);
    }

    public AggregatePatternRules {
        rules = rules == null ? List.of() : List.copyOf(rules);
        if (rules.size() > MAX_RULES) {
            throw new IllegalArgumentException("aggregate pattern rules exceed " + MAX_RULES);
        }
        manual = immutableCopy(manual);
        recipeOptions = immutableCopy(recipeOptions);
        recipeOptions.values().forEach(overrides -> {
            if (overrides == null) {
                throw new IllegalArgumentException("null recipe options");
            }
        });
        baselineOff = baselineOff == null || baselineOff.isEmpty() ? Set.of() : Set.copyOf(baselineOff);
        ingredients = ingredients == null ? IngredientChoices.EMPTY : ingredients;
    }

    private static <V> Map<String, V> immutableCopy(@Nullable Map<String, V> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, V> copy = new LinkedHashMap<>(source.size());
        for (Map.Entry<String, V> entry : source.entrySet()) {
            requireValidId(entry.getKey());
            copy.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(copy);
    }

    static void requireValidId(@Nullable String id) {
        if (!isValidId(id)) {
            throw new IllegalArgumentException("invalid aggregate pattern rules id");
        }
    }

    private static boolean isValidId(@Nullable String id) {
        return id != null && !id.isBlank() && id.length() <= MAX_ID_LENGTH;
    }

    public boolean isEmpty() {
        return rules.isEmpty() && manual.isEmpty() && recipeOptions.isEmpty() && baselineOff.isEmpty()
                && ingredients.isEmpty();
    }

    /** True when evaluation needs more than manual states: any rule or per-recipe option exists. */
    public boolean hasRulesOrOptions() {
        return !rules.isEmpty() || !recipeOptions.isEmpty();
    }

    /** Effective manual state: the explicit entry, else the migration baseline, else FOLLOW. */
    public ManualState manualState(String id) {
        Boolean on = manual.get(id);
        if (on != null) {
            return on ? ManualState.FORCED_ON : ManualState.FORCED_OFF;
        }
        return id != null && baselineOff.contains(id.hashCode()) ? ManualState.FORCED_OFF : ManualState.FOLLOW;
    }

    /** How many recipes the manual states and the baseline switch off, without rules and options. */
    public int switchedOffCount() {
        int off = baselineOff.size();
        for (Map.Entry<String, Boolean> pin : manual.entrySet()) {
            boolean baselined = baselineOff.contains(pin.getKey().hashCode());
            if (pin.getValue() && baselined) {
                off--;
            } else if (!pin.getValue() && !baselined) {
                off++;
            }
        }
        return off;
    }

    /** Sets the effective manual state; FOLLOW for a baselined id drops its baseline hash. */
    public AggregatePatternRules withManual(String id, ManualState state) {
        requireValidId(id);
        if (manualState(id) == state) {
            return this;
        }
        boolean baselined = baselineOff.contains(id.hashCode());
        Map<String, Boolean> updated = new LinkedHashMap<>(manual);
        updated.remove(id);
        Set<Integer> baseline = baselineOff;
        switch (state) {
            case FOLLOW -> {
                if (baselined) {
                    baseline = new HashSet<>(baselineOff);
                    baseline.remove(id.hashCode());
                }
            }
            case FORCED_ON -> updated.put(id, true);
            case FORCED_OFF -> {
                if (!baselined) {
                    updated.put(id, false);
                }
            }
        }
        return new AggregatePatternRules(rules, updated, recipeOptions, baseline, ingredients);
    }

    /** Returns every id in {@code ids} to FOLLOW, dropping explicit entries and baseline hashes. */
    public AggregatePatternRules withoutManual(Collection<String> ids) {
        if (manual.isEmpty() && baselineOff.isEmpty()) {
            return this;
        }
        Set<String> removed = ids instanceof Set<String> set ? set : new HashSet<>(ids);
        Map<String, Boolean> updated = new LinkedHashMap<>(manual);
        boolean changed = updated.keySet().removeAll(removed);
        Set<Integer> baseline = baselineOff;
        if (!baselineOff.isEmpty()) {
            Set<Integer> hashes = new HashSet<>(removed.size() * 2);
            for (String id : removed) {
                if (id != null) {
                    hashes.add(id.hashCode());
                }
            }
            Set<Integer> kept = new HashSet<>(baselineOff);
            if (kept.removeAll(hashes)) {
                baseline = kept;
                changed = true;
            }
        }
        return changed ? new AggregatePatternRules(rules, updated, recipeOptions, baseline, ingredients) : this;
    }

    public AggregatePatternRules withoutAllManual() {
        return manual.isEmpty() && baselineOff.isEmpty()
                ? this
                : new AggregatePatternRules(rules, Map.of(), recipeOptions, Set.of(), ingredients);
    }

    /** Appends a rule; returns this unchanged when the list already holds {@link #MAX_RULES}. */
    public AggregatePatternRules withRuleAdded(RecipeRule rule) {
        if (rules.size() >= MAX_RULES) {
            return this;
        }
        List<RecipeRule> updated = new ArrayList<>(rules);
        updated.add(rule);
        return withRules(updated);
    }

    public AggregatePatternRules withRuleReplaced(int index, RecipeRule rule) {
        if (index < 0 || index >= rules.size()) {
            return this;
        }
        List<RecipeRule> updated = new ArrayList<>(rules);
        updated.set(index, rule);
        return withRules(updated);
    }

    public AggregatePatternRules withRuleRemoved(int index) {
        if (index < 0 || index >= rules.size()) {
            return this;
        }
        List<RecipeRule> updated = new ArrayList<>(rules);
        updated.remove(index);
        return withRules(updated);
    }

    /** Moves a rule by {@code delta} positions; out-of-range moves leave the rules unchanged. */
    public AggregatePatternRules withRuleMoved(int index, int delta) {
        int target = index + delta;
        if (delta == 0 || index < 0 || index >= rules.size() || target < 0 || target >= rules.size()) {
            return this;
        }
        List<RecipeRule> updated = new ArrayList<>(rules);
        updated.add(target, updated.remove(index));
        return withRules(updated);
    }

    private AggregatePatternRules withRules(List<RecipeRule> updated) {
        return new AggregatePatternRules(updated, manual, recipeOptions, baselineOff, ingredients);
    }

    /** Sets the per-recipe options; empty options remove the entry. */
    public AggregatePatternRules withRecipeOptions(String id, OptionOverrides overrides) {
        requireValidId(id);
        if (overrides.equals(recipeOptions.getOrDefault(id, OptionOverrides.NONE))) {
            return this;
        }
        Map<String, OptionOverrides> updated = new LinkedHashMap<>(recipeOptions);
        if (overrides.isEmpty()) {
            updated.remove(id);
        } else {
            updated.put(id, overrides);
        }
        return new AggregatePatternRules(rules, manual, updated, baselineOff, ingredients);
    }

    public AggregatePatternRules withIngredients(IngredientChoices choices) {
        return ingredients.equals(choices)
                ? this
                : new AggregatePatternRules(rules, manual, recipeOptions, baselineOff, choices);
    }

    /**
     * Drops manual states, per-recipe options, ingredient choices and baseline hashes of recipe ids
     * that are no longer present; returns this when nothing was dropped.
     *
     * <p>No id at all means that the catalog is not known, for example after a pack update made one
     * recipe unreadable, so nothing is dropped: the rescan that follows finds the settings again.</p>
     */
    public AggregatePatternRules reconciled(Collection<String> currentIds) {
        if (currentIds.isEmpty()) {
            return this;
        }
        Collection<String> current = currentIds instanceof Set<?> ? currentIds : new HashSet<>(currentIds);
        Map<String, Boolean> keptManual = new LinkedHashMap<>(manual);
        Map<String, OptionOverrides> keptOptions = new LinkedHashMap<>(recipeOptions);
        boolean changed = keptManual.keySet().retainAll(current);
        changed |= keptOptions.keySet().retainAll(current);
        IngredientChoices keptIngredients = ingredients.reconciled(current);
        changed |= keptIngredients != ingredients;
        Set<Integer> keptBaseline = baselineOff;
        if (!baselineOff.isEmpty()) {
            Set<Integer> currentHashes = new HashSet<>(current.size() * 2);
            for (String id : current) {
                if (id != null) {
                    currentHashes.add(id.hashCode());
                }
            }
            if (!currentHashes.containsAll(baselineOff)) {
                keptBaseline = new HashSet<>(baselineOff);
                keptBaseline.retainAll(currentHashes);
                changed = true;
            }
        }
        return changed
                ? new AggregatePatternRules(rules, keptManual, keptOptions, keptBaseline, keptIngredients)
                : this;
    }

    /**
     * Converts a legacy selection to manual states using the current catalog. A non-inverted
     * selection forces its disabled recipes off by id. An inverted selection forces its enabled
     * recipes on by id and every other current recipe off through the hash baseline. A missing or
     * all-enabled selection yields {@link #EMPTY}; ids outside {@code currentIds} are ignored and
     * therefore follow the rules once they appear.
     */
    public static AggregatePatternRules migrate(@Nullable AggregatePatternSelection old, Collection<String> currentIds) {
        if (old == null || old.isAllEnabled()) {
            return EMPTY;
        }
        Set<String> listed = new HashSet<>(old.ids());
        Map<String, Boolean> manual = new LinkedHashMap<>();
        Set<Integer> baseline = new HashSet<>();
        for (String id : new LinkedHashSet<>(currentIds)) {
            if (!isValidId(id)) {
                continue;
            }
            boolean enabled = old.inverted() == listed.contains(id);
            if (!old.inverted()) {
                if (!enabled) {
                    manual.put(id, false);
                }
            } else if (enabled) {
                manual.put(id, true);
            } else {
                baseline.add(id.hashCode());
            }
        }
        return new AggregatePatternRules(List.of(), manual, Map.of(), baseline);
    }

    /**
     * Takes over the on/off states of a legacy selection that an older version changed: a recipe it
     * switched off is forced off, one it switched on follows the rules again. Every other state
     * stays, as do rules, options and ingredient choices; returns this when no state differs.
     *
     * <p>An older version forgets which recipes are off when it cannot read the catalog once. So if
     * it has more of the recipes that are forced off here on than off, its list was lost, and none
     * of them is switched on.</p>
     *
     * <p>Like {@link #migrate}, an inverted selection switches recipes off through the hash
     * baseline, because that can be almost the whole catalog.</p>
     */
    public AggregatePatternRules withSelection(AggregatePatternSelection selection, Collection<String> currentIds) {
        Set<String> listed = new HashSet<>(selection.ids());
        // A baseline hash also switches off an enabled recipe that shares it; those need a pin by id.
        Set<Integer> listedHashes = new HashSet<>();
        listed.forEach(id -> listedHashes.add(id.hashCode()));
        Map<String, Boolean> updated = new LinkedHashMap<>(manual);
        Set<Integer> baseline = new HashSet<>(baselineOff);
        List<String> switchedOn = new ArrayList<>();
        int offInBoth = 0;
        boolean changed = false;
        for (String id : currentIds) {
            if (!isValidId(id)) {
                continue;
            }
            boolean on = selection.inverted() == listed.contains(id);
            if (manualState(id) == ManualState.FORCED_OFF) {
                if (on) {
                    switchedOn.add(id);
                } else {
                    offInBoth++;
                }
            } else if (!on) {
                changed = true;
                updated.remove(id);
                if (selection.inverted() && !listedHashes.contains(id.hashCode())) {
                    baseline.add(id.hashCode());
                } else {
                    updated.put(id, false);
                }
            }
        }
        if (!switchedOn.isEmpty() && switchedOn.size() <= offInBoth) {
            changed = true;
            for (String id : switchedOn) {
                updated.remove(id);
                baseline.remove(id.hashCode());
            }
        }
        return changed ? new AggregatePatternRules(rules, updated, recipeOptions, baseline, ingredients) : this;
    }

    /**
     * The legacy selection the effective manual states alone represent over {@code currentIds},
     * reconciled. Forced-off recipes are disabled; forced-on and following recipes are enabled.
     * Older versions read it from the item, and it keeps the virtual ids of migrated patterns
     * identical, so its result must not change. Storage mode is inverted when a
     * migration baseline or any forced-on state exists, which is what {@link #migrate} produces
     * from an inverted selection, so that equal-cost ties reconcile exactly as the original
     * selection did.
     */
    public AggregatePatternSelection legacySelection(Collection<String> currentIds) {
        Collection<String> current = currentIds instanceof Set<?> ? currentIds : new LinkedHashSet<>(currentIds);
        boolean inverted = !baselineOff.isEmpty();
        List<String> enabled = new ArrayList<>();
        List<String> disabled = new ArrayList<>();
        for (String id : current) {
            if (!isValidId(id)) {
                continue;
            }
            ManualState state = manualState(id);
            if (state == ManualState.FORCED_OFF) {
                disabled.add(id);
            } else {
                enabled.add(id);
                inverted |= state == ManualState.FORCED_ON;
            }
        }
        // The same choice as AggregatePatternSelection.reconciled, without a second pass over a large catalog.
        if (enabled.size() != disabled.size()) {
            inverted = enabled.size() < disabled.size();
        }
        return new AggregatePatternSelection(inverted, inverted ? enabled : disabled);
    }
}
