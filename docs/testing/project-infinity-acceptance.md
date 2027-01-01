# Project Infinity 0.1 - acceptance checklist and pack-version CI profile

Branch `claude/mc1201-addon-support` (AE All Pattern 0.2.8-beta.1, Forge 1.20.1).
Host list and per-host path analysis: [project-infinity-inventory.md](project-infinity-inventory.md) (table A). This page
does not copy it; use that table to decide which hosts to cover in section 3.

Status legend for the Result column: leave blank until tested, then write `pass`, `fail` or `n/a` plus a short note.
The "Path noted" column records which route the aggregate took on that host: `explicit` (dedicated mixin),
`base` (AE2 `PatternProviderLogic` mixin), `fallback` (generic fallback, see the INFO log of Task 2) or
`marker-only` (only the marker pattern was published, no children).

## 1. Automated evidence (done on this branch)

### 1.1 Pack-version CI profile `runtime_pack_infinity`

Additive, default `false` (`gradle.properties`). It loads the pack's addon versions as development runtime mods only; the
mod itself has no new dependency. Use it instead of the per-addon profiles:

```
./gradlew runGameTestServer -Pae2_version=15.4.11 -Pexpected_ae2_version=15.4.11 \
  -Pruntime_pack_infinity=true \
  -Pruntime_jei=false -Pruntime_emi=false -Pruntime_mekanism=false -Pruntime_neoecoae=false \
  -Pruntime_ae_provider_addons=false -Pruntime_extendedae_plus=false \
  -Pruntime_packaged_addons=false -Pruntime_mekanism_addons=false
```

CI runs the same set as the matrix entry `Project-Infinity-pack` of "No-GUI GameTest" in `.github/workflows/build.yml`.

| Pack mod (version) | Coordinate used by the profile | Source of the ID |
| --- | --- | --- |
| Applied Energistics 2 15.4.11 | `-Pae2_version=15.4.11` (`appeng:appliedenergistics2-forge`, modmaven) | same property the routing CI job already uses |
| ExtendedAE 1.4.21 | **manual only in CI**; CI substitutes 1.4.18 (`maven.modrinth:JiOqfoFM:uq3lO4ER`). Locally: `-Ppack_infinity_extendedae_dir=<folder with ExtendedAE-1.20-1.4.21-forge.jar>` | 1.4.21 is CurseForge-only (Modrinth `extended-ae` lists nothing newer than 1.4.18 for 1.20.1, https://api.modrinth.com/v2/project/extended-ae/version); CurseForge file page is behind a bot challenge, so no file ID could be read |
| ExtendedAE Plus 1.6.3 | `maven.modrinth:xr109llC:HNyEHPOp` | https://api.modrinth.com/v2/project/extendedae-plus/version |
| AdvancedAE 1.3.6 | `maven.modrinth:rxYaglEe:d83Wdhdn` | https://api.modrinth.com/v2/project/advancedae/version |
| Neo ECO AE Extension 20.4.2 | `maven.modrinth:udZtKfzP:Qm3GW128` + LDLib 1.0.52.a `maven.modrinth:B1CBVXHX:YSOP0G6O`, **opt-in** via `-Ppack_infinity_neoecoae=true` | https://api.modrinth.com/v2/project/neoecoae/version, https://api.modrinth.com/v2/project/ldlib/version. Not in the default profile, see 1.3 |
| PackagedAuto 3.4.15.46 | `maven.modrinth:ugIdhQx4:JlONTeuu` | https://api.modrinth.com/v2/project/packagedauto/version |
| Applied Mekanistics 1.4.3 | `maven.modrinth:applied-mekanistics:1.4.3` (version number resolves to file `9n9p68Qq`) | https://api.modrinth.com/v2/project/applied-mekanistics/version |
| Mekanism 10.4.16.80 | `mekanism:Mekanism:1.20.1-10.4.16.80:all` (existing `mekanism_version`) | already pinned in `gradle.properties` |
| JEI 15.56.0.205 | `mezz.jei:jei-1.20.1-forge:15.56.0.205` | https://api.modrinth.com/v2/project/jei/version (file `jei-1.20.1-forge-15.56.0.205.jar`) |
| Glodium 1.5, GeckoLib 4.8.4, Cucumber 7.0.16 | `UhW5uCKw:eoUaDkZf`, `8BmcQJ2H:aC5KMoNg`, `maven.modrinth:cucumber:xnLznSfT` | required dependencies of the mods above, same versions as the pack |

AE2 GuideME stays at the repository default (20.1.7); the pack ships 20.1.15, which is not on modmaven. Masterful Machinery,
the Mekanism factory addons and the other pack mods are not part of this profile (existing profiles cover them).

### 1.2 Local result (Forge 47.4.20 dev runtime, Windows)

- Pack profile with the real pack jar ExtendedAE 1.4.21: `All 87 required tests passed :)`, no
  `Compat layer expected but not active` warning, no mixin failure. Note: this is **not** a `missing=[]` verification. The only evidence is the absence of
  `Compat layer expected but not active` WARN lines in the server log; no `/aeallpattern status` output was captured
  (that stays check A2). Expected mods asserted:
  `aeallpattern,ae2,expatternprovider,extendedae_plus,advanced_ae,packagedauto,mekanism,appmek,jei`.
- Same profile exactly as CI runs it (ExtendedAE 1.4.18 from Modrinth): `All 87 required tests passed :)`.
- Default profile (JEI + Mekanism): unchanged, see the task report.

### 1.3 Neo ECO 20.4.2 does not launch in the dev runtime (finding)

With `-Ppack_infinity_neoecoae=true` the dedicated-server launch aborts before any test:

```
Mixin apply failed neoecoae.mixins.json:CraftingServiceMixin -> appeng.me.service.CraftingService:
InvalidInjectionException Invalid descriptor on ...@Inject::neoecoae$submitJobWithSimulationFlag(..., Z, CallbackInfoReturnable)V!
Expected (ICraftingPlan, ICraftingRequester, ICraftingCPU, Z, IActionSource, CallbackInfoReturnable)V but found (..., Z, IActionSource, Z, CallbackInfoReturnable)V
```

The injector targets a six-argument `submitJob(..., IActionSource, Z)` that AE2 15.4.11 does not have. The inventory predicted
the injector would be skipped (`require = 0`); under Mixin 0.8.5 in the Forge 47.4.20 dev runtime it is not. This matches the
old CI comment (overloaded `CraftingService` targets). Whether the real pack launcher behaves differently is unknown, hence
check A1 below is mandatory.

Verified by `javap` on the jars: Neo ECO 20.4.2's `CraftingServiceMixin` injects into a 6-argument `CraftingService.submitJob(..., IActionSource, boolean)` overload, while AE2 15.4.10 and 15.4.11 (modmaven and the pack's own jar) only have the 5-argument `submitJob`. The failure is therefore not a dev-profile artifact; it is a real risk for the pack, to be confirmed in check A1.

## 2. Build the jar for the test instance

```
export JAVA_HOME=<JDK 21>   # Gradle provisions the Java 17 toolchain
./gradlew build
```

Jar to drop into the instance: `build/libs/aeallpattern-1.20.1-forge-0.2.8-beta.1.jar` (not the `-sources` jar).

## 3. Checklist (for Tore, in-game)

Setup: create a **new** Project Infinity 0.1 instance (same pack version), replace
`aeallpattern-1.20.1-forge-0.2.6-beta.1.jar` by the jar from section 2, and use a **copy** of the real world. Save the dedicated
server log and the client `latest.log` next to this file.

### A. Startup and diagnostics

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| A1 | Client and dedicated server start with Neo ECO 20.4.2 + EAEP 1.6.3 + EAE 1.4.21 | Start both, grep log for `Mixin apply failed`, `InvalidInjectionException`, `Compat layer expected but not active` | Reaches the title screen / `Done`; none of those strings | | n/a |
| A2 | Status line | `/aeallpattern status` on the server | `compat: applied=N, missing=[], notLoaded=[...], unsupportedHosts=[], degraded=[]`; paste the exact line here: `__________` | | n/a |
| A3 | Save server log | Copy `logs/latest.log` after a clean stop | File stored | | n/a |

### B. Provider matrix (aggregate with at least 2 children in each host)

Hosts: take every host with a provider from table A of the [inventory](project-infinity-inventory.md) (at minimum AE2
Pattern Provider, ExtendedAE Pattern Provider, ExtendedAE Assembler Matrix, EAEP Assembler Matrix, AdvancedAE provider,
Neo ECO pattern bus, PackagedAuto packaging provider, Crazy Pattern Provider, MEGA Pattern Provider if present).

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| B1 | Aggregate accepted and children published, per host | Put one aggregate pattern (>= 2 children) into the host | Pattern accepted; every child shows up as craftable in a terminal | | |
| B2 | Second child crafts | Order child 2 (not the first) | Job runs to completion | | |
| B3 | MEGA pattern provider (Task N4; a GameTest with MEGA Cells 2.4.6 covers the slot and the published recipes) | Insert an aggregate into a MEGA Pattern Provider | Accepted by the slot filter and children published | | |
| B4 | EAEP 1.6.3 Super Assembler Matrix (Task N1, unit tests against fakes only) | Hybrid Core holding one aggregate, matrix formed | Child patterns appear in the matrix, can be crafted; no duplicate child (the wrapped aggregate marker is dropped, Task N1 follow-up) | | |
| B5 | mae2 and EAEP TAIL injectors after the HEAD-cancel removal (Task N3) | Provider with an aggregate next to a mae2 pattern P2P and an EAEP Mirror provider | Pattern sync / P2P refresh still works, children still published. Refreshing one provider leaves the other providers' Smart Doubling settings intact. | | |
| B6 | EAEP Smart Doubling for aggregate processing patterns | Order 64 stone through AE2 and Tianshu with a single AE2 provider and no batch limit. Repeat with doubling off on a second provider offering the same pattern. | Each planner requests a single batch of 64 when enabled. Both use single crafts when any provider disables doubling. Recipes that feed an output back into the same recipe stay unscaled. | | |

### C. Persistence

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| C1 | Rejoin | Leave and re-enter the world, touch no pattern | Children still craftable | | |
| C2 | Server restart | Restart the dedicated server, touch no pattern | Children still craftable | | |
| C3 | Running job across a restart (GameTests swap the recipe ids; here KubeJS renumbers them for real) | Order a large amount, restart the server while the job runs, join again | The job goes on about a minute after joining, without a new order | | |

### D. Generic keys

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| D1 | Chemical (Mekanism) | Recipe with a chemical input; generator filter off, then on | Off: input present; on: removed | | |
| D2 | FE (AppliedFlux) | Same with FE | same | | |
| D3 | Mana (Applied Botanics / Botanical Machinery) | Same with mana | same | | |
| D4 | EMC (AppliedE), only if it occurs as a pattern input | Same with EMC | same | | |

### E. Generator smoke (table C machines)

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| E1 | Mekanism factory | Use the generator on it | Recipes recognised, no exception in the log | | |
| E2 | Masterful Machinery controller | same | same | | |
| E3 | Extended Crafting table | same | same | | |
| E4 | Thermal machine | same | same | | |
| E5 | Botania machine | same | same | | |

### F. Surroundings (table D) and robustness

| # | What | How | Expected | Result | Path noted |
| --- | --- | --- | --- | --- | --- |
| F1 | Crafting confirmation from a wireless terminal | Open the confirmation from WCWT / AE2WTLib terminal | Screen opens, routing UI usable | | n/a |
| F2 | Tianshu Router controls visible (fix for #25) | Place a router, open the confirmation screen | Router controls visible | | n/a |
| F3 | Crafting tree | Open the crafting tree | Opens without error | | n/a |
| F4 | OmniSequence batch query (Task N6, issue #45) | Query a pattern batch with many OmniSequence providers on the server | Server does not stall (check tick time / no watchdog) | | n/a |
| F5 | `/reload` during a running JEI/EMI scan (Task 5 H6) | Start a generator scan, run `/reload` in the middle | No crash; scan finishes or aborts cleanly | | n/a |
| F5b | Double-click during an EMI scan | Start a generator scan with EMI loaded, right-click the machine again before it finishes | Second click shows the scan-in-progress message; no second (JEI) scan starts | | n/a |

### G. Linker: Mekanism machines and dispatch speed

| # | Check | How | Expected | Result | Log |
| --- | --- | --- | --- | --- | --- |
| G1 | Mekanism Combiner | Bind a Combiner (and a combining factory) to a linker, order a combiner output | Binding succeeds; main item and cobblestone land in the machine together; output returns to ME | | |
| G2 | Precision Sawmill | Bind a sawmill/sawing factory, order planks | Binding succeeds; planks return, sawdust (chance output) also returns via auto-return | | |
| G3 | Mekanism Extras factory | Bind e.g. an absolute crushing/smelting/enriching factory | Binding succeeds (was "unsupported" before) and crafts run | | |
| G4 | Alternating recipes ramp up | Smart batching on, order two different recipes for one machine at the same time | Dispatch grows beyond 1-2 per tick for both recipes (watch the machine fill faster than before) | | |
| G5 | Max/tick button | Linker GUI, left/right click "Max/tick" | Steps 1,2,4,…,64 and back; with 4, a machine never receives more than 4 crafts of a recipe per round; value survives a world reload | | |
| G6 | Interval button | Linker GUI, set "Interval" to 20 t | Crafts are handed over once per second; outputs still return continuously; value survives a world reload | | |
