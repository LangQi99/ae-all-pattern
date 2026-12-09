# Issue triage - Forge 1.20.1 branch (2026-12-09)

Source: `gh issue list -R LangQi99/ae-all-pattern --state open --limit 100` (5 open issues at the time: #37, #38, #39, #40, #45).
Branch under triage: `claude/mc1201-addon-support` @ `origin/mc/1.20.1` 10e22f6 (0.2.8-beta.1).
All five issues come from the Project Infinity 0.1 pack (Forge 1.20.1) and are in scope. None has a label.

Task mapping: the plan's Task 1-4 titles were deliberately not read for this task (brief scope); the only fixed anchor known to me is "Task 3 = generic AE keys",
which none of these issues touches. Every issue is therefore marked **NEW** with a suggested category; the controller can re-map to Task 1-4.

| # | Title | Reporter / date | Applies to this branch? (evidence) | Assignment |
| --- | --- | --- | --- | --- |
| 45 | Server hang (watchdog) in `RecipeFingerprint.stableKey` called from `VirtualCraftingProvider.isBusy` | Papxx, 2026-12-09; AE All Pattern 0.2.6-beta.1, AE2 15.4.11, OmniSequence 2.0.9, Applied Enhancements 1.1.2, EAEP 1.6.3, Neo ECO 20.4.2, Forge 47.4.20, dedicated server | **Yes, verified.** `src/main/java/io/github/langqi99/aeallpattern/ae/VirtualCraftingProvider.java` `isBusy()` runs `routes.values().stream().allMatch(... route.recipe.fingerprint().stableKey() ...)`; `recipe/RecipeFingerprint.java` `stableKey()` creates a `MessageDigest` and re-hashes on every call, no caching. The pack's Omni 2.0.9 `MolecularBatchDispatchSafety.getAvailableBatchOffers` iterates `CraftingService.getProviders(pattern)` and calls `ICraftingProvider.isBusy()` (bytecode offset 74), which matches the reporter's stack (`getAvailableBatchLimit` -> `getAvailableBatchOffers` -> `isBusy`). Both files are unchanged since 0.2.6. | **NEW** (performance/hang, server crash; also tracked as N6 in `docs/testing/project-infinity-inventory.md`). Highest priority of the five: kills dedicated servers. **Fixed in this branch (N6):** each route now caches its stable key once when the route table is built, so `isBusy()` and the push paths no longer hash per call. |
| 40 | Option to exclude reversible / cyclic recipes from an Aggregate Pattern | Papxx, 2026-12-08; reported on 0.2.8-beta.1, "identical on main" | Feature request. The branch has the same generator/expander code path (`aggregate/AggregatePatternExpander`, `internal/routing/ae2/crafting/FastCraftingPlanner`, both present); no player-facing "skip reversible" setting exists here. `docs/product/limitations.md` line 23 (Chinese) does list "recipes whose inputs and outputs form recursive duplication that may destabilise AE planning" as filtered, as the reporter says; no matching filter was searched for in the generator code `[unverified]`. | **NEW** (aggregate-pattern feature, version-independent; not Forge-1.20.1 specific) |
| 39 | Stonecutter-style variant recipes (Chipped / Rechiseled) lose tag alternatives and flood the catalog | Papxx, 2026-12-08 | Likely yes. `AggregatePatternExpander.java` lines ~698-718 encode stonecutting inputs as `itemKey(aggregate.inputs().get(0))` (first alternative only; the issue cites `.getFirst()` from the Java 21 mainline, same logic). Pack contains the relevant mods only via KubeJS scripts (not examined). | **NEW** (aggregate generation/UI feature; version-independent) |
| 38 | Aggregate Pattern management: scrolling, recipe tiles, settings labels and guide need usability work | Papxx, 2026-12-08 | **Partly fixed already**: point 1 (scroll by rows, Shift+wheel by page) is merged for 1.20.1 via PR #42 (`a877fef`, merge `10e22f6`; `AggregatePatternSelectionScreen.mouseScrolled` now calls `SelectionGridScroll.scrollByWheel`). Remaining points (tooltip with recipe ID/mod/machine, JEI/EMI hotkey, visible search syntax, enabled/disabled filter, page jump, labels/guide) are suggestions and still open. | **NEW** (UI follow-ups; partially done, do not re-implement point 1) |
| 37 | Tianshu routing picks expensive routes when cheap ones are in stock (Botania Mana Glass instead of furnace glass) | Papxx, 2026-12-08; AE2 15.4.12, JEI 15.75.0.244 on the reporter's setup | Yes, same constants on the branch: `DEFAULT_PREFERENCE_ORDER = 0x2031` in `internal/routing/ae2/crafting/CraftingRoutePolicy.java`; `core/planner/CraftPlannerV2.java` exists. Behavioural claim (full-chain stock before cost) not re-run `[unverified]`. Note: the pack's 0.2.6 jar predates the #25 router fix. | **NEW** (router planning quality; version-independent) |

## Related items found during the add-on inventory (not GitHub issues)

See `docs/testing/project-infinity-inventory.md`, section "New tasks needed": N1 (EAEP Super Assembler Matrix), N2 (production-name reflection `getLevel`),
N3 (`updatePatterns` HEAD-cancel vs mae2/EAEP TAIL injectors), N4 (MEGA Cells slot filter), N5 (OmniSequence Molecular Center / Matter Fabrication), N6 (= issue #45), N7 (CI pins).

## Notes

- Closed issues were not reviewed; only open ones were requested.
- #45 attaches two server crash logs (GitHub user-attachments); they were not downloaded, the stack trace in the issue body was used.
