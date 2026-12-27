# Aggregate Pattern Rules Tab Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A "Rules" tab for aggregate patterns: exclusion rules and option rules defined by search queries, per-recipe crafting options, and three-state manual tile states. This replaces deselecting recipes one click at a time.

**Architecture:**
- A pure-Java rules model and evaluator in the new package `aggregate/rules` decide, per recipe, whether it is published and which options it uses. Both are JUnit-tested with stub matchers.
- `AggregatePatternExpander.expandOne` asks the evaluator instead of `AggregatePatternSelection`. Its public API is unchanged, so all compat mixins inherit the behavior.
- The old selection NBT is migrated into the new component, using the current catalog. Virtual ids stay identical for migrated patterns that have no rules.
- The selection menu and screen gain a third tab, new payloads for editing rules, and a rule editor sub-screen.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge, AE2 15.4.x, JUnit 5, Minecraft GameTest.

**Spec:** `docs/superpowers/specs/2026-12-15-aggregate-rules-tab-design.md`

## Global Constraints

- Base branch `mc/1.20.1` (fork Papxx/ae-all-pattern). Work branch: `claude/aggregate-patterns-recipe-selection-438e4e`. Build JDK: `JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot"`.
- **Modpack compatibility (hard):**
  - The public `AggregatePatternExpander` methods (`expand`, `expandScheduled`, `expandScheduledWithStatus`, `expandFirst`, `firstChildOrPending`, `expandRecipe`, `filterResult`, `cachedFilterResult`) keep their signatures.
  - No new dependencies, no new mixins.
  - Saved patterns publish the same children with the same virtual ids until the player adds a rule or a per-recipe option.
- Patterns without rules: no extra per-recipe work beyond one empty-check. The cold-expansion budget (`SCHEDULED_MAX_STEPS_PER_TICK`) is untouched.
- Exclusion rules and options are per recipe. Partial scheduled expansions keep publishing while only these are active. Only the recipe set filters withhold partial lists, as they do today.
- Only option bits 0–13 of `AggregatePatternOptions.flags()` are overridable (`OptionOverrides.OVERRIDABLE_MASK = 0x3FFF`). Recipe set filters (bits 14–17) stay pattern-wide.
- Limits:
  - `MAX_RULES = 32`.
  - Rule query length 1–64, the same as the search box.
  - Pattern ids ≤ 160 (`AggregatePatternSelection.MAX_ID_LENGTH`).
- New NBT key: `aggregate_pattern_rules`. The old `aggregate_pattern_selection` key is only read for migration and cleared afterwards.
- Out of scope:
  - Linker (`VirtualCraftingProvider`), `PackagedCraftingAdapter`, EMI scanner.
  - Redesign of the Settings tab.
  - Recipe-namespace token, tab completion.
- Player-visible text goes into `en_us.json`, `de_de.json` and `zh_cn.json`. Guide pages: `guides/aeallpattern/guide/{,_de_de/,_zh_cn/}aggregate_patterns.md`.
- Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Verification: `./gradlew test` (JUnit) and `./gradlew runGameTestServer` (expect `All N required tests passed`).

## Review Focus

1. **Old pattern with an inverted selection, sitting in a provider while the mod updates:** after migration it must publish the same children with byte-identical virtual ids, so running crafting jobs are not orphaned. Test in Task 5 (`migratedInvertedSelectionKeepsVirtualIds`).
2. **Pack update adds and removes recipes in a migrated pattern:** manual states and per-recipe options of removed ids are dropped. New recipes follow the rules (published when no rule matches). Test in Task 2 (`reconcileDropsMissingAndNewFollowRules`).
3. **Two option rules set the same option to opposite values:** the later rule wins, and moving it up flips the result. Test in Task 3 (`laterOptionRuleWinsAndReorderFlips`).
4. **A purely negated query such as `!@minecraft` matches almost everything:** it is a valid rule, and its count shows the size. A blank query is rejected at every entry point, both codec and payload. Test in Task 2 (`blankQueryRejected`) and Task 1 (`negatedOnlyQueryMatches`).
5. **The 33rd rule:** the server refuses it without corrupting the list, and the client's "+ New rule" button is disabled at 32. Test in Task 6 (`ruleLimitEnforced`).

---

### Task 1: Search – `$` wildcard and recipe-level matcher

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSearch.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSearchQueryTest.java`

**Interfaces:**
- Produces:
  - `static boolean globMatches(String glob, String text)` (package-private). `*` means any characters, the match is anchored at both ends, and every other character is literal.
  - In `SearchQuery.matches`, a TAG token whose term contains `*` uses `globMatches` against the full tag id. Without `*` it uses `contains`, as today.
  - `public static boolean matchesRecipe(AggregateRecipe recipe, SearchQuery query, AggregateSearchMode mode, Function<AEKey,String> lowerCaseName)` – the existing private logic, made public with the mode semantics of `filterRecipes`.
  - `public static Function<AEKey,String> cachingNameLookup()`, which returns a new per-call caching lower-case name function.

- [ ] **Step 1: Write the failing tests**

```java
@Test void globIsAnchored() {
    assertTrue(AggregatePatternSearch.globMatches("*/copper", "forge:ingots/copper"));
    assertFalse(AggregatePatternSearch.globMatches("*/copper", "forge:ingots/copper_alloy"));
    assertTrue(AggregatePatternSearch.globMatches("forge:*/iron", "forge:nuggets/iron"));
    assertFalse(AggregatePatternSearch.globMatches("forge:*/iron", "c:nuggets/iron"));
}
@Test void tagWildcardMatchesFamily() {   // Items.IRON_INGOT is in forge:ingots/iron
    assertTrue(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "$*/iron"));
    assertFalse(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "$*/iro"));
    assertTrue(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "$ingots/ir")); // substring kept
}
@Test void negatedOnlyQueryMatches() {
    assertTrue(AggregatePatternSearch.matchesStack(AEItemKey.of(Items.IRON_INGOT), "!@mekanism"));
}
```

- [ ] **Step 2: Run** `./gradlew test --tests "*AggregatePatternSearchQueryTest"`. Expected: FAIL (`globMatches` undefined).
- [ ] **Step 3: Implement** `globMatches`, the TAG branch and `matchesRecipe`/`cachingNameLookup`. Make `filterRecipes` call the new public `matchesRecipe`, so the logic has one source.
- [ ] **Step 4: Run** the same command. Expected: PASS, and the existing oracle tests in the file stay green.
- [ ] **Step 5: Commit** `feat(search): $ tag wildcard and public recipe matcher`

---

### Task 2: Rules model

**Files:**
- Create in `src/main/java/io/github/langqi99/aeallpattern/aggregate/rules/`: `OptionOverrides.java`, `RuleAction.java`, `RecipeRule.java`, `ManualState.java`, `AggregatePatternRules.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/rules/AggregatePatternRulesTest.java`

**Interfaces:**
- Produces:
  - `record OptionOverrides(int setMask, int valueMask)`
    - Constants: `OVERRIDABLE_MASK = 0x3FFF`, `NONE`.
    - The compact constructor masks both values with `OVERRIDABLE_MASK` and clears value bits that are not in `setMask`.
    - `@Nullable Boolean get(int bit)`, `OptionOverrides with(int bit, @Nullable Boolean value)`.
    - `boolean isEmpty()`, `int count()`.
    - `AggregatePatternOptions applyTo(AggregatePatternOptions base)` → `AggregatePatternOptions.fromFlags((base.flags() & ~setMask) | valueMask)`.
    - Codecs: `CODEC` (fields `set`, `value`), `STREAM_CODEC`.
  - `enum RuleAction { EXCLUDE, SET_OPTIONS }`
  - `enum ManualState { FOLLOW, FORCED_ON, FORCED_OFF }`
  - `record RecipeRule(String query, AggregateSearchMode scope, RuleAction action, OptionOverrides overrides)`
    - Constant `MAX_QUERY_LENGTH = 64`.
    - The constructor rejects a blank query or a query longer than 64 characters with `IllegalArgumentException`, and normalizes `overrides` to `NONE` for `EXCLUDE`.
    - Codecs: `CODEC` (fields `query`, `scope` as lower-case name, `action`, `overrides` optional), `STREAM_CODEC`.
  - `record AggregatePatternRules(List<RecipeRule> rules, Map<String, Boolean> manual, Map<String, OptionOverrides> recipeOptions)`
    - `manual`: the value `true` means forced on. Insertion-ordered immutable copies. Constant `MAX_RULES = 32`. Constant `EMPTY`.
    - Queries: `isEmpty()`, `hasRulesOrOptions()`, `ManualState manualState(String id)`.
    - Copy-on-write methods:
      - `withManual(String id, ManualState s)`
      - `withoutManual(Collection<String> ids)`
      - `withoutAllManual()`
      - `withRuleAdded(RecipeRule r)`: returns `this` when the list is at `MAX_RULES`.
      - `withRuleReplaced(int i, RecipeRule r)`
      - `withRuleRemoved(int i)`
      - `withRuleMoved(int i, int delta)`
      - `withRecipeOptions(String id, OptionOverrides o)`: empty `o` removes the entry.
    - `AggregatePatternRules reconciled(Collection<String> currentIds)`: drops manual and recipe-option entries whose ids are gone.
    - `static AggregatePatternRules migrate(AggregatePatternSelection old, Collection<String> currentIds)`.
    - `AggregatePatternSelection legacySelection(Collection<String> currentIds)`: the selection that the manual states alone represent, reconciled. Used for virtual-id compatibility in Task 5.
    - Codecs: `CODEC` (fields `rules`, `manual` as a list of `{id, on}`, `recipe_options` as a list of `{id, overrides}`), `STREAM_CODEC`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void overridesApplyOnlySetBits() {
    var base = AggregatePatternOptions.DEFAULT;                         // bit 7 removeInputFluids = false
    var o = OptionOverrides.NONE.with(7, true).with(1, false);
    assertTrue(o.applyTo(base).removeInputFluids());
    assertFalse(o.applyTo(base).ignoreOutputComponents());
    assertEquals(base.skipProbabilisticMainOutput(), o.applyTo(base).skipProbabilisticMainOutput());
    assertEquals(base.recipeFilters(), o.applyTo(base).recipeFilters());
    assertNull(o.with(7, null).get(7));
}
@Test void blankQueryRejected() {
    assertThrows(IllegalArgumentException.class, () -> new RecipeRule("  ", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
    assertThrows(IllegalArgumentException.class, () -> new RecipeRule("x".repeat(65), AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
}
@Test void migrateNonInvertedKeepsDisabledAsForcedOff() {
    var old = new AggregatePatternSelection(false, List.of("b"));
    var r = AggregatePatternRules.migrate(old, List.of("a", "b", "c"));
    assertEquals(ManualState.FOLLOW, r.manualState("a"));
    assertEquals(ManualState.FORCED_OFF, r.manualState("b"));
    assertEquals(old.reconciled(List.of("a","b","c")), r.legacySelection(List.of("a","b","c")));
}
@Test void migrateInvertedForcesEverythingElseOff() {
    var old = new AggregatePatternSelection(true, List.of("a"));
    var r = AggregatePatternRules.migrate(old, List.of("a", "b", "c"));
    assertEquals(ManualState.FORCED_ON, r.manualState("a"));
    assertEquals(ManualState.FORCED_OFF, r.manualState("b"));
    assertEquals(ManualState.FORCED_OFF, r.manualState("c"));
    assertEquals(old.reconciled(List.of("a","b","c")), r.legacySelection(List.of("a","b","c")));
}
@Test void reconcileDropsMissingAndNewFollowRules() {
    var r = AggregatePatternRules.migrate(new AggregatePatternSelection(true, List.of("a")), List.of("a", "b"))
            .withRecipeOptions("b", OptionOverrides.NONE.with(0, true))
            .reconciled(List.of("a", "c"));
    assertFalse(r.manual().containsKey("b"));
    assertFalse(r.recipeOptions().containsKey("b"));
    assertEquals(ManualState.FOLLOW, r.manualState("c"));
}
@Test void ruleLimitAndMoves() {
    var r = AggregatePatternRules.EMPTY;
    for (int i = 0; i < 33; i++) r = r.withRuleAdded(new RecipeRule("q" + i, AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE));
    assertEquals(32, r.rules().size());
    assertEquals("q1", r.withRuleMoved(1, -1).rules().get(0).query());
    assertSame(r, r.withRuleMoved(0, -1));   // out of range: unchanged
}
@Test void codecRoundTrip() { /* JsonOps encode→decode equals for a rules object with 2 rules, 2 manual, 1 recipe option */ }
```

- [ ] **Step 2: Run** `./gradlew test --tests "*AggregatePatternRulesTest"`. Expected: FAIL (classes missing).
- [ ] **Step 3: Implement** the five types.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `feat(rules): rules model, overrides, migration from selection`

---

### Task 3: Rule evaluator

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/rules/RuleEvaluator.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/rules/RuleEvaluatorTest.java`

**Interfaces:**
- Consumes: the Task 2 types.
- Produces:
  - `record Resolution(boolean published, AggregatePatternOptions options, Decider decider, int ruleIndex)` with `enum Decider { NONE, MANUAL, RULE }`. `ruleIndex` is -1 unless `decider == RULE`. For a published recipe it is the excluding or last option-setting rule.
  - `static Resolution resolve(String patternId, AggregatePatternRules rules, AggregatePatternOptions base, IntPredicate ruleMatches)`. `ruleMatches.test(i)` says whether rule `i` matches this recipe. Precedence is exactly as in the spec:
    1. `FORCED_ON` publishes and `FORCED_OFF` does not.
    2. Otherwise any matching `EXCLUDE` rule excludes the recipe.
    3. Options are resolved per bit: the recipe override first, then the last matching `SET_OPTIONS` rule that sets the bit, then `base`.
  - `static boolean wouldPublishByRules(String patternId, AggregatePatternRules rules, IntPredicate ruleMatches)` returns the result while ignoring the manual state. The tile click in Task 6 uses it.

- [ ] **Step 1: Write the failing tests** (rules: 0 = `EXCLUDE`, 1 = `SET_OPTIONS` bit 7 on, 2 = `SET_OPTIONS` bit 7 off)

```java
@Test void excludeRuleRemovesUnlessForcedOn() {
    var rules = rulesWith(exclude("@mekanism"));
    assertFalse(RuleEvaluator.resolve("a", rules, BASE, i -> true).published());
    assertTrue(RuleEvaluator.resolve("a", rules.withManual("a", ManualState.FORCED_ON), BASE, i -> true).published());
    assertEquals(Decider.MANUAL, RuleEvaluator.resolve("a", rules.withManual("a", ManualState.FORCED_ON), BASE, i -> true).decider());
}
@Test void forcedOffBeatsNoMatch() {
    assertFalse(RuleEvaluator.resolve("a", AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_OFF), BASE, i -> false).published());
}
@Test void laterOptionRuleWinsAndReorderFlips() {
    var rules = rulesWith(setOpt(7, true), setOpt(7, false));
    assertFalse(RuleEvaluator.resolve("a", rules, BASE, i -> true).options().removeInputFluids());
    assertTrue(RuleEvaluator.resolve("a", rules.withRuleMoved(1, -1), BASE, i -> true).options().removeInputFluids());
}
@Test void recipeOverrideBeatsRules() {
    var rules = rulesWith(setOpt(7, true)).withRecipeOptions("a", OptionOverrides.NONE.with(7, false));
    assertFalse(RuleEvaluator.resolve("a", rules, BASE, i -> true).options().removeInputFluids());
}
@Test void emptyRulesReturnBaseUnchanged() {
    var r = RuleEvaluator.resolve("a", AggregatePatternRules.EMPTY, BASE, i -> { throw new AssertionError("must not match"); });
    assertTrue(r.published()); assertSame(BASE, r.options()); assertEquals(Decider.NONE, r.decider());
}
```

- [ ] **Step 2: Run** `./gradlew test --tests "*RuleEvaluatorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** The `EMPTY` path must not call `ruleMatches`, which is what makes patterns without rules free.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `feat(rules): precedence evaluator`

---

### Task 4: Storage, migration on open, item tooltip

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/registry/ModDataComponents.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/rules/AggregatePatternRulesStore.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternItem.java`
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java`

**Interfaces:**
- Produces:
  - `ModDataComponents`: `getAggregatePatternRules(ItemStack)` (`@Nullable`), `setAggregatePatternRules(ItemStack, AggregatePatternRules)`, `clearAggregatePatternRules(ItemStack)`, key `aggregate_pattern_rules`.
  - `AggregatePatternRulesStore.load(ItemStack stack, List<String> currentIds)` returns `AggregatePatternRules`. It runs these steps in order:
    1. If the new key exists, reconcile it.
    2. Otherwise, if the old selection exists, migrate it and clear the old key.
    3. Otherwise return `EMPTY`.
    4. Write back only when the value changed. Store nothing when the result `isEmpty()`, and clear the key in that case.
  - `AggregatePatternItem.openSelectionMenu` uses the store and passes `AggregatePatternRules` to the menu (see Task 6 for the constructor).
  - The tooltip `selected_count` line is computed from the manual states when `!rules.hasRulesOrOptions()`, and from the legacy selection while it is not migrated yet. Otherwise it is omitted. A new line `tooltip.aeallpattern.aggregate_pattern.rule_count` shows "%s rules" when rules exist.

- [ ] **Step 1: Write the failing GameTest** `rulesStoreMigratesOldSelectionOnce`:
  1. Build an aggregate stack whose library has recipes `a,b,c`, using the existing CoreGameTests helper pattern (search for `AggregatePatternLibrary` in `CoreGameTests`), and set the old selection to `(true,[a])`.
  2. Call `AggregatePatternRulesStore.load`.
  3. Assert that the old key is gone, the new key is present, `manualState(b) == FORCED_OFF`, and that a second `load` returns an equal value without rewriting (`stack.getTag()` is unchanged by `equals`).
- [ ] **Step 2: Run** `./gradlew runGameTestServer`. Expected: FAIL (store missing).
- [ ] **Step 3: Implement** the storage accessors, the store and the item changes.
- [ ] **Step 4: Run** `./gradlew runGameTestServer`. Expected: `All N required tests passed`.
- [ ] **Step 5: Commit** `feat(rules): NBT storage and selection migration`

---

### Task 5: Expander integration (compatibility-critical)

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/aggregate/rules/CompiledRules.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternExpander.java`
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `RuleEvaluator.resolve` (Task 3), `AggregatePatternRulesStore.load` (Task 4), `AggregatePatternSearch.matchesRecipe`/`cachingNameLookup` (Task 1).
- Produces:
  - `final class CompiledRules` with `static CompiledRules of(AggregatePatternRules rules)`, which parses every query once.
  - `RuleEvaluator.Resolution resolve(AggregateRecipe recipe, AggregatePatternOptions base)`, which evaluates `ruleMatches` lazily with `matchesRecipe` and one name cache per `CompiledRules` instance.
  - `boolean matches(int ruleIndex, AggregateRecipe recipe)`.
  - `int stableHash()`.
  - Expander internals:
    - `ExpansionContext` and `PendingExpansion` carry `CompiledRules` instead of `AggregatePatternSelection`.
    - `resolveContext` loads rules through the store.
    - `CacheKey.selectionHash` becomes `rules.isEmpty() ? 0 : compiled.stableHash()`.
    - `expandOne(recipe, options, compiled, prefixSuffix, level)` returns `null` when the recipe is not published. Otherwise it calls `expandRecipe(recipe, resolution.options(), level, prefix)`.
  - **Virtual-id prefix (compatibility):**
    - When `!rules.hasRulesOrOptions()`, the suffix is `":sel=" + hex(legacySelection(currentIds).hashCode())`, only if that selection is not all-enabled. This is byte-identical to today.
    - Otherwise the suffix is `":rules=" + hex(stableHash())`.
    - Compute the suffix once per context, not per recipe.
  - `partialExpansion` stays as it is: it only withholds when the recipe set filters are active.

- [ ] **Step 1: Write the failing GameTests:**
  - `migratedInvertedSelectionKeepsVirtualIds`:
    1. Take a stack with old selection `(true,[a])`.
    2. Record the virtual ids of the children with the *old* code path. Compute them with the selection prefix formula `"aggregate:" + id + ":sel=" + hex(selection.hashCode())` and pass the result to `expandRecipe` directly.
    3. Call `expand(stack, level)`, which migrates.
    4. Assert that the same set of `ModDataComponents.getVirtualPatternId` values is published.
  - `excludeRuleRemovesMatchingChildren`: with an `EXCLUDE @minecraft` rule on a vanilla crafting aggregate, `expand` publishes 0 children whose primary output is in the `minecraft` namespace. With the rule removed, the count is back to the original.
  - `optionRuleChangesOnlyMatchingChild`: a `SET_OPTIONS` rule with bit 13 (`ignoreInputComponents`) on, matched to one recipe's output, changes the options of that child only. The ids of all children change, because each one carries the `:rules=` suffix.
  - `ruleChangeRepublishes`: the `CacheKey` differs before and after adding a rule (assert through `expand` returning a new list instance with different ids).
- [ ] **Step 2: Run** `./gradlew runGameTestServer`. Expected: FAIL.
- [ ] **Step 3: Implement** `CompiledRules` and the expander changes. Remove the `AggregatePatternSelection` reconciliation from `resolveContext`, because the store does it now.
- [ ] **Step 4: Run** `./gradlew test` and `./gradlew runGameTestServer`. Expected: all green, including `ProviderCompatibilityGameTests`.
- [ ] **Step 5: Commit** `feat(rules): apply rules during aggregate expansion`

---

### Task 6: Menu state, tile click, payloads (server side)

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSelectionMenu.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/network/AggregateSearchResultPayload.java`
- Create in `src/main/java/io/github/langqi99/aeallpattern/network/`:
  - `AggregateRuleEditPayload.java`
  - `AggregateRecipeOptionsPayload.java`
  - `AggregateRulePreviewPayload.java`
  - `AggregateRulePreviewResultPayload.java`
  - `AggregateRulesSyncPayload.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/network/BindingNetwork.java`, `ClientNetworkHandlers.java` (client)
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: Tasks 2–5.
- Produces:
  - `record TileState(boolean published, ManualState manual, RuleEvaluator.Decider decider, int ruleIndex, OptionOverrides recipeOptions)` (in the menu file). It replaces the `List<Boolean> enabledStates` field and the payload field. The payload stream codec writes `published` and `manual` as one byte, plus `ruleIndex` and the two override ints.
  - Menu constructor: `AggregatePatternSelectionMenu(int id, Inventory inv, @Nullable InteractionHand hand, List<Entry> entries, AggregatePatternRules rules)`.
  - Button ids:
    - `SELECT_ALL`/`DESELECT_ALL` are removed.
    - `RESET_MANUAL = -3`: with a filtered view it clears the manual states of all search hits, otherwise it clears all of them.
    - A tile click (`id >= 0`) means: `FOLLOW` → `FORCED_ON` if `!wouldPublishByRules`, else `FORCED_OFF`; any forced state → `FOLLOW`.
    - The client optimistic update only flips `published` and leaves `manual` unchanged until the server page refresh.
  - `AggregateRuleEditPayload(Op op, int index, @Nullable RecipeRule rule)` with `enum Op { ADD, REPLACE, DELETE, MOVE_UP, MOVE_DOWN }` → `menu.editRule(ServerPlayer, payload)`. Invalid indices and `ADD` at the limit are ignored.
  - `AggregateRecipeOptionsPayload(String patternId, OptionOverrides overrides)` → `menu.setRecipeOptions(ServerPlayer, patternId, overrides)`. It is ignored for ids that are not in the catalog.
  - `AggregateRulePreviewPayload(UUID requestId, String query, AggregateSearchMode scope)` → the server answers with `AggregateRulePreviewResultPayload(UUID requestId, int matchCount)`. An invalid query answers -1.
  - `AggregateRulesSyncPayload(List<RecipeRule> rules, List<Integer> matchCounts)` S2C. The server sends it on menu open and after every rule edit. Each count is the number of catalog recipes that match the query plus scope (spec call).
  - After every mutation the menu persists through `ModDataComponents.setAggregatePatternRules` (clearing when empty), calls `refreshFilterState()` and re-issues `lastSearch`.

- [ ] **Step 1: Write the failing GameTests** (drive the menu directly, as the existing `AggregatePatternConfigMenu` GameTest at `CoreGameTests` ~line 209 does):
  - `tileClickCyclesManualState`: on an excluded recipe, FOLLOW → click → `FORCED_ON` (published) → click → FOLLOW (not published).
  - `resetManualWithSearchOnlyClearsHits`: two forced recipes, a search that matches one of them, and `RESET_MANUAL` clear exactly that one.
  - `ruleLimitEnforced`: 33 `ADD` edits leave 32 rules and a valid stack NBT.
  - `previewCountMatchesSearchTotal`: the preview count for `@minecraft`/OUTPUTS equals the `totalResults` of `applySearch` with the same text and mode.
- [ ] **Step 2: Run** `./gradlew runGameTestServer`. Expected: FAIL.
- [ ] **Step 3: Implement** the menu changes, the payloads and their registration in `BindingNetwork.register()`. C2S handlers check `player.containerMenu instanceof AggregatePatternSelectionMenu`, as the search payload does.
- [ ] **Step 4: Run** `./gradlew test` and `./gradlew runGameTestServer`. Expected: all green. Update `UploadLimitTest`/payload tests if they cover `AggregateSearchResultPayload`.
- [ ] **Step 5: Commit** `feat(rules): menu state, tile cycle and rule payloads`

---

### Task 7: Rule editor sub-screen

**Files:**
- Create: `src/main/java/io/github/langqi99/aeallpattern/client/RuleEditorScreen.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/client/TriStateOptionButton.java`
- Modify: `src/main/resources/assets/aeallpattern/lang/{en_us,de_de,zh_cn}.json`

**Interfaces:**
- Consumes: `RecipeRule`, `OptionOverrides`, `RuleAction`, and the payloads from Task 6. `parent` is the existing `AggregatePatternSelectionScreen`, which needs no changes for this task.
- Produces:
  - `static void openForRule(AggregatePatternSelectionScreen parent, int index /* -1 = new */, String query, AggregateSearchMode scope, RuleAction action, OptionOverrides overrides)`.
  - `static void openForRecipe(AggregatePatternSelectionScreen parent, String patternId, Component title, OptionOverrides current)`.
  - Rule mode layout:
    - Query `EditBox` (max 64).
    - Scope buttons (reuse `AggregateSearchModeButton`).
    - Action toggle (Exclude / Set options).
    - 14 `TriStateOptionButton`s, shown only for Set options. They reuse the labels and tooltips `gui.aeallpattern.aggregate_config.*` of option indices 0–13 and cycle Default → On → Off.
    - A live count line that sends a debounced `AggregateRulePreviewPayload`, 300 ms after the last keystroke (as the search debounce does).
    - **Save**, which is disabled while the query is blank or the count is -1, and **Cancel**.
  - Recipe mode: no query, scope or action. It shows the 14 switches, **Reset to default** and **Save**. Save sends `AggregateRecipeOptionsPayload`.
  - `onClose` returns to `parent`, and the parent keeps its tab, search and scroll.
  - Lang keys `gui.aeallpattern.aggregate_rules.editor.*`: `title_new`, `title_edit`, `title_recipe`, `query_hint`, `action`, `default`, `on`, `off`, `save`, `cancel`, `reset_recipe`, `live_count`, `invalid_query`.

- [ ] **Step 1: Implement** both classes and the lang keys.
- [ ] **Step 2: Run** `./gradlew test`. Expected: PASS.
- [ ] **Step 3: Run the client manually** (open the editor through a temporary debug key or wait for Task 8; at the latest, do this check after Task 8):
  1. Create a SET_OPTIONS rule `$*/copper` (inputs) with "Remove input fluids" set to On, and check the live count.
  2. Right-click one copper tile, set the same option to Off, and save.
  3. Check that the tile shows the gear marker and the tooltip names the per-recipe override.
  4. Reopen the editor on the rule and check that the values persist.
- [ ] **Step 4: Commit** `feat(rules): rule and per-recipe option editor`

---

### Task 8: Screen – Rules tab, recipe tab buttons, tile markers

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/client/AggregatePatternSelectionScreen.java`
- Create: `src/main/java/io/github/langqi99/aeallpattern/client/RulesTabPanel.java` (list rendering, row buttons, scroll; keeps the screen file from growing further)
- Modify: `src/main/resources/assets/aeallpattern/lang/{en_us,de_de,zh_cn}.json`

**Interfaces:**
- Consumes: the payloads and `TileState` from Task 6. `RuleEditorScreen.openForRule`/`openForRecipe` (Task 7).
- Produces:
  - `enum MainTab { SETTINGS, RECIPES, RULES }` replaces `boolean settingsPage`. The third side tab sits at index 2 with an AE2 `Icon` other than the two that are already used (pick from `appeng.client.gui.Icon`).
  - Recipes tab: `allButton` becomes **Reset manual states** (`RESET_MANUAL`). A new button **Search → Rule** opens the editor prefilled with the search text and scope. It is disabled while the search is blank.
  - Rules tab rows: `#n scope query action|"Options: N changed" count [▲][▼][✎][✕]`, plus a **+ New rule** button that is disabled at 32. All row actions send `AggregateRuleEditPayload`.
  - Tile markers:
    - A rule-excluded tile is washed out (existing alpha) and shows a red top-right corner pixel block.
    - A forced tile shows a pin dot in the top-left corner (cyan for on, grey for off).
    - A tile with `recipeOptions` that are not empty shows a gear dot in the bottom-left corner.
  - Tile tooltip: one extra line for the decider: `rule_decided` with `#n` and the query, or `manual_on`/`manual_off`, plus `recipe_options` with the count when it is not empty. Right-click on a tile opens `RuleEditorScreen.openForRecipe`.
  - Lang keys under `gui.aeallpattern.aggregate_rules.*`: `tab`, `new_rule`, `search_to_rule`, `reset_manual`, `reset_manual.tooltip`, `action_exclude`, `options_changed`, `matches`, `rule_decided`, `manual_on`, `manual_off`, `recipe_options`, `empty`, `limit_reached`. Remove the keys of the unused `select_all`/`deselect_all` only if nothing else references them.

- [ ] **Step 1: Implement** the tab enum, the panel, the buttons, the markers, the tooltip and the lang keys in all three files.
- [ ] **Step 2: Run** `./gradlew test` (`GuideResourcesTest`/`ModResourcesTest` check the lang files). Expected: PASS.
- [ ] **Step 3: Run the client manually** (`./gradlew runClient`):
  1. Open a vanilla crafting aggregate pattern and create the rule `@minecraft` EXCLUDE through **Search → Rule**.
  2. Check that the Rules tab shows the count, the tiles show the red marker, and clicking a marked tile pins it on.
  3. Check that **Reset manual states** clears the pin.
- [ ] **Step 4: Commit** `feat(rules): rules tab and recipe tab controls`

---

### Task 9: Docs, guide, full compatibility run

**Files:**
- Modify: `src/main/resources/assets/aeallpattern/guides/aeallpattern/guide/aggregate_patterns.md`, `_de_de/aggregate_patterns.md`, `_zh_cn/aggregate_patterns.md` (a section on the Rules tab: the query syntax including `$*/x`, precedence, manual states, per-recipe options)
- Modify: `docs/product/limitations.md` (rules are per pattern, Linker is not covered, name tokens use server-side names)

- [ ] **Step 1: Write** the guide sections and the limitations entries.
- [ ] **Step 2: Run** `./gradlew test` and `./gradlew runGameTestServer`. Expected: all green, including `ProviderCompatibilityGameTests`.
- [ ] **Step 3: Run** the production-client smoke test as described in `docs/development/production-client-testing.md`, with the compat mods listed there.
  - Put a migrated old pattern into an ExtendedAE pattern provider and a Mega/Overloaded provider. Check that its outputs stay craftable in the terminal without re-inserting it.
  - Check that a running craft that uses it finishes.
- [ ] **Step 4: Commit** `docs(rules): guide and limitations for rules tab`
