# Changelog

## 0.2.12 - 2027-01-01

First full release since 0.2.8. It contains everything listed under the two betas below, and these corrections:

- Fix jobs that waited forever when they were ordered in the first moments after an aggregate pattern was inserted or the world was loaded, for example by an export bus with a crafting card. AE2's pattern provider, and providers without support of their own in this mod, offered the first recipe under a placeholder that vanished once all recipes were ready.
- A running job returns to its own pattern. When a pattern has no provider for half a minute, another one with the same recipe takes over; for the All Pattern Linker that can be another bound machine. In 0.2.12-beta.2 that was for good, so a job hung when the other machine could not work, even though its own pattern was back. It is still for good when the server restarts or the crafting CPU is unloaded in the meantime. A machine recipe of an aggregate pattern is no longer replaced by one of another machine, because that one may make the product only by chance.
- Fix stonecutting jobs that made another product of the same block when the ID of their recipe belonged to another recipe after a modpack update.
- The limits named for 0.2.12-beta.2 were incomplete. After their IDs changed, crafting recipes that make different amounts of one product are also found only once a player joins. A job still loses its pattern when an update changes the recipe itself, for example the items that an ingredient of a machine recipe accepts.

## 0.2.12-beta.2 - 2027-01-01

- PackagedAuto packages for the combination crafter (Extended Crafting) are also built when its recipes have no separate centre item, as on 1.20.1. Extended Crafting 7.0.7, the version tested here, was not affected.
- Running crafting jobs go on after a server restart, or after the chunk of the crafting CPU was unloaded. Until now a job with recipes of an aggregate pattern or of the All Pattern Linker waited forever and had to be cancelled. This works on AE2's crafting CPUs and on the quantum computer of Advanced AE, also for crafts that ExtendedAE Plus Smart Doubling has grouped. The computers of Neo ECO AE Extension and AE2 Lightning Tech are not covered yet. A Linker still misses a machine two or more chunks away, or in another dimension, if that chunk loads after the Linker: its recipes, and jobs that need them, then wait for the next `/reload`.
- These jobs also go on when their recipes have other IDs after the restart, because KubeJS numbered them anew or the modpack was updated: a job now recognizes its recipe by ingredients and product, and a Linker does the same with crafts that wait for a PackagedAuto machine. This can take about half a minute. Stonecutting and smithing recipes of an aggregate pattern are found once a player joins, because only then the recipes are scanned again. Ordinary AE2 patterns are not covered: their jobs still wait forever in this case.
- Finish two kinds of running jobs before you update, or cancel them and order again: jobs with machine recipes that accept several items for one ingredient or use an input option such as *Split identical items*, because these recipes get a new pattern ID one last time, and jobs grouped by Smart Doubling, because older versions did not save the grouped amounts. All other jobs go on after the update, even if they have been waiting since an earlier restart. The only exception are jobs that an older version has loaded after a crafting, stonecutting or smithing recipe got another ID: that recipe is missing in the saved job, so cancel them and order again.

## 0.2.12-beta.1 - 2026-12-29

For NeoForge this release brings everything that 0.2.9 to 0.2.12 added on 1.20.1; 0.2.9 to 0.2.11 never existed for NeoForge.

- Finish running crafting jobs before updating: aggregate patterns whose leading ingredient changes get a new definition, and a running job can lose its pattern. With AE2 19.2.17 and 19.2.18 the same goes for patterns whose result carries components. Saved patterns, selections and catalogs stay valid.
- Network protocol 7 (0.2.8 had 3): update clients and servers together.
- Going back to 0.2.8 keeps the patterns, and recipes you switched off by hand stay off (up to 4096 recipe ids are stored for it). Rules, options of single recipes and chosen ingredients are lost for patterns that 0.2.8 loads and saves, and recipe set rules do not apply there. Take patterns that you used or changed out of ME storage first: 0.2.8 can only show them there as AE2's "Missing Content" until the newer version is back.
- Aggregate patterns: new **Rules** tab. A rule matches recipes by search query and either excludes them or gives them their own encoding options; right-clicking a tile sets options for that recipe alone. Manual pins beat rules, rules also cover recipes added by a later reload or pack update, and each pattern holds up to 32 rules. The existing selection of saved patterns is carried over into pins.
- Aggregate patterns lead with a sensible ingredient when a recipe accepts several. The new config list `aggregatePattern.ingredientPreference` (mod IDs or item IDs, default `["minecraft"]`) replaces the alphabetical choice (LangQi99/ae-all-pattern#53).
- Choose an ingredient in the pattern itself: right-click a recipe in the management screen, click an ingredient that allows several items and pick one, for this recipe or for the whole pattern. The choice is saved in the pattern item and beats the config list.
- Three optional recipe set rules per pattern (all off by default): "Reversible recipes" (Off / Keep compressing / Drop both, also for recipes that accept several block variants), "Merge duplicate recipes" and "Skip recipes with hidden items" (JEI scans only). Pattern Linker and packaged-machine bindings do not apply them yet (LangQi99/ae-all-pattern#40, LangQi99/ae-all-pattern#39).
- Large patterns with such a rule expand in the background after `/reload` or a restart instead of stalling the server; they cannot be ordered for a moment.
- New button to the left of AE's crafting confirmation: when an order cannot be crafted, it shows one sentence instead of the list of missing ingredients. It is off by default and every player sets it for themselves (`craftConfirm.shortMissingMessage` in `aeallpattern-client.toml`).
- ExtendedAE Plus (1.5.5 and newer) Smart Doubling can group aggregate crafts into a single batch when all providers holding the pattern allow it.
- Aggregate patterns now publish through a universal fallback for unknown pattern providers (`universalProviderFallback`), are accepted by MEGA pattern providers, and work with ExtendedAE Plus super assembler matrices. Compatibility failures are logged once and listed by `/aeallpattern status`.
- mae2 and ExtendedAE Plus keep syncing their pattern lists.
- Mekanism: the Linker now binds the Combiner, the Precision Sawmill and their factories, and accepts Mekanism Extras factories for every supported operation.
- Linker: each linker has two new settings, "Max/tick" (1-64) and "Interval" (1-40 ticks). Smart batching keeps its ramp per recipe.
- Linker: machines with the same recipe share a request, the 64-craft limit is now per machine, a finished machine releases its craft at once, and auto-return moves several output stacks per tick. A TPS governor slows Linker work when the TPS stays below `throttleMinTps`.
- Aggregate search: `*` works as a wildcard in tags, for example `$*/copper`.
- Fix recipes that were switched off being published again after a restart, for example with KubeJS. A catalog that is empty or cannot be read no longer drops them either.
- Fix a crash and missing recipes when a pattern reports an empty (`null`) input candidate (LangQi99/ae-all-pattern#52).
- Fix a crash at the start without JEI, also when EMI is installed without TooManyRecipeViewers. Scanning a machine still needs JEI, or EMI together with TooManyRecipeViewers.
- Fix the All Pattern Linker and the Tianshu Pattern Router dropping nothing when mined: a pickaxe now gives the block back.
- Machine scans with JEI keep the data of ingredients such as potions. When an item tag held exactly the scanned items, the pattern asked for new ones without that data. Patterns saved with such a tag repair themselves.
- Fix a server crash after a machine scan that contains an item the game cannot save, for example block data without an id. Such recipes are left out, and the server log says how many.
- "Ignore output NBT/components", which is on by default, now also works with AE2 19.2.17 and 19.2.18. These two versions report the wrong way round whether an item carries components, so the option had no effect there.
- Restore Aggregate Pattern recipes in ME Packaging Providers after a restart or chunk reload, and update loaded providers when a catalog is replaced.
- World-entry rescans use the same workstation mapping as a first scan and keep the saved catalog when the recipe viewer cannot find or read the machine's recipes.
- Robustness and performance: recipe-viewer scans no longer read game state off-thread, a failing EMI scan no longer crashes the client, uploads are limited per player, and several hot paths are cached. A broken packet can no longer make the server reserve gigabytes of memory.

## 0.2.8 - 2026-10-28

- Restore output-only Aggregate Pattern search by default, with separate Outputs, Inputs and All controls. Search and bulk selection apply across the complete catalog (Issue #24).
- Discover online Tianshu Routers when opening the crafting confirmation menu and refresh availability before AE GUI synchronization. Keep the routing controls in sync when a router joins or leaves the network (Issue #25).
- Add regression coverage for initial routing availability and full/delta AE GUI synchronization; require actual GameTest success markers in CI.
- Network protocol 3 carries the search scope. Update clients and servers together.

## 0.2.7 - 2026-10-09

- Fix Issue #23: AE2 UELM 15.5.5 widens crafting-confirmation amounts from int to long. Delegate order retention to AE2 and preserve the full missing-material report when routing settings trigger a recalculation. Synchronize the menu change across both Minecraft versions.
- Preserve explicit JEI/EMI catalyst declarations and guaranteed exact EMI remainders in aggregate catalogs; keep ambiguous, durability-consuming and input/output-paired ingredients required. Update clients and servers together for network protocol 2.
- Add real AE confirmation-menu regressions for routing priority, path preferences and order quantities, including a 3,000,000,000-item UELM order; add a 12,000-reachable-recipe dedicated-server planning test.
- Add a pinned AE2 UELM 15.5.5 Forge no-GUI CI profile with an explicit loaded-version assertion. Each tested server profile now runs 77 required GameTests.

## 0.2.6 - 2026-09-17

- Update the NeoForge runtime requirement to 21.1.233 for the MixinExtras runtime required by current ECO.

- Fix ECO aggregate publication for the separate catalog introduced in Neo ECO 21.2.0-beta3; choose old/new integration by class availability and remove marker patterns before publishing children.
- Guard deferred ECO catalog refreshes while their AE node is destroyed; the normal ready lifecycle restores publication.
- Allow aggregate items in Useless Mod's ME Pattern Assembly while retaining the formed furnace's per-recipe validation (the current Forge release does not contain this multiblock).
- Add real-addon slot/publication/dispatch tests and fresh-process save/reopen regressions for ECO and the formed alloy furnace. The reported need to reinsert after rejoining has not reproduced in these fixtures; do not treat the compatibility fixes as a confirmed fix for every rejoin report.

- Added Linker right-click controls for blocking mode (off), smart batch dispatch (on), and automatic output return (on), with persistent per-Linker settings.
- Smart dispatch ramps already-owned same-recipe crafts up to 64 per tick, backs off on rejection, and keeps a bounded recoverable queue. Disabled batching sends one craft per tick; blocking remains an independent setting.
- Added vanilla/Mekanism input-occupancy checks and regression coverage for menu permissions, settings migration, batching, queue recovery, and full-network output return.
- Fixed live Linker pattern-option refresh identity and input-NBT variant validation during provider delivery.

## 0.2.5 - 2026-09-17

- Added an opt-in **Ignore input NBT** option to aggregate-pattern and Linker configuration (Issue #20).
- Processing item inputs can match same-item NBT/component variants without stripping data from actual delivered stacks. Both native AE2 planning and the Tianshu planner support stocked and craftable variants.
- Defaults remain strict, including existing saved patterns. Fluid/chemical matching and crafting-table recipe validation are unchanged. Enable only when the target machine accepts those variants; names, enchantments and damage are ignored too.
- Added persistence/flag, menu-toggle, planner, input-delivery, splitting, alternatives and non-item regression coverage on both Minecraft versions.

## 0.2.4 - 2026-09-17

- Added structure-aware Masterful Machinery aggregate scanning for multiple controllers and recipe categories, excluding unrelated structures and external FE requirements.
- Added a craftable GuideME guide with five English and Simplified Chinese pages covering aggregate patterns, the All Pattern Linker, the Tianshu Pattern Router, and multiblock troubleshooting.
- Added reproducible Masterful Machinery fixtures, dedicated-server regression tests, and real-client guide/encoding checks.
- GuideME is now an explicit required dependency. Back up existing worlds before upgrading.

## 0.2.3 - 2026-09-12

- Added Mekanism rotary condensentrator direction-aware aggregate pattern support, including MekMM large machines.
- Preserved rotary aggregate catalogs across startup refreshes and separated generated patterns by machine mode.
- Improved aggregate metadata synchronization, client scanning, EMI/JEI integration, and localization for mode variants.

## 0.2.2 - 2026-09-05

- Aggregate generation now keeps a machine catalog in one physical pattern item instead of creating numbered `[1/2]` parts.
- Raised the single Aggregate Pattern recipe limit to 1,048,576 while retaining bounded network-transfer and server-storage pages.
- Existing aggregate catalogs are rescanned once per server startup by the first available JEI or EMI/TMRV client and are replaced under the same server-library UUID.
- Recipe selections now discard deleted IDs and automatically store the smaller of the enabled-ID and disabled-ID sets after catalog changes.
- Item substitution and output-component ignoring are now enabled by default; aggregate management uses compact AE-style side tabs and one combined input/output search field.
- Aggregate selection now has server-backed previous/next controls; each UI page loads 1,024 recipes by default while search and bulk selection still cover the complete catalog.
- Added a default-on Tianshu Router qualification for direct self-amplifying recipes such as `A + D -> 2 A`; planning reserves a real startup seed, schedules net growth, and rejects zero-seed or non-growing loops.
- Added four dedicated amplifying-cycle CI gates covering recipe classification, closed-form demand planning, the AE adapter policy gate, and policy migration/persistence.
- Added a Forge 1.20.1 build line with Java 17 and Applied Energistics 2 15.4.10 compatibility.
- Fixed large Aggregate Patterns failing to open their management screen by moving initial recipes and selection state to bounded, server-backed pages.

## 0.2.1 - 2026-09-03

- Unified aggregate-pattern settings and child-pattern selection into one right-click management panel with separate tabs, search scopes, and clearer enabled-state styling.
- Added a default-on safeguard that excludes recipes which consume tool durability while keeping unchanged catalysts and returned containers available.
- Added paged aggregate metadata and paged generation transfers so catalogs with thousands of recipes no longer depend on one oversized payload.
- Expanded compatibility coverage for AE provider add-ons, PackagedAuto, Extended Crafting, Mekanism, Mekanism Extras, Mekanism More Machine, Create, Mystical Agriculture, Industrial Foregoing, and Neo ECO AE Extension.
- Added JEI and EMI/TMRV-specific scanner tests, real client startup smoke tests, and nine no-GUI GameTest dependency profiles that download pinned mod fixtures in CI.

## 0.1.25 - 2026-09-01

- Added aggregate-pattern support for ExtendedAE and ExtendedAE Plus assembler matrices, including slot validation and full child-pattern publication.
- Fixed PackagedExCrafting tables omitting recipes supported by lower table tiers.
- Fixed tagged Extended Crafting recipes being dropped when an ingredient expanded beyond the old 32-alternative limit.
- Added a configurable ingredient-tag expansion limit, defaulting to 1024 with a supported range of 1-2147483647, and exposed it in the config screen.
- Unified aggregate recipe limits across server adapters, JEI, EMI, network uploads, saved libraries, and selection paging.

## 0.1.24 - 2026-09-01

- Fixed aggregate provider refresh callbacks being lost when expansion ticks hit their time budget.
- Ensured completed aggregate jobs always republish to every registered provider after reloads and world reopen.

## 0.1.23 - 2026-09-01

- Mapped all Mekanism More Machine and Mekanism Extras factories to their real single-block workstations.
- Fixed incorrect workstation ids for injection, sawing, chemical processing, and MekMM machines.
- Added support for every shipped MekMM factory tier and normalized mismatched JEI category names.
- Fixed aggregate patterns disappearing after reopening a world or reloading datapacks until manually reinserted.
- Refresh loaded AE2, ECO, matrix, Advanced AE, AE2 Lightning Tech, and packaged providers after recipe reloads.
- Added aggregate expansion and reload refresh support for AE2 Crystal Science integrated and mirror providers.

## 0.1.22 - 2026-09-01

- Fixed EMI aggregate scans failing when a category and recipe produced a pattern id longer than the 160-character protocol limit.
- Kept long pattern ids stable and unique by retaining a readable prefix with a SHA-256 suffix.

## 0.1.21 - 2026-09-01

- Fixed pure-JEI pattern generation for Mekanism's Chemical Oxidizer by mapping its machine id to the oxidizing recipe category.
- Added a configurable aggregate-pattern picker result limit, defaulting to 1024 with a supported range of 1-16384.
- Made aggregate-pattern searches cover the complete recipe library while limiting only the displayed results.
- Right-aligned the result-limit notice and shortened it to "First xx results".
- Prevented the inventory key from closing the picker while typing in its search box.

## 0.1.20 - 2026-09-01

- Deferred aggregate expansion callbacks to keep provider updates off the current tick and preserve compatibility with optional add-ons.
- Restored compatibility and null-safety guards across routing, machine adapters, and client integrations.

## 0.1.19 - 2026-08-30

- Let Advanced AE's advanced pattern encoder open infusing-factory aggregate patterns: the editor now sees the first selected child and can edit it.
- Kept every other aggregate non-editable in external editors by handing back the marker wrapper, and never expose deselected children.
- Gated the encoder mixin behind `advanced_ae` so clean builds without the addon stay untouched.
- Added regression coverage for editable infusing aggregates, editor-locked non-infusing aggregates, and deselected children.

## 0.1.18 - 2026-08-30

- Fixed the generator picking the wrong JEI category for a machine: it matched the first category sharing the namespace, so a Mekanism infusing factory produced infusion-conversion recipes instead of metallurgic infusing ones.
- Category selection now derives a keyword from the machine id, prefers a category whose path contains it, falls back to the longest common prefix, and only then to the previous behaviour.
- Added unit coverage that an `infusing_factory` must resolve to `metallurgic_infusing` rather than `infusion_conversion`.

## 0.1.17 - 2026-08-30

- Fixed a startup crash (`IllegalClassLoadError`) introduced in 0.1.16: the shared `Reflect` helper lived inside the package owned by `aeallpattern.mixins.json`, which transformed target classes may not reference at runtime.
- Moved the helper to `io.github.langqi99.aeallpattern.util` and added a GameTest that loads the addon provider mixins when the addon is present.

## 0.1.16 - 2026-08-30

- Fixed add-on pattern providers that ship their own pattern list logic reading only the first child of an aggregate: Pigmee provider (AE2 Lightning Tech), advanced and extended advanced providers (Advanced AE), and the stable/packaged provider (ae2ltpp).
- Shared the expansion plumbing through `AggregateProviderExpansion` and a small reflection helper, injecting before each host's `requestUpdate` so the complete list is in place before the network is notified.
- Guarded against re-entrant self-scheduling when an aggregate has no selected children.
- Note: this release was superseded by 0.1.17 because of the class-loading crash above.

## 0.1.15 - 2026-08-29

- Fixed opening an AE2 terminal stalling on large aggregates: the per-recipe expansion cache was far smaller than the recipe count, so every refresh re-encoded the whole aggregate.
- Raised the expansion caches to hold a full multi-thousand-recipe aggregate for the whole session.
- Stopped notifying the network when a provider's expanded list did not actually change, so the crafting index is no longer rebuilt on every refresh.
- Moved the Lightning Tech matrix, ECO pattern bus, and overloaded-catalog hosts from synchronous full expansions to the scheduled cross-tick expansion.

## 0.1.14 - 2026-08-29

- Fixed a startup crash where the Lightning Tech matrix mixin used a `@Shadow` field type that does not match the shipped jar; the host is now accessed reflectively so version differences cannot break mixin application.

## 0.1.13 - 2026-08-29

- Made aggregate patterns insertable into the AE2 Lightning Tech matter warping matrix pattern storage: the decoder marker now implements `IMolecularAssemblerSupportedPattern`, which the matrix slot validation requires.
- Published every assembler-capable child into the matrix pattern cache instead of the single decode marker.
- Made the decoder use a lightweight first-child expansion so slot validation no longer pays for a full aggregate expansion.
- Fixed add-on providers only recognizing the first child pattern, and fixed full-selection aggregates being rejected while single-selection ones were accepted.

## 0.1.12 - 2026-08-29

- Made the picker search cover every stored recipe instead of only the first 1024 synced entries: the server now filters the complete library and streams the matches back in bounded pages.
- Added the search request/result payloads and a request id so stale responses from earlier queries are ignored.

## 0.1.11 - 2026-08-29

- Added a search bar to the aggregate pattern picker with input/output mode tabs and the same query syntax as the AE2 terminal.
- Made the select-all button smaller so the picker reads better with thousands of patterns.

## 0.1.10 - 2026-08-29

- Fixed aggregate generation silently failing on very large recipe libraries: the server rejected uploads once the player walked away during the multi-minute scan, so the distance check was dropped in favour of machine and held-item validation.
- Sped up large scans dramatically by resolving vanilla crafting and stonecutting recipes directly from the recipe manager on a background thread instead of building JEI layouts for each one.
- Cached tag lookups, limited tooltip parsing to processing categories, and reported truncation past the recipe cap.

## 0.1.9 - 2026-08-29

- Fixed machines with thousands of recipes never producing an aggregate: a single failing recipe aborted the incremental scan and left the job suspended.
- Fixed oversized pages being dropped by the protocol: pages are now cut by a byte budget instead of a fixed entry count.
- Added a scan progress message so large machines show that they are still working.

## 0.1.8 - 2026-08-29

- Added the aggregate pattern picker: shift-right-click an aggregate pattern to enable or disable individual children, with selected entries ordered first, drag-capable scrolling, split input/output icons, and select-all support.
- Fixed a placeholder pattern leaking to the network when every child was deselected.
- Cached aggregate expansions server-side so providers no longer re-encode every child on each refresh.
- Spread cold aggregate expansions and client JEI scans across ticks with a per-tick budget.
- Rebuilt linker route refresh as a cross-tick job that keeps publishing the previous routes until the new table is complete.
- Made incoming-buffer work checks O(1) instead of scanning all bindings every tick.

## 0.1.7 - 2026-08-29

- Expanded aggregate-pattern configuration and execution for candidate inputs, input ordering, probabilistic outputs, and multi-output recipes.
- Added aggregate-pattern support for PackagedAuto packaging providers while preserving the selected target-machine workflow.
- Added optional compatibility for the Useless Mod advanced alloy furnace.
- Added aliases for Mekanism Extras factories and fixed TMRV package recipe ID resolution.
- Fixed aggregate generation leaking recipes from unrelated machines into the selected target.
- Let the pattern binder select linkers reliably and extended linker support to automated workstations.
- Added regression coverage for machine resolution, aggregate input limits, binding validation, packaging, and expanded pattern options.
- Fixed the merged optional-mixin gate so clean builds and both dependency-matrix GameTest runs compile again.

## 0.1.6 - 2026-08-28

- Added EMI + TooManyRecipeViewers support to the aggregate-pattern generator, including JEI compatibility recipes exposed through TMRV.
- Preserved candidate ingredients, Mekanism chemicals, and probabilistic output metadata when scanning EMI recipes.
- Added per-pattern safeguards for chance-based main outputs and byproducts.
- Fixed Mekanism recipe retention and oversized custom-payload failures during client-side aggregate scans.
- Standardized the Chinese “样板” terminology across the interface.
- Reworked the aggregate-pattern right-click settings into compact AE-style option rows with inline states and hover help.
- Added an explicit EMI/TMRV development runtime while keeping the release JAR and dedicated server independent of recipe-viewer mods.
- Isolated automated GameTests from the playable test save so minimal dependency runs cannot remove optional-mod machines.

## 0.1.0 - 2026-08-25

- Added the channel- and power-aware All Pattern Linker AE2 node.
- Added server-authoritative two-step binding, ownership validation, world persistence, and owner-only purple target outlines.
- Added virtual AE2 processing patterns backed by deterministic recipe snapshots and stable binding-specific identities.
- Added persistent, all-or-nothing incoming material buffering with safe recovery on unbind or linker removal.
- Added vanilla furnace, blast furnace, and smoker support.
- Added optional Mekanism smelting, crushing, and enriching machine/factory adapters.
- Added optional JEI contextual help without making JEI a server recipe authority.
- Added reload-aware caches, diagnostics commands, a 10,000-fingerprint performance guard, dual dependency-matrix GameTests, and release JAR verification.
- Added original binder/linker pixel art and a mod icon.
