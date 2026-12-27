# Ingredient menu: design

Status: approved on 2026-12-24. Target branch: `mc/1.20.1`, on top of the
[preferred ingredients](2026-12-24-preferred-ingredients-design.md).

## Intent

The config list `aggregatePattern.ingredientPreference` decides for the whole server which item leads when a
recipe accepts several. A player who wants birch planks in one chest recipe has to edit a file that only the
server owner can reach, and the change hits every pattern.

The player wants to pick the ingredient in the game, in the pattern itself.

## Goals

1. Right-click a recipe in the management screen: the window shows its ingredients above the options that are
   already there. An ingredient with several allowed items can be clicked and opens a picker.
2. A choice applies to this recipe or to the whole pattern.
3. Order: the choice for the recipe, then the choice for the pattern, then the config list. "Automatic"
   removes a choice.
4. The choice is saved in the pattern item. Every pattern has its own, also on servers, and patterns that
   exist today stay valid.
5. The tile, the search, the rules and the published pattern use the chosen ingredient.
6. With item substitution on, AE2 takes the choice first and may use other allowed items. With substitution
   off, only the choice is used. This also holds for machine recipes.

```text
Right-click on "Chest"              Click on the planks
┌ Recipe options: Chest ───────┐    ┌ Choose ingredient ──────────┐
│ Ingredients                  │    │ [birch                    ] │
│  [oak planks ▾] x8           │ →  │ [oak] [birch✓] [spruce] …   │
│                              │    │ [Automatic]                 │
│ (existing options)           │    │ Applies to: (•) this recipe │
│ [Reset]  [Save]  [Cancel]    │    │             ( ) whole pattern│
└──────────────────────────────┘    └─────────────────────────────┘
```

## Non-goals

- A separate item or block for the choice.
- A choice per rule, forbidding items, or an order of several items for one ingredient.
- Pattern Linker bindings. They publish one pattern per ingredient variant.
- Changing the ingredient of a job that is already running. Like every other edit of a pattern, a new
  ingredient gives the recipe a new definition, so its running jobs should be finished first.

## Approaches

| | Approach | Trade-off |
| --- | --- | --- |
| A | Only the config list | Exists. No menu, one choice for the server |
| B | An own item that carries the choice | Works for several patterns, but the player has to carry it, and the screen of a pattern would not show why an item leads |
| **C** | **Pick it in the right-click window of the pattern** | Everything about a recipe is in one place, and the pattern keeps its choice when it is moved or traded. Needs a request and an answer, because the client knows only the leading item of a recipe |

The player picked **C**.

## Design

### Model

`IngredientChoices` is an immutable value with two parts: a list of items for the whole pattern, and a list
of items per recipe id. It stores items, not slot numbers, so a choice survives a rescan that changes the
order of the ingredients, and one choice for the whole pattern covers every recipe that accepts the item.

- An ingredient takes the first item of the recipe's own list that it accepts, else the first item of the
  pattern's list that it accepts, else the automatic item (the config list, as today).
- Picking an item for one recipe removes the other items this ingredient accepts from that list and puts the new
  one first. Picking one for the whole pattern keeps the earlier picks behind it, because other recipes may accept
  only those. **Automatic** removes every item this ingredient accepts from the list of its scope.
- Items are compared with their NBT. An item without NBT equals a fresh item: a new pickaxe in a recipe
  carries `Damage: 0`, the same pickaxe from a tag carries nothing.
- Never chosen: a product of the recipe, the ingredients of a result that copies their data (armor trims),
  and an ingredient that a machine returns as recorded (tools, molds). The preferred ingredients follow the
  same limits.

If two ingredients of one recipe accept some of the same items, a choice for one can also change the other.
The window shows the result. This affects 2 of 15,969 recipes in the Project Infinity test world.

### Storage

The choices are a fifth part of `AggregatePatternRules`, in the same item tag, as two optional fields. Missing
fields mean "no choice", so older patterns load unchanged. An item of a removed mod is skipped and does not
make the rules unreadable. A choice for a recipe that left the catalog is dropped, like its other settings.

An older version of the mod ignores the two fields and drops them with the next change of the rules.

### Applying

`AggregatePatternLibrary.preferredRecipes(server, libraryId, choices)` puts the choice on top of the cached
view. One place decides, so the screen, the search, the rules, the pattern and the packages agree. The result
is cached for the last few choices of a catalog.

The choices are part of the key of cached expansions, but not of the pattern id that all recipes of a pattern
share. So only the recipes whose ingredient changes get a new definition.

A slot remembers that its leading item was chosen by the player. A machine recipe with item substitution off
then accepts only this item. Without a choice it keeps accepting all listed items, as today, so existing
setups do not stop.

### Menu and network

The server owns everything. The client asks for the ingredients of one recipe and gets one packet per
ingredient: its amount, the automatic item, the current choices and the items to choose from. That keeps
every packet small, even for a tag with a thousand members.

Saving sends the wanted state of every changed ingredient. The server looks up the recipe in its own catalog
and accepts only items that this ingredient allows. The network protocol goes from 5 to 6.

A recipe with an own choice gets the same corner mark as a recipe with own options, and a line in its tooltip.
The tooltip of every recipe also says that a right-click opens the window.

### Screens

- **Recipe window:** a row of slots with the ingredients and their amounts. Ingredients with a choice have a
  bright frame and a small arrow; the tooltip says where the current item comes from. Changes are kept in the
  window until "Save". "Reset" clears the options and the own choices of this recipe, "Cancel" discards.
- **Picker:** search box, scrolling grid, "Automatic", and the two scopes. The scope starts at the place the
  current choice comes from. A click on an item takes it and returns to the recipe window.
- "Automatic" for this recipe removes its own choice; the choice of the pattern then applies again.
  "Automatic" for the whole pattern removes both. Choosing an item for the whole pattern also removes the own
  choice of this recipe, otherwise the click would have no visible effect.

Both windows fit into 240 GUI pixels, which is the smallest height the game offers.

## Effect on existing worlds

Nothing changes until a player picks an ingredient. Clients and servers must be updated together, as with
every protocol change.

## Testing

- Unit tests: choosing and clearing, order of the three levels, saved form including old data, unknown items
  and vanished recipes, packets with bad input, and the pending state of the window.
- GameTests: a choice for a recipe and for the pattern reaches the published pattern and the tile; other
  recipes keep their definition; substitution off for crafting and machine recipes; two patterns of one
  catalog have separate choices; packages of the PackagedAuto addons.
- Both windows in the running client, in English and German.
