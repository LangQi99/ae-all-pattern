---
navigation:
  title: Generator and Aggregate Patterns
  position: 1
  icon: aeallpattern:all_pattern_generator
item_ids:
  - aeallpattern:all_pattern_generator
  - aeallpattern:aggregate_pattern
---

# Generator and Aggregate Patterns

1. Install JEI, or EMI with TooManyRecipeViewers, on the client.
2. Hold an All Pattern Generator and **sneak-right-click the machine/controller**.
3. Put the resulting Aggregate Pattern into an AE2 Pattern Provider or supported provider add-on.
4. Supply the machine with power and arrange its item/fluid inputs and outputs. Return finished products to the ME network.

Crafting-table patterns use a Molecular Assembler. Processing patterns still need the actual machine; generating a pattern does not construct or power it.

## Managing a catalog

Hold an Aggregate Pattern and right-click to open its management panel. Use the tabs to select recipes and edit encoding settings. Inputs are ingredients consumed or required by the recipe; outputs are the products returned. Searching filters the catalog, not the machine's physical inventory. Search defaults to **Outputs**; choose **Inputs** to find recipes that use an ingredient, or **All** to match either side. Every click on a recipe tile switches the recipe on or off. If the new state differs from what the rules yield, the tile is pinned by hand; if a pin was working against the rules, the click removes it and the tile follows the rules again. The **Reset manual** button removes all pins, and with an active search only those of the matches.

Large catalogs are stored in the server library and transferred in bounded pages. Keep the world/server data when moving a save, not just the pattern item. Back up the world before updating the mod. Recipe selections belong to each physical pattern.

Disabling a recipe removes it from the published catalog. Encoding options such as removing fluids, chemicals or catalysts can make patterns unsuitable for the real machine: enable them only when your automation supplies those requirements separately. Let running crafting jobs finish before you change recipes, rules or settings of a pattern: all its recipes are published anew, and a running job can lose its pattern.

### Choosing an ingredient

Some recipes accept several items, for example any planks. Right-click the recipe tile: the window shows the ingredients above the options, and an ingredient with a bright frame and an arrow allows several items. Click it, pick **This recipe** or **Whole pattern**, and click the item you want. **Save** stores the choice in the pattern item, so every pattern has its own.

A choice for the recipe beats a choice for the whole pattern, and both beat the server list below. If you pick several items for the whole pattern, a recipe uses the latest one it accepts. **Automatic** removes a choice, and the next of these decides. With item substitution on, AE takes the chosen item first and may still use the others. With it off, the recipe uses only the chosen item, also in machines. Let running jobs of a recipe finish before you change its ingredient.

### Preferred ingredients

Without a choice, the server config `aggregatePattern.ingredientPreference` decides which item leads, for all patterns. By default vanilla items lead, so any glass means plain glass. Among items matched by the same entry, the order of the tag or of the scanned list decides. Add a mod ID such as `ae2` or an item ID such as `minecraft:birch_planks`; item IDs beat mod IDs, then the earlier entry wins. Without a match, usually the first ID in alphabetical order leads. The management panel shows the item that is used.

With item substitution on, AE takes the leading item first and crafts it when nothing is in stock. With it off, crafting, stonecutting and smithing recipes use only the leading item. Machine recipes still accept every listed item, unless you choose one.

Let running crafting jobs finish before you change the list. Patterns whose leading item changes are published anew, and a running job can lose its pattern.

### Recipe set rules

Three optional rules clean up the recipe set of one pattern. All are off by default and are set per pattern in its settings (also on the selection screen's settings page).

- **Reversible recipes**: *Off*, *Keep compressing* or *Drop both*. An exact inverse pair such as 9 ingots to 1 block and 1 block back to 9 ingots counts as reversible, also when a recipe accepts several variants of the block, as with chisel mods. *Keep compressing* keeps the many-to-one direction; 1 to 1 pairs are only removed by *Drop both*, variant swaps never.
- **Merge duplicate recipes**: recipes with identical inputs and outputs but different IDs are merged; the one with the smallest recipe ID is kept.
- **Skip recipes with hidden items**: skips recipes whose output is hidden in JEI or where a whole input slot is hidden. Only works for patterns created from a JEI scan.

The rules run after your selection and the per-recipe switches, each time the pattern is expanded, so they survive recipe reloads. Longer cycles (3 or more recipes) are only counted, never removed. A status line in the settings shows how many recipes were removed and how many longer cycles exist; excluded recipes on the selection screen are dimmed and their tooltip names the setting. Pattern Linker and packaged-machine bindings do not apply these rules yet.

### Rules tab

Third tab of the management panel. A rule is a search query plus a scope (**Outputs**/**Inputs**/**All**, default **Outputs**) plus an action: **Exclude** (matching recipes are not published) or **Set options** (matching recipes get their own encoding options; each switch has *Default* (shown as –), *On* and *Off*, and *Default* inherits the pattern setting).

The query syntax matches the search: `@mod` (mod), `$tag` (tag, partial word), `=id` or `#id` (registry ID), `!` negates, and several words must all match. New: `*` in a tag, e.g. `$*/copper` matches `forge:ingots/copper`, `forge:nuggets/copper` and so on, but not `forge:ingots/copper_alloy` (with `*` the whole tag must match).

Each rule shows live how many recipes its query matches. Rules can be edited, deleted and reordered with arrows; at most 32 rules per pattern. The **Search → Rule** button on the **Patterns** tab takes the current search as a new rule.

To publish only a few recipes, add an **Exclude** rule with the query `=`, which matches every recipe, and then click the tiles you want. A manual pin beats the rule, and recipes that appear later stay off.

Right-clicking a tile opens the ingredients and options of that recipe alone.

Priority: manual pin > exclude rule > published. Per switch, the value used is: recipe option > the last matching set-options rule in the list > pattern setting.

Rules run on every expansion, so they also cover recipes that appear after a reload or pack update. The recipe set rules (reversible/duplicates/hidden) run afterwards and stay the same for the whole pattern.

Tile markings: red corner = excluded by a rule, dot at the top-left = manually pinned, dot at the bottom-left = own options or an own ingredient; the tooltip names the deciding rule. Old patterns: the previous selection is carried over into pins on first load, and clicks on tiles toggle recipes as before. New recipes that appear later follow the rules; previously they stayed off in patterns where you had deselected everything and then enabled single recipes. **Reset manual** also removes the carried-over pins, so the rules take full effect.

[Back to overview](index.md)

**Ignore input NBT** is off by default. For processing item inputs only, it accepts the same item regardless of NBT/components, including names, enchantments and damage. Actual delivered stacks keep their data. It does not relax fluids, chemicals or crafting-table recipe validation, and cannot force a machine to accept an invalid ingredient. Enable it only for machines whose recipes accept those variants. The input and output options are independent.
