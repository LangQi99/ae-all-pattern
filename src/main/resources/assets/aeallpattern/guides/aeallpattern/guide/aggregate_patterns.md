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

Hold an Aggregate Pattern and right-click to open its management panel. Use the tabs to select recipes and edit encoding settings. Inputs are ingredients consumed or required by the recipe; outputs are the products returned. Searching filters the catalog, not the machine's physical inventory. Search defaults to **Outputs**; choose **Inputs** to find recipes that use an ingredient, or **All** to match either side. Select All and Deselect All apply to the current search results across every page.

Large catalogs are stored in the server library and transferred in bounded pages. Keep the world/server data when moving a save, not just the pattern item. Back up the world before updating the mod. Recipe selections belong to each physical pattern.

Disabling a recipe removes it from the published catalog. Encoding options such as removing fluids, chemicals or catalysts can make patterns unsuitable for the real machine: enable them only when your automation supplies those requirements separately.

### Recipe set rules

Three optional rules clean up the recipe set of one pattern. All are off by default and are set per pattern in its settings (also on the selection screen's settings page).

- **Reversible recipes**: *Off*, *Keep compressing* or *Drop both*. An exact inverse pair such as 9 ingots to 1 block and 1 block back to 9 ingots counts as reversible. *Keep compressing* keeps the many-to-one direction; 1 to 1 pairs are only removed by *Drop both*.
- **Merge duplicate recipes**: recipes with identical inputs and outputs but different IDs are merged; the one with the smallest recipe ID is kept.
- **Skip recipes with hidden items**: skips recipes whose output is hidden in JEI or where a whole input slot is hidden. Only works for patterns created from a JEI scan.

The rules run after your selection and the per-recipe switches, each time the pattern is expanded, so they survive recipe reloads. Longer cycles (3 or more recipes) are only counted, never removed. A status line in the settings shows how many recipes were removed and how many longer cycles exist; excluded recipes on the selection screen are dimmed and their tooltip names the rule. Pattern Linker and packaged-machine bindings do not apply these rules yet.

[Back to overview](index.md)

**Ignore input NBT** is off by default. For processing item inputs only, it accepts the same item regardless of NBT/components, including names, enchantments and damage. Actual delivered stacks keep their data. It does not relax fluids, chemicals or crafting-table recipe validation, and cannot force a machine to accept an invalid ingredient. Enable it only for machines whose recipes accept those variants. The input and output options are independent.
