# Feature ideas and priorities

Status: 2026-12-24, for the `mc/1.20.1` line. This page collects ideas for the mod, says why each one
is worth building or not, and puts them in an order. It is a proposal, not a promise: a feature only
counts as shipped when the [support matrix](support-matrix.md) says so.

Sources are the open and closed issues of this repository, open requests in AE2 and its add-ons, and
comparable mods. Every "missing" statement below was checked against the code of the rules-tab branch
(`083fba8`).

## Order of work

| Milestone | Content | State |
| --- | --- | --- |
| M0 | Land what already exists: rules tab, NPE fix, CI fix, Smart Doubling, Material Groups | Code exists on branches |
| M1 | Preferred ingredients and the ingredient menu | Designs for the [list](../superpowers/specs/2026-12-24-preferred-ingredients-design.md) and the [menu](../superpowers/specs/2026-12-24-ingredient-menu-design.md), implemented for 0.2.11, not released |
| M2 | Selection screen: find, understand and clean up recipes faster | Idea |
| M3 | Router: use existing stock first, and explain the choice | Idea |
| M4 | Share rules and settings between patterns and players | Idea |

M1 goes first because it fixes a reported bug that makes generated patterns unusable. Each milestone
after M1 gets its own design and plan when its turn comes.

Rule for every milestone: saved patterns keep working, existing compatibility mixins keep working, and
no new mod dependency is added. The Project Infinity profile has to pass before anything counts as done.

## M0: land existing work

Suggested merge order into `mc/1.20.1`:

1. `fix/cucumber-version-ci`. Three CI jobs cannot download Cucumber without it.
2. The rules tab branch, which already contains the NPE fix.
3. Smart Doubling ([PR 49](https://github.com/LangQi99/ae-all-pattern/pull/49)). It conflicts with the
   rules tab in `CHANGELOG.md` and `aeallpattern.mixins.json`.
4. Material Groups. The branch exists only locally so far.

Two points need care:

- **Protocol number.** The rules tab and Material Groups both use network protocol `5` with different
  messages. The one that lands second has to use `6`. Otherwise a client and a server with different
  builds connect and then fail on the first unknown message.
- **Self-recycling recipes.** ExtendedAE Plus has an open report that Smart Doubling stalls when an
  output is also an input ([ExtendedAE Plus 186](https://github.com/GaLicn/ExtendedAE_Plus/issues/186),
  filed for 1.21.1). PR 49 has no check for this, so test it here and skip such recipes if it also
  happens on 1.20.1.

## M1: preferred ingredients

**Problem.** When a recipe accepts a tag, the mod encoded the alphabetically first registry id.
`botania:` and `ae2:` sort before `minecraft:`, so a recipe that needs any glass got Bifrost glass
([issue 53](https://github.com/LangQi99/ae-all-pattern/issues/53)). With item substitution off, the
pattern only accepted that item. With it on, AE2 could use any glass.

**Idea.** An ordered list of mods and items decides which candidate leads. The default prefers vanilla
items. With an empty list nearly every recipe keeps its old ingredient.

**Evidence.** Issue 53. Demand exists in AE2 too: priorities and block lists for substitutes
([AE2 7495](https://github.com/AppliedEnergistics/Applied-Energistics-2/issues/7495)), and a separate
add-on, [AE2 Tag Preferences](https://www.curseforge.com/minecraft/mc-mods/ae2-tag-preferences).

**Second step.** A player asked for a menu instead of a config file. Right-clicking a recipe now shows its
ingredients, and a picker sets the item for that recipe or for the whole pattern. A choice per rule stays
an open idea: the choice for the whole pattern covers most of it.

## M2: selection screen

[Issue 38](https://github.com/LangQi99/ae-all-pattern/issues/38) and
[issue 39](https://github.com/LangQi99/ae-all-pattern/issues/39) were closed on 2026-12-11. Row scrolling,
the recipe set rules and the rules tab came out of them. These points are still missing, in the order I
would build them:

1. **Recipe id and mod in the tile tooltip.** The tooltip names inputs, outputs and the deciding rule,
   but not where the recipe comes from. The recipe id has to be added to the page message.
2. **Filter by state:** only published, only off, only pinned.
3. **Open the recipe in JEI or EMI** with R/U on a tile.
4. **Search syntax in the search box tooltip.** The guide book explains it, the screen does not.
5. **Only outputs with several recipes,** plus "keep one per output". This is the fastest way to clean
   up a catalog of 13,000 recipes.
6. **Page number entry and Shift+click ranges.**
7. **Group variant families** (Chipped, Rechiseled) into one expandable tile. This is the largest item
   and needs its own design.

## M3: router

[Issue 37](https://github.com/LangQi99/ae-all-pattern/issues/37) describes orders that craft Mana Glass
although plain glass was cheaper. The router still has the same four criteria: path, stock surplus,
yield and waiting time. None of them counts what *this* order has to craft.

1. **"Least new crafting" criterion.** Counts the crafting operations an order adds; stocked
   intermediates are free. It is computed per order, so it depends on the amount.
2. **Preferred recipe per output,** used while it is feasible.
3. **Reason in the confirmation screen:** the chosen recipe per item, and a clear note when the search
   limit was reached. Today a bad route and an aborted search look the same.

The planner is the most delicate part of the mod, and part of it is ported from Thunderbolt Core.
Item 3 should come first: it shows whether the other two solve the right problem.

## M4: sharing

**Copy rules from one pattern to another, and export them as text.** Players rebuild the same rules for
every machine and every world. Comparable features exist:
[AE2 Pattern Archive](https://www.curseforge.com/minecraft/mc-mods/ae2-pattern-archive) exports pattern
libraries, and there are requests for clipboard copies in
[ExtendedAE](https://github.com/GlodBlock/ExtendedAE/issues/479) and memory card support in
[AE2](https://github.com/AppliedEnergistics/Applied-Energistics-2/issues/6359). Only rules and options
should travel, not recipe catalogs: those depend on the installed mods.

## Not planned

| Idea | Seen in | Why not |
| --- | --- | --- |
| Encode chance-based outputs with an expected number of attempts | [Probability Pattern](https://modrinth.com/mod/probability-pattern) | Orders can end short. The mod skips such recipes on purpose, and the switch to include them already exists |
| Split production across recipes by percentage | [AE2 Patterns](https://www.curseforge.com/minecraft/mc-mods/ae2-patterns) | Very low demand, and it works against the router |
| Ignore NBT when matching | [AE2 7588](https://github.com/AppliedEnergistics/Applied-Energistics-2/issues/7588) | Already covered by "Ignore input NBT" and "Ignore output NBT" |
| Crafting tree viewer | [JEI Crafting Tree](https://modrinth.com/mod/jei-crafting-tree) | Existing mods do this well. M3 item 3 covers the part players need here |
| A crafting CPU of our own | AE2 add-ons with their own CPUs | The router only plans; the player's normal CPU keeps running the job |
