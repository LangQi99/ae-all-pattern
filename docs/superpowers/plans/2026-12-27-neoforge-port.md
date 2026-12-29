# NeoForge 1.21.1 Port and Joint Release Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** NeoForge 1.21.1 gets everything that Forge 1.20.1 gained from 0.2.9 to 0.2.12. Both versions then appear in one release, 0.2.12-beta.1, in `LangQi99/ae-all-pattern` and in the fork `Papxx/ae-all-pattern`.

**Architecture:** The final state of `mc/1.20.1` is ported once. A script first translates both Forge states, the common ancestor and the new head, into the spelling of `main`, so that a three-way merge per file shows only real differences. The coordinator resolves the conflicts and settles the shared interfaces; helpers then take over separate files. Integration, save test, review and release follow.

**Tech Stack:** Java 21, Minecraft 1.21.1, NeoForge 21.1.233, AE2 19.2.17, ModDevGradle 2.0.143, MixinExtras (part of NeoForge), JUnit 5, Minecraft GameTest, GitHub Actions.

**Spec:** No new behavior. The designs in `docs/superpowers/specs/` on `mc/1.20.1` apply; `docs/development/dual-version-development.md` sets the rules for both lines.

## Status (2026-12-29)

Tasks 0 to 12 are done in [PR 57](https://github.com/LangQi99/ae-all-pattern/pull/57). Task 13 follows after its merge; the [releases](https://github.com/LangQi99/ae-all-pattern/releases) show whether it is done. The message to LangQi99 in Task 0 was not sent; PR 57 names the overlap with `codex/smart-crafting`.

- 595 unit tests pass, and 188 GameTests in every CI profile: AE2 alone, AE2 19.2.20, JEI, EMI, Mekanism, the tech mods, the provider add-ons and PackagedAuto.
- The JAR from CI runs in a real client with JEI and in the GameTest server. There one test fails as it should: its probe class is not part of the JAR.
- A world of 0.2.8 was opened with the port, changed, opened with 0.2.8 and then with the port again (Task 10).

## Starting Point (2026-12-27)

| Feature | Forge 1.20.1 | NeoForge 1.21.1 |
| --- | --- | --- |
| Aggregate patterns in providers without a compat layer, MEGA providers, super assembler matrices (0.2.9) | yes | missing |
| ME Packaging Provider keeps its patterns after a restart, #32 (0.2.9) | yes | missing |
| Linker: Combiner, Precision Sawmill, Mekanism Extras, Max/tick, Interval, TPS governor (0.2.9) | yes | missing |
| Recipe set rules, expansion in the background (0.2.10) | yes | missing |
| Rules tab, options and ingredient choice per recipe (#53), `ingredientPreference`, no crash on empty candidates (#52), switched-off recipes stay off (0.2.11) | yes | missing |
| Smart Doubling (#49), block variants under *Keep compressing*, short message (0.2.12) | yes | missing |
| Scrolling by rows, German translation | yes | yes |
| EMI scans every category of a machine, Rotary Condensentrator direction, MI/IC Metal Former, `zh_tw` | no | yes |

| | `mc/1.20.1` | `main` |
| --- | --- | --- |
| Head | `4c30a01`, [PR 56](https://github.com/LangQi99/ae-all-pattern/pull/56), open | `a64fec2` |
| `mod_version`, network protocol | 0.2.12-beta.1, `7` | 0.2.8, `3` |
| GameTests, unit tests | 182, 589 | 80 (all exist on Forge too), 286 |

A plain merge leaves 50 files with conflicts and, with the Forge side taken, 504 compile errors in 59 files; most are the same few spellings. With the translation first, 146 files are new, 72 merge clean, and 38 files keep 82 conflict blocks, 59 of them in 26 Java files.

LangQi99's branch `codex/smart-crafting` (`dffe5bc`, no pull request) changes 25 of the same files: `README.md`, `build.gradle`, `gradle.properties`, `AeAllPattern`, `AggregateInputSlot`, `AggregatePattern{Expander,Item,Library,Selection,SelectionMenu,SelectionScreen}`, `AggregateStartupRefreshService`, `ClientJeiAggregateScanner`, `EmiAggregateScanner`, `CoreGameTests`, `FastCraftingPlanner`, `AggregateGenerationService`, `BindingNetwork`, `AggregatePatternSelectionTest` and the guide pages `aggregate_patterns` and `tianshu_router` in three languages.

## Decisions

1. **Port the final state once.** Rejected: one pull request per version, because nobody will play the states in between, yet each would need its own port and test.
2. **Translate, then merge per file; the result goes in as normal commits.** Rejected: `git merge` between the lines, which the rules for both lines forbid, and copying 25,000 lines by hand.
3. **NeoForge keeps its own branch** (set by the user): `claude/port-1.21.1` into `main`. Rejected: one branch for both loaders, because Java, AE2 API and storage differ.
4. **Same class, method and payload names, real 1.21.1 API underneath.** Later fixes then transfer in both directions. Rejected: bringing `FriendlyStreamCodec`, `CompatMath` and `GenericStackCodec` along, which only imitate what 1.21.1 has.
5. **The calls for the five existing components stay as on `main`** (`stack.get(ModDataComponents.X.get())`, 109 places). Only the rules get the static accessors of the Forge line. Rejected: accessors everywhere, because the diff and the overlap with `codex/smart-crafting` would grow for nothing.
6. **Storage: one new component for the rules, the five existing ones keep their format, new fields are optional.** The selection hash of the Forge line stays there: it recognizes changes that an older version made next to the rules. 0.2.8 drops the rules component instead of keeping it, so NeoForge has nothing to recognize. Rejected: all new data in `minecraft:custom_data`. Task 10 showed that 0.2.8 loses no item: AE2 keeps a pattern with an unknown component in ME storage as "Missing Content" until the newer version is back.
7. **Port first, LangQi99's planner part on top**, with protocol `8`. Rejected: building on an unmerged branch that can still change. Two pairs overlap and need a decision afterwards: `MaterialPreference` with `IngredientPreference`, `CatalogSelectionHistory` with `StableRecipeIds`.
8. **Version 0.2.12-beta.1 and protocol `7` on both lines.** Rejected: a number of its own for NeoForge, because a joint release has one tag.
9. **Every release holds both JARs** (set by the user), marked as pre-release like every beta so far. Rejected: two releases per version as until 0.2.8, where players had to find the right one. "Latest" stays on the stable 0.2.8.
10. **The fork publishes the same files under the same tag; its PR 6 stays unmerged**, because the user wants to test first. Rejected: a second build in the fork, which would give the same names with other checksums.
11. **Plans, designs, task notes, Project Infinity pages and the 1.20.1 issue triage stay on `mc/1.20.1`**; `docs/index.md` on `main` links there. Only this plan lies on `main`, because it describes work on this branch. Rejected: copies on both lines, which drift apart.
12. **The option "Ignore output NBT/components" works on every AE2 version.** `AEItemKey.hasComponents()` returns the opposite of its name in AE2 19.2.17 and 19.2.18 (fixed in 19.2.19), so the option had no effect there. The port asks the item stack instead. Rejected: keeping the old effect, because then the same pattern behaves differently from one AE2 version to the next.
13. **Smart Doubling follows the setting that ExtendedAE Plus 1.5.5 and newer keep in the provider's config manager** (`EAPSettings.SMART_DOUBLING`), because `eap$getSmartDoubling()` of the Forge line no longer exists there. With older versions aggregate patterns are not doubled. Rejected: both ways side by side, because CI could test only one of them.
14. **Icons that AE2 19.2.x no longer draws are replaced.** `WHITELIST`, `BLACKLIST` and `VALID` are only placeholders there; `AeIconTest` checks every icon the mod uses.

## Global Constraints

- Work branch `claude/port-1.21.1` (exists, cut from `upstream/main` `a64fec2`), pull request into `main`. Nothing of the port goes into `mc/1.20.1`.
- `FORGE` is the head of PR 56, `4c30a01`. Task 9 carries over what changes there later.
- All tasks share one worktree. Whoever works on a task edits only its files; a change needed elsewhere goes to the coordinator as a note.
- API on `main`: `ResourceLocation.fromNamespaceAndPath`/`parse`, `Math.clamp`, `GenericStack.CODEC`, `AEItemKey.CODEC`, `RecipeHolder.id()`, `List<GenericStack> getOutputs()`, `ModConfigSpec`, `ServerTickEvent.Post`, `HolderLookup.Provider` wherever something is saved or loaded. Comparisons of item NBT become comparisons of the component patch; `AEItemKey.hasComponents()` is never used (decision 12).
- Not ported: `GenericStackCodec`, `CompatMath`, `FriendlyStreamCodec`, `pack.mcmeta`, `META-INF/mods.toml`, `data/aeallpattern/{loot_tables,recipes,tags/blocks,tags/items}`, `tools/testworld/build_showcase_staging.py`. Data folders keep the 1.21.1 names (`recipe`, `loot_table`, `tags/block`, `tags/item`).
- Untouched on `main`: `compat/mekanism/RotaryCondensentratorSupport`, `compat/mioicif/*`, `network/RotaryDirection*`. `ClientEventsMixin` and `ClientJeiAggregateScannerMixin` hook into our own classes and are required: if `registerScreens`, `chooseStack`, `chooseInputSlot`, `isMasterfulPowerSlot` or `dispatchScan` is renamed, the game does not start.
- No new mod dependency. Pattern ids of unchanged recipes stay as in 0.2.8.
- Commits: Conventional Commits, English, trailer `Ported-from: mc/1.20.1@<sha>`. The co-author trailers of selbereth (#32), moerderin (#49) and LangQi99 (`7c0bc47`) are kept.
- One Gradle build or game at a time, because the computer runs other programs too; nothing stays in memory afterwards.
- The user has asked for the merges into the original and for the joint release in both repositories (2026-12-27); PR 56 waits until the NeoForge version is finished, too (2026-12-28). Only with a further yes: messages in the user's name, updates of the fork's branches. Platform tokens are entered by their owners.

`MAIN` is `src/main/java/io/github/langqi99/aeallpattern`, `TEST` is `src/test/java/io/github/langqi99/aeallpattern`. **Compile check** means javac with the class path of the Gradle project and `-Xmaxerrs 3000` (javac stops after 100 errors by default); it passes when no error line names a file of the task.

## Review Focus

1. A 0.2.8 world with patterns, bound machines, items in the Linker buffer and a running job: everything is still there. (Tasks 2, 6, 10)
2. An item of a removed mod inside rules or ingredient choices: only that entry goes, not all rules and never the pattern. (Task 1)
3. A dedicated server loads no client class despite nine new payloads. (Tasks 1, 4)
4. Thousands of pins in one pattern: the component fits the packet, compares by value and is not sent again every tick. (Task 1)
5. An add-on version with other class or method names: one warning and an entry in `/aeallpattern status`, no crash. (Task 3)
6. A fix that exists only on `main` disappeared in a conflict block. (Tasks 1, 11)
7. A client without JEI, or with EMI alone: the recipe scanner needs the JEI API and must not be loaded. (Tasks 4, 9)

## Order

Tasks 0 and 1 come first. Tasks 2 to 8 follow in any order, then 9, 10 and 11 in this order and Task 13. Task 12 runs in PR 55 at the same time. PR 55 is merged only after the joint release and when the user says so; until it builds both JARs, its workflow would answer the tag with a release that holds only the Forge JAR.

### Task 0: agreement, baseline, storage check

**Files:** `build.gradle`, `gradle.properties` (cherry-pick only)

- [ ] Before the merge, show the user this message for LangQi99 and send it only after their yes: "I'd like to bring 0.2.9–0.2.12 from mc/1.20.1 to main (1.21.1) so both versions match, and then release both JARs together. codex/smart-crafting touches 25 of the same files. Is it OK if I port first and your planner part goes on top afterwards?"
- [x] `git cherry-pick -x 5e43889`: LangQi99's fix that loads Cucumber and Mystical Agriculture from Modrinth. The old Maven addresses answer 404, so the default game run of `main` fails on a clean machine.

**Check:** the CI of `main` at `a64fec2` is green with 286 unit tests and 80 GameTests.

### Task 1: foundation

**Files:** all conflict blocks in the 38 files; afterwards this task owns `build.gradle`, `gradle.properties`, `.gitignore`, `MAIN/AeAllPattern.java`, `MAIN/registry/ModDataComponents.java`, `MAIN/config/*`, `MAIN/client/ClientNetworkHandlers.java`, `MAIN/network/BindingNetwork.java`, `MAIN/network/*Payload.java`, `MAIN/aggregate/{AggregateInputSlot,AggregateRecipe,AggregatePatternOptions,AggregatePatternSelection}.java`, `MAIN/aggregate/{filter,rules}/*`, `TEST/TestMinecraftBootstrap.java`, `TEST/config/*`, `TEST/network/*` without `UploadLimitTest`, `TEST/aggregate/{filter,rules}/*` and the tests of the four aggregate classes

**Interfaces:**
- `ModDataComponents`: the five public holders, plus `AGGREGATE_PATTERN_RULES` with `get/set/has/clearAggregatePatternRules`.
- Payloads: records with `TYPE` (`aeallpattern:` and the name in snake case, such as `aggregate_rule_edit`) and `STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, …>`. New: `AggregateIngredientChoice`, `AggregateIngredientRow`, `AggregateIngredientsRequest`, `AggregateRecipeOptions`, `AggregateRuleEdit`, `AggregateRulePreview`, `AggregateRulePreviewResult`, `AggregateRulesSync`, `AggregateTileClick`.
- `BindingNetwork.sendToPlayer(ServerPlayer, CustomPacketPayload)` and `sendToServer(CustomPacketPayload)`; protocol `7`.
- `GenerateAggregatePayload.encodesAll(List<GenerateAggregatePayload>, RegistryAccess, ConnectionType): boolean`, for the upload that JEI and EMI scans share.
- Gradle property `client_screen_smoke_test` for `runClient`, which sets `aeallpattern.clientScreenSmokeTest`.

- [x] Translate `80cc943` and `FORGE` with the same script: `ResourceLocation` factories, stream codecs, component calls, packages, `getFirst()`, `PacketDistributor`. Merge per file against `upstream/main` with the translated ancestor as base, imports as sets.
- [x] Resolve the 82 blocks by meaning, never one side for a whole file. For each block, look at what `main` changed: `git diff 80cc943 upstream/main -- <file>`. Most blocks: `CoreGameTests` 9, `build.gradle` 8, `EmiAggregateScanner` 6.
- [x] Files that `main` deleted and Forge changed: `ClientNetworkHandlers` comes back, so the handlers of the new payloads stay out of common code. `ProductionScreenSmokeTest` comes back for the screen test in Task 9. `FriendlyStreamCodec`, `tools/production_client_smoke.py` and `docs/development/production-client-testing.md` stay deleted; the last two check the renamed production names of Forge, which NeoForge does not have.
- [x] Rules codec: items through `AEItemKey.CODEC` instead of `CompoundTag`, each entry on its own, so an unknown item drops only its entry. Test this with an item id that does not exist.
- [x] Payload decoders throw on malformed bytes, which closes that player's connection; the tests expect an exception instead of `null`. Handlers still catch and log `IllegalArgumentException`.
- [x] Wiring in `AeAllPattern`: client config, `IngredientPreferenceReloader`, `CompatReport.logMissing` after the server start, the five cleanups after the server stop, the three new calls per server tick; the average tick time comes in nanoseconds on 1.21.1.
- [x] `TestMinecraftBootstrap` for 1.21.1 (24 test classes use it). If the plain bootstrap fails without the loader, use `neoForge { unitTest { … } }` of ModDevGradle.

**Check:** compile check for the files above; no conflict marker left (`git grep -nE '^(<<<<<<<|>>>>>>>)'` prints nothing).

### Task 2: patterns, library, generation

**Files:** `MAIN/aggregate/`: `AggregateAssemblerPatternDetails`, `AggregatePatternDecoder`, `AggregatePatternDetails`, `AggregatePatternEditPolicy`, `AggregatePatternExpander`, `AggregatePatternItem`, `AggregatePatternLibrary`, `AggregatePatternMarkerDetails`, `AggregatePatternSearch`, `AggregateProviderExpansion`, `AggregateProviderRefreshService`, `AllPatternGeneratorItem`, `IgnoreInputNbtInput`, `IngredientPreference`, `IngredientPreferenceReloader`, `IngredientRow`, `KeyCategory`, `PreferredRecipes`, `RecipeFilterCounters`, `ScaledAggregatePatternDetails`, `StableRecipeIds`, `TagOrder`; `MAIN/binding/{BindingSavedData,PatternBinderItem}`, `MAIN/diagnostics/ModCommands`, `MAIN/network/{AggregateGenerationService,UploadRegistry}`, `MAIN/recipe/RecipeFingerprint`, `MAIN/util/{PossibleInputs,Reflect}`; `TEST/{binding,util}/*`, the remaining tests in `TEST/aggregate/`, `TEST/network/UploadLimitTest`

- [x] Library and bindings save and load with `HolderLookup.Provider`; a 0.2.8 catalog without `HiddenIngredients` loads, and its pattern ids stay the same.
- [x] The decoder skips `null` candidates and offers the marker for patterns whose children are still being calculated.
- [x] `AggregateGenerationService` keeps `machineVariant(ServerLevel, GenerateAggregatePayload)` from `main` next to the upload limits.
- [x] `TagOrder` loses the check for Forge 47.1.36 to 47.2.5 and keeps the fixed order of tag entries.

**Check:** compile check.

### Task 3: AE2 and add-on hooks

**Files:** `MAIN/ae/*`, `MAIN/compat/*.java`, `MAIN/internal/*`, `MAIN/machine/{PackagedAutoAggregateCompat,PackagedCraftingAdapter}`, `MAIN/tianshu/{TianshuPatternSelectorBlockEntity,TianshuRoutingPolicies}`, all of `MAIN/mixin/` except `CraftConfirmMenuMixin` and `client/*` (among them `AeAllPatternMixinPlugin`, `ECOCraftingPatternBusBlockEntityMixin`, `ECOCraftingPatternBusCatalogMixin`, `ExtendedAeAssemblerMatrixFilterMixin`, `ExtendedAePlusAssemblerMatrixFilterMixin`, `compat/useless/MePatternAssemblyBlockEntityMixin`), `src/main/resources/*.mixins.json`, `neoforge.mods.toml`, `third_party/thunderbolt-core/*`, `TEST/{ae,compat,machine}/*` without the Mekanism and MI/IC tests

- [x] Mixins in two configs as on Forge: AE2 hooks required, add-on hooks optional with a report. `neoforge.mods.toml` lists both; the probe config is loaded only by the GameTest run and never enters the JAR.
- [x] `NetworkCraftingProviders` of AE2 19.2.17 has a second method `addProvider(ICraftingProvider)`. `NetworkCraftingProvidersFallbackMixin` therefore needs the full descriptor `addProvider(Lappeng/api/networking/IGridNode;)V`; providers without a node keep their list. The other AE2 targets were compared with the JAR and fit: `ProviderState`, `CraftingCpuHelper.getValidItemTemplates`, `PatternProviderLogic.updatePatterns` and `pushPattern`, `CraftingCalculation.computePlan`, `CraftingService.getProviders`, `CraftConfirmMenu.planJob`.
- [x] `PatternProviderLogicMixin` no longer cancels `updatePatterns`; the check whether expanding changed the item compares component instance and hash.
- [x] Compare the add-on targets with the 1.21.1 JARs before porting: `ISmartDoublingHolder`, `PatternScaler` and `ModConfig` of ExtendedAE Plus, `AdvPatternProviderLogic.pushPattern`, `MEGAPatternProviderBlock.createLogic`. A target that does not exist: leave the mixin out and give the reason in the ledger. (Result: `ISmartDoublingHolder` is gone, see decision 13.) MEGA Cells had no test on either line; since 2026-12-29 the add-on profiles load it, and a test puts an aggregate pattern into its provider.
- [x] `null` guards in `third_party/thunderbolt-core`: not ported. That reference code is never compiled on either line; only its license goes into the JAR.

**Check:** compile check; `./gradlew runGameTestServer` in Task 9 starts without `InvalidInjectionException`.

### Task 4: menus and screens

**Files:** `MAIN/aggregate/{AggregatePatternConfigMenu,AggregatePatternSelectionMenu,IntDataSlots}`, `MAIN/client/`: `AeAllPatternConfigScreen`, `AggregateConfigStepButton`, `AggregatePatternConfigScreen`, `AggregatePatternSelectionScreen`, `ClientEvents`, `IngredientMenuClientTest`, `IngredientPickerScreen`, `IngredientSlotButton`, `ProductionScreenSmokeTest`, `RoutingQualificationButton`, `RuleEditorScreen`, `RulesTabPanel`, `SelectionGridScroll`, `ShortMissingButton`, `ShortMissingMessage`, `TriStateOptionButton`; `MAIN/mixin/CraftConfirmMenuMixin`, `MAIN/mixin/client/{ClientEventsMixin,CraftConfirmScreenRoutingMixin}`, `MAIN/tianshu/{CraftConfirmRoutingMenu,TianshuRoutingScreen}`, `TEST/client/{SelectionGridScrollTest,ShortMissingMessageTest}`, `TEST/aggregate/IntDataSlotsTest`

- [x] `Screen.render` draws the background itself on 1.21.1: remove our own calls, or the screen is darkened twice. `mouseScrolled` has a fourth parameter.
- [x] Both lines gained the scrolling by rows on their own: keep one `SelectionGridScroll` that passes the tests of both.
- [x] `@GuiSync(48)` for the ordered item: AE2 19.2.17 uses 1, 2, 3, 6, 7 and 8 in this menu and can sync a `GenericStack`.
- [x] Keep `CompatibilityClientSmokeTest` and `ImmersiveCatalystClientTest` reachable from `ClientEvents`.

**Check:** compile check; the screen test in Task 9.

### Task 5: scanners

**Files:** `MAIN/client/{AggregateStartupRefreshService,ClientJeiAggregateScanner,ClientRecipeMachineResolver,JeiHiddenIngredients,VanillaRecipeScan}`, `MAIN/compat/emi/EmiAggregateScanner`, `MAIN/mixin/client/ClientJeiAggregateScannerMixin`, `TEST/client/VanillaRecipeScanTest`

- [x] EMI keeps `selectCategories` of `main` (every category of a machine) and gains the Forge changes: one scan at a time, and a failed scan ends without a crash.
- [x] JEI keeps `findNativeCategory`, `isRotary` and the four methods that `ClientJeiAggregateScannerMixin` hooks, and gains the hidden ingredients. The shared upload sends all pages or none.
- [x] A rescan keeps the saved catalog when the viewer finds nothing or cannot read the recipes.

**Check:** compile check; in Task 9 the CI jobs `viewer-unit-tests` with JEI and EMI-TMRV.

### Task 6: machines and Linker

**Files:** `MAIN/compat/mekanism/{MekanismAdapters,MekanismCombinerAdapter,MekanismItemToItemAdapter,MekanismMachineIds}`, `MAIN/linker/{AdaptiveDispatchBudget,IncomingBuffer,LinkerDispatchSettings,LinkerThroughputGovernor,PatternLinkerBlockEntity}`, `MAIN/machine/RecipeSnapshots`, `MAIN/machine/vanilla/VanillaFurnaceAdapter`, `TEST/linker/*`, `TEST/compat/mekanism/MekanismMachineIdsTest`

- [x] Combiner and Sawmill against the Mekanism 10.7 API; two inputs go in as one transaction.
- [x] Compare the factory ids of Mekanism Extras and More Machine with their 1.21.1 JARs (profile `Mekanism-factory-addons`).
- [x] A Linker saved by 0.2.8 loads with Max/tick 64 and Interval 1, and its buffered items and running jobs are kept.

**Check:** compile check.

### Task 7: GameTests

**Files:** `MAIN/gametest/{CoreGameTests,LinkerOperationGameTests,ProviderCompatibilityGameTests,FakeCopyLogicProvider}`, `MAIN/gametest/probe/*`

- [x] Port the tests that exist only on Forge and keep the 80 of `main` unchanged in what they check. New: rules and choices with item components survive saving. Recipe JSON and item tags in tests use the 1.21.1 format. A test that cannot exist here (AE2 UELM, Project Infinity) is left out and listed with its reason in the pull request.

**Check:** compile check.

### Task 8: texts, documentation, CI

**Files:** `.github/*`, `README.md`, `CHANGELOG.md`, `CONTRIBUTING.md`, `.editorconfig`, `.gitattributes`, `docs/*` (without decision 11), `tools/check_docs.py`, `src/main/resources/icon.png`, `lang/*.json`, `guide/{,_de_de/,_zh_cn/}{aggregate_patterns,pattern_linker,tianshu_router}.md`

- [x] 66 new lang keys in `en_us`, `de_de` and `zh_cn`. `zh_tw` exists only here: add its missing keys from `zh_cn` in traditional characters and ask in the pull request for a native reader.
- [x] One changelog section `0.2.12-beta.1`, because 0.2.9 to 0.2.11 never existed for NeoForge. Versions in README, support matrix and `docs/development/git-and-multiversion.md` name NeoForge, Java 21 and AE2 19.2.17.
- [x] `build.yml`: check the documentation and add the screen test (JEI). `AE-provider-addons` already loads ExtendedAE Plus and Advanced AE, so Smart Doubling needs no profile of its own.

**Check:** `python tools/check_docs.py` exits with 0; `python -c "import json,glob;print({f[-10:-5]:len(json.load(open(f,encoding='utf-8'))) for f in glob.glob('src/main/resources/assets/aeallpattern/lang/*.json')})"` prints the same number for all four languages.

### Task 9: integration

- [x] Compile and test everything together; work off the notes. javac reports missing returns and unassigned variables only when no symbol error is left.
- [x] Carry over what changed on `mc/1.20.1` since `7f72238`: `4c30a01`, the start without the JEI API.
- [x] Screen test: run `./gradlew runGameTestServer -Pgametest_directory=run-gametest-screens`, copy its `world` to `run/saves/ScreenTest`, then `./gradlew runClient -Pclient_smoke_test=true -Pclient_screen_smoke_test=true -Pquickplay_world=ScreenTest`. Look at the five screenshots.
- [x] Dedicated server without JEI and Mekanism: the GameTest server is one and loads no client class. `runServer` was not used, because it needs a yes to the Minecraft EULA.
- [x] Start the client with EMI alone and without any recipe viewer. Both get a CI entry on both lines: 0.2.8 and every Forge version up to 0.2.11-beta.4 load the scanner without the JEI API.
- [x] GameTests against the newest AE2 19.2.x too, because the new mixins depend on its internals.

**Check:** `./gradlew clean check build` successful with 595 unit tests; `./gradlew runGameTestServer` logs that all required tests passed, and the pull request lists the Forge tests that do not exist here; the client log contains `PRODUCTION_SCREEN_SMOKE_TEST_PASSED`, `INGREDIENT_MENU_CLIENT_TEST_PASSED` and `CLIENT_SMOKE_TEST_PASSED`.

### Task 10: saves of 0.2.8

- [x] Seed on `a64fec2`, then open the same directory with the port: `runGameTestServer` with the properties of the CI job `restart-persistence`, first `-Ppersistence_phase=seed`, then `verify`.
- [x] A world made by 0.2.8 (built from `a64fec2`) with a normal and an inverted selection, changed options, two bound machines, items in the Linker buffer, a running job and a router. Open it with the port, compare, add a rule and an ingredient choice, save. A throwaway probe wrote every item, binding and buffer to a text file, so that the states could be compared line by line.
  - Result: everything is kept in the chest, the shulker box, the provider, the storage cell, the Linker with its buffer, and the router. The Linker starts with Max/tick 64 and Interval 1.
  - The running job stays in its crafting CPU but does not go on after a restart. 0.2.8 does the same without the port.
- [x] Open that world with 0.2.8 again: patterns in a chest, a provider and a storage cell are still there, and the selection counts.
  - Result: 0.2.8 starts, and patterns in chests, shulker boxes and providers keep the manual selection, their options and their name. Rules and choices are gone, and the Linker returns to its default Max/tick and Interval.
  - Patterns with a rules component in ME storage appear as AE2's "Missing Content". Back in the port they are complete again, including their rules.

**Check:** the logs contain `PERSISTENCE_RESTART_SEED_PASSED` and `PERSISTENCE_RESTART_VERIFY_PASSED`; the results of both steps stand in the pull request.

### Task 11: review and pull request

- [x] Two fresh reviewers for the whole branch with the review focus above, one for data, network and patterns, one for mixins, screens and add-ons. Every fix started with a failing test.
  - Fixed on both lines: mined blocks dropped nothing, an item tag lost the data of an input, a packet could reserve gigabytes of memory, the button for a new rule did not say why it is off.
  - Fixed here: the server crashed while saving a catalog with an item that cannot be saved, very long lists of switched-off recipes did not reach the client, two windows lost the keyboard focus.
  - Left as a known limitation on both lines, as in 0.2.8: running jobs with aggregate patterns do not go on after a restart.
- [x] Pull request into `main` with the ledger of `dual-version-development.md`: feature, SHA on `main`, SHA on `mc/1.20.1`, state, allowed difference. Name the overlaps with `codex/smart-crafting`.

**Check:** `gh pr checks <number> --repo LangQi99/ae-all-pattern` shows only passed jobs.

### Task 12: one tag builds both loaders

**Files:** `.github/workflows/release.yml`, `docs/release/build-and-publish.md` on `mc/1.20.1`, [PR 55](https://github.com/LangQi99/ae-all-pattern/pull/55)

Pushing the tag `v<mod_version>` on `mc/1.20.1` publishes a pre-release with both files and uploads them to CurseForge and Modrinth if their tokens exist. Pull requests that change the workflow are dry runs. Manual runs would need the file on `main` too, because GitHub offers them only for workflows on the default branch.

- [x] The tagged commit is built with Java 17 and the head of `main` with Java 21. If `mod_version` on `main` differs from the tag or one build fails, nothing is published; a dry run only warns about the version. Rejected: releasing Forge alone in that case, because every release holds both files, and a second tag, because one release has one.
- [x] One release with both JARs, one `SHA256SUMS`, both commit SHAs in the text, title "AE All Pattern <version> — 1.20.1 Forge + 1.21.1 NeoForge".
- [x] Platforms per loader: loader, game version, Java version and dependencies from the matching `mods.toml`.
- [x] No limit to one repository: once the fork's branches are up to date, the same tag publishes the same two files there. Without tokens the platforms are skipped.

**Check:** the dry run of the pull request keeps both JARs and warns while `main` has another version; `sha256sum --check SHA256SUMS` in its artifact reports `OK` twice.

### Task 13: joint release

**Files:** `docs/release/0.2.12-beta.1.md` on `mc/1.20.1` (English and Chinese: changes, dependencies and minimum loader per version, differences, test results, back up and update client and server together)

0.2.12-beta.1 waits for the port: no release appears with only one of the two files.

- [ ] PR 55, PR 56 with the release text and the port are merged, both `mod_version` say `0.2.12-beta.1`, and CI is green on both branches.
- [ ] `git fetch upstream`, `git tag v0.2.12-beta.1 upstream/mc/1.20.1`, `git push upstream v0.2.12-beta.1`. The workflow of Task 12 builds and publishes both files. If it fails, nothing is published, and `gh release create` with `--verify-tag --prerelease --latest=false` takes the JARs from the CI runs of both branch heads.
- [ ] Fork: `git push origin v0.2.12-beta.1` (only the tag, no branch), `gh release download v0.2.12-beta.1 --repo LangQi99/ae-all-pattern` into an empty folder, `sha256sum --check SHA256SUMS`, then `gh release create v0.2.12-beta.1 --repo Papxx/ae-all-pattern --verify-tag --prerelease --latest=false` with the same files, title and text. The fork's `mc/1.20.1` is at 0.2.10-beta.1 and its `main` at 0.2.8; bringing them up to date, with or without PR 6, is the user's decision.

**Check:** download both releases again; `sha256sum --check SHA256SUMS` reports `OK` for both JARs, and the two `SHA256SUMS` files are identical.

## What Stays Different

- Only NeoForge: MI/IC Metal Former, Rotary Condensentrator direction, EMI scan over every category, `zh_tw`.
- Smart Doubling asks ExtendedAE Plus in another way on each line (decision 13).
- Only Forge: AE2 UELM, the Project Infinity profile, the production client test, the tag order fix for Forge 47.1.36 to 47.2.5.
- A malformed request closes the sender's connection on NeoForge; Forge drops the request.

## Going Back

- Players: back up the world, then replace the JAR on client and server together (protocol `7` and `3` do not connect). Take patterns out of ME storage first: 0.2.8 shows the changed ones there only as "Missing Content". 0.2.8 keeps the patterns and the selection. Rules, options of single recipes and chosen ingredients are dropped with a log entry, and recipe set rules do not apply. Task 10 confirmed this. Aggregate patterns get new definitions in both directions, so finish running crafting jobs first.
- Repository: `git revert -m 1 <merge commit>` on `main`, never a force-push. A faulty release becomes a draft; the tag stays, and the fix gets a new number.
