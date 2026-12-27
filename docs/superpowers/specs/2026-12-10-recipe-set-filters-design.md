# Recipe set filters for aggregate patterns (reversible pairs, duplicates, hidden items) – design

Upstream issues: LangQi99/ae-all-pattern#40, #39 (points 4 and 5).
Target branch: `mc/1.20.1` (fork Papxx/ae-all-pattern, then upstream PR).

## Intent

An aggregate pattern generated from a crafting table or machine contains every recipe the
machine offers. In a large pack (Project Infinity) that includes:

- reversible pairs such as 9 ingots → block and block → 9 ingots, or nugget ⇄ ingot;
- content-identical duplicates with different recipe IDs (original + KubeJS copy);
- recipes that only exist for items Almost Unified hides in JEI.

They bloat the catalog and the selection screen, enlarge the router's search space (budget
runs out sooner), and produce odd routes ("decompress stock, then recompress it"). Today
they can only be removed by hand, one tile at a time. The player wants rules that exclude
them automatically, as easy as the existing pattern switches.

## Goals

- Three new per-pattern rules in the existing aggregate pattern settings:
  1. **Reversible recipes**: `Off` / `Keep compressing direction` / `Drop both`.
  2. **Merge duplicate recipes**: on/off.
  3. **Skip recipes with JEI-hidden items**: on/off.
- Rules apply automatically, every time the pattern is expanded — also after a recipe
  reload or a regenerated pattern, without player action.
- Longer cycles (3+ recipes) are **detected and counted only, never removed**.
- The player sees what the rules did: counts for removed pairs, merged duplicates,
  skipped hidden recipes and detected longer cycles.
- `docs/product/limitations.md` matches the code afterwards.

## Non-goals

- The Linker (next PR, see section 3).
- Removing longer cycles (decided: count only; revisit with real numbers from the pack).
- #39 points 1–3 (variant groups, tag alternatives for stonecutting): separate project.
- One-shot cleanup buttons in the selection screen (approach B): possible later addition.
- Merging duplicates by union of input alternatives (see Approaches / builder calls).

## Anti-goals (failure even if it "works")

- An existing pattern changes behaviour without the player switching a rule on.
  All new rules default to **off**, for old and new patterns.
- A recipe disappears that is not part of a detected pair/duplicate/hidden case
  (false positives). Detection must be exact, not heuristic.
- Server tick spikes: detection over 100k+ recipes must not run per tick or per provider
  refresh; it runs once per (recipe list, options, recipe generation) and is cached.
- A save written by the new version cannot be read by the old one in a way that breaks it
  (new fields are optional with defaults; old versions ignore unknown fields).

## Constraints

- Minecraft 1.20.1 Forge, Java 17, AE2 15.4.x (also UELM 15.5.x).
- Upstream policy: `main` (1.21.1) is the source of truth for features. This change is built
  on `mc/1.20.1` because the player's pack runs there; detection logic goes into plain Java
  classes without Minecraft API so the port to `main` is cheap. The port is a follow-up.
- `AggregatePatternOptions` already has 14 boolean fields; `RecordCodecBuilder.group`
  allows at most 16. The network form is a single varint bit set (`flags()`), and that bit
  set is also part of every expansion cache key.
- Existing per-recipe filters live in `AggregatePatternExpander.expandRecipeUncached` and
  see one recipe at a time. The new rules need the whole recipe list of the pattern.
- Which items are hidden in JEI is only known on the client (JEI runtime).
- Two generation paths exist: server-side adapter catalog (`AllPatternGeneratorItem`) and
  client JEI scan upload (`ClientJeiAggregateScanner` → `AggregateGenerationService`).
- The Linker (`VirtualCraftingProvider`) also expands a whole catalog with the pattern
  options, recipe by recipe, through `AggregatePatternExpander.expandRecipe`.

## Approaches

| | Approach | Trade-off |
|---|---|---|
| **A (chosen)** | Rules as pattern settings, evaluated over the whole recipe list at expansion time | Automatic and stable across reloads/regeneration; fits the existing switches. To keep a single detected pair, the player has to turn the rule off for the whole pattern. |
| B | Cleanup buttons in the selection screen that write matches into the selection once | Transparent, per-tile reversible; but new recipes after a reload are not covered, the player has to click again. |
| C | Filter once at generation time and store only the survivors | Simplest runtime; but changing the rule needs a regenerated pattern, and the original recipes are lost. Rejected. |

The player picked **A**. Longer cycles: the player picked **count only**.

## Design

### 1. Options

Add to the pattern options:

- `reversibleMode`: enum `OFF`, `KEEP_COMPRESSING`, `DROP_BOTH` (2 bits in `flags()`).
- `mergeDuplicates`: boolean (1 bit).
- `skipHiddenItems`: boolean (1 bit).

All default to off. Codec: because of the 16-field limit, put the three new values into a
nested optional object `recipe_filters` (its own small record + codec) rather than flat
fields; missing object = all off. `flags()` / `fromFlags()` get bits 14–17; the stream codec
stays a varint. Compat constructors keep producing "all off".

UI: three new entries in `AggregatePatternConfigScreen` and in the settings page of
`AggregatePatternSelectionScreen`, built like the existing option buttons. The reversible
rule cycles through its three states. Tooltips explain each rule. Translations in `en_us`,
`de_de`, `zh_cn`.

### 2. Recipe set analysis (pure Java)

New class, e.g. `aggregate/RecipeSetFilter` (no Minecraft API in the algorithm part, so it
ports to `main` and is unit-testable). Input: the pattern's `List<AggregateRecipe>` plus the
options. Output: an immutable result with

- `Set<String> excludedPatternIds`
- counts: `reversiblePairs`, `droppedReversible`, `mergedDuplicates`, `skippedHidden`,
  `longerCycles`.

**Input list (Claude's call).** The analysis runs on the recipes that would actually be
published without the new rules: the player's selection is applied first (deselected
recipes are not part of the analysis), then the existing per-recipe option filters
(probabilistic output, durability, removed outputs, …), and comparisons use the recipes
*after* option normalization (e.g. with output NBT already stripped when
`ignoreOutputComponents` is on). This prevents "both directions gone" when the player
deselected one direction by hand, and makes duplicate detection match what AE2 would see.
Consequence: the filter result depends on the selection hash and the options flags, both
already in the expansion cache key.

Order of evaluation: hidden → duplicates → reversible → cycle count, each on the survivors
of the previous step. Each excluded recipe carries a reason (`HIDDEN`, `DUPLICATE`,
`REVERSIBLE`).

**Duplicates.** Two recipes are duplicates when they have the same `kind`, the same output
list (item/fluid key + amount, in order, same probabilistic mask) and the same input slots
(per slot: same alternatives set + amount, slot order respected for crafting kinds,
order-insensitive multiset for processing kinds). Only the recipe ID differs. Keep one
representative: the one with the smallest recipe ID (deterministic), exclude the rest.

*Limitation as built:* the implemented duplicate key (`RecipeSetFilter.duplicateKey`, built
from `PatternShapes.of`) has no `kind` and no probabilistic output mask. A crafting and a
processing recipe never collide (the ordered-slots flag is part of the key), but crafting,
stonecutting and smithing recipes with identical slots and outputs can, and two processing
recipes that differ only in which outputs are probabilistic count as duplicates. Children whose input amount
overflows a `long` are left out of the analysis and always kept.

**Reversible pairs.** Only single-output, single-input-key recipes qualify: recipe A turns
`a × X` into `b × Y`, recipe B turns `c × Y` into `d × X`, `X != Y`, and the conversion is
an exact inverse: running A and then B returns exactly the starting amount, i.e.
`a · c == b · d` (example: 9 X → 1 Y and 1 Y → 9 X; also 18 X → 2 Y with 1 Y → 9 X).
Recipes whose inputs have several alternatives per slot count only if every alternative of
the relevant slot is the same key. `KEEP_COMPRESSING` keeps the direction with
fewer output items than input items (9 → 1) and excludes the other; on equal counts (1 ⇄ 1)
it keeps neither direction preferred — exclude none and count it (builder call below).
`DROP_BOTH` excludes both.

**Longer cycles (count only, Claude's call).** Build a directed graph key → key from the
surviving recipes that have exactly one output key: an edge from each input slot's
*primary* key (no tag alternatives, keeps the graph linear in recipe count) to the output
key. Find strongly connected components with ≥ 3 nodes (iterative Tarjan, no recursion).
Report two numbers: the number of such components and the number of recipes whose input
and output both lie inside the same component ("recipes in longer cycles"). The second
number is the meaningful one when one large component swallows many items. Nothing is
excluded.

### 3. Where the analysis runs

- **Aggregate pattern expansion** (`AggregatePatternExpander.resolveContext` /
  `ExpansionContext`): compute the filter result once per context and store it in the
  existing expansion cache next to the expanded list; the cache key already contains
  `options.flags()`, the recipe list identity and `RecipeIndexService.generation()`.
  `expandOne` treats `excludedPatternIds` like a disabled selection entry. The scheduled
  (cold, cross-tick) expansion computes it in the first step of the job before iterating.
- **Linker**: not in this change (player's decision). The Linker gets the same analysis in
  the next PR, run over all bindings of one linker together (so pairs split across two
  machines are caught), with its own cache and a three-state button in its settings menu.
  The analysis class must therefore not assume a single machine or a single pattern.
- **Packaged crafting adapter** (`PackagedCraftingAdapter`): a binding (Linker-side) path;
  it gets the rules together with the Linker in the next PR (Claude's call, follows the
  player's Linker decision).

### 4. Hidden items

The client marks recipes during the JEI scan: a recipe gets the mark when any output is
hidden in JEI, or when an input slot has *all* of its alternatives hidden (a tag slot such
as `#forge:ingots/copper` that also lists a hidden non-preferred copper ingot does not
count, otherwise every tag recipe of a unified material would be skipped) (`IIngredientManager` / visibility API of the JEI
runtime; the scanner already has the runtime). The mark is a new optional field on
`AggregateRecipe` (`hidden_ingredients`, default false; codec + stream codec). The rule
`skipHiddenItems` excludes marked recipes.

Server-side adapter generation has no JEI knowledge. v1 covers the JEI scan path; for
adapter-generated patterns the rule has no effect and the tooltip says so. The EMI scanner
(`compat/emi/EmiAggregateScanner`, chosen when EMI + TooManyRecipeViewers are loaded) is
not covered in v1; Project Infinity runs JEI (JEI 15.56 per the pack inventory), so the
player's case is covered (Claude's call).

### 5. Feedback to the player

- Generator message after creation: append counts when any rule is on and something
  matched, e.g. "Created … with 1,234 recipes (rules: 210 reversible, 35 duplicates,
  12 hidden skipped; 3 longer cycles found)". Because rules default to off at creation, the
  counts mostly show up later; therefore also:
- Pattern tooltip / settings screen: a status line with the counts of the current filter
  result (computed on the server, synced with the existing metadata sync).
- Selection screen: excluded recipes stay visible as tiles (same as the existing per-recipe
  filters), with a tooltip line naming the rule that excludes them. The server already
  streams the selection entries page by page (`AggregatePatternSelectionMenu`); each entry
  gets one extra reason byte (none / hidden / duplicate / reversible), so no new payload and
  no full map for 100k recipes is needed (Claude's call).

### 6. Docs

- `docs/product/limitations.md`: replace the claimed "recursive duplication" filter with the
  real rules and the count-only behaviour for longer cycles.
- README / guide book: short section on the three rules (en, de, zh).
- CHANGELOG Unreleased entry.

### 7. Tests

- Unit-style GameTests (pure algorithm, no world) in `CoreGameTests`: pairs (9⇄1, 4⇄1,
  1⇄1), proportional amounts, alternatives, duplicates with different IDs, hidden marks,
  3-cycle counted not removed, determinism of the kept duplicate, 100k-recipe timing bound.
- Expansion GameTest: pattern with a pair + duplicate, rule off → all published; rule on →
  excluded ones not published; flip rule → cache invalidated, published set changes.
- Linker GameTest: moved to the Linker PR (the Linker is out of scope here, see section 3).
- Codec round trip: old options without `recipe_filters` decode to all off; new options
  survive NBT and network round trips.

## Calls made by Claude (please check)

- All three rules default to **off**, also for newly generated patterns.
- Duplicates keep the representative with the smallest recipe ID; no union of alternatives.
- 1 ⇄ 1 conversions (no compression direction) are never excluded by `KEEP_COMPRESSING`,
  only counted; `DROP_BOTH` drops them.
- Hidden-items rule covers JEI-scanned patterns only in v1.
- Built on `mc/1.20.1` first, port to `main` as follow-up.

## Left to the builder

- Exact class/package names, enum representation, button layout.
- Whether the filter result lives in the existing expansion cache entry or its own cache.
- JEI API call used to test visibility.
