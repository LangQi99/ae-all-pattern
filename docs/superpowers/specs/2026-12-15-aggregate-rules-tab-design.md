# Aggregate pattern rules tab (exclusion rules, option rules, per-recipe options) – design

Target branch: `mc/1.20.1` (fork Papxx/ae-all-pattern).

## Intent

An aggregate pattern holds every recipe of a machine or crafting category. Today the player
removes unwanted recipes by clicking tiles one by one, or by searching and pressing
"Deselect all". The result is stored as a fixed list of recipe IDs
(`AggregatePatternSelection`), so recipes added later by a reload or pack update are enabled
by default, and nothing records *why* a recipe was removed. Encoding options
(`AggregatePatternOptions`, 14 booleans + recipe set filters) apply to the whole pattern;
there is no way to treat one recipe or one group of recipes differently.

The player wants to work with **rules** instead of clicks:

- exclude whole mods and whole material families in one step;
- give a group of recipes, or a single recipe, its own crafting options.

## Goals

1. A third main tab **Rules** next to Settings and Recipes in `AggregatePatternSelectionScreen`.
2. A rule = search query (existing syntax of `AggregatePatternSearch`) + scope
   (Outputs / Inputs / All, default Outputs) + action:
   - **Exclude**: matching recipes are not published;
   - **Set options**: matching recipes use overridden crafting options (three-state per
     option: Default / On / Off).
3. New search token for material families: `$*/copper` matches any tag whose path ends with
   `/copper` (any namespace, any prefix). Generalised: in a `$` token, a `*` is a wildcard for
   any characters. Works in normal search too, not only in rules.
4. Rules list shows, per rule: scope, query, action (or "Options: N changed"), the number of
   recipes it currently matches, edit (✎) and delete (✕) buttons, and up/down reordering.
5. **Rule editor** sub-screen: query field with live match count, scope buttons, action
   choice, and the three-state option switches when the action is "Set options".
6. Recipes tab: new button "Search → Rule" that opens the rule editor prefilled with the
   current search text and scope.
7. **Per-recipe options**: right-click on a recipe tile opens the same editor for exactly that
   recipe (no query, no exclude action — only the option switches plus "Reset to default").
   Tiles with per-recipe options carry a small marker.
8. Rules apply on every expansion, including recipes that appear after a recipe reload or
   pack update, without player action.

## Tile states and bulk buttons (decided with the player)

Each recipe has one of three tile states: **follow rules** (default), **forced on**,
**forced off**. The current two-sided compacted id list (`AggregatePatternSelection`) is
replaced or extended so these three states are representable.

- Left-click on a tile in "follow rules" sets the forced state opposite to what the rules
  currently produce (rule-excluded → forced on, published → forced off). Left-click on a
  forced tile returns it to "follow rules".
- "Select all" / "Deselect all" are replaced by one **Reset manual states** button: without
  a search it clears every forced state; with a search it clears only the forced states of
  the matching recipes. Bulk exclusion by search goes through "Search → Rule".
- Migration of saved patterns, so every old pattern behaves exactly as before:
  - non-inverted list (ids = disabled): each listed id becomes forced off; all other recipes
    follow rules (there are none yet, so they stay published);
  - inverted list (ids = the only enabled): listed ids become forced on, **every other
    current recipe becomes forced off**. Rules affect such a pattern only after the player
    resets manual states.
  - Recipes that appear later in a migrated inverted pattern: they follow rules (published
    unless a rule excludes them). This is a deliberate change from today, where an inverted
    list keeps new recipes disabled.
- Forced states are reconciled like the selection today: ids that no longer exist are dropped.

## Precedence

Publication (is the recipe published at all?):

1. A forced tile state wins (see above).
2. Otherwise any matching Exclude rule excludes it.
3. Otherwise it is published.
4. The existing recipe set filters (reversible / duplicates / hidden) run afterwards on the
   published set, as today.

Crafting options (for a published recipe), resolved per option:

1. Per-recipe override, if set to On/Off.
2. Otherwise the **last** matching Set-options rule in list order that sets this option.
3. Otherwise the pattern-wide value from the Settings tab.

Only the 14 per-recipe booleans of `AggregatePatternOptions` are overridable. The recipe set
filters (reversible mode, merge duplicates, skip hidden) work on the whole set and stay
pattern-wide.

## Non-goals

- Redesign of the Settings tab ("how things are crafted" look and grouping): separate
  follow-up brainstorm.
- Regex or free boolean logic (OR, parentheses) in rules.
- Rules shared across several aggregate patterns, or global/pack-wide rules.
- Changing ingredients or outputs of a recipe.

## Anti-goals

- A rule silently affecting recipes the player cannot find: every rule must show its live
  match count, and the Recipes tab must make rule-excluded recipes visibly distinct from
  click-disabled ones.
- Breaking existing patterns: patterns without rules behave exactly as before; old NBT loads
  unchanged.
- Making expansion noticeably slower for patterns without rules.

## Constraints

- Minecraft 1.20.1 / Forge; item data stored as NBT via `ModDataComponents`
  (new keys, e.g. `aggregate_pattern_rules`, `aggregate_pattern_recipe_options`).
- Rule matching runs on the server (`AggregatePatternSearch`, full catalog), like search today.
- Expansion caches (`EXPANSION_CACHE`, per-recipe `RECIPE_EXPANSION_CACHE` keyed by option
  flags) must include the rules, so changes are observed by providers the same way selection
  and option changes are (virtual id prefix / cache key).
- Per-recipe overrides are reconciled like the selection: ids that no longer exist are dropped.
- Existing project style; no new dependencies; translations in `en_us.json` and the other
  lang files the mod already ships.

## Modpack compatibility (hard constraint, from the player)

The player runs a large pack (Project Infinity) and everything must stay compatible:

- The public expansion API of `AggregatePatternExpander` (`expand`, `expandScheduled`,
  `expandScheduledWithStatus`, `expandFirst`, `firstChildOrPending`, `expandRecipe`) keeps its
  signatures; ~74 call sites in the provider/assembler mixins and compat code
  (ExtendedAE, ExtendedAE Plus, AE2CS, ECO, Packaged Auto, Mega/Overloaded/Pigmee providers,
  Matrix, Tianshu, AdvAE) must work unchanged. Rules live entirely behind that API.
- Saved aggregate patterns, including ones sitting in providers and assemblers, load and
  publish exactly the same children until the player adds a rule or per-recipe option.
- No new mod dependencies; no new mixins.
- Patterns without rules: no measurable extra cost on expansion (cold-expansion budget work
  from 2026-12-11 must not regress).
- `ProviderCompatibilityGameTests`, `CoreGameTests` and all JUnit tests stay green; the
  production-client smoke test (docs/development/production-client-testing.md) is run once
  before release.

## Approaches

- **A – Rules tab + shared option editor (chosen).** Clear overview of all rules, one editor
  for rules and single recipes. Most UI work.
- **B – Collapsible rules strip above the recipe grid.** Rules and their effect on one screen,
  but the grid shrinks and option editing still needs a sub-screen.
- **C – Only right-click and search, no rules overview.** Least work, but the player never
  sees what is in effect; quickly opaque.

The player picked A.

## Decided with the player

- Rules for whole mods (`@mod`) and material families (`$*/material`).
- Rules can both exclude and set options; options also per single recipe.
- Own sub-screen (rule editor), third tab "Rules".
- Precedence as above (single recipe > rules, later rule wins > pattern default; a tile click
  can re-enable a rule-excluded recipe).

## Calls made by the designer (correctable)

- Live match count = all catalog recipes the rule's query + scope matches, regardless of
  precedence (one server-side search per rule). Overrides are visible in the Recipes tab:
  forced tiles and rule-excluded tiles get distinct markers, and the tile tooltip names the
  rule or the manual state that decided it.
- `$` tokens containing `*` match the **whole** tag id, anchored at both ends, with `*` as
  "any characters" (`$*/copper` matches `forge:ingots/copper`, not
  `forge:ingots/copper_alloy`). `$` tokens without `*` keep today's substring match.
- Default scope for new rules is Outputs.
- Per-recipe options are keyed by recipe pattern id and vanish with the recipe.
- Exclusion rules act before the recipe set filters, like the current selection does.

## Left to the builder

- Exact NBT layout, network payloads for rule CRUD and live match counts, limits (max rules,
  max query length — reuse search max length 64).
- Storage of the three tile states (as long as old NBT migrates as described).
- Screen layout details within the existing GUI size and style.

## Research findings (before planning)

### Prior art (other mods)

- **KubeJS recipe filters** (`event.remove({...})`): keys `output`, `input`, `mod`, `id`,
  `type`; several keys AND, an array ORs, `not` negates. Same model as our token query
  (AND + `!`), which confirms the "one query per rule, several rules OR for exclusion" shape.
  KubeJS `mod` matches the *recipe's* namespace; our `@mod` matches the *item's* mod. Not
  added here (see non-goals of this spec); possible follow-up token.
- **AE2 Label View Cell** (1.20.1 Forge): tag whitelist/blacklist with *full-match* regex
  (`minecraft:.*_wool`). Supports the anchored-wildcard call for `$` tokens with `*`.
- **AE2 Mod ID View Cell**: mod-id black/whitelist with tab completion of mod ids. Completion
  in the rule editor is a nice-to-have, not in scope.
- **AE2 Tag Preferences** (github.com/Zatone0/AE2-Tag-Preferences): ordered preferences,
  checked top to bottom, first valid wins; read-only audit shows "actual → preferred".
  We keep "later rule wins" for options (reorderable list); the tile tooltip naming the
  deciding rule plays the role of their audit.
- **AEA-AEE Pattern Encoding Modifier** (github.com/REFactoryTeam/AEA): separate input and
  output blacklists — matches our per-rule scope (Inputs / Outputs / All).
- **Create attribute filter**: allow/deny list, match-any vs match-all. Our exclusion rules
  are match-any (any rule excludes); a match-all mode is not needed because one query can AND
  tokens.
- **RecipeDisabler** (github.com/NerjalNosk/RecipeDisabler): regex over recipe ids, config-file
  only, no counts — the missing live feedback is exactly what our match counts address.

### Code facts the plan builds on

- `AggregatePatternExpander.expandOne` is the single place where selection decides
  publication; `expandRecipe` already caches per `(prefix, patternId, options.flags())`, so
  per-recipe effective options fit the existing cache without a new layer.
- The expansion `CacheKey` and the virtual id prefix carry a selection hash today; the
  rules and manual states must be folded in the same way so providers republish.
- Exclusion rules and per-recipe options are deterministic per recipe, so the scheduled
  (partial) expansion may keep publishing partial lists when only these are active — unlike
  the recipe set filters, which withhold partial lists.
- `clickMenuButton` only carries an int; rule create/edit/delete/reorder and per-recipe
  options need new C2S payloads (strings), and rule match counts need an S2C payload.
  Pattern registration lives in `BindingNetwork.register()`.
- The item tooltip (`AggregatePatternItem.enabledCount`) derives the published count from
  the selection alone; with rules it cannot, so it must show manual-state counts or be
  dropped when rules exist.
- Selection migration needs the current catalog (for inverted lists); both places that
  normalize today (`AggregatePatternItem.openSelectionMenu`, `Expander.resolveContext`) have it.
- Linker bindings (`VirtualCraftingProvider`) use pattern-wide options only and are out of
  scope.
- Player-visible text: `en_us.json`, `de_de.json`, `zh_cn.json`; guide page
  `guides/aeallpattern/guide/**/aggregate_patterns.md` needs the rules section.
- Rule matching for bare-name tokens uses server-side display names (same as search today).
