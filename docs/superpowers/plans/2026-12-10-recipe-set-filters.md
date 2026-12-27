# Recipe Set Filters Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Three per-pattern rules for aggregate patterns (reversible pairs, duplicate merge, JEI-hidden skip) plus count-only detection of longer cycles.

**Architecture:** A pure-Java analysis (`aggregate/filter`, generic over the key type, JUnit-tested) runs over the children an aggregate pattern would publish *after* selection and the existing per-recipe filters. `AggregatePatternExpander` expands as today, converts the published `IPatternDetails` to shapes, runs the analysis once, drops excluded children and caches list + result together. Options, menus and screens expose the rules; the selection screen shows a reason per tile.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge, AE2 15.4.x, JEI 15 API, JUnit 5, Minecraft GameTest.

**Spec:** `docs/superpowers/specs/2026-12-10-recipe-set-filters-design.md`

## Global Constraints

- Branch `feat/recipe-dedupe-cycles` (from fork `mc/1.20.1`); build JDK: `JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot"`.
- All three rules default to **off** for old and new patterns; with all rules off, published children must be identical to today.
- No new dependencies. No Minecraft/AE2 types inside `RecipeSetFilter` (pure Java, ports to `main`).
- New saved data fields are optional with defaults (`recipe_filters`, `hidden_ingredients`).
- Generator message counts (spec §5): not implemented – rules are off at creation, so the message would never show counts; the settings status line (Task 8) carries them.
- Out of scope: Linker (`VirtualCraftingProvider`), `PackagedCraftingAdapter`, EMI scanner, removing longer cycles.
- Player-visible text in `en_us.json`, `de_de.json`, `zh_cn.json`.
- Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Verification commands: `./gradlew test` (JUnit) and `./gradlew runGameTestServer` (expect `All N required tests passed`).

## Review Focus

1. Tag input slot with one hidden alternative (Almost Unified copper ingot inside `#forge:ingots/copper`) → recipe must NOT be marked hidden. Test in Task 6.
2. Crafting compression 9 ingots → block is nine slots of 1 ingot each, not one slot of 9 → must still be detected as a reversible pair. Test in Task 2.
3. Player deselected the compress direction by hand, rule `KEEP_COMPRESSING` on → the decompress direction must stay published (deselected recipes are not analysed). Test in Task 7.
4. Option sync above 16 bits: `ContainerData` sends shorts; option bits 14–17 must survive menu sync (client button state matches server). Test in Task 5.
5. Rule flipped while the pattern sits in a provider → provider must republish (virtual id / cache key changes with the flags). Test in Task 7.

---

### Task 1: Filter core – shapes, hidden and duplicate rules

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/ReversibleMode.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilterSettings.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeShape.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/ExclusionReason.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilterResult.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilter.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilterTest.java`

**Interfaces:**
- Produces:
  - `enum ReversibleMode { OFF, KEEP_COMPRESSING, DROP_BOTH; ReversibleMode next(); }` (`next` cycles OFF→KEEP→DROP→OFF)
  - `record RecipeSetFilterSettings(ReversibleMode reversible, boolean mergeDuplicates, boolean skipHidden)` with `static final RecipeSetFilterSettings NONE` (OFF,false,false) and `boolean isActive()`
  - `record RecipeShape<K>(String patternId, String recipeId, boolean orderedInputs, List<Slot<K>> inputs, List<Amount<K>> outputs, boolean hidden)` with nested `record Slot<K>(Set<K> alternatives, long amount)` and `record Amount<K>(K key, long amount)`
  - `enum ExclusionReason { HIDDEN, DUPLICATE, REVERSIBLE }`
  - `record RecipeSetFilterResult(Map<String, ExclusionReason> excluded, int reversiblePairs, int droppedReversible, int mergedDuplicates, int skippedHidden, int cycleGroups, int recipesInCycles)` with `static final RecipeSetFilterResult EMPTY`, `boolean isExcluded(String patternId)`, `ExclusionReason reason(String patternId)` (null if kept)
  - `final class RecipeSetFilter { static <K> RecipeSetFilterResult analyze(List<RecipeShape<K>> recipes, RecipeSetFilterSettings settings) }`

- [ ] **Step 1: Write the failing tests** (keys are `String`s)

```java
@Test void inactiveSettingsReturnEmpty() {
    assertSame(RecipeSetFilterResult.EMPTY, RecipeSetFilter.analyze(List.of(shape("a","r:a",in("x",9),out("y",1))), RecipeSetFilterSettings.NONE));
}
@Test void hiddenRecipesSkippedWhenRuleOn() {
    var r = RecipeSetFilter.analyze(List.of(hidden("a"), plain("b")), new RecipeSetFilterSettings(ReversibleMode.OFF,false,true));
    assertEquals(ExclusionReason.HIDDEN, r.reason("a")); assertNull(r.reason("b")); assertEquals(1, r.skippedHidden());
}
@Test void duplicatesKeepSmallestRecipeId() {
    // same inputs/outputs, recipe ids "kubejs:copy" and "minecraft:orig"
    var r = analyzeDup(shape("p1","kubejs:copy",in("x",1),out("y",4)), shape("p2","minecraft:orig",in("x",1),out("y",4)));
    assertEquals(ExclusionReason.DUPLICATE, r.reason("p2")); // "kubejs:copy" < "minecraft:orig"
    assertNull(r.reason("p1")); assertEquals(1, r.mergedDuplicates());
}
@Test void differentAmountsAreNotDuplicates() { /* out("y",4) vs out("y",2) → excluded empty */ }
@Test void orderedInputsCompareBySlotOrder() { /* orderedInputs=true, slots [x,z] vs [z,x] → not duplicates; orderedInputs=false → duplicates */ }
@Test void alternativesComparedAsSets() { /* slot {x1,x2} vs {x2,x1} → duplicates */ }
@Test void duplicateTieBreaksOnPatternId() { /* same recipeId → smaller patternId kept */ }
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew test --tests "*RecipeSetFilterTest"` → FAIL (classes missing).

- [ ] **Step 3: Implement** the records and `analyze` with the hidden and duplicate passes. Evaluation order: hidden → duplicates → (reversible, Task 2) → (cycles, Task 3), each pass on survivors of the previous. Duplicate key: `orderedInputs` + inputs (as list when ordered, as multiset otherwise; slot = alternatives set + amount) + outputs list (key + amount, in order). Group by key, keep min by `(recipeId, patternId)`. Return `EMPTY` when `!settings.isActive()`. `excluded` is an unmodifiable map.

- [ ] **Step 4: Run tests** → PASS.

- [ ] **Step 5: Commit** `feat(filter): recipe set filter core with hidden and duplicate rules`

---

### Task 2: Reversible pair rule

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilter.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilterTest.java`

**Interfaces:** Consumes Task 1 types. No new public API.

Qualifying recipe ("conversion"): exactly one output entry, and every input slot has the same single alternative key `X` (`alternatives.size()==1`, all equal), `X != output key`. Its amounts are `a = sum of slot amounts`, `b = output amount`. Two conversions A (`a·X → b·Y`) and B (`c·Y → d·X`) form a pair iff `a·c == b·d` (use `Math.multiplyExact`, skip on overflow).

- [ ] **Step 1: Write failing tests**

```java
@Test void nineSlotCompressionPairDetected() { // crafting: 9 slots × 1 ingot → 1 block; block → 9 ingots
    var r = analyze(KEEP, comp("c", 9 /*slots of 1*/), decomp("d", 1, 9));
    assertEquals(ExclusionReason.REVERSIBLE, r.reason("d")); assertNull(r.reason("c"));
    assertEquals(1, r.reversiblePairs()); assertEquals(1, r.droppedReversible());
}
@Test void dropBothRemovesBoth() { /* DROP_BOTH → c and d REVERSIBLE, droppedReversible 2 */ }
@Test void proportionalAmountsCount() { /* 18 X → 2 Y with 1 Y → 9 X → pair */ }
@Test void nonInverseAmountsIgnored() { /* 9 X → 1 Y with 1 Y → 4 X → no pair */ }
@Test void oneToOneKeptButCountedUnderKeepCompressing() { /* 1 X → 1 Y, 1 Y → 1 X: KEEP → none excluded, reversiblePairs 1; DROP_BOTH → both excluded */ }
@Test void tagSlotDoesNotQualify() { /* slot alternatives {x,x2} → not a conversion */ }
@Test void offModeExcludesNothing() { /* OFF with mergeDuplicates on → no REVERSIBLE */ }
```

- [ ] **Step 2: Run** `./gradlew test --tests "*RecipeSetFilterTest"` → new tests FAIL.
- [ ] **Step 3: Implement** the reversible pass: index conversions by `(X,Y)`; for each A with a matching B (counted once per unordered pair of recipes), `KEEP_COMPRESSING` excludes the decompressing recipe (output amount > input amount) and keeps the compressing one; a 1⇄1 pair (input amount == output amount on both sides) excludes nothing under KEEP; `DROP_BOTH` excludes both. A recipe already excluded keeps its first reason.
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** `feat(filter): detect and filter reversible recipe pairs`

---

### Task 3: Longer cycle counting and scale bound

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilter.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeSetFilterTest.java`

**Interfaces:** fills `cycleGroups`, `recipesInCycles` of the result. Nothing is excluded.

Graph: from surviving recipes with exactly one output entry, an edge from each slot's *primary* key (first element in iteration order of a `LinkedHashSet`; Task 4 builds slots with the primary first) to the output key. Strongly connected components with ≥ 3 nodes, iterative Tarjan (explicit stack). `recipesInCycles` = surviving single-output recipes whose output key and at least one primary input key are in the same counted component.

- [ ] **Step 1: Write failing tests**

```java
@Test void threeCycleCountedNotRemoved() { /* a→b, b→c, c→a with mergeDuplicates on: excluded empty, cycleGroups 1, recipesInCycles 3 */ }
@Test void twoCycleIsNotALongerCycle() { /* x⇄y only → cycleGroups 0 */ }
@Test void reversiblePairRemovedBeforeCycleCount() { /* DROP_BOTH removes x⇄y, remaining chain no cycle → 0 */ }
@Test void hundredThousandRecipesUnderTwoSeconds() {
    // 100_000 chain recipes k_i → k_{i+1} plus one back edge closing a 100k-node cycle, settings mergeDuplicates on
    long start = System.nanoTime(); var r = RecipeSetFilter.analyze(chain(100_000), dupOnly);
    assertTrue(System.nanoTime() - start < 2_000_000_000L); assertEquals(1, r.cycleGroups()); // no StackOverflowError
}
```

- [ ] **Step 2: Run** → FAIL.
- [ ] **Step 3: Implement** the cycle pass (iterative Tarjan).
- [ ] **Step 4: Run** `./gradlew test --tests "*RecipeSetFilterTest"` → PASS.
- [ ] **Step 5: Commit** `feat(filter): count longer recipe cycles`

---

### Task 4: Pattern options carry the rules

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/RecipeFilterOptions.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternOptions.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternOptionsTest.java`

**Interfaces:**
- Produces:
  - `record RecipeFilterOptions(ReversibleMode reversible, boolean mergeDuplicates, boolean skipHidden)` with `static final RecipeFilterOptions NONE`, `static final Codec<RecipeFilterOptions> CODEC` (fields `reversible` as string `off|keep_compressing|drop_both`, `merge_duplicates`, `skip_hidden`, all optional, default off), `RecipeSetFilterSettings toSettings()`.
  - `AggregatePatternOptions` gains a 15th component `RecipeFilterOptions recipeFilters` (last). Existing constructors without it pass `RecipeFilterOptions.NONE`. Accessor `recipeFilters()`; convenience `withRecipeFilters(RecipeFilterOptions)`.
  - CODEC: the existing 14 fields stay; the new one is `RecipeFilterOptions.CODEC.optionalFieldOf("recipe_filters", RecipeFilterOptions.NONE)` (15 ≤ 16 group limit).
  - `flags()` bits: 14–15 = `reversible.ordinal()`, 16 = `mergeDuplicates`, 17 = `skipHidden`. `fromFlags` reads them (ordinal 3 → OFF). Constant `AggregatePatternOptions.FLAG_BITS = 18`.

- [ ] **Step 1: Write failing tests**

```java
@Test void defaultsHaveNoRecipeFilters() { assertEquals(RecipeFilterOptions.NONE, AggregatePatternOptions.DEFAULT.recipeFilters()); }
@Test void flagsRoundTripRecipeFilters() {
    var o = AggregatePatternOptions.DEFAULT.withRecipeFilters(new RecipeFilterOptions(ReversibleMode.DROP_BOTH, true, true));
    assertEquals(o, AggregatePatternOptions.fromFlags(o.flags())); assertTrue(o.flags() >= 1 << 14);
}
@Test void oldNbtWithoutRecipeFiltersDecodesToNone() { /* decode JsonOps/NbtOps map with only the 14 old fields → recipeFilters NONE */ }
@Test void codecRoundTripKeepsRecipeFilters() { /* encode → decode equals */ }
```

- [ ] **Step 2: Run** `./gradlew test --tests "*AggregatePatternOptionsTest"` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew test` → all PASS (existing option tests unchanged).
- [ ] **Step 5: Commit** `feat(options): store recipe set filter rules on aggregate patterns`

---

### Task 5: Menus and screens expose the rules

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/IntDataSlots.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternConfigMenu.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSelectionMenu.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/AggregatePatternConfigScreen.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/AggregatePatternSelectionScreen.java`
- Modify: `src/main/resources/assets/aeallpattern/lang/en_us.json`, `de_de.json`, `zh_cn.json`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/IntDataSlotsTest.java`

**Interfaces:**
- Produces:
  - `final class IntDataSlots { static int low(int v); static int high(int v); static int join(int low, int high); }` (16-bit halves; `ContainerData` values travel as shorts).
  - Config menu ids: `CYCLE_REVERSIBLE_RECIPES = 14`, `TOGGLE_MERGE_DUPLICATE_RECIPES = 15`, `TOGGLE_SKIP_HIDDEN_RECIPES = 16`. Selection menu option indices 14 (cycle), 15, 16 via existing `optionButtonId(index)`.
  - Both menus sync option flags with two data slots (low/high) instead of one `& 16383` slot.
- Behaviour: the reversible button cycles `ReversibleMode.next()` (server computes new options, not XOR). The three entries are **hidden and rejected server-side when the config menu is opened for a Linker** (`linkerPos != null`). Reversible uses `AggregateConfigStepButton` with label `"<name>: <Off|Keep compressing|Drop both>"`; the two toggles use `AggregateConfigOptionButton` like their neighbours. The screen grows by the rows needed (layout is the builder's call).
- Lang keys (en values; de/zh translate):
  - `gui.aeallpattern.aggregate_config.reversible_recipes` = "Reversible recipes", `.off` = "Off", `.keep_compressing` = "Keep compressing", `.drop_both` = "Drop both", `.tooltip` = "Recipe pairs that undo each other exactly (9 ingots → block, block → 9 ingots). Keep compressing keeps the many-to-one direction; 1 ⇄ 1 pairs are only removed by Drop both."
  - `gui.aeallpattern.aggregate_config.merge_duplicate_recipes` = "Merge duplicate recipes", `.tooltip` = "Recipes with identical inputs and outputs but different IDs (e.g. KubeJS copies) are published once."
  - `gui.aeallpattern.aggregate_config.skip_hidden_recipes` = "Skip recipes with hidden items", `.tooltip` = "Skips recipes whose output, or a whole input slot, is hidden in JEI (e.g. by Almost Unified). Only patterns created from a JEI scan carry this information."

- [ ] **Step 1: Write failing test** `IntDataSlotsTest.roundTripsEighteenBitFlags`: for `v` in `{0, 16383, 1<<14 | 1<<17, 0x3FFFF}` → `join(low(v), high(v)) == v`, and `low/high` each fit in `0..0xFFFF`.
- [ ] **Step 2: Run** `./gradlew test --tests "*IntDataSlotsTest"` → FAIL.
- [ ] **Step 3: Implement** `IntDataSlots`, the two-slot sync in both menus, the new ids/handlers, buttons and lang entries.
- [ ] **Step 4: Run** `./gradlew test` → PASS; `./gradlew runGameTestServer` → all pass (menus still load).
- [ ] **Step 5: Manual check** in `./gradlew runClient`: open an aggregate pattern's settings, cycle reversible through all three states, toggle the two others, reopen → states persist; open a Linker's settings → the three entries are absent.
- [ ] **Step 6: Commit** `feat(ui): settings for reversible, duplicate and hidden recipe rules`

---

### Task 6: Hidden-ingredient mark from the JEI scan

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregateRecipe.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/client/JeiHiddenIngredients.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/ClientJeiAggregateScanner.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/AggregateRecipeHiddenTest.java`

**Interfaces:**
- Produces:
  - `AggregateRecipe` gains last component `boolean hiddenIngredients`; CODEC field `hidden_ingredients` optional default `false`; STREAM_CODEC writes it last. Existing constructors pass `false`. `AggregateRecipe withHiddenIngredients(boolean)`.
  - `final class JeiHiddenIngredients { static boolean isHidden(List<List<Boolean>> inputSlotAlternativesHidden, List<Boolean> outputsHidden) }` – pure rule: true if any output hidden, or any input slot whose list is non-empty and all `true`. The scanner fills the booleans via `runtime.getJeiHelpers().getIngredientVisibility().isIngredientVisible(typedIngredient)` (negated) for each slot's displayed ingredients and each output.

- [ ] **Step 1: Write failing tests**

```java
@Test void tagSlotWithOneHiddenAlternativeIsNotHidden() { assertFalse(JeiHiddenIngredients.isHidden(List.of(List.of(false, true)), List.of(false))); }
@Test void fullyHiddenInputSlotIsHidden() { assertTrue(JeiHiddenIngredients.isHidden(List.of(List.of(true)), List.of(false))); }
@Test void hiddenOutputIsHidden() { assertTrue(JeiHiddenIngredients.isHidden(List.of(List.of(false)), List.of(true))); }
@Test void hiddenFlagSurvivesCodec() { /* AggregateRecipe with hiddenIngredients=true → CODEC encode/decode → true; old data without field → false */ }
```
(If `JeiHiddenIngredients` in `client` cannot load JEI classes in JUnit, keep the pure method free of JEI types – it only takes booleans.)

- [ ] **Step 2: Run** `./gradlew test --tests "*AggregateRecipeHiddenTest"` → FAIL.
- [ ] **Step 3: Implement** field, codecs, pure rule and the scanner wiring (`destination.add(new AggregateRecipe(...).withHiddenIngredients(hidden))`).
- [ ] **Step 4: Run** `./gradlew test` and `./gradlew runGameTestServer` → PASS.
- [ ] **Step 5: Commit** `feat(scan): mark JEI recipes with hidden ingredients`

---

### Task 7: Expansion applies the rules

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/filter/PatternShapes.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternExpander.java`
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `RecipeSetFilter.analyze`, `RecipeFilterOptions.toSettings()`, `AggregateRecipe.hiddenIngredients()`.
- Produces:
  - `final class PatternShapes { static RecipeShape<AEKey> of(AggregateRecipe recipe, IPatternDetails details) }` – inputs from `details.getInputs()` (alternatives = keys of `getPossibleInputs()`, primary first; amount = first possible input amount × `getMultiplier()`), outputs from `details.getOutputs()`, `orderedInputs = recipe.kind() != PROCESSING`, `hidden = recipe.hiddenIngredients()`.
  - Cache value becomes `record Expansion(List<IPatternDetails> children, RecipeSetFilterResult filter)` (private in the expander).
  - `public static RecipeSetFilterResult filterResult(ItemStack aggregateStack, Level level)` – cached result, computing a synchronous `expand` if cold; `EMPTY` when no rule is active.
- Behaviour: in `expand`, after the per-recipe loop, when `options.recipeFilters().toSettings().isActive()` build shapes for the published `(recipe, details)` pairs, analyse, remove excluded children, cache `Expansion`. The scheduled job does the same once at completion, before caching and before running callbacks (partial lists before completion are unfiltered – acceptable, they are replaced on completion). `expandFirst` with an active rule returns `expand(...).get(0)` (or null) instead of the shortcut. The options flags are already in `CacheKey` and in each child's virtual id prefix, so flipping a rule invalidates caches and makes providers republish.

- [ ] **Step 1: Write failing GameTests** in `CoreGameTests` (default batch, synchronous mode), using a library with crafting recipes `9 iron_ingot (9 slots) → iron_block`, `iron_block → 9 iron_ingot`, and a content duplicate of the block recipe with another recipe id:
  - `recipeFiltersOffPublishAll`: rules off → 3 children published.
  - `keepCompressingDropsDecompress`: `KEEP_COMPRESSING` → children are the block recipe(s) only; `filterResult(...).reason(decompressId) == REVERSIBLE`.
  - `mergeDuplicatesPublishesOnce`: `mergeDuplicates` → one block recipe, the smaller recipe id kept.
  - `deselectedCompressKeepsDecompress` (Review Focus 3): selection disables both block recipes, `KEEP_COMPRESSING` → the decompress recipe is still published.
  - `flippingRuleChangesPublishedChildren` (Review Focus 5): expand with rules off, then set `KEEP_COMPRESSING` on the same stack → second `expand` returns the filtered list (not the cached unfiltered one).
  - `hiddenRecipesSkipped`: one recipe with `hiddenIngredients=true`, `skipHidden` on → not published.
- [ ] **Step 2: Run** `./gradlew runGameTestServer` → new tests FAIL.
- [ ] **Step 3: Implement** `PatternShapes` and the expander changes.
- [ ] **Step 4: Run** `./gradlew runGameTestServer` → `All N required tests passed`; `./gradlew test` → PASS.
- [ ] **Step 5: Commit** `feat(expander): apply recipe set filters when expanding aggregate patterns`

---

### Task 8: Feedback in the selection and settings screens

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSelectionMenu.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternConfigMenu.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/AggregatePatternSelectionScreen.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/AggregatePatternConfigScreen.java`
- Modify: lang files (3)
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `AggregatePatternExpander.filterResult`, `IntDataSlots`.
- Produces:
  - `AggregatePatternSelectionMenu.Entry` gains `ExclusionReason excludedBy` (nullable); its stream encoding adds one byte (`0` = none, `1 + ordinal`). `entriesFromRecipes(List<AggregateRecipe>, int page, RecipeSetFilterResult filter)` overload; the old overloads pass `EMPTY`.
  - Both menus sync the five counters (`reversiblePairs`, `droppedReversible`, `mergedDuplicates`, `skippedHidden`, `recipesInCycles`) plus `cycleGroups` via `IntDataSlots` (two slots each), recomputed server-side when the menu opens and after each rule change. Linker config menu: counters stay 0 and are not shown.
- Screens: one status line under the rule buttons when any rule is on: `gui.aeallpattern.aggregate_config.filter_status` = "Removed: %s reversible, %s duplicates, %s hidden · Longer cycles: %s (%s recipes, not removed)". Selection tiles with `excludedBy != null` render dimmed and add tooltip line `gui.aeallpattern.selection.excluded_by.hidden|duplicate|reversible` = "Excluded by rule: hidden items | duplicate | reversible recipe".

- [ ] **Step 1: Write failing GameTest** `selectionEntriesCarryExclusionReason`: library from Task 7, `KEEP_COMPRESSING` on → `entriesFromRecipes(recipes, 0, filterResult)` gives `REVERSIBLE` for the decompress entry and `null` for the others; entry stream codec round trip keeps the reason.
- [ ] **Step 2: Run** `./gradlew runGameTestServer` → FAIL.
- [ ] **Step 3: Implement** entries, counters, status line, tile rendering, lang keys.
- [ ] **Step 4: Run** `./gradlew runGameTestServer` and `./gradlew test` → PASS.
- [ ] **Step 5: Manual check** in `runClient` with a crafting-table aggregate pattern: turn on `Keep compressing` → status line shows counts; selection screen shows the decompress tiles dimmed with the reason tooltip.
- [ ] **Step 6: Commit** `feat(ui): show recipe filter results in settings and selection screens`

---

### Task 9: Docs

**Files:**
- Modify: `docs/product/limitations.md` (zh; replace the line claiming a recursive-duplication filter)
- Modify: `README.md` (short section on the three rules, en/zh as the README is organised), guide book pages if the repo has en/de/zh guide entries for pattern settings (`grep -rl "skip_durability" src/main/resources/assets/aeallpattern` to find them)
- Modify: `CHANGELOG.md` (Unreleased)

- [ ] **Step 1:** Update `limitations.md`: rules exist and are opt-in; longer cycles (3+ recipes) are only counted; Linker / packaged paths not yet covered; hidden-item rule only for JEI-scanned patterns.
- [ ] **Step 2:** README / guide sections and CHANGELOG entry referencing LangQi99/ae-all-pattern#40 and #39.
- [ ] **Step 3:** `./gradlew build` → BUILD SUCCESSFUL (lang JSON valid, guide parses).
- [ ] **Step 4: Commit** `docs: recipe set filter rules and limitations`
