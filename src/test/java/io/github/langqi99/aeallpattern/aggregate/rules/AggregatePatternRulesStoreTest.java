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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Players swap the JAR in both directions: the on/off states have to survive on the item. */
class AggregatePatternRulesStoreTest {
    private static final String RULES = "aggregate_pattern_rules";
    private static final String OLD_SELECTION = "aggregate_pattern_selection";
    private static final String HASH = "aggregate_pattern_selection_hash";
    private static final Set<String> ALL_KEYS = Set.of(RULES, OLD_SELECTION, HASH);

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
        ModDataComponents.setAggregatePatternSelection(stack, selection);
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

    private static CompoundTag root(ItemStack stack) {
        CompoundTag root = stack.getTagElement("aeallpattern");
        return root == null ? new CompoundTag() : root;
    }

    /** Versions before 0.2.11 do this on every expansion; keys they do not know stay. */
    private static AggregatePatternSelection oldVersionLoads(ItemStack stack, List<String> currentIds) {
        AggregatePatternSelection stored = ModDataComponents.getAggregatePatternSelection(stack);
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
            ModDataComponents.clearAggregatePatternSelection(stack);
        } else {
            ModDataComponents.setAggregatePatternSelection(stack, selection);
        }
    }

    /** One click per id in the menu of such a version. */
    private static void oldVersionToggles(ItemStack stack, List<String> currentIds, String... ids) {
        AggregatePatternSelection selection = oldVersionLoads(stack, currentIds);
        for (String id : ids) {
            selection = selection.toggled(id, currentIds);
        }
        oldVersionStores(stack, selection);
    }

    private static List<String> onInOldVersion(ItemStack stack, List<String> currentIds) {
        AggregatePatternSelection selection = oldVersionLoads(stack.copy(), currentIds);
        return currentIds.stream().filter(selection::isEnabled).toList();
    }

    private static List<String> on(AggregatePatternRules rules, List<String> currentIds) {
        return currentIds.stream().filter(id -> rules.manualState(id) != ManualState.FORCED_OFF).toList();
    }

    /** The old key holds {@code expected}, or is absent when that switches everything on; the hash fits it. */
    private static void assertMirror(AggregatePatternSelection expected, ItemStack stack, String message) {
        assertEquals(!expected.isAllEnabled(), ModDataComponents.hasAggregatePatternSelection(stack),
                message + ": old key present");
        assertEquals(expected.isAllEnabled() ? null : expected,
                ModDataComponents.getAggregatePatternSelection(stack), message + ": old key");
        int idsHash = expected.ids().stream().sorted().toList().hashCode();
        assertEquals(OptionalInt.of(31 * idsHash + Boolean.hashCode(expected.inverted())),
                ModDataComponents.getAggregatePatternSelectionHash(stack), message + ": hash");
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

            CompoundTag before = stack.getTag().copy();
            oldVersionLoads(stack, IDS);
            assertEquals(before, stack.getTag(), "an old version rewrites " + old);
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
            assertEquals(ALL_KEYS, root(stack).getAllKeys());
            CompoundTag before = stack.getTag().copy();
            Map<String, Tag> values = new HashMap<>();
            ALL_KEYS.forEach(key -> values.put(key, root(stack).get(key)));

            assertEquals(first, AggregatePatternRulesStore.load(stack, IDS));
            assertEquals(before, stack.getTag());
            // The same objects, so not even an equal value was written.
            values.forEach((key, value) -> assertSame(value, root(stack).get(key), key));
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
    void recipesAnOldVersionSwitchedAreTakenOver() {
        ItemStack stack = currentItem(settings);

        oldVersionToggles(stack, IDS, "d");
        AggregatePatternRules expected = settings.withManual("d", ManualState.FORCED_OFF);
        assertEquals(expected, AggregatePatternRulesStore.load(stack, IDS), "d switched off");
        assertEquals(expected, ModDataComponents.getAggregatePatternRules(stack));
        assertMirror(off("b", "c", "d"), stack, "d switched off");

        oldVersionToggles(stack, IDS, "b");
        expected = expected.withManual("b", ManualState.FOLLOW);
        assertEquals(expected, AggregatePatternRulesStore.load(stack, IDS), "b switched on again");
        assertMirror(off("c", "d"), stack, "b switched on again");

        // The pin that forced a on gives way, and does not come back.
        oldVersionToggles(stack, IDS, "a");
        expected = expected.withManual("a", ManualState.FORCED_OFF);
        assertEquals(expected, AggregatePatternRulesStore.load(stack, IDS), "a switched off");
        oldVersionToggles(stack, IDS, "a");
        expected = expected.withManual("a", ManualState.FOLLOW);
        assertEquals(expected, AggregatePatternRulesStore.load(stack, IDS), "a switched on again");
        assertMirror(off("c", "d"), stack, "a switched on again");

        assertEquals(settings.rules(), expected.rules());
        assertEquals(settings.recipeOptions(), expected.recipeOptions());
        assertEquals(settings.ingredients(), expected.ingredients());
    }

    /** An exclude rule is no state of a recipe: for an old version the recipe is on, and it has to stay FOLLOW. */
    @Test
    void takingOverAnInvertedListForcesNothingOn() {
        AggregatePatternRules rules = settings
                .withManual("d", ManualState.FORCED_OFF).withManual("e", ManualState.FORCED_OFF);
        ItemStack stack = currentItem(rules);
        oldVersionToggles(stack, IDS, "f");
        assertEquals(onlyOn("a", "g", "h"), ModDataComponents.getAggregatePatternSelection(stack));

        AggregatePatternRules taken = AggregatePatternRulesStore.load(stack, IDS);
        assertEquals(List.of("a", "g", "h"), on(taken, IDS));
        assertEquals(Map.of("a", true, "b", false, "c", false, "d", false, "e", false), taken.manual());
        assertEquals(Set.of("f".hashCode()), taken.baselineOff());
        assertMirror(onlyOn("a", "g", "h"), stack, "f switched off");

        // The pin that forced a on gives way here, too.
        oldVersionToggles(stack, IDS, "a");
        assertEquals(List.of("g", "h"), on(AggregatePatternRulesStore.load(stack, IDS), IDS));
        assertMirror(onlyOn("g", "h"), stack, "a switched off");

        oldVersionToggles(stack, IDS, "a", "f", "e");
        taken = AggregatePatternRulesStore.load(stack, IDS);
        assertEquals(settings.withManual("a", ManualState.FOLLOW).withManual("d", ManualState.FORCED_OFF), taken);
        assertMirror(off("b", "c", "d"), stack, "a, f and e switched on again");
    }

    /** The machine was scanned again while the old version was in use: c is gone, "new" came. */
    @Test
    void aChangeAfterARescanIsTakenOver() {
        List<String> rescanned = List.of("new", "a", "b", "d", "e", "g");
        ItemStack fewOff = currentItem(settings);
        oldVersionToggles(fewOff, rescanned, "d");
        assertEquals(settings.reconciled(rescanned).withManual("d", ManualState.FORCED_OFF),
                AggregatePatternRulesStore.load(fewOff, rescanned));
        assertMirror(off("b", "d"), fewOff, "few recipes off");

        // For the old version a recipe that is not in a list of the enabled ones is off, a new one as well.
        ItemStack fewOn = oldItem(onlyOn("b", "g"));
        AggregatePatternRulesStore.load(fewOn, IDS);
        oldVersionToggles(fewOn, rescanned, "d");
        AggregatePatternRules taken = AggregatePatternRulesStore.load(fewOn, rescanned);
        assertEquals(Map.of("b", true, "g", true), taken.manual());
        assertEquals(Set.of("new".hashCode(), "a".hashCode(), "e".hashCode()), taken.baselineOff());
        assertMirror(onlyOn("b", "d", "g"), fewOn, "few recipes on");
    }

    @Test
    void theSameStatesInAnotherListAreNoChange() {
        for (AggregatePatternSelection same : List.of(off("c", "b"), onlyOn("a", "d", "e", "f", "g", "h"),
                onlyOn("h", "g", "f", "e", "d", "a"))) {
            ItemStack stack = currentItem(settings);
            ModDataComponents.setAggregatePatternSelection(stack, same);
            assertEquals(settings, AggregatePatternRulesStore.load(stack, IDS), "rules after " + same);
            assertEquals(settings, ModDataComponents.getAggregatePatternRules(stack), "stored after " + same);
            assertMirror(off("b", "c"), stack, "old key after " + same);
        }
    }

    /** What an older version, or an earlier beta, leaves behind without the player changing anything. */
    @Test
    void statesThatAppearByThemselvesLoseAgainstTheRules() {
        ListTag blankId = new ListTag();
        blankId.add(StringTag.valueOf(" "));
        Map<String, Consumer<ItemStack>> causes = new LinkedHashMap<>();
        causes.put("a beta deleted the old key", ModDataComponents::clearAggregatePatternSelection);
        causes.put("the catalog was unreadable", stack -> oldVersionLoads(stack, List.of()));
        causes.put("everything is on", stack -> ModDataComponents.setAggregatePatternSelection(
                stack, AggregatePatternSelection.ALL_ENABLED));
        causes.put("every current recipe is on", stack -> ModDataComponents.setAggregatePatternSelection(
                stack, off("gone")));
        causes.put("there is no hash", stack -> {
            oldVersionToggles(stack, IDS, "d");
            ModDataComponents.clearAggregatePatternSelectionHash(stack);
        });
        causes.put("the old key is no compound", stack -> root(stack).putString(OLD_SELECTION, "?"));
        causes.put("the old key has an invalid id",
                stack -> root(stack).getCompound(OLD_SELECTION).put("ids", blankId));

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

    /** A version before 0.2.11 that cannot read the catalog once forgets what was off, and its player goes on. */
    @Test
    void aListTheOldVersionLostSwitchesNothingOn() {
        List<String> ids = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l");
        AggregatePatternRules fiveOff = pinnedOff(ids.subList(0, 5));
        for (String clicked : List.of("f", "b")) {
            ItemStack stack = betaItem(fiveOff);
            AggregatePatternRulesStore.load(stack, ids);
            oldVersionLoads(stack, List.of());
            oldVersionToggles(stack, ids, clicked);
            assertEquals(off(clicked), ModDataComponents.getAggregatePatternSelection(stack));

            assertEquals(fiveOff.withManual(clicked, ManualState.FORCED_OFF),
                    AggregatePatternRulesStore.load(stack, ids), clicked + " switched off");
            assertMirror(clicked.equals("b") ? off("a", "b", "c", "d", "e") : off("a", "b", "c", "d", "e", "f"),
                    stack, clicked + " switched off");
        }
    }

    @Test
    void switchingOnCountsForUpToHalfOfTheDeselectedRecipes() {
        AggregatePatternRules fourOff = pinnedOff(List.of("a", "b", "c", "d"));
        ItemStack two = currentItem(fourOff);
        oldVersionToggles(two, IDS, "a", "c");
        assertEquals(pinnedOff(List.of("b", "d")), AggregatePatternRulesStore.load(two, IDS), "two of four");
        assertMirror(off("b", "d"), two, "two of four");

        ItemStack three = currentItem(fourOff);
        oldVersionToggles(three, IDS, "a", "b", "c");
        assertEquals(fourOff, AggregatePatternRulesStore.load(three, IDS), "three of four");
        assertMirror(off("a", "b", "c", "d"), three, "three of four");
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
                    ModDataComponents.getAggregatePatternSelection(stack));

            assertEquals(List.of(), on(AggregatePatternRulesStore.load(stack, rescanned), rescanned));
            assertMirror(AggregatePatternSelection.NONE_ENABLED, stack, "catalog " + rescanned);
        }
    }

    @Test
    void switchingEverythingOffCountsWhenFewRecipesWereOff() {
        ItemStack stack = currentItem(settings);
        oldVersionToggles(stack, IDS, "a", "d", "e", "f", "g", "h");
        assertEquals(AggregatePatternSelection.NONE_ENABLED, ModDataComponents.getAggregatePatternSelection(stack));

        AggregatePatternRules taken = AggregatePatternRulesStore.load(stack, IDS);
        assertEquals(List.of(), on(taken, IDS));
        assertEquals(settings.rules(), taken.rules());
        assertMirror(AggregatePatternSelection.NONE_ENABLED, stack, "everything switched off");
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
                ModDataComponents.setAggregatePatternSelection(stack, emptied);

                assertEquals(rules, AggregatePatternRulesStore.load(stack, ids), emptied + " in " + ids);
                assertMirror(ids == IDS ? onlyOn("b", "g") : onlyOn("g", "b"), stack, emptied + " in " + ids);
            }
        }
    }

    /** Ids share parts of their text, so the hashes of two different lists can have the same sum. */
    @Test
    void aChangeToASimilarListIsTakenOver() {
        List<String> ids = List.of("white_bed", "black_bed", "white_dye", "black_dye", "a", "b", "c", "d", "e", "f");
        ItemStack stack = betaItem(pinnedOff(List.of("white_bed", "black_dye", "a", "b")));
        AggregatePatternRulesStore.load(stack, ids);
        oldVersionToggles(stack, ids, "white_bed", "black_dye", "black_bed", "white_dye");

        assertEquals(pinnedOff(List.of("black_bed", "white_dye", "a", "b")),
                AggregatePatternRulesStore.load(stack, ids));
        assertMirror(off("black_bed", "white_dye", "a", "b"), stack, "similar list");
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
        oldVersionToggles(stack, IDS, "d");
        assertEquals(ALL_KEYS, root(stack).getAllKeys());
        CompoundTag before = stack.getTag().copy();

        assertEquals(settings, AggregatePatternRulesStore.load(stack, List.of()));
        assertEquals(before, stack.getTag(), "load");
        AggregatePatternRulesStore.save(stack, AggregatePatternRules.EMPTY.withRuleAdded(EXCLUDE), List.of());
        AggregatePatternRulesStore.save(stack, AggregatePatternRules.EMPTY, List.of());
        assertEquals(before, stack.getTag(), "save");
        // The change of the old version waits for the catalog.
        assertEquals(settings.withManual("d", ManualState.FORCED_OFF), AggregatePatternRulesStore.load(stack, IDS));
    }

    @Test
    void undecodableRulesChangeNoKey() {
        ItemStack stack = currentItem(settings);
        oldVersionToggles(stack, IDS, "d");
        ListTag blankId = new ListTag();
        blankId.add(StringTag.valueOf(" "));
        root(stack).getCompound(RULES).put("forced_off", blankId);
        assertEquals(ALL_KEYS, root(stack).getAllKeys());
        CompoundTag before = stack.getTag().copy();

        assertSame(AggregatePatternRules.EMPTY, AggregatePatternRulesStore.load(stack, IDS));
        assertEquals(before, stack.getTag());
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
        assertEquals(Set.of(RULES), root(stack).getAllKeys(), "4097 ids after an edit");
        assertEquals(tooMany, ModDataComponents.getAggregatePatternRules(stack));

        ItemStack migrated = oldItem(new AggregatePatternSelection(false, ids.subList(0, 4097)));
        assertEquals(tooMany, AggregatePatternRulesStore.load(migrated, ids));
        assertEquals(Set.of(RULES), root(migrated).getAllKeys(), "4097 ids after the migration");
    }

    @Test
    void takingOverALargeInvertedListKeepsTheItemSmall() throws IOException {
        List<String> ids = longIds(13_000);
        ItemStack stack = betaItem(pinnedOff(ids.subList(0, 1)));
        AggregatePatternRulesStore.load(stack, ids);
        List<String> hundred = ids.subList(500, 600);
        oldVersionStores(stack, new AggregatePatternSelection(true, hundred));

        AggregatePatternRules rules = AggregatePatternRulesStore.load(stack, ids);
        assertEquals(hundred, on(rules, ids));
        assertMirror(new AggregatePatternSelection(true, hundred), stack, "100 recipes on");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(stack.getTag(), new DataOutputStream(bytes));
        assertTrue(bytes.size() < 64 * 1024, "the item takes " + bytes.size() + " bytes");
    }

    @Test
    void emptyRulesRemoveEveryKey() {
        ItemStack edited = currentItem(settings);
        assertEquals(ALL_KEYS, root(edited).getAllKeys());
        AggregatePatternRulesStore.save(edited, AggregatePatternRules.EMPTY, IDS);
        assertEquals(Set.of(), root(edited).getAllKeys(), "after an edit");

        // The only recipe that was off is gone.
        ItemStack rescanned = oldItem(off("b"));
        AggregatePatternRulesStore.load(rescanned, IDS);
        assertEquals(ALL_KEYS, root(rescanned).getAllKeys());
        assertTrue(AggregatePatternRulesStore.load(rescanned, List.of("a", "c")).isEmpty());
        assertEquals(Set.of(), root(rescanned).getAllKeys(), "after a rescan");
    }
}
