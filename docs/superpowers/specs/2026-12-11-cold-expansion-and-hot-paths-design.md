# Cold expansion without tick spikes, and hot-path optimisations (1.20.1)

Short design. Approved approach: "A" for the cold expansion, standard fixes for A–G.

## Intent

Players with large aggregate patterns (10k–100k recipes) in Project Infinity should not see server
stalls. Two sources remain:

1. **Cold expansion with a recipe set rule active.** Since the recipe set filters (PR #4), the
   decoder (`AggregatePatternDecoder.decodePattern` → `AggregatePatternExpander.expandFirst`)
   expands the whole aggregate synchronously when a rule is active and the cache is cold (after a
   recipe reload, a JEI upload, or the first insert). The marker's delegate is published and
   crafted while the cold expansion runs (`PatternProviderLogicMixin` adds the decoded marker,
   `UniversalAggregatePublication.expandMarkers` keeps the marker on an empty expansion), so it
   must never be an excluded child; that is why `expandFirst` blocks today.
2. **Hot paths A–G** found in the earlier optimisation pass (see below).

## Goals

- No synchronous full expansion on the server thread from the decoder, menus or search, with or
  without rules.
- No excluded child is ever published or crafted.
- Hot paths A–G drop their per-call linear or quadratic work.

## Non-goals

- New features, UI changes, save-format or network changes.
- The 1.21.1 port (separate PR).
- Pattern Linker / packaged binding paths for the recipe rules (separate PR).

## Anti-goals

- Any behaviour change with all recipe rules off (children, order, cache keys, virtual ids,
  marker publication while cold stay exactly as today).
- Breaking any of the addon host paths (ECO, Matrix, Overloaded, ExtendedAE Plus, universal
  fallback, ME Packaging Providers).

## Approaches considered (cold expansion)

- **A) Pending placeholder while cold with a rule active (chosen by the user).** The decoder
  returns a non-publishable placeholder instead of expanding; the scheduled cross-tick expansion
  still runs and the provider republishes the filtered children on completion. Cost: right after
  a reload, an aggregate with an active rule is not orderable for a few ticks to seconds.
- B) Find a guaranteed-kept delegate without expanding: needs the duplicate/reversible analysis on
  raw recipes — another full pass, complex, gains only one orderable recipe while loading.
- C) Publish the unfiltered first child as delegate: rejected, an excluded recipe could be crafted.

## Design: pending placeholder

- `AggregatePatternMarkerDetails` gets a third state next to "normal" and "placeholder"
  (deselected): **pending**. Pending is also a placeholder for publication purposes
  (`isPlaceholder()` stays the single "never publish" check), plus `isPending()` to tell hosts that
  an expansion must still be requested.
- `AggregatePatternExpander.expandFirst` with a rule active and a cold cache no longer calls
  `expand()`: it schedules the expansion (existing scheduled path; no-op if already pending) and
  returns a signal that the decoder turns into a pending marker. With a warm cache it returns the
  first kept child as today. With rules off nothing changes.
- The pending marker needs a structurally valid delegate for slot validity. Builder's call: reuse
  the existing stand-in used for the deselected case (cobblestone → stone processing pattern).
- Every host path that today falls back to the decoded marker on an empty/cold expansion must:
  skip publishing a pending marker, and make sure the scheduled expansion has a completion
  callback that refreshes the host (re-run of `updatePatterns`, or the universal fallback's
  deferred refresh). In particular `UniversalAggregatePublication.expandMarkers` must not
  `continue` past a pending marker without calling the expander (today it skips placeholders
  before expanding, so a pending aggregate would never be expanded there).
- Builder checks each caller of `expandScheduled`/decode fallbacks: `PatternProviderLogicMixin`,
  `AggregateProviderExpansion`, `ECOCraftingPatternBusBlockEntityMixin`,
  `ECOCraftingPatternBusCatalogMixin`, `MatrixPatternStorageBlockEntityMixin`,
  `OverloadedProviderPatternCatalogMixin`, `UniversalAggregatePublication`.
- Synchronous mode (GameTests) completes the expansion immediately, so the decoder then sees a
  warm cache and behaves as before.
- Tests: a GameTest with async mode: rule active, cold cache, decode → pending marker; provider
  publishes nothing for it; after ticking to completion the provider publishes exactly the kept
  children; the excluded child is never published at any tick. Rules-off regression: decode while
  cold still yields the first child marker as today.

## Design: hot paths A–G

| # | Where | Fix |
|---|---|---|
| A | `BindingSavedData.byAnchor` scans all bindings per linker per tick | Secondary index `Map<GlobalPos, List<BindingRecord>>` kept in sync on every put/remove/load |
| B | `TianshuRoutingPolicies.findRouter` streams + sorts active machines on every call (called thousands of times while planning, e.g. via `CraftingServiceSecondaryOutputMixin`) | Cache the chosen router per grid, invalidated when a router joins/leaves or changes its online state (follow the existing revision pattern) |
| C | Adapter sorts `Comparator.comparing(s -> s.fingerprint().stableKey())` in Mekanism Combiner, Mekanism ItemToItem (2×), Packaged, Vanilla Furnace | Compute each key once (decorate–sort–undecorate or `Comparator.comparing` over a precomputed map) |
| D | `AggregatePatternSearch.matchesStack` lower-cases and regex-splits the query per stack and rebuilds display names | Parse the query once per search; cache display names per `AEKey` for the search's duration |
| E | `IncomingBuffer.tick` uses `queue.remove(index--)` in a loop (O(n²)) and builds pending sets via streams per tick | Single pass with `removeIf`/compaction; keep the busy set incrementally |
| F | `VirtualCraftingProvider.isBusy` streams over all routes per call | Cache per tick/generation or per machine, invalidated on buffer change |
| G | `AggregateProviderRefreshService.track` linear duplicate check per `updatePatterns` | Identity-based set (e.g. `Collections.newSetFromMap(new WeakHashMap<>())`-style) keyed by owner |

Each fix must keep results identical (same order where order is observable). Measure with
`/aeallpattern perf` and `PerformanceMetrics`/`stableKeyComputations()` where applicable; unit
tests for A, C, D, E, G; GameTests where the code needs a level (B, F).

## Left to the builder

- Exact cache invalidation hooks for B and F, as long as no stale router/busy state survives a
  grid change or buffer change.
- Whether D's name cache lives per search request or in a bounded LRU.
