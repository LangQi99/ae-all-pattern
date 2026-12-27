# Preferred ingredients: design

Status: approved on 2026-12-24. Target branch: `mc/1.20.1`, on top of the rules tab branch
(`claude/aggregate-patterns-recipe-selection-438e4e`, 083fba8).

## Intent

A recipe slot often accepts a whole tag, for example "any glass". An AE2 pattern needs one concrete item
for that slot, and that item decides a lot:

- With item substitution off, it is the only item the pattern accepts.
- With item substitution on, AE2 takes it from storage first, and it is the only one AE2 crafts when
  nothing is in stock.

Today the mod picks the alphabetically first registry id. `ae2:` and `botania:` come before `minecraft:`,
so players get Bifrost glass in a glass fiber recipe
([issue 53](https://github.com/LangQi99/ae-all-pattern/issues/53)). "Vanilla first" alone is not enough:
within `minecraft:`, `black_stained_glass` still sorts before `glass`.

The player wants generated patterns to use the ordinary item without fixing recipes by hand.

## Goals

1. An ordered list in the config says which candidates lead. An entry is a mod id (`minecraft`) or an
   item or fluid id (`minecraft:birch_planks`). Exact ids beat mod ids; within each group, earlier
   entries win.
2. The default is `["minecraft"]`, so issue 53 is fixed without any setup.
3. Between candidates with the same rank, the order of the recipe or tag decides. That gives plain glass
   and oak planks, because Forge and Minecraft list those first.
4. An empty list gives the patterns of version 0.2.10, except where that version used another item than its
   own screen showed (goal 5): table crafter packages from EMI catalogs, and crafting recipes whose result
   copies input data.
5. The selection screen, the search and the rules use the same leading item as the published pattern.
6. A changed list takes effect without a restart and without generating patterns again.

## Non-goals

- A preferred ingredient per rule or per recipe. The [ingredient menu](2026-12-24-ingredient-menu-design.md)
  builds on this work.
- Forbidding candidates. With substitution on, the other tag members stay valid.
- Pattern Linker bindings. They publish one pattern per ingredient variant, so there is no choice to make.
- Changing how the Tianshu Router ranks candidates by stock.

## Constraints

- **Stored catalogs are not rewritten.** Selections, pins and rules refer to recipes by pattern id, and the
  ids of JEI scans are a hash over the scanned slots. So the scanners stay untouched and the choice is made
  when a catalog is read.
- Works in the Project Infinity pack: no new dependency, no new mixin, no network change. Public method
  signatures of `AggregatePatternExpander` and `AggregatePatternLibrary.recipes` stay as they are.
- A catalog can hold more than 13,000 recipes and is read on hot paths, such as slot checks. The choice
  must not be recomputed on every read.

## Approaches

| | Approach | Trade-off |
| --- | --- | --- |
| A | Pick the leading item while scanning in the client | Fixes the source, but changes pattern ids, so saved selections and pins would be lost. The server also could not control the result |
| B | Apply the preference in each encoder | Small diff, but crafting, stonecutting, smithing, processing, the screen and the search would each need it, and one missed place shows a different item than the pattern uses |
| **C** | **Apply it once, when the server reads a catalog** | One place decides, and everything that reads recipes agrees. Needs a cached view per catalog |

Recommended: **C**.

## Design

### Preference

`IngredientPreference` is an immutable value built from the list. It answers one question: in which order
should these candidates be tried?

- Candidates named by their exact id come first, in the order of the list.
- Candidates whose mod is listed come next, in the order of the list. Exact ids go first so that adding
  `minecraft:birch_planks` to the default list works, wherever the player puts it.
- Candidates with the same rank keep the order of the recipe or tag.
- If the list names no candidate, the smallest registry id leads, as before. The screen shows it too.

Upper case and surrounding spaces are accepted. Entries that are neither a valid mod id nor a valid
registry id are ignored. An id of a mod that is not
installed simply never matches, so one list works for several packs.

### Catalog view

`AggregatePatternLibrary.preferredRecipes(server, libraryId)` returns the stored recipes with the
preferred candidate as the first alternative of each slot. Recipe ids, outputs and all other data are
unchanged, and recipes without a better candidate are the same objects as before.

- A slot with a tag asks the current datapack for the members of the tag and keeps the tag.
- A slot with a plain list of alternatives reorders the list.
- If no candidate matches the list, a crafting slot and a tag slot lead with the smallest registry id. This
  is the item the pattern always used; until now the screen could show another one. Lists of the other
  recipe kinds keep the scanned order, which their patterns follow.
- The product of a recipe never becomes its own preferred input: "any glass to plain glass" leads with
  the next listed glass.
- A machine recipe that returns the stored candidate, such as a tool or a mold, keeps it. Its outputs
  were recorded for that candidate and would be wrong for another one.
- A crafting or smithing result that copies data of its inputs, such as an armor trim, keeps the stored
  inputs. Otherwise the pattern would make another armor than the screen shows.
- Patterns that are rebuilt from the recipe (crafting table, table crafter packages) take the item the
  view shows. Old catalogs without stored alternatives let the preference decide directly.

The view is cached per catalog. It is rebuilt when the catalog is replaced or when the recipe generation,
the content hash or the list changes.

These readers switch to the view: pattern expansion, opening the management screen, the screen's own
catalog reads (tiles, search, rule counts), and the PackagedAuto adapter. The generator and the
startup rescan keep using the stored recipes.

Two places read live recipe data instead of the catalog: `AggregatePatternExpander.leadingItem` for
crafting grids and table crafter packages, and `AggregateInputSlot.resolve` for tag members. Both follow
the candidate that leads in the view. In `resolve`, the preference is applied before the tag limit, so a
preferred item can no longer be cut off in a very large tag.

Forge 47.1.36 to 47.2.5 load tags in random order
([Forge issue 9774](https://github.com/MinecraftForge/MinecraftForge/issues/9774)). On these versions the
order of the item registry breaks ties instead of the order of the tag.

### Config

`aggregatePattern.ingredientPreference`, a list of strings in the common config, default `["minecraft"]`.
It appears in the config screen under "Aggregate pattern". As with the other common options, the server's
file decides on a dedicated server.

When the list changes while a server runs, the change is applied on the server thread: the new preference
is set, the recipe generation goes up, and all providers are asked to publish again. This is the path a
`/reload` already takes.

### Effect on existing worlds

- Selections, pins, rules and catalogs stay valid, because no id changes.
- Patterns whose leading ingredient changes get a new definition. A crafting job that was already
  running with such a pattern can lose its provider. For machine recipes the order of the other tag members
  counts too. The changelog must say: finish running jobs before updating.
- A rule that searches inputs matches the leading ingredient, as today. If that changes, the rule may
  match other recipes than before. The live match count shows it.

### With the router

The router prefers candidates that are in stock and only falls back to the order of the candidates on a
tie. So the preference decides what is crafted when nothing is in stock. It does not override
"more stock".

### With Material Groups

The unmerged Material Groups branch has its own mod priority list for the leading item of a group. When
both land, Material Groups should use this preference and drop its own list, so players maintain one.

## Testing

- Unit tests for ranking, ties, invalid entries, the empty list, and the view (unchanged recipes are the
  same objects, ids never change).
- GameTests with real recipes: AE2 quartz fiber uses `minecraft:glass`; an item entry changes the planks
  of a chest; the screen shows the same item as the pattern; a changed list reaches a pattern provider.
- Existing GameTests in the minimal and Project Infinity profiles, plus the restart persistence test.
