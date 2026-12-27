# Cold Expansion and Hot Paths Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the remaining server-thread stalls for large aggregate patterns: no synchronous cold expansion when a recipe set rule is active, and no linear/quadratic work in hot paths A–G.

**Architecture:** A third marker state "pending" lets the decoder answer immediately while the existing cross-tick scheduled expansion runs; providers publish nothing for a pending aggregate and republish on completion. Partial (incomplete) scheduled lists are hidden while a rule is active, because they are unfiltered. Hot paths get indexes, caches and precomputed keys with identical results.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge 47.4.x, AE2 15.4.x, JUnit 5 (`src/test/java`), Minecraft GameTests (`src/main/java/io/github/langqi99/aeallpattern/gametest`).

**Spec:** `docs/superpowers/specs/2026-12-11-cold-expansion-and-hot-paths-design.md`

## Global Constraints

- With all recipe set rules off: children, order, cache keys, virtual ids and marker publication while cold stay exactly as today.
- No excluded child (recipe set rules) is ever published or crafted, at any tick.
- No save-format change, no network protocol change, no new dependency, no UI change.
- Every optimisation keeps results identical, including order where order is observable (published pattern lists, adapter catalogs, search results, chosen router).
- Addon host mixins stay optional: never a hard dependency, failures stay `CompatLog.warnOnce`.
- Build: `JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.13.10002-hotspot"`; verify with `./gradlew test` and `./gradlew runGameTestServer` ("All N required tests passed").
- Commits: Conventional Commits, trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Never push.

## Review Focus

1. A neighbour/redstone change triggers `updatePatterns` on a provider while a rule-active aggregate is still expanding: nothing unfiltered may be published (covered in Task 1 Step 1, test `partialChildrenHiddenWhileRuleActive`).
2. A recipe reload (`RecipeIndexService` generation change) drops a pending job: the provider must still end up publishing the filtered children, not stay empty forever (Task 2, test `pendingAggregateRecoversAfterGenerationChange`).
3. A router is removed from the grid, or a second router joins with a smaller position: the cached router must never be the removed one, and must equal what the uncached `findRouter` returns (Task 4, test `cachedRouterMatchesUncachedAfterJoinAndLeave`).
4. A binding is rebound to a different anchor via `put` with the same id: the anchor index must drop it from the old anchor (Task 3, test `rebindMovesRecordBetweenAnchors`).
5. Search query with multiple spaces, upper case and an empty query: results identical to the old matcher (Task 6, test `parsedQueryMatchesLegacyMatcher`).

---

### Task 1: Expander — pending first child and hidden partials

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternExpander.java` (`expandFirst` ~247-270, `expandScheduledWithStatus` ~395-425)
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternMarkerDetails.java`
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternDecoder.java`
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/CoreGameTests.java` (reuse the `rsf-` library helpers from the recipe-filter tests)

**Interfaces:**
- Produces:
  - `public record FirstChild(IPatternDetails child, boolean pending)` nested in `AggregatePatternExpander`, with `static final FirstChild NONE = new FirstChild(null, false)`.
  - `public static FirstChild firstChildOrPending(ItemStack aggregateStack, Level level)`:
    - warm cache: first cached child (or `NONE` if the cached list is empty);
    - cold, rules off: unchanged per-recipe shortcut (first `expandOne` hit), `pending=false`;
    - cold, rule active, synchronous mode: `expand()` as today (keeps GameTests immediate);
    - cold, rule active, async: calls `expandScheduledWithStatus(stack, level, null)` (schedules or joins the job, never blocks) and returns `new FirstChild(null, true)`.
  - `expandFirst(ItemStack, Level)` stays and returns `firstChildOrPending(...).child()`.
  - `AggregatePatternMarkerDetails`: new factory `static AggregatePatternMarkerDetails pending(AEItemKey definition, IPatternDetails standIn)`; `isPending()`; `isPlaceholder()` returns true for both the deselected and the pending state.
  - `expandScheduledWithStatus`: when the stack's recipe rules are active and the job is incomplete, returns `new ScheduledExpansion(List.of(), false)` instead of the unfiltered partial list. Rules off: unchanged.
  - Decoder: `firstChildOrPending` → child → normal marker; `pending` → `AggregatePatternMarkerDetails.pending(key, standIn)` using the existing cobblestone→stone stand-in; neither → existing deselected placeholder.

- [ ] **Step 1: Write the failing GameTests** (async mode: `setSynchronous(false)`, restore `true` in `finally`)
  - `decodeColdWithRuleReturnsPendingMarker`: mergeDuplicates on, cold cache → `PatternDetailsHelper.decodePattern(stack, level)` is an `AggregatePatternMarkerDetails` with `isPending()` and `isPlaceholder()` true; it took no full expansion (assert `AggregatePatternExpander` cache still cold right after the call, i.e. `expandScheduledWithStatus(...).complete()` is false).
  - `partialChildrenHiddenWhileRuleActive`: rule on, start a job, tick `tickServer` once so `partial` is non-empty but incomplete → `expandScheduledWithStatus` returns an empty list with `complete=false`; after ticking to completion it returns exactly the filtered children (the excluded duplicate absent).
  - `decodeColdWithoutRuleKeepsFirstChildMarker` (regression): rules off, cold cache → normal marker (`isPlaceholder()` false) whose `delegate()` equals the first child of the full expansion.
  - Adjust `expandFirstColdCacheSkipsExcludedDuplicate`: in async mode cold+rule → `expandFirst` returns `null`; after completion it returns the kept child, never the excluded one.
- [ ] **Step 2: Run** `./gradlew runGameTestServer` — expected: the new tests FAIL.
- [ ] **Step 3: Implement the interfaces above.**
- [ ] **Step 4: Run** `./gradlew test runGameTestServer` — expected: all required tests pass.
- [ ] **Step 5: Commit** `fix(expander): answer cold rule-active decodes with a pending marker`

### Task 2: Provider paths handle pending markers

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/mixin/PatternProviderLogicMixin.java` (~70-90)
- Modify: `src/main/java/io/github/langqi99/aeallpattern/ae/UniversalAggregatePublication.java` (`expandMarkers` ~134-165)
- Audit (change only if they can publish a marker or a partial list): `aggregate/AggregateProviderExpansion.java`, `mixin/ECOCraftingPatternBusBlockEntityMixin.java`, `mixin/ECOCraftingPatternBusCatalogMixin.java`, `mixin/MatrixPatternStorageBlockEntityMixin.java`, `mixin/OverloadedProviderPatternCatalogMixin.java`, `mixin/AdvPatternProviderLogicMixin.java`, `mixin/StablePatternProviderLogicMixin.java`, `mixin/PigmeePatternProviderBlockEntityMixin.java`, `mixin/Ae2csIntegratedInterfaceLogicMixin.java`, `mixin/ExtendedAeAssemblerMatrixPatternMixin.java`, `mixin/ExtendedAePlusSuperAssemblerMatrixMixin.java`
- Test: `CoreGameTests.java` and `src/test/java/io/github/langqi99/aeallpattern/ae/UniversalAggregatePublicationTest.java`

**Interfaces:**
- Consumes: Task 1 (`isPending()`, `isPlaceholder()`, hidden partials).
- Rules: `PatternProviderLogicMixin` already skips placeholders; it must keep the completion callback registered by `expandScheduled` (it is). `UniversalAggregatePublication.expandMarkers` must, for a pending marker, call `expander.apply(marker)` (which schedules and registers the deferred refresh) and publish its children only if complete and non-empty, otherwise publish nothing for it — never the marker. Deselected placeholders keep today's `continue`.
- Report the audit result per file in the task report (publishes marker? publishes partial? change made?).

- [ ] **Step 1: Write failing tests**
  - GameTest `pendingAggregatePublishesNothingUntilComplete`: async mode, rule on, a real pattern provider on a grid holding the aggregate → after insert the grid's craftable set contains neither the marker's output nor the excluded duplicate's id; tick to completion → the grid publishes exactly the kept children; at no tick in between is the excluded child published (check every tick).
  - GameTest `pendingAggregateRecoversAfterGenerationChange`: same setup, bump the recipe generation (the way existing reload tests do) while pending → eventually the provider publishes the filtered children.
  - JUnit `pendingMarkerIsExpandedNotPublished` in `UniversalAggregatePublicationTest`: a pending marker with an expander returning incomplete children → result excludes the marker and the partial children; expander was called once.
- [ ] **Step 2: Run** both suites — expected: new tests FAIL.
- [ ] **Step 3: Implement** the rules above and any audit fixes.
- [ ] **Step 4: Run** `./gradlew test runGameTestServer` — all pass, including the existing `fallback*` and provider-compat tests.
- [ ] **Step 5: Commit** `fix(providers): never publish pending aggregate markers`

### Task 3 (A): Anchor index in `BindingSavedData`

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/binding/BindingSavedData.java`
- Test: `src/test/java/io/github/langqi99/aeallpattern/binding/BindingSavedDataIndexTest.java` (JUnit; fall back to a GameTest in `LinkerOperationGameTests` if `GlobalPos`/`SavedData` cannot be constructed without bootstrap — say so in the report)

**Interfaces:**
- `byAnchor(GlobalPos)` returns the same records in the same order as today (insertion order of `bindings`), now from `Map<GlobalPos, List<BindingRecord>>` maintained by `put`, `remove`, `removeByAnchor` and `load`. Return an unmodifiable list.

- [ ] **Step 1: Tests** `byAnchorMatchesLinearScan` (random puts/removes, compare with a linear filter over `all()`), `rebindMovesRecordBetweenAnchors`, `removeByAnchorClearsIndex`, `loadRebuildsIndex` (save → load round trip).
- [ ] **Step 2: Run** — FAIL (or compile failure if a helper is needed).
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew test` — PASS.
- [ ] **Step 5: Commit** `perf(binding): index bindings by anchor`

### Task 4 (B): Cache the Tianshu router per grid

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/tianshu/TianshuRoutingPolicies.java`
- Modify where routers go online/offline or are removed: `tianshu/TianshuPatternSelectorBlockEntity.java`
- Test: `CoreGameTests.java` (or the existing Tianshu GameTest class if there is one)

**Interfaces:**
- `findRouter(IGrid)` keeps its contract (min by dimension id, then `BlockPos.asLong()`), served from a weak per-grid cache. Invalidate on router `onReady`/`setRemoved`/`onChunkUnloaded`/grid-node state changes. If no reliable invalidation hook exists for a case, validate the cached router cheaply on read (still in `grid.getActiveMachines`-equivalent state, not removed) and recompute on mismatch.

- [ ] **Step 1: Test** `cachedRouterMatchesUncachedAfterJoinAndLeave`: place router R1, query; add R2 with a smaller position, query → R2; remove R2 → R1; remove R1 → null. Compare each result with a fresh uncached computation.
- [ ] **Step 2: Run** — FAIL where the cache is missing (or passes trivially; then add a call counter in a test-visible metric and assert it does not recompute on repeated queries).
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew runGameTestServer` — PASS.
- [ ] **Step 5: Commit** `perf(tianshu): cache the active router per grid`

### Task 5 (C + G): Precomputed sort keys and identity tracking

**Files:**
- Modify: `compat/mekanism/MekanismCombinerAdapter.java:87`, `compat/mekanism/MekanismItemToItemAdapter.java:156,201`, `machine/PackagedCraftingAdapter.java:118`, `machine/vanilla/VanillaFurnaceAdapter.java:94`
- Modify: `aggregate/AggregateProviderRefreshService.java:26-33` (path as found; it lives under `src/main/java/io/github/langqi99/aeallpattern/`)
- Test: `src/test/java/io/github/langqi99/aeallpattern/machine/PackagedCraftingAdapterTest.java` (extend), `src/test/java/io/github/langqi99/aeallpattern/aggregate/AggregateProviderRefreshServiceTest.java` (new, if constructible without a server; otherwise GameTest)

**Interfaces:**
- One shared helper `RecipeSnapshots.sortByStableKey(List<RecipeSnapshot>)` (new, package `machine`) computing each `stableKey()` once and sorting stably by it; all five call sites use it. Order identical to `Comparator.comparing(s -> s.fingerprint().stableKey())`.
- `track(server, owner, refresh)`: identity-based membership (no linear `noneMatch` scan), still weak on `owner`, same refresh semantics.

- [ ] **Step 1: Tests** `sortByStableKeyMatchesComparatorOrder` (random snapshots, assert same order and `stableKeyComputations()` grows by n, not n log n), `trackIgnoresDuplicateOwner`, `trackDropsCollectedOwners`.
- [ ] **Step 2: Run** — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew test` — PASS.
- [ ] **Step 5: Commit** `perf: compute adapter sort keys once and track providers by identity`

### Task 6 (D): Parse search queries once

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSearch.java` (~70-100)
- Test: `src/test/java/io/github/langqi99/aeallpattern/aggregate/AggregatePatternSearchQueryTest.java` (JUnit for the parser), GameTest only if `AEKey` names are needed

**Interfaces:**
- `record SearchQuery(List<String> tokens)` with `static SearchQuery parse(String raw)` (lower-case `Locale.ROOT`, split on whitespace, drop empties) and `boolean matches(String candidateLowerCase)` with the old token semantics.
- `matchesStack(AEKey, String)` stays as a thin wrapper; the search loop parses once per request and caches each key's lower-cased display name for that request.

- [ ] **Step 1: Tests** `parsedQueryMatchesLegacyMatcher` (table of queries incl. `""`, `"  Iron   Ingot "`, mixed case, against candidate strings; expected = old implementation's result, copy the old logic into the test as the oracle).
- [ ] **Step 2: Run** — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew test runGameTestServer` — PASS (existing search GameTests unchanged).
- [ ] **Step 5: Commit** `perf(search): parse aggregate search queries once per request`

### Task 7 (E + F): Linker buffer and busy check

**Files:**
- Modify: `src/main/java/io/github/langqi99/aeallpattern/linker/IncomingBuffer.java` (path as found; `tick` ~120-200)
- Modify: `VirtualCraftingProvider.java` (`isBusy` ~127-133)
- Test: `src/main/java/io/github/langqi99/aeallpattern/gametest/LinkerOperationGameTests.java`

**Interfaces:**
- `IncomingBuffer.tick`: dispatched entries are removed in one compaction pass after the loop (no `queue.remove(index--)`); order of remaining entries unchanged; the busy-binding set is maintained incrementally instead of streamed each tick.
- `isBusy()`: same boolean as today, computed per machine/binding rather than per route, or cached until the buffer or route set changes (dirty flag set by every buffer mutation and `refresh()`).

- [ ] **Step 1: Tests** `bufferDispatchKeepsQueueOrder` (mixed blocked/unblocked entries; assert dispatched set and remaining order equal the old behaviour), `isBusyMatchesRouteScan` (toggle buffer fullness across several routes and compare with the old `allMatch` expression evaluated in the test).
- [ ] **Step 2: Run** — FAIL where new hooks are missing.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `./gradlew runGameTestServer` — PASS (all Linker tests).
- [ ] **Step 5: Commit** `perf(linker): compact the dispatch queue and cache the busy check`

### Task 8: Docs

**Files:**
- Modify: `CHANGELOG.md` (Unreleased), `docs/product/limitations.md` (zh: remove/replace the note that a cold rule-active aggregate expands synchronously, add: right after a reload a rule-active aggregate is briefly not orderable)

- [ ] **Step 1:** Write the entries (one bullet for the pending marker behaviour, one for A–G performance).
- [ ] **Step 2: Run** `./gradlew build` — BUILD SUCCESSFUL.
- [ ] **Step 3: Commit** `docs: cold expansion and performance notes`
