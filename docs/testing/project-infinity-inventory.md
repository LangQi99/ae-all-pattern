# Project Infinity 0.1 - AE2 add-on inventory (Forge 1.20.1)

Date: 2026-12-09. Branch `claude/mc1201-addon-support` (based on `origin/mc/1.20.1` @ 10e22f6, 0.2.8-beta.1).
Purpose: decide, per AE2-related mod in Tore's Project Infinity 0.1 pack, how aggregate patterns can be published
by that mod's pattern host: **explicit mixin**, **base mixin suffices**, **fallback**, or **not a provider**.

## 0. Method, scope and honesty notes

- Source of truth: the 368 jars of Tore's `mods.zip`, extracted to `tools/pack-jars/mods/` (git-ignored, never committed).
- Tools: `javap -p -c` (JDK 25 Adoptium) with `appliedenergistics2-forge-15.4.11.jar` on the classpath, plus a small
  throw-away class-file parser (kept outside the repo) that dumps `@Mixin`/`@Inject`/`@Shadow`/... annotations of every
  mixin class listed in a jar's mixin config, and checks target class + target method existence.
- **Everything below is static analysis. No Minecraft instance was started.** Runtime behaviour (Mixin 0.8.5 on the real
  launcher, load order, timing) is marked `[unverified]` where it matters.
- Forge version of the pack: **not contained in `mods.zip` - Tore to fill in: `____`** (our build targets 47.4.20,
  minimum 47.1.25; the pack's own AE All Pattern jar declares `[47.1.25,)`).
- Validity of "our mixins vs. pack jars": the pack contains `aeallpattern-1.20.1-forge-0.2.6-beta.1.jar`, not this branch
  (0.2.8-beta.1). I compared both: `aeallpattern.mixins.json` lists the **same 25 + 1 client mixin classes**, and the
  `method = "..."` / `@Invoker` / `@Accessor` strings of every common mixin are **identical** between the 0.2.6 jar and
  the branch sources (scripted comparison, no differences). Where `@At` targets or `@Shadow` types matter I checked the
  branch sources directly (javap of the pack class vs. the string in the source).
- AE2 base: pack has 15.4.11, branch compiles against 15.4.10. All AE2 targets of our mixins resolve against 15.4.11.

## 1. Table A - provider / pattern hosts, with host class and path

Legend for "overrides `updatePatterns`": `no` = inherits AE2's public `PatternProviderLogic.updatePatterns()`
(which our `PatternProviderLogicMixin` injects at HEAD, cancellable); `own` = declares its own pattern-list logic.

| Mod (pack version) | Host class(es) in the pack jar | Extends `PatternProviderLogic`? | `updatePatterns` | Resulting path |
| --- | --- | --- | --- | --- |
| Applied Energistics 2 15.4.11 | `appeng.helpers.patternprovider.PatternProviderLogic` (implements `ICraftingProvider`; `public void updatePatterns()`, fields `patterns`, `patternInputs`, `patternInventory`, `host`, `mainNode` all present) | - (base) | base | **base mixin** (all 7 AE2 mixin targets resolve, see section 3) |
| AE All Pattern 0.2.6-beta.1 | own jar | - | - | Pack lacks the 0.2.7/0.2.8 changes (#25 router fix, row-scroll, packaged restart fix); mixin set identical |
| ExtendedAE 1.20-1.4.21-forge (`expatternprovider`) | `TileExPatternProvider extends PatternProviderBlockEntity`; `PartExPatternProvider implements PatternProviderLogicHost`; both `createLogic()` = `new PatternProviderLogic(node, host, int)`, no slot filter | no (plain AE2 logic) | no | **base mixin** |
| | `TileAssemblerMatrixPattern implements ICraftingProvider` (+ `Filter` record) | no (not a logic) | own (public, calls `requestUpdate`) | **explicit mixin** (exists; see N2 for a reflection problem) |
| ExtendedAE Plus 1.6.3 (`extendedae_plus`) | `MirrorPatternProviderBlockEntity extends PatternProviderBlockEntity` with `MirrorLogic extends PatternProviderLogic` (only overrides `getPatternInv`) | yes | no | **base mixin** (semantic of mirrored inventory `[unverified]`) |
| | `PatternCorePlusBlockEntity extends TileAssemblerMatrixPattern`; `HybridCoreBlockEntity extends PatternCorePlusBlockEntity` | no | inherited from EAE matrix | **explicit mixins** (EAE matrix mixin + `PatternCorePlusBlockEntity$Filter` mixin both resolve) |
| | `SuperAssemblerMatrixBlockEntity implements ICraftingProvider`, `SuperAssemblerMatrixCluster.getAvailablePatterns()` iterates `patternCores` (`List<HybridCoreBlockEntity>`) | no | own (`getAvailablePatterns`) | **explicit mixin exists but is broken for 1.6.3** (method `getPatternInventorySources` absent) -> N1 |
| AdvancedAE 1.3.6-1.20.1 (`advanced_ae`) | `AdvPatternProviderLogic implements InternalInventoryHost, ICraftingProvider` (does **not** extend AE2 logic; copy of it); entities `AdvPatternProviderEntity`, `SmallAdvPatternProviderEntity`, parts `AdvPatternProviderPart`, `SmallAdvPatternProviderPart` | no | own (public) | **explicit mixin** (verified: INVOKE `ICraftingProvider.requestUpdate` at bytecode offset 268; fields `patterns`, `patternInventory`, `patternInputs`, `outputCache`, `craftingWatcher`, `host` present) |
| Neo ECO AE Extension 20.4.2 (`neoecoae`) | `ECOCraftingPatternBusBlockEntity implements ICraftingProvider, InternalInventoryHost, PatternContainer`; **no** `ECOCraftingPatternBusCatalog` class in 20.4.2 | no | own (`private updatePatternDetails`) | **explicit mixin** (`ECOCraftingPatternBusBlockEntityMixin`; our plugin selects it because the Catalog class is absent) |
| PackagedAuto 3.4.15.46 (`packagedauto`) | `integration.appeng.blockentity.AEPackagingProviderBlockEntity implements ICraftingProvider` (+ `AEPackagerBlockEntity`, `AEUnpackagerBlockEntity`, no patterns of ours) and `inventory.PackagingProviderItemHandler` | no | own (`getAvailablePatterns`) | **explicit mixins** (both resolve) |
| PackagedAvaritia:Re 2.2.2.13, PackagedDraconic 3.1.2.9, PackagedExCrafting 3.4.0.21, PackagedExExCrafting 1.0.0.6, PackagedExExExCrafting 1.0.0.0 | no AE host class (grep over all classes: none implements `ICraftingProvider`/extends the AE2 provider classes); only `*PackageRecipeInfo` classes | - | - | **not a provider** (they feed PackagedAuto; the 24 `thelm.*` class names used reflectively by `PackagedCraftingAdapter`/`PackagedAutoAggregateCompat` all exist) |
| Crazy AE2 Addons 2.6.2 (`crazyae2addons`) | `CrazyPatternProviderBE`, `BrokenPatternProviderBE extends PatternProviderBlockEntity`; `CrazyPatternProviderPart extends PatternProviderPart`; all three `createLogic()` = `new appeng...PatternProviderLogic(node, host, 72/..)`, no slot filter | no (plain AE2 logic) | no | **base mixin suffices** (plan guessed "fallback candidate no. 1": not needed) |
| | `HackedPatternProviderLogic extends PatternProviderLogic` used by `EjectorBE`, `AutoBuilderBE` (`PatternProviderLogicHost`); overrides only `pushPattern` (no `patterns.contains`, no `super`) | yes | no | base mixin would expand, but these two blocks are machine hosts, not player pattern hosts `[unverified usage]` |
| MEGA Cells 2.4.6-1.20.1 (`megacells`) | `MEGAPatternProviderBlockEntity extends PatternProviderBlockEntity`, `MEGAPatternProviderPart extends PatternProviderPart`; both use `MEGAPatternProviderBlock.createLogic` = `new PatternProviderLogic(node, host, 18)` **plus** `patternInv.setFilter(new AEItemDefinitionFilter(AEItems.PROCESSING_PATTERN))` | no | no | **explicit mixin (slot filter)**: base mixin would expand children, but the aggregate item cannot even be inserted -> N4 |
| Modern AE2 Additions (mae2) 2.1.0 | no provider host (classes: `PatternP2PTunnelLogic`, mixins only) | - | - | **not a provider**, but mixes into `PatternProviderLogic.updatePatterns` at TAIL -> collision, see N3 |
| Applied Enhancements 1.1.2-forge | no host (pattern-terminal/duplicate/batch-move APIs, calculation mixins); grep: no `ICraftingProvider`/provider subclass | - | - | **not a provider** (mixin collisions on `CraftConfirmMenu`/`CraftingCalculation`, section 4) |
| OmniSequence: Transfinite 2.0.9-forge (`molecularmanipulator`) | `MolecularManipulatorBlockEntity` -> `MolecularManipulatorLogic extends PatternProviderLogic` (`updatePatterns` calls `super.updatePatterns()` then copies `getAvailablePatterns()`) | yes | calls `super` | **base mixin suffices** |
| | `MolecularCenterBlockEntity` -> `MolecularCenterLogic extends PatternProviderLogic`; `MatterFabricationPatternAssemblyBlockEntity` -> `MatterFabricationPatternLogic extends PatternProviderLogic` | yes | **own, no `super`**, own lists (`availablePatterns` / `patterns` field redeclared), own `getAvailablePatterns()` | **fallback / explicit mixin needed**: base mixin never runs; aggregate would only decode to the single-child marker -> N5 |
| | `MolecularAutoCrafterBlockEntity extends PatternProviderBlockEntity`; `createLogic()` = plain `new PatternProviderLogic(.., .., int)` | no | no | **base mixin** |
| Polymorphic Energistics 0.1.1-1.20.1 (`polyeng`) | 8 classes; mixins `AEBaseMenuAccessor`, `PatternEncodingTermMenuMixin` (`setItem`); no host | - | - | **not a provider** |

Other `ICraftingProvider` implementers found in the pack outside Table A (full scan of all 368 jars): AE2 `StorageLevelEmitterPart`,
Crazy `MultiStorageLevelEmitterPart`, MEGA `DecompressionModulePart`, AppliedE `EMCModulePart`, `bmaddon`
`BloodAltarAssemblerBlockEntity`. None of them is a pattern-slot host except possibly `bmaddon` (Blood Magic assembler, **not in Tore's
Table A**, pattern acceptance `[unverified]`, low priority; see section 6).

## 2. Evidence per mod (short)

- **Crazy**: `CrazyPatternProviderBE.createLogic()`: `new appeng/helpers/patternprovider/PatternProviderLogic` with `bipush 72` and
  `<init>(IManagedGridNode, PatternProviderLogicHost, I)`; `BrokenPatternProviderBE.createLogic()` same class; `PatternProviderPart.createLogic()` (inherited by `CrazyPatternProviderPart`)
  same. `HackedPatternProviderLogic` declares only `pushPattern` (+ private helpers); it is instantiated by `EjectorBE` and `AutoBuilderBE`.
  Crazy's own `MixinPatternProviderLogic` (priority 1100) injects `writeToNBT`/`readFromNBT` TAIL and two `ModifyExpressionValue`s inside `pushPattern`
  (`patterns.contains` and `getCraftingLockedReason`); the `contains` hook returns `true` if the pattern class is Crazy's
  `PatternDetailsSerializer$PatternDetails`, otherwise the original value: harmless for aggregate children.
- **MEGA Cells**: `gripe._90.megacells.block.MEGAPatternProviderBlock.createLogic`: `new PatternProviderLogic(.., 18)`, then
  `getPatternInv()` cast to `AppEngInternalInventory.setFilter(new AEItemDefinitionFilter(AEItems.PROCESSING_PATTERN))`.
  `AEItemDefinitionFilter.allowInsert` = `ItemDefinition.isSameAs(stack)`. Our aggregate item is a different item, so it is rejected. AE2's own provider
  (15.4.11 `PatternProviderLogic.<init>`), ExtendedAE, Crazy, AAE and EAEP Mirror set **no** filter (grep for `setFilter`/`Filter` in their `createLogic`/ctor: none).
- **OmniSequence**: `MolecularCenterLogic.updatePatterns` bytecode: `List.clear`, `Set.clear`, `isFormed` check, `PatternDetailsHelper.decodePattern`
  for slots `< ModConfig.activePatternSlots()`, `List.add`, `ICraftingProvider.requestUpdate`; **no** `invokespecial PatternProviderLogic.updatePatterns`.
  `MatterFabricationPatternLogic.updatePatterns` likewise (iterates its own `patternInventory`, own `patterns`/`patternSet`/`definitions`, no `super`).
  `MolecularManipulatorLogic.updatePatterns` starts with `invokespecial PatternProviderLogic.updatePatterns`.
  `isSupportedPattern` (Center/MatterFabrication) falls through to `PatternDetailsHelper.isEncodedPattern(stack)`, which our registered decoder satisfies, so the aggregate item
  is insertable. Omni's `PatternProviderLogicMixin` (target AE2 logic) injects only `pushPattern`, `readFromNBT`, `writeToNBT`, `hasWorkToDo`, `sendStacksOut`, `clearContent`
  (+ wraps in `pushPattern`/`lambda$pushPattern$2`): **no** `updatePatterns`. Omni's `TileAssemblerMatrixPatternMixin` only adds interface methods to the EAE matrix (no injectors).
- **EAEP 1.6.3**: `SuperAssemblerMatrixCluster` declares `refreshCraftingProvider()`, `getAvailablePatterns()`, field `core`, field `patternCores` (`List<HybridCoreBlockEntity>`); bytecode of
  `getAvailablePatterns` reads `HybridCoreBlockEntity.getPatternInventory()` directly and wraps decoded patterns with `StrictMolecularAssemblerPattern.wrap`.
  There is no `getPatternInventorySources` and no `inventory()` accessor anywhere in the jar (grep over `javap -p` of all 435 classes).
- **The "EAEP >= 1.6.2 lifecycle mixin on a method absent from every 1.20 ExtendedAE" claim** (build.gradle comment, plan row "highest risk"): in 1.6.3 the lifecycle mixins
  (`TileAssemblerMatrixGlassLifecycleMixin`, `ChannelCardNetworkBlockEntityLifecycleMixin`, `ChannelCardPartLifecycleMixin`) target **AE2** classes
  (`AENetworkBlockEntity.onChunkUnloaded` - declared there in 15.4.11; `AENetworkBlockEntity.setRemoved` = refmap `m_7651_`; `AEBasePart.removeFromWorld`), not an ExtendedAE class.
  Scripted validation of **all** 124 EAEP mixin classes (84 common + 40 client) against the pack (AE2 15.4.11, EAE 1.4.21, AAE 1.3.6): every target class exists (except the optional EMI `BoMScreen`) and the only unresolved injector method names are MC-mapped ones (`broadcastChanges`, `use`, `neighborChanged`, ... which need the refmap and were not resolvable by this check) or methods added by other mods' mixins. The old comment therefore does not
  apply to 1.6.3 as far as static analysis can tell. Runtime `[unverified]` (EAEP `required` is `false`, `defaultRequire` 1).
- **Neo ECO 20.4.2**: `ECOCraftingPatternBusBlockEntity` fields `inventory` (`AppEngInternalInventory`), `patternDetails` (`List<IPatternDetails>`); `private updatePatternDetails()` contains
  `ICraftingProvider.requestUpdate` (offset 69) after `decodePattern` + list add. `AEEncodedPatternFilter.allowInsert` = `decodePattern(stack, level) instanceof IMolecularAssemblerSupportedPattern`;
  our `AggregatePatternMarkerDetails` and `AggregateAssemblerPatternDetails` both implement `IMolecularAssemblerSupportedPattern`, so insertion works. `isExecutablePattern` does not exist in 20.4.2
  (our `@Inject` has `require = 0`, so it is skipped without crashing).
  **Overloaded `CraftingService` targets**: ECO 20.4.2's `neoecoae.mixins.json` has `required:true`, `defaultRequire:1`; `CraftingServiceMixin` contains two injectors
  `submitJob(ICraftingPlan, ICraftingRequester, ICraftingCPU, Z, IActionSource)` and `...IActionSource, Z)` - both with the **full descriptor in the `method` string and `require = 0`**.
  AE2 15.4.11 has only the 5-argument `submitJob`; the 6-argument injector therefore simply finds no target and is skipped. I found **no static reason** why this fails under Mixin 0.8.5
  (descriptor-qualified targets, `require = 0`). The CI pin to 20.3.0 may rest on an issue seen with another ECO build `[unverified]`. ECO 20.4.2 depends on `ae2 [15.4.10,)`, `ldlib [1.0.33,)`.

## 3. Our mixin targets vs. the pack (all 26 mixin classes of `aeallpattern.mixins.json`)

`ok` = target class and every `method=`/`@Invoker`/`@Accessor` name resolves in the pack jar (declared in the target class itself, which Mixin requires for injectors).

| Our mixin | Target (pack jar) | Result |
| --- | --- | --- |
| `AEBaseMenuAccessor` | AE2 `AEBaseMenu.registerClientAction/sendClientAction` | ok |
| `NetworkCraftingProvidersAccessor` | AE2 `NetworkCraftingProviders.craftingMethods`, `setLastModifiedOnTick` | ok |
| `TianshuCraftingServiceMixin` | AE2 `CraftingService.beginCraftingCalculation` (INVOKE `ExecutorService.submit`) | ok |
| `TianshuCraftingCalculationMixin` | AE2 `CraftingCalculation.run`, `runCraftAttempt`, shadows | ok |
| `CraftingServiceSecondaryOutputMixin` | AE2 `CraftingService.getCraftingFor`, `getCraftables`, shadows | ok |
| `PatternProviderLogicMixin` | AE2 `PatternProviderLogic.updatePatterns`, 5 shadow fields | ok (collision: N3) |
| `CraftConfirmMenuMixin` | AE2 `CraftConfirmMenu.<init>`, `planJob`, `broadcastChanges` (`remap=true`, MC name) | ok |
| `client.CraftConfirmScreenRoutingMixin` | AE2 `CraftConfirmScreen.<init>`, `updateBeforeRender`, `keyPressed` (`remap=true`) | ok |
| `PackagedAutoPackagingProviderBlockEntityMixin` | PackagedAuto `AEPackagingProviderBlockEntity.getAvailablePatterns` | ok |
| `PackagedAutoPackagingProviderItemHandlerMixin` | PackagedAuto `PackagingProviderItemHandler.isItemValid`, `updateRecipeList` | ok |
| `ECOCraftingPatternBusBlockEntityMixin` | Neo ECO 20.4.2 `ECOCraftingPatternBusBlockEntity` (`updatePatternDetails` INVOKE ok, fields ok, `isExecutablePattern` absent, `require=0`) | ok / partial |
| `ECOCraftingPatternBusCatalogMixin` | `ECOCraftingPatternBusCatalog` | class absent in 20.4.2, plugin skips it (correct) |
| `ExtendedAeAssemblerMatrixPatternMixin` | EAE 1.4.21 `TileAssemblerMatrixPattern.updatePatterns` (INVOKE ok, fields `patterns`/`patternInventory` ok) | target ok, **reflection `getLevel` problem (N2)** |
| `ExtendedAeAssemblerMatrixFilterMixin` | EAE `TileAssemblerMatrixPattern$Filter.allowInsert`, `world()` | ok |
| `ExtendedAePlusAssemblerMatrixFilterMixin` | EAEP `PatternCorePlusBlockEntity$Filter.allowInsert`, `world()` | ok |
| `ExtendedAePlusSuperAssemblerMatrixMixin` | EAEP `SuperAssemblerMatrixCluster.getAvailablePatterns` | target ok, **reflection `getPatternInventorySources` missing (N1), `getLevel` problem (N2)** |
| `AdvPatternProviderLogicMixin` | AAE `AdvPatternProviderLogic.updatePatterns` | ok |
| `AdvPatternEncoderMenuMixin` | AAE `AdvPatternEncoderMenu.decodeInputPattern`, `copyItemToOutputSlot` (both call `PatternDetailsHelper.decodePattern(ItemStack, Level, Z)`) | ok |
| `Ae2csMirrorPatternProviderLogicMixin`, `Ae2csIntegratedInterfaceLogicMixin` (target `ae2cs`) | not in pack | CI only |
| `compat.useless.AdvancedAlloyFurnaceAeManagerMixin`, `compat.useless.MePatternAssemblyBlockEntityMixin` (target `useless_mod`) | not in pack | CI only |
| `MatrixPatternStorageBlockEntityMixin`, `PigmeePatternProviderBlockEntityMixin`, `OverloadedProviderPatternCatalogMixin` (`ae2lt`), `StablePatternProviderLogicMixin` (`ae2ltpp`) | not in pack | CI only |

Mod ids used by `AeAllPatternMixinPlugin.shouldApplyMixin` match the pack: `expatternprovider`, `extendedae_plus`, `advanced_ae`, `neoecoae`, `packagedauto` (from each jar's `mods.toml`).

## 4. Mixin collisions (other mods mixing into the same AE2/add-on classes we target)

Findings come from scanning every mixin class of all 368 jars for targets we mix into. "TAIL"/"HEAD" are `@At` values read from the annotations.

| Shared target | Our injection | Other mod(s) | Assessment |
| --- | --- | --- | --- |
| AE2 `PatternProviderLogic.updatePatterns` | `HEAD`, `cancellable`, always cancels (default priority 1000) | **mae2** `PatternProviderLogicMixin.onPatternUpdate` (TAIL; calls `PatternP2PTunnelLogic.refreshInputs` for adjacent pattern P2P); **EAEP** `PatternProviderLogicDoublingMixin.eap$applySmartDoublingToPatterns` (TAIL; iterates `patterns`, sets `ISmartDoublingAwarePattern` allow-scaling/multiplier) | **Real collision (static)**: a HEAD callback that cancels returns before TAIL injectors; mae2's P2P refresh and EAEP's smart doubling never run on any provider. The pack's own 0.2.6 jar has the same HEAD+cancel. -> N3 |
| AE2 `PatternProviderLogic` (other methods) | none | AAE (`getActiveSides`), AppFlux, Crazy (`writeToNBT`/`readFromNBT`/`pushPattern`), Omni (`pushPattern` family), ae2-crafting-time (`pushPattern` redirects), mae2 (`pushPattern`), EAEP (many `pushPattern`/`onChangeInventory`/`<init>`) | different methods: no overlap |
| `AdvPatternProviderLogic.updatePatterns` | `INVOKE requestUpdate` BEFORE (no cancel) | EAEP `AdvPatternProviderLogicDoublingMixin.eap$applySmartDoublingToPatterns` TAIL | compatible (both run) |
| `CraftingService.beginCraftingCalculation` | `INVOKE ExecutorService.submit` BEFORE, priority 2000 | Neo ECO `neoecoae$beginPlanningOnECOHost` HEAD `cancellable`, `require=0` | When ECO hosts the planning, ECO returns early and our route-policy capture never runs (router inert for ECO CPUs) `[unverified runtime]` |
| `CraftConfirmMenu.planJob` -> `ICraftingService.beginCraftingCalculation` | `@WrapOperation` | Applied Enhancements `appliedenhancements$trackCalculationProgress` (`WrapOperation` on the same INVOKE) | MixinExtras chains `WrapOperation`s; both call `original.call`; no conflict expected `[unverified runtime]` |
| `CraftConfirmMenu.planJob` HEAD / `broadcastChanges` | `@Inject` HEAD/TAIL | Applied Enhancements (`beforeNativePlan`, several `broadcastChanges` injects), ae2-crafting-time (`broadcastChanges` wrap/return) | different insertion points; ok statically |
| `CraftConfirmScreen.updateBeforeRender` | HEAD + TAIL | Applied Enhancements (TAIL + `ModifyArg setTextContent`, prio 1100), EAEP (RETURN/TAIL buttons, plan title), Neo ECO (TAIL x2) | same method, different points; possible UI overlap with our routing buttons `[unverified, needs screenshot test]` |
| `CraftConfirmScreen.<init>` | TAIL | ae2-crafting-time, ae2ct (RETURN) | ok |
| `CraftingCalculation.run` / `runCraftAttempt` | `HEAD` (+ cancellable on `runCraftAttempt`), priority 2000 | Applied Enhancements (`WrapMethod` `run`/`runCraftAttempt`, `WrapOperation`s), Omni (`WrapMethod run`, 3 `WrapOperation`s in `runCraftAttempt`), ae2-crafting-time (Inject `runCraftAttempt`), EAEP (`<init>`) | inert unless a Tianshu policy is set; with a policy our HEAD return skips the inner wrapped operations; `[unverified runtime]` |
| `CraftingService.getCraftingFor/getCraftables` | RETURN, cancellable | none in the pack | no overlap |
| `AEBaseMenu` | invokers only | EAE (`isPlayerSideSlot` HEAD), EAEP (`clicked` HEAD, prio 2000), polyeng (own accessor) | no overlap |
| `NetworkCraftingProviders`, EAE matrix `updatePatterns`, AAE encoder menu, PackagedAuto classes, ECO bus | accessors/injectors | none other (Omni's EAE matrix mixin only adds interface methods) | no overlap |

## 5. Tables B-D (carried over, with checks)

**B. Generic AE keys (Task 3).** Key ids read from `AEKeyType` constructors in the pack jars (`ResourceLocation(MODID, path)`):

| Mod | Version | Key |
| --- | --- | --- |
| Applied Mekanistics | 1.4.3 | `appmek:chemical` (one type; verified) |
| AppliedFlux | 1.20-1.3.7-forge | `appflux:flux` (`FluxKeyType`, verified in bytecode) |
| Applied Botanics | 1.5.2 | `appbot:mana` (`ManaKeyType`, verified) |
| AppliedE | 0.14.3-fix | `appliede:emc` (`EMCKeyType`, verified); also `EMCModulePart implements ICraftingProvider` and `CraftingServiceMixin` (injects `getProviders`, "interceptTransmutationRequests"): the Task 3 fallback must be a no-op without a marker, as planned |

**C. Recipe sources (smoke test).** Present in the pack by jar name (exact versions match the plan where checked): JEI 15.56.0.205, Mekanism 10.4.16.80 (+ Extras, Upgrades Reborn, More Thermal Evaporation, Compact
Mekanism Machines), Extended Crafting 6.1.9, Industrial Foregoing 3.5.22, Mystical Agriculture 7.0.24, Thermal series 11.0.x, Ender IO 6.2.18-beta, Botania 456, Botanical Machinery, Draconic Evolution 3.1.2.621, ProjectE 1.0.1, PneumaticCraft 6.0.23, NuclearCraft 1.2.36.
Not examined beyond file names.

*Masterful Machinery (`mm`, pack `3-1.20.1-0.1.35.10`).* All reflective references of `compat/masterful/MasterfulMachineryBridge.java` resolve in the pack jar:
`io.ticticboom.mods.mm.structure.StructureManager.getStructuresForController(ResourceLocation)` (public static, returns `List<StructureModel>`), `StructureModel.id()`,
`io.ticticboom.mods.mm.compat.jei.category.MMRecipeCategory.getStructureModel()`, `io.ticticboom.mods.mm.recipe.RecipeModel.structureId()` (record accessor).
CI version: `docs/development/masterful-and-guideme-testing.md` states CI file `curse.maven:masterful-machinery-fork-1361830:8803045` = **0.1.34.7** (no web access to confirm the CurseForge page; automated lookup was not performed). Pack is 0.1.35.10 = three patch versions newer.
CI version unresolved beyond that repo statement `[unverified against CurseForge]`.

**D. Environment (smoke test only).** AE2WTLib 15.3.3, WCWT 1.20.1.11, ae2ct 1.1.1, AE2 Crafting Time 1.3.0, AE2NetworkAnalyzer 1.0.6, AEInfinityBooster, AE2 Insert Export Card, ME Requester 1.2.1, Better P2P 1.5.0,
AE Omni Cells 1.1.6, Universal Bulk Cell 1.1.1, GuideME 20.1.15, Polymorph 0.49.10, ModernFix 5.27.89: all present as jars. Collisions relevant to us: see section 4 (ae2-crafting-time, ae2ct, AEInfinityBooster, bmaddon, ae2wtlib were scanned for AE2 provider/mixin overlap; only the rows in section 4 matter).

## 6. New tasks needed

Each entry: what, evidence, proposed failing GameTest (no code written in Task 0).

- **N1 - EAEP 1.6.3 Super Assembler Matrix aggregate expansion is a silent no-op.**
  Evidence: `ExtendedAePlusSuperAssemblerMatrixMixin` calls `Reflect.invoke(this, "getPatternInventorySources")`; in EAEP 1.6.3 `SuperAssemblerMatrixCluster` has no such method (no hit in `javap -p` of all classes); the cluster reads `patternCores` (`List<HybridCoreBlockEntity>`) and `getPatternInventory()`. The `NoSuchMethodException` is swallowed (`LOGGER.debug`).
  Proposed failing GameTest: with EAEP 1.6.3 + EAE 1.4.21, place a Super Assembler Matrix with a Hybrid Core holding one aggregate pattern (N children) and assert `cluster.getAvailablePatterns()` contains the N child patterns. Needs a CI/GameTest profile for EAEP 1.6.3 (current CI pins 1.6.1-f1).
- **N2 - `Reflect.invoke(..., "getLevel")` uses a Mojang name that is `m_58904_` in production.**
  Evidence: `ExtendedAeAssemblerMatrixPatternMixin` (`Reflect.invoke(this, "getLevel")`) and `ExtendedAePlusSuperAssemblerMatrixMixin` (`Reflect.invoke(core, "getLevel")`); `Reflect.invoke` uses `getClass().getMethod(name)`. ExtendedAE 1.4.21's own `TileAssemblerMatrixPattern.updatePatterns` bytecode calls `invokevirtual m_58904_:()Level`, i.e. the runtime name in a production Forge 1.20.1 launch is SRG. `getMethod("getLevel")` would throw and be swallowed (`debug` log) -> no aggregate expansion in the EAE matrix in production. Whether the GameTest/dev runtime hides this depends on its mappings `[unverified runtime]`.
  Proposed failing test: a GameTest/smoke run on the reobfuscated release jar (production names) that expects matrix expansion; plus a source-scan unit test that fails if any `Reflect.invoke`/`getMethod` string names a Minecraft member (`getLevel`, `isRemoved`, ...).
- **N3 - `PatternProviderLogicMixin` (HEAD + cancel) suppresses other mods' TAIL injectors on `updatePatterns`.**
  Evidence: section 4 (mae2 `onPatternUpdate` -> `PatternP2PTunnelLogic.refreshInputs`; EAEP `eap$applySmartDoublingToPatterns`). Present in the pack's 0.2.6 jar too.
  Proposed failing GameTest: with a probe mixin/hook (or EAEP present) assert that after an aggregate-aware `updatePatterns` the TAIL handler of another mixin ran (EAEP: a `ProcessingPattern` in `patterns` has `ISmartDoublingAwarePattern` limit applied; mae2: pattern provider adjacent to a Pattern P2P gets `refreshInputs`).
- **N4 - MEGA Pattern Provider rejects the aggregate item (slot filter `AEItemDefinitionFilter(PROCESSING_PATTERN)`).**
  Evidence: `MEGAPatternProviderBlock.createLogic` bytecode (section 2).
  Proposed failing GameTest: instantiate `MEGAPatternProviderBlockEntity`, `getLogic().getPatternInv().insertItem(0, aggregate, false)` must return empty (accepted) and `updatePatterns` must publish children.
- **N5 - OmniSequence Molecular Center and Matter Fabrication Pattern Assembly do not call `super.updatePatterns`.**
  Evidence: `MolecularCenterLogic.updatePatterns` / `MatterFabricationPatternLogic.updatePatterns` bytecode (own lists, no `invokespecial`). `MolecularManipulatorLogic` is fine.
  Proposed failing GameTest: place each BE with an aggregate in a pattern slot and assert the number of patterns returned by `getAvailablePatterns()` equals the child count (today: 1 marker).
- **N6 - Issue #45: `VirtualCraftingProvider.isBusy` recomputes SHA-256 for every route on every call; Omni 2.0.9 calls it per provider per batch query.**
  Evidence: branch sources `VirtualCraftingProvider.isBusy` -> `route.recipe.fingerprint().stableKey()` (`RecipeFingerprint.stableKey` builds a `MessageDigest` each call); Omni `MolecularBatchDispatchSafety.getAvailableBatchOffers` loops `CraftingService.getProviders(pattern)` and calls `ICraftingProvider.isBusy()` (bytecode offset 74). Matches the reporter's stack trace.
  Proposed failing GameTest: a provider with e.g. 5,000 routes; call `isBusy()` 1,000 times and assert wall time below a budget / `stableKey` computed once per recipe.
- **N7 - CI pin alignment (no failing test; unblocks the tests above).** Static evidence contradicts two CI comments in `build.gradle` (EAEP lifecycle mixin 1.6.2+; ECO 20.4.x overload ambiguity), and the pack differs from CI in: EAE 1.4.21 (CI 1.4.6), EAEP 1.6.3 (CI 1.6.1-f1), ECO 20.4.2 (CI 20.3.0), Masterful 0.1.35.10 (CI 0.1.34.7), AE2 15.4.11, JEI 15.56 (CI 15.20). Add GameTest profiles for the pack versions; if EAEP 1.6.3 / ECO 20.4.2 really fail at launch, record the actual log instead of the comment. **Outcome (Task 4):** profile `runtime_pack_infinity` added, see [project-infinity-acceptance.md](project-infinity-acceptance.md); EAEP 1.6.3 loads and passes GameTests, ECO 20.4.2 aborts the dev-runtime launch with `InvalidInjectionException` on `neoecoae$submitJobWithSimulationFlag`.
- **Watch items (no task yet):** ECO `beginCraftingCalculation` HEAD-cancel vs our Tianshu capture; CraftConfirmScreen UI overlap with EAEP/Applied Enhancements/ECO; `bmaddon` Blood Altar assembler as an extra pattern host not in Table A; Applied Enhancements `PatternValidityCache` and Polymorphic Energistics `PatternEncodingTermMenu.setItem` reaction to aggregate items (`[unverified]`).

## 7. Open `[unverified]` points

- Forge version of the pack (not in `mods.zip`).
- All runtime behaviour (no game start): N1/N2/N3 are static conclusions; N2 depends on production naming.
- Masterful CI version beyond the repo's own doc line; CurseForge was not queried.
- Semantics of EAEP Mirror provider inventory and of Crazy's Ejector/AutoBuilder as aggregate hosts.
- Table C/D mods beyond file-name/version spot checks.
