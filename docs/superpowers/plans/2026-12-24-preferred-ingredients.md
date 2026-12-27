# Preferred Ingredients Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Generated patterns lead with the ingredient the player prefers (vanilla by default) instead of the alphabetically first registry id. Fixes LangQi99/ae-all-pattern#53.

**Architecture:** An immutable `IngredientPreference` orders the candidates of a slot. `AggregatePatternLibrary.preferredRecipes` applies it once per catalog and caches the result, so expansion, screen, search and rules all see the same leading ingredient. Two places that read live recipe data (`chooseItem`, `AggregateInputSlot.resolve`) use the preference directly. A config change goes through the same invalidation as `/reload`.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge 47.x, AE2 15.4.x, Cloth Config (optional config screen), JUnit 5, Minecraft GameTest.

**Spec:** `docs/superpowers/specs/2026-12-24-preferred-ingredients-design.md`

## Global Constraints

- Base: `mc/1.20.1` with the rules tab merged (branch `claude/aggregate-patterns-recipe-selection-438e4e`, 083fba8 or later). Work branch: `claude/mod-ideas-quality-plan-36f740`, not pushed until the player says so.
- Build JDK: `JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot"`.
- Config key `aggregatePattern.ingredientPreference`, default `["minecraft"]`. An empty list gives exactly the old behavior.
- Exact ids beat mod ids; within each group, earlier entries win; equal rank keeps the order of the recipe or tag; candidates that match nothing keep the old order.
- Do not touch the scanners (`ClientJeiAggregateScanner`, `VanillaRecipeScan`, `EmiAggregateScanner`). Pattern ids, stored catalogs and content hashes must not change.
- **Modpack compatibility (hard):** no new dependency, no new mixin, no network change. Public signatures of `AggregatePatternExpander` and `AggregatePatternLibrary.recipes` stay.
- Lang keys in `en_us`, `de_de` and `zh_cn`. `LangFilesTest` only compares German with English, so check `zh_cn` by hand.
- Commit messages: Conventional Commits, English.

In the paths below, `MAIN` is `src/main/java/io/github/langqi99/aeallpattern` and `TEST` is `src/test/java/io/github/langqi99/aeallpattern`.

Minimal GameTest profile, called **MINIMAL** below:

```bash
./gradlew runGameTestServer -Pruntime_jei=false -Pruntime_emi=false -Pruntime_mekanism=false \
  -Pruntime_mystical_agriculture=false -Pruntime_create=false -Pruntime_industrial_foregoing=false \
  -Pruntime_neoecoae=false -Pruntime_ae_provider_addons=false -Pruntime_packaged_addons=false \
  -Pruntime_mekanism_addons=false
```

It passed when `run-gametest/logs/latest.log` contains `All <n> required tests passed :)`.

## Review Focus

1. A player appends `minecraft:birch_planks` after `minecraft`: birch must lead. (Task 1)
2. Entries typed as ` Minecraft ` or with an empty line: accepted or ignored, never a crash or a reset config. (Tasks 1 and 2)
3. The tag of a stored slot no longer exists after a pack update: the stored candidate stays, the recipe is still published. (Task 3)
4. A preferred item in a tag larger than `tagExpansionLimit`: it must survive the limit. (Task 4)
5. Catalogs saved before the update: selection, pins and rules still refer to the same recipes. (Tasks 3 and 4)

---

### Task 1: IngredientPreference

**Files:**
- Create: `MAIN/aggregate/IngredientPreference.java`
- Test: `TEST/aggregate/IngredientPreferenceTest.java`

**Interfaces:**
- Produces (all public, class is `final`):
  - `static final List<String> DEFAULT_ENTRIES` = `List.of("minecraft")`
  - `static IngredientPreference of(List<? extends String> entries)`: trims, lower-cases, drops invalid entries
  - `static boolean isValidEntry(Object entry)`: a `String` that is a mod id (`[a-z0-9_.-]+`) or a registry id after trimming and lower-casing
  - `static IngredientPreference current()` and `static IngredientPreference replaceCurrent(IngredientPreference next)` (returns the previous one); a `volatile` field that starts as `of(DEFAULT_ENTRIES)`
  - `boolean isEmpty()`
  - `boolean prefers(ResourceLocation id)`: true if any entry matches
  - `<T> List<T> order(Collection<T> declared, Function<? super T, ResourceLocation> id, @Nullable Comparator<? super T> rest)`: matching candidates first; the rest sorted by `rest`, or in the given order when `rest` is null
  - `equals`/`hashCode` over the normalized entries

- [ ] **Step 1: Write the failing test**

```java
class IngredientPreferenceTest {
    private static final List<String> GLASS = List.of(
            "minecraft:glass", "minecraft:white_stained_glass", "minecraft:black_stained_glass",
            "botania:bifrost_perm", "ae2:quartz_glass");

    private static List<String> order(List<String> entries, List<String> declared) {
        return IngredientPreference.of(entries)
                .order(declared, ResourceLocation::new, Comparator.naturalOrder());
    }

    @Test
    void emptyListKeepsTheOldAlphabeticalOrder() {
        assertEquals("ae2:quartz_glass", order(List.of(), GLASS).get(0));
        assertTrue(IngredientPreference.of(List.of()).isEmpty());
    }

    @Test
    void modEntryLeadsInDeclaredOrderAndTheRestStaysSorted() {
        assertEquals(List.of(
                "minecraft:glass", "minecraft:white_stained_glass", "minecraft:black_stained_glass",
                "ae2:quartz_glass", "botania:bifrost_perm"), order(List.of("minecraft"), GLASS));
    }

    @Test
    void exactIdBeatsItsModWhereverItStands() {
        List<String> planks = List.of("minecraft:oak_planks", "minecraft:birch_planks");
        assertEquals("minecraft:birch_planks",
                order(List.of("minecraft", "minecraft:birch_planks"), planks).get(0));
    }

    @Test
    void earlierEntryWinsWithinAGroup() {
        assertEquals("ae2:quartz_glass", order(List.of("ae2", "minecraft"), GLASS).get(0));
        assertEquals("botania:bifrost_perm",
                order(List.of("botania:bifrost_perm", "minecraft:glass"), GLASS).get(0));
    }

    @Test
    void sloppyEntriesAreNormalizedAndInvalidOnesIgnored() {
        assertEquals(IngredientPreference.of(List.of("minecraft")),
                IngredientPreference.of(List.of(" Minecraft ", "", "not valid!", "a:b:c")));
        assertTrue(IngredientPreference.isValidEntry(" Minecraft:Glass "));
        assertFalse(IngredientPreference.isValidEntry("not valid!"));
        assertFalse(IngredientPreference.isValidEntry(""));
        assertFalse(IngredientPreference.isValidEntry(7));
    }

    @Test
    void withoutARestComparatorTheGivenOrderIsKept() {
        assertEquals(List.of("ae2:b", "ae2:a"), IngredientPreference.of(List.of("minecraft"))
                .order(List.of("ae2:b", "ae2:a"), ResourceLocation::new, null));
    }
}
```

- [ ] **Step 2: Run it and see it fail**

Run: `./gradlew test --tests "*IngredientPreferenceTest"`
Expected: compilation fails, `IngredientPreference` does not exist.

- [ ] **Step 3: Implement `IngredientPreference`** with the interface above. Two maps from id and from namespace to list position give a rank in constant time. The class must not reference the config class.

- [ ] **Step 4: Run the test again.** Expected: 6 tests pass.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/github/langqi99/aeallpattern/aggregate/IngredientPreference.java src/test/java/io/github/langqi99/aeallpattern/aggregate/IngredientPreferenceTest.java
git commit -m "feat(ingredients): add an ordered ingredient preference"
```

---

### Task 2: Config option

**Files:**
- Modify: `MAIN/config/AeAllPatternCommonConfig.java`
- Modify: `MAIN/client/AeAllPatternConfigScreen.java` (after the `tag_expansion_limit` entry)
- Modify: `src/main/resources/assets/aeallpattern/lang/{en_us,de_de,zh_cn}.json`
- Test: `TEST/config/AeAllPatternCommonConfigTest.java`

**Interfaces:**
- Consumes: `IngredientPreference.DEFAULT_ENTRIES`, `isValidEntry`, `of`
- Produces:
  - `ForgeConfigSpec.ConfigValue<List<? extends String>> INGREDIENT_PREFERENCE`
  - `static IngredientPreference ingredientPreference()`: from the config, or from the default while it is not loaded (same pattern as `aggregateExpansionCacheEntries()`)

- [ ] **Step 1: Write the failing test**

```java
@Test
void ingredientPreferenceDefaultsToVanillaAndAllowsAnEmptyList() {
    assertEquals(List.of("minecraft"), AeAllPatternCommonConfig.INGREDIENT_PREFERENCE.getDefault());
    // The config is not loaded in unit tests; callers fall back to the default.
    assertEquals(IngredientPreference.of(List.of("minecraft")), AeAllPatternCommonConfig.ingredientPreference());
    ForgeConfigSpec.ValueSpec spec = AeAllPatternCommonConfig.SPEC.getSpec()
            .get("aggregatePattern.ingredientPreference");
    assertTrue(spec.test(List.of()));
    assertTrue(spec.test(List.of("ae2", "minecraft:glass")));
    assertFalse(spec.test(List.of("not valid!")));
}
```

- [ ] **Step 2: Run it and see it fail.** Run: `./gradlew test --tests "*AeAllPatternCommonConfigTest"`. Expected: compilation fails.

- [ ] **Step 3: Add the option** in the `aggregatePattern` section with `defineListAllowEmpty("ingredientPreference", IngredientPreference.DEFAULT_ENTRIES, IngredientPreference::isValidEntry)` and this comment:

```text
Which item leads when a recipe accepts several, for example any glass.
Entries are mod ids (minecraft) or item/fluid ids (minecraft:birch_planks). Exact ids beat mod ids, then the
earlier entry wins. An empty list picks the alphabetically first id, as before.
Finish running crafting jobs before changing this: affected patterns get a new definition.
```

- [ ] **Step 4: Add the config screen entry** with `startStrList`, the default list, the save consumer, and a cell error supplier that returns `config.aeallpattern.ingredient_preference.invalid` for entries where `isValidEntry` is false. Lang keys:

| Key `config.aeallpattern.ingredient_preference` | en_us | de_de | zh_cn |
| --- | --- | --- | --- |
| (label) | Preferred ingredients | Bevorzugte Zutaten | 优先原料 |
| `.tooltip` | Which item leads when a recipe accepts several. Mod ids (minecraft) or item ids (minecraft:birch_planks); item ids beat mod ids, then the earlier entry wins. Empty: alphabetical, as before. On a server, its own config decides. | Welcher Gegenstand vorne steht, wenn ein Rezept mehrere erlaubt. Mod-IDs (minecraft) oder Gegenstands-IDs (minecraft:birch_planks); Gegenstands-IDs gehen vor, danach zählt der frühere Eintrag. Leer: alphabetisch wie bisher. Auf einem Server zählt dessen Konfiguration. | 配方接受多种物品时优先使用哪一种。可填模组 ID（minecraft）或物品 ID（minecraft:birch_planks）；物品 ID 优先于模组 ID，其次靠前的条目优先。留空则按字母顺序（旧行为）。在服务器上以服务器配置为准。 |
| `.invalid` | Not a mod id or item id | Keine Mod-ID oder Gegenstands-ID | 不是有效的模组 ID 或物品 ID |

- [ ] **Step 5: Run** `./gradlew test --tests "*AeAllPatternCommonConfigTest" --tests "*LangFilesTest"`. Expected: pass.

- [ ] **Step 6: Commit** the five changed files: `feat(config): add the ingredient preference list`

---

### Task 3: Cached catalog view

**Files:**
- Create: `MAIN/aggregate/PreferredRecipes.java`
- Modify: `MAIN/aggregate/AggregateRecipe.java`
- Modify: `MAIN/aggregate/AggregatePatternLibrary.java`
- Test: `TEST/aggregate/PreferredRecipesTest.java`

**Interfaces:**
- Consumes: Task 1
- Produces:
  - `AggregateRecipe withInputSlots(List<AggregateInputSlot> slots)`: every other field stays, including `probabilisticOutputMask` and `hiddenIngredients`
  - `static List<AggregateRecipe> PreferredRecipes.view(List<AggregateRecipe> stored, IngredientPreference preference, Function<ResourceLocation, List<Item>> tagMembers)`, package-private class
  - `Optional<List<AggregateRecipe>> AggregatePatternLibrary.preferredRecipes(MinecraftServer server, UUID libraryId)`

Rules for one slot in `view`:

- With a tag: take the best member of `tagMembers.apply(tag)`. If the preference matches it and it is not already the first alternative, the new slot is `List.of(new GenericStack(AEItemKey.of(member), primary.amount()))` with the same tag and the same `viewerCatalyst`. Unknown tag (empty list): slot unchanged.
- Without a tag and with more than one alternative: `preference.order(alternatives, stack -> stack.what().getId(), null)`. Same order as before: slot unchanged.
- Look up each tag once per call.

- [ ] **Step 1: Write the failing test.** Use `TestMinecraftBootstrap.initialize()` in `@BeforeAll`. Build recipes with `kind PROCESSING`, output `Items.CHEST`. Assertions:

```java
@Test
void tagSlotLeadsWithThePreferredMemberAndKeepsIdTagAmountAndCatalystMark() {
    AggregateInputSlot slot = new AggregateInputSlot(
            List.of(stack(Items.BLACK_STAINED_GLASS, 3)), Optional.of(new ResourceLocation("forge", "glass")), true);
    AggregateRecipe stored = recipe("glass", slot);
    AggregateRecipe seen = PreferredRecipes.view(List.of(stored), VANILLA,
            tag -> List.of(Items.GLASS, Items.BLACK_STAINED_GLASS)).get(0);
    assertEquals(List.of(stack(Items.GLASS, 3)), seen.inputs());
    assertEquals(stored.patternId(), seen.patternId());
    assertEquals(slot.itemTag(), seen.inputSlots().get(0).itemTag());
    assertTrue(seen.inputSlots().get(0).viewerCatalyst());
}

@Test
void alternativesAreReorderedNotDropped() {
    AggregateInputSlot slot = new AggregateInputSlot(
            List.of(stack(Items.ACACIA_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1)), Optional.empty());
    AggregateRecipe seen = PreferredRecipes.view(List.of(recipe("planks", slot)),
            IngredientPreference.of(List.of("minecraft:birch_planks")), tag -> List.of()).get(0);
    assertEquals(List.of(stack(Items.BIRCH_PLANKS, 1), stack(Items.ACACIA_PLANKS, 1)),
            seen.inputSlots().get(0).alternatives());
}

@Test
void recipesWithoutABetterCandidateAreTheSameObjects() {
    AggregateRecipe exact = recipe("exact", AggregateInputSlot.exact(stack(Items.IRON_INGOT, 1)));
    AggregateRecipe missingTag = recipe("missing", new AggregateInputSlot(
            List.of(stack(Items.GLASS, 1)), Optional.of(new ResourceLocation("gone", "tag"))));
    List<AggregateRecipe> seen = PreferredRecipes.view(List.of(exact, missingTag), VANILLA, tag -> List.of());
    assertSame(exact, seen.get(0));
    assertSame(missingTag, seen.get(1));
}

@Test
void changedRecipesKeepOutputFlagsAndHiddenMark() {
    // Stored recipe: outputs CHEST + STICK, probabilisticOutputMask 0b10, hiddenIngredients true, ticks 40.
    AggregateRecipe seen = PreferredRecipes.view(List.of(flagged()), VANILLA,
            tag -> List.of(Items.GLASS)).get(0);
    assertEquals(0b10, seen.probabilisticOutputMask());
    assertTrue(seen.hiddenIngredients());
    assertEquals(40, seen.processingTicks());
    assertEquals(2, seen.outputs().size());
}
```

- [ ] **Step 2: Run it and see it fail.** Run: `./gradlew test --tests "*PreferredRecipesTest"`. Expected: compilation fails.

- [ ] **Step 3: Implement `withInputSlots` and `PreferredRecipes.view`.**

- [ ] **Step 4: Implement `preferredRecipes`** in the library:
  - Empty preference: return `recipes(server, libraryId)`.
  - Otherwise use a transient `ConcurrentHashMap<UUID, PreferredView>` with `private record PreferredView(IngredientPreference preference, long generation, String contentHash, List<AggregateRecipe> recipes)`. An entry is valid while the preference object, `RecipeIndexService.generation()` and `Entry.contentHash()` are the same.
  - Tag members come from the server's item registry in tag order. An unknown tag gives an empty list.
  - Do not cache an empty `Optional` (missing page).

- [ ] **Step 5: Run the test again.** Expected: 4 tests pass.

- [ ] **Step 6: Commit:** `feat(ingredients): add a cached catalog view with preferred ingredients`

---

### Task 4: Use the preference everywhere patterns are read

**Files:**
- Modify: `MAIN/aggregate/AggregatePatternExpander.java` (`resolveContext`, `chooseItem`)
- Modify: `MAIN/aggregate/AggregateInputSlot.java` (`resolve`)
- Modify: `MAIN/aggregate/AggregatePatternItem.java` (`openSelectionMenu`)
- Modify: `MAIN/aggregate/AggregatePatternSelectionMenu.java` (`catalog`)
- Modify: `MAIN/machine/PackagedCraftingAdapter.java` (`packageRecipeInfos`)
- Test: `MAIN/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: Tasks 1 and 3. No new public API.

Shared test helper, next to the other aggregate helpers in `CoreGameTests`:

```java
/** Runs {@code body} with a temporary preference; the caller must finish within the same tick. */
private static void withPreference(List<String> entries, Runnable body) {
    IngredientPreference previous = IngredientPreference.replaceCurrent(IngredientPreference.of(entries));
    try {
        body.run();
    } finally {
        IngredientPreference.replaceCurrent(previous);
    }
}
```

Each test uses its own catalyst id and pattern id, so the expansion caches cannot mix results.

- [ ] **Step 1: Write the failing GameTests**

| Test | Setup | Assertion |
| --- | --- | --- |
| `craftingPatternPrefersPlainVanillaGlass` | CRAFTING recipe `ae2:network/parts/quartz_fiber_part`, stored input `BLACK_STAINED_GLASS`, output `ae2:quartz_fiber` x3, preference `["minecraft"]` | the input with multiplier 6 (the glass) has `Items.GLASS` as its first possible input |
| `emptyPreferenceKeepsTheOldChoice` | same recipe, preference `[]` | the same input has `Items.BLACK_STAINED_GLASS` first |
| `exactIdDecidesTheChestPlanks` | CRAFTING recipe `minecraft:chest`, preference `["minecraft", "minecraft:birch_planks"]` | first possible input is `Items.BIRCH_PLANKS` |
| `processingTagLeadsWithThePreferredItem` | PROCESSING, slot `ACACIA_PLANKS` x3 with tag `minecraft:planks`, preference `["minecraft:birch_planks"]` | first possible input is `BIRCH_PLANKS`, amount 1, multiplier 3; the number of possible inputs equals the size of the tag |
| `selectionScreenShowsTheUsedIngredient` | the processing recipe above, a menu opened like in `rulesMenuAggregate` tests | `menu.entries().get(0).inputs().get(0).what()` is `BIRCH_PLANKS`; searching `=minecraft:birch_planks` with scope INPUTS finds one entry |
| `preferenceKeepsManualPinsAndPatternIds` | two recipes, one pinned off by pattern id, expanded with `[]` and with `["minecraft:birch_planks"]` | the same one recipe is published both times and its `patternId` is equal |

- [ ] **Step 2: Run MINIMAL and see them fail.** Expected: `craftingPatternPrefersPlainVanillaGlass` fails because `black_stained_glass` leads. `emptyPreferenceKeepsTheOldChoice` passes already; it pins the old behavior.

- [ ] **Step 3: Switch the four catalog readers** (`resolveContext`, `openSelectionMenu`, `catalog`, `packageRecipeInfos`) from `recipes(...)` to `preferredRecipes(...)`. Leave `AggregateGenerationService` and the generator on `recipes(...)`. `encodeStonecutting` and `encodeSmithing` read `aggregate.inputs()`, so this step covers them too and they need no change of their own (LangQi99/ae-all-pattern#39). Vanilla stonecutting recipes take one fixed item, so that case is checked in the pack in Task 6.

- [ ] **Step 4: Change `chooseItem`** to `IngredientPreference.current().order(nonEmptyItems, itemId, Comparator.comparing(AggregatePatternExpander::itemIdentity))` and take the first element.

- [ ] **Step 5: Change the tag branch of `AggregateInputSlot.resolve`:** order the tag members with the current preference and the old registry id comparator as `rest`, and only then apply `configuredAlternativeLimit()`. The branch without a tag stays.

- [ ] **Step 6: Pin the limit order.** Move the ordering and the limit into the package-private method `static List<Item> orderedMembers(Collection<Item> declared, IngredientPreference preference, int limit)` in `AggregateInputSlot`. Add this test to a new `TEST/aggregate/AggregateInputSlotTest.java` (with `TestMinecraftBootstrap`):

```java
@Test
void preferredItemSurvivesTheTagLimit() {
    List<Item> tag = List.of(Items.ACACIA_PLANKS, Items.BIRCH_PLANKS, Items.WARPED_PLANKS);
    assertEquals(List.of(Items.WARPED_PLANKS), AggregateInputSlot.orderedMembers(
            tag, IngredientPreference.of(List.of("minecraft:warped_planks")), 1));
    assertEquals(List.of(Items.ACACIA_PLANKS), AggregateInputSlot.orderedMembers(
            tag, IngredientPreference.of(List.of()), 1));
}
```

- [ ] **Step 7: Run** `./gradlew test`, then MINIMAL. Expected: everything passes, including the older aggregate tests.

- [ ] **Step 8: Commit:** `fix(aggregate): lead with the preferred ingredient instead of the first registry id`

---

### Task 5: Apply config changes to a running server

**Files:**
- Create: `MAIN/aggregate/IngredientPreferenceReloader.java`
- Modify: `MAIN/AeAllPattern.java` (constructor, mod bus)
- Test: `MAIN/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `AeAllPatternCommonConfig.ingredientPreference()`, `IngredientPreference.replaceCurrent`, `RecipeIndexService.invalidate()`, `AggregateProviderRefreshService.requestRefresh(MinecraftServer)`
- Produces:
  - `static void onLoading(ModConfigEvent.Loading event)` and `static void onReloading(ModConfigEvent.Reloading event)`; both ignore specs other than `AeAllPatternCommonConfig.SPEC`
  - `static boolean apply(@Nullable MinecraftServer server, IngredientPreference next)`: false when nothing changed. Without a server it only replaces the preference. With a server it replaces, invalidates and requests the refresh, and must run on the server thread

- [ ] **Step 1: Write the failing GameTest** `changedPreferenceReachesAPlacedProvider` with `batch = "ingredient_preference"`, because it changes global state over several ticks. Place a pattern provider and insert the chest recipe of Task 4, as in `pendingAggregateRecoversAfterGenerationChange`. Then:

```java
helper.assertFalse(IngredientPreferenceReloader.apply(server, IngredientPreference.current()),
        "an unchanged preference must not rebuild every catalog");
helper.assertTrue(IngredientPreferenceReloader.apply(server, IngredientPreference.of(List.of("minecraft:birch_planks"))),
        "a changed preference was not applied");
// After 5 ticks: the first possible input of the provider's pattern is BIRCH_PLANKS.
```

Restore the previous preference in an `@AfterBatch(batch = "ingredient_preference")` method, so a failed test cannot affect others.

- [ ] **Step 2: Run MINIMAL and see it fail.** Expected: compilation fails.

- [ ] **Step 3: Implement the class.** `onReloading` is called on the config watcher thread. Read the new value there and hand it over with `server.execute(() -> apply(server, next))`, where the server is `ServerLifecycleHooks.getCurrentServer()`. Register both listeners on the mod bus next to `registerConfig`.

- [ ] **Step 4: Run MINIMAL.** Expected: pass.

- [ ] **Step 5: Commit:** `feat(ingredients): apply a changed preference without a restart`

---

### Task 6: Documentation and final verification

**Files:**
- Modify: `README.md` (English and Chinese aggregate sections), `CHANGELOG.md` ("Unreleased"), `docs/product/limitations.md`, `docs/operations/troubleshooting.md`, `docs/product/feature-ideas.md` (M1 state)
- Modify: `src/main/resources/assets/aeallpattern/guides/aeallpattern/guide/aggregate_patterns.md` and its `_de_de` and `_zh_cn` versions

- [ ] **Step 1: Write the texts.** Each one says: what leads, the default, how to add an item, and that an empty list restores the old choice. The changelog entry also says: "Finish running crafting jobs before updating: patterns whose leading ingredient changes get a new definition. Set `aggregatePattern.ingredientPreference = []` to keep the old choice." The limitations page adds: slots stored as a plain list instead of a tag are ordered alphabetically within the same mod, because the scan stores them that way.

- [ ] **Step 2: Remove the issue 53 workaround** from `docs/operations/troubleshooting.md` and point to the option instead.

- [ ] **Step 3: Run the complete check:** `./gradlew clean check build`. Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Run the Project Infinity profile** with the properties of the `Project-Infinity-pack` job in `.github/workflows/build.yml`. Expected: all required tests pass.

- [ ] **Step 5: Run both phases of the restart test** as in the `restart-persistence` job. Expected: the saved pattern is still craftable after the restart.

- [ ] **Step 6: Commit:** `docs(ingredients): describe the ingredient preference`

- [ ] **Step 7: Check by hand in the pack.** Generate a pattern at the crafting table, open glass fiber in the management screen: it shows plain glass. Turn item substitution off and order one: only plain glass is used. If the pack has a stonecutting recipe that accepts a tag, check that its pattern leads with the vanilla item. Load a world saved with the previous version: selections, pins and rules are unchanged, and the patterns can be ordered. This step needs the player.
