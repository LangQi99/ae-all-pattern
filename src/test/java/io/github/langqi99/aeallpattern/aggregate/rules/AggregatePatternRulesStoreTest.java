package io.github.langqi99.aeallpattern.aggregate.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Players swap the JAR in both directions: the on/off states have to survive on the item. */
class AggregatePatternRulesStoreTest {
    private static final String RULES = "aggregate_pattern_rules";
    private static final String OLD_SELECTION = "aggregate_pattern_selection";
    private static final Set<String> ALL_KEYS = Set.of(RULES, OLD_SELECTION);

    private static final List<String> IDS = List.of("a", "b", "c", "d", "e", "f", "g", "h");
    private static final RecipeRule EXCLUDE =
            new RecipeRule("@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE);

    /** Everything a pattern can hold: a is forced on, b and c are off. */
    private static AggregatePatternRules settings;

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
        AEItemKey birch = AEItemKey.of(Items.BIRCH_PLANKS);
        settings = AggregatePatternRules.EMPTY
                .withRuleAdded(EXCLUDE)
                .withManual("a", ManualState.FORCED_ON)
                .withManual("b", ManualState.FORCED_OFF)
                .withManual("c", ManualState.FORCED_OFF)
                .withRecipeOptions("b", OptionOverrides.NONE.with(3, true))
                .withIngredients(new IngredientChoices(List.of(birch), Map.of("d", List.of(birch))));
    }

    private static AggregatePatternSelection off(String... ids) {
        return new AggregatePatternSelection(false, List.of(ids));
    }

    private static AggregatePatternSelection onlyOn(String... ids) {
        return new AggregatePatternSelection(true, List.of(ids));
    }

    /** An item as a version before 0.2.11 leaves it. */
    private static ItemStack oldItem(AggregatePatternSelection selection) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), selection);
        return stack;
    }

    /** An item as the first betas of 0.2.11 leave it: rules, but no old key. */
    private static ItemStack betaItem(AggregatePatternRules rules) {
        ItemStack stack = new ItemStack(Items.PAPER);
        ModDataComponents.setAggregatePatternRules(stack, rules);
        return stack;
    }

    /** An item this version has loaded. */
    private static ItemStack currentItem(AggregatePatternRules rules) {
        ItemStack stack = betaItem(rules);
        AggregatePatternRulesStore.load(stack, IDS);
        return stack;
    }

    /** The mod's components on the item, by name. */
    private static Set<String> keys(ItemStack stack) {
        return Stream.of(ModDataComponents.AGGREGATE_PATTERN_RULES.get(),
                        ModDataComponents.AGGREGATE_PATTERN_SELECTION.get())
                .filter(stack::has)
                .map(type -> BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type).getPath())
                .collect(Collectors.toSet());
    }

    /** Version 0.2.8 does this on every expansion; it drops the rules component, which it does not know. */
    private static AggregatePatternSelection oldVersionLoads(ItemStack stack, List<String> currentIds) {
        ModDataComponents.clearAggregatePatternRules(stack);
        AggregatePatternSelection stored = stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
        if (stored == null) {
            return AggregatePatternSelection.ALL_ENABLED;
        }
        AggregatePatternSelection reconciled = stored.reconciled(currentIds);
        if (!reconciled.equals(stored)) {
            oldVersionStores(stack, reconciled);
        }
        return reconciled;
    }

    private static void oldVersionStores(ItemStack stack, AggregatePatternSelection selection) {
        if (selection.isAllEnabled()) {
            stack.remove(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
        } else {
            stack.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), selection);
        }
    }

    private static List<String> onInOldVersion(ItemStack stack, List<String> currentIds) {
        AggregatePatternSelection selection = oldVersionLoads(stack.copy(), currentIds);
        return currentIds.stream().filter(selection::isEnabled).toList();
    }

    private static void assertSameItem(ItemStack expected, ItemStack actual, String message) {
        assertEquals(expected.getComponentsPatch(), actual.getComponentsPatch(), message);
    }

    private static List<String> on(AggregatePatternRules rules, List<String> currentIds) {
        return currentIds.stream().filter(id -> rules.manualState(id) != ManualState.FORCED_OFF).toList();
    }

    /** The old key holds {@code expected}, or is absent when that switches everything on. */
    private static void assertMirror(AggregatePatternSelection expected, ItemStack stack, String message) {
        assertEquals(!expected.isAllEnabled(), stack.has(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()),
                message + ": old key present");
        assertEquals(expected.isAllEnabled() ? null : expected,
                stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()), message + ": old key");
    }

    @Test
    void migrationKeepsTheOldKeyForOlderVersions() {
        for (AggregatePatternSelection old : List.of(off("b", "d"), onlyOn("b", "d"),
                off("d", "gone", "b"), onlyOn("d", "gone", "b"), AggregatePatternSelection.NONE_ENABLED)) {
            ItemStack stack = oldItem(old);
            List<String> onBefore = onInOldVersion(stack, IDS);

            AggregatePatternRules rules = AggregatePatternRulesStore.load(stack, IDS);
            assertEquals(AggregatePatternRules.migrate(old, IDS), rules, "rules of " + old);
            assertEquals(rules, ModDataComponents.getAggregatePatternRules(stack), "stored rules of " + old);
            assertMirror(old.reconciled(IDS), stack, "migration of " + old);

            AggregatePatternSelection mirrored = stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());
            oldVersionLoads(stack, IDS);
            assertEquals(mirrored, stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()),
                    "an old version rewrites " + old);
            assertEquals(onBefore, onInOldVersion(stack, IDS), "states after the migration of " + old);
        }
    }

    @Test
    void anItemOfAnEarlierBetaGetsTheOldKey() {
        ItemStack fewOff = betaItem(settings);
        assertEquals(settings, AggregatePatternRulesStore.load(fewOff, IDS));
        assertMirror(off("b", "c"), fewOff, "few recipes off");

        AggregatePatternRules inverted = AggregatePatternRules.migrate(onlyOn("g", "b"), IDS);
        ItemStack fewOn = betaItem(inverted);
        assertEquals(inverted, AggregatePatternRulesStore.load(fewOn, IDS));
        assertMirror(onlyOn("b", "g"), fewOn, "few recipes on");
    }

    @Test
    void settingsOlderVersionsDoNotKnowAreNotMirrored() {
        for (AggregatePatternRules rules : List.of(
                AggregatePatternRules.EMPTY.withRuleAdded(EXCLUDE),
                AggregatePatternRules.EMPTY.withIngredients(settings.ingredients()),
                AggregatePatternRules.EMPTY.withRecipeOptions("b", OptionOverrides.NONE.with(3, true)))) {
            assertMirror(AggregatePatternSelection.ALL_ENABLED, currentItem(rules), rules.toString());
        }
        assertMirror(off("b"), currentItem(AggregatePatternRules.EMPTY
                .withRuleAdded(EXCLUDE).withManual("b", ManualState.FORCED_OFF)), "a pin next to an exclude rule");
    }

    @Test
    void aSecondLoadWritesNothing() {
        for (ItemStack stack : List.of(betaItem(settings), oldItem(off("d", "b")), oldItem(onlyOn("d", "b")))) {
            AggregatePatternRules first = AggregatePatternRulesStore.load(stack, IDS);
            assertEquals(ALL_KEYS, keys(stack));
            ItemStack before = stack.copy();
            var rules = stack.get(ModDataComponents.AGGREGATE_PATTERN_RULES.get());
            var selection = stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get());

            assertEquals(first, AggregatePatternRulesStore.load(stack, IDS));
            assertSameItem(before, stack, "second load");
            // The same objects, so not even an equal value was written.
            assertSame(rules, stack.get(ModDataComponents.AGGREGATE_PATTERN_RULES.get()));
            assertSame(selection, stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()));
        }
    }

    @Test
    void aChangedCatalogChangesTheOldKey() {
        ItemStack fewOff = currentItem(settings);
        List<String> withoutC = List.of("new", "a", "b", "d", "e");
        assertEquals(settings.reconciled(withoutC), AggregatePatternRulesStore.load(fewOff, withoutC));
        assertMirror(off("b"), fewOff, "few recipes off");
        assertEquals(List.of("new", "a", "d", "e"), onInOldVersion(fewOff, withoutC));

        ItemStack fewOn = oldItem(onlyOn("b", "g"));
        AggregatePatternRules inverted = AggregatePatternRulesStore.load(fewOn, IDS);
        List<String> withoutG = List.of("a", "b", "c", "new", "d", "e");
        AggregatePatternRules reconciled = AggregatePatternRulesStore.load(fewOn, withoutG);
        assertEquals(inverted.reconciled(withoutG), reconciled);
        assertEquals(ManualState.FOLLOW, reconciled.manualState("new"));
        // A list of the recipes that are on has to name the new one, or an old version switches it off.
        assertMirror(onlyOn("b", "new"), fewOn, "few recipes on");
        assertEquals(List.of("b", "new"), onInOldVersion(fewOn, withoutG));
    }

    @Test
    void theSameStatesInAnotherListAreNoChange() {
        for (AggregatePatternSelection same : List.of(off("c", "b"), onlyOn("a", "d", "e", "f", "g", "h"),
                onlyOn("h", "g", "f", "e", "d", "a"))) {
            ItemStack stack = currentItem(settings);
            stack.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), same);
            assertEquals(settings, AggregatePatternRulesStore.load(stack, IDS), "rules after " + same);
            assertEquals(settings, ModDataComponents.getAggregatePatternRules(stack), "stored after " + same);
            assertMirror(off("b", "c"), stack, "old key after " + same);
        }
    }

    /** What an older version, or an earlier beta, leaves behind without the player changing anything. */
    @Test
    void statesThatAppearByThemselvesLoseAgainstTheRules() {
        Map<String, Consumer<ItemStack>> causes = new LinkedHashMap<>();
        causes.put("a beta deleted the old key",
                stack -> stack.remove(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()));
        causes.put("everything is on", stack -> stack.set(
                ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), AggregatePatternSelection.ALL_ENABLED));
        causes.put("every current recipe is on", stack -> stack.set(
                ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), off("gone")));

        AggregatePatternRules inverted = AggregatePatternRules.migrate(onlyOn("b", "g"), IDS).withRuleAdded(EXCLUDE);
        causes.forEach((cause, change) -> {
            for (AggregatePatternRules rules : List.of(settings, inverted)) {
                ItemStack stack = currentItem(rules);
                change.accept(stack);
                assertEquals(rules, AggregatePatternRulesStore.load(stack, IDS), cause);
                assertEquals(rules, ModDataComponents.getAggregatePatternRules(stack), cause);
                assertMirror(rules == settings ? off("b", "c") : onlyOn("b", "g"), stack, cause);
            }
        });
    }

    /** The old version scanned the machine again and lost the recipe that was on: it publishes nothing. */
    @Test
    void theFewRecipesThatWereOnAreGone() {
        for (List<String> rescanned : List.of(
                List.of("i", "j", "k"),
                List.of("a", "c", "d", "e", "f", "g", "h"),
                List.of("a", "c", "d", "e", "f", "g", "h", "new"))) {
            ItemStack stack = oldItem(onlyOn("b"));
            AggregatePatternRulesStore.load(stack, IDS);
            oldVersionLoads(stack, rescanned);
            assertEquals(AggregatePatternSelection.NONE_ENABLED,
                    stack.get(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get()));

            assertEquals(List.of(), on(AggregatePatternRulesStore.load(stack, rescanned), rescanned));
            assertMirror(AggregatePatternSelection.NONE_ENABLED, stack, "catalog " + rescanned);
        }
    }

    /** An unreadable catalog also empties a list of the recipes that are on, and nobody switched anything. */
    @Test
    void anEmptiedListLosesWhileItsRecipesAreStillThere() {
        List<String> reordered = new ArrayList<>(IDS);
        Collections.reverse(reordered);
        for (AggregatePatternSelection emptied : List.of(AggregatePatternSelection.NONE_ENABLED, onlyOn("gone"))) {
            for (List<String> ids : List.of(IDS, reordered)) {
                ItemStack stack = oldItem(onlyOn("b", "g"));
                AggregatePatternRules rules = AggregatePatternRulesStore.load(stack, IDS);
                stack.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), emptied);

                assertEquals(rules, AggregatePatternRulesStore.load(stack, ids), emptied + " in " + ids);
                assertMirror(ids == IDS ? onlyOn("b", "g") : onlyOn("g", "b"), stack, emptied + " in " + ids);
            }
        }
    }

    /** The item lay in a chest while an older version gave every recipe a new id, and published nothing. */
    @Test
    void aPatternWithFewRecipesOnDoesNotPublishAReplacedCatalog() {
        List<String> replaced = List.of("i", "j", "k");
        for (AggregatePatternSelection old : List.of(onlyOn("b"), AggregatePatternSelection.NONE_ENABLED)) {
            ItemStack stack = oldItem(old);
            AggregatePatternRulesStore.load(stack, IDS);

            assertEquals(List.of(), on(AggregatePatternRulesStore.load(stack, replaced), replaced), "after " + old);
            assertMirror(AggregatePatternSelection.NONE_ENABLED, stack, "after " + old);
        }
    }

    @Test
    void otherNewRecipesFollowTheRules() {
        ItemStack fewOn = oldItem(onlyOn("b"));
        AggregatePatternRulesStore.load(fewOn, IDS);
        List<String> oneKnown = List.of("a", "new");
        assertEquals(List.of("new"), on(AggregatePatternRulesStore.load(fewOn, oneKnown), oneKnown));

        ItemStack fewOff = oldItem(off("b"));
        AggregatePatternRulesStore.load(fewOff, IDS);
        List<String> replaced = List.of("i", "j", "k");
        assertEquals(replaced, on(AggregatePatternRulesStore.load(fewOff, replaced), replaced));
    }

    @Test
    void anUnknownCatalogChangesNoKey() {
        ItemStack stack = currentItem(settings);
        assertEquals(ALL_KEYS, keys(stack));
        ItemStack before = stack.copy();

        assertEquals(settings, AggregatePatternRulesStore.load(stack, List.of()));
        assertSameItem(before, stack, "load");
        AggregatePatternRulesStore.save(stack, AggregatePatternRules.EMPTY.withRuleAdded(EXCLUDE), List.of());
        AggregatePatternRulesStore.save(stack, AggregatePatternRules.EMPTY, List.of());
        assertSameItem(before, stack, "save");

        // A legacy selection waits for the catalog.
        ItemStack old = oldItem(off("d"));
        ItemStack untouched = old.copy();
        assertEquals(AggregatePatternRules.EMPTY, AggregatePatternRulesStore.load(old, List.of()));
        assertSameItem(untouched, old, "legacy");
        assertEquals(AggregatePatternRules.migrate(off("d"), IDS), AggregatePatternRulesStore.load(old, IDS));
    }

    @Test
    void undecodableRulesChangeNoKey() {
        ItemStack stack = currentItem(settings);
        CompoundTag unreadable = new CompoundTag();
        ListTag blankId = new ListTag();
        blankId.add(StringTag.valueOf(" "));
        unreadable.put("forced_off", blankId);
        stack.set(ModDataComponents.AGGREGATE_PATTERN_RULES.get(), new StoredRules(null, unreadable));
        assertEquals(ALL_KEYS, keys(stack));
        ItemStack before = stack.copy();

        assertSame(AggregatePatternRules.EMPTY, AggregatePatternRulesStore.load(stack, IDS));
        assertSameItem(before, stack, "load");
        AggregatePatternRulesStore.save(stack, AggregatePatternRules.EMPTY, List.of());
        assertSameItem(before, stack, "save without a catalog");

        var ops = RegistryOps.create(NbtOps.INSTANCE,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        Tag encoded = StoredRules.CODEC
                .encodeStart(ops, stack.get(ModDataComponents.AGGREGATE_PATTERN_RULES.get()))
                .getOrThrow();
        assertEquals(unreadable, encoded);
        assertEquals(new StoredRules(null, unreadable), StoredRules.CODEC.parse(ops, encoded).getOrThrow());
    }

    /** Ids as a scan makes them have 64 characters. */
    private static List<String> longIds(int count) {
        List<String> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            ids.add(String.format("%064x", index));
        }
        return ids;
    }

    private static AggregatePatternRules pinnedOff(List<String> ids) {
        Map<String, Boolean> manual = new LinkedHashMap<>();
        ids.forEach(id -> manual.put(id, false));
        return new AggregatePatternRules(List.of(), manual, Map.of());
    }

    @Test
    void aMirrorBeyondTheLimitIsNotStored() {
        assertEquals(4096, AggregatePatternRulesStore.MAX_MIRRORED_IDS);
        List<String> ids = longIds(10_000);
        AggregatePatternRules tooMany = pinnedOff(ids.subList(0, 4097));

        ItemStack stack = betaItem(pinnedOff(ids.subList(0, 4096)));
        AggregatePatternRulesStore.load(stack, ids);
        assertMirror(new AggregatePatternSelection(false, ids.subList(0, 4096)), stack, "4096 ids");
        AggregatePatternRulesStore.save(stack, tooMany, ids);
        assertEquals(Set.of(RULES), keys(stack), "4097 ids after an edit");
        assertEquals(tooMany, ModDataComponents.getAggregatePatternRules(stack));

        ItemStack migrated = oldItem(new AggregatePatternSelection(false, ids.subList(0, 4097)));
        assertEquals(tooMany, AggregatePatternRulesStore.load(migrated, ids));
        assertEquals(Set.of(RULES), keys(migrated), "4097 ids after the migration");
    }

    @Test
    void takingOverALargeInvertedListKeepsTheItemSmall() throws IOException {
        List<String> ids = longIds(13_000);
        ItemStack stack = betaItem(pinnedOff(ids.subList(0, 1)));
        AggregatePatternRulesStore.load(stack, ids);
        List<String> hundred = ids.subList(500, 600);
        ModDataComponents.clearAggregatePatternRules(stack);
        oldVersionStores(stack, new AggregatePatternSelection(true, hundred));

        AggregatePatternRules rules = AggregatePatternRulesStore.load(stack, ids);
        assertEquals(hundred, on(rules, ids));
        assertMirror(new AggregatePatternSelection(true, hundred), stack, "100 recipes on");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Tag saved = stack.save(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        NbtIo.write((CompoundTag) saved, new DataOutputStream(bytes));
        assertTrue(bytes.size() < 64 * 1024, "the item takes " + bytes.size() + " bytes");
    }

    @Test
    void emptyRulesRemoveEveryKey() {
        ItemStack edited = currentItem(settings);
        assertEquals(ALL_KEYS, keys(edited));
        AggregatePatternRulesStore.save(edited, AggregatePatternRules.EMPTY, IDS);
        assertEquals(Set.of(), keys(edited), "after an edit");

        // The only recipe that was off is gone.
        ItemStack rescanned = oldItem(off("b"));
        AggregatePatternRulesStore.load(rescanned, IDS);
        assertEquals(ALL_KEYS, keys(rescanned));
        assertTrue(AggregatePatternRulesStore.load(rescanned, List.of("a", "c")).isEmpty());
        assertEquals(Set.of(), keys(rescanned), "after a rescan");
    }
}
