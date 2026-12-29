# Compressed blocks with variants and a short "not enough resources" message: design

Status: approved on 2026-12-27. Target branch: `mc/1.20.1`, on top of 0.2.11-beta.4.

## Intent

A player asked for two things on Discord:

1. "Address the issue with aggregate recipes using chiseled item variants." In a modpack, the recipe
   *iron block → 9 iron ingots* also accepts the chiseled iron blocks of other mods. "Keep compressing" does
   not recognize such a recipe, so AE keeps offering to unpack blocks.
2. "An option to just say *you don't have the resources to craft said item* instead of saying I need 9x
   compressed item or some essence I don't have access to yet."

## Goals

1. "Reversible recipes" (Keep compressing and Drop both) also finds pairs in which a recipe accepts several
   items, no matter which of them leads.
2. Tables such as *any variant → this variant* and pairs that only look reversible stay in the pattern.
3. A button in AE's crafting confirmation screen replaces the list of missing items with one sentence that
   names the item and the amount. It is off by default and remembers its state on this computer.

## Non-goals

- Longer cycles. They are still only counted.
- Leaving out single missing items, or explaining why something is missing.
- Changing the plan itself. The button only changes what the player sees.
- A server setting. Every player decides for themselves.

## Part 1: pairs with several accepted items

### Approaches

| | Approach | Trade-off |
| --- | --- | --- |
| A | Compare only the leading item of each slot | Simple, but misses pairs in which a variant leads, and the result depends on the ingredient preference |
| B | Compare every accepted item and let the amounts cancel out, as for single items | Finds everything, but also *3 quartz blocks → 6 slabs* against *2 slabs → 1 chiseled quartz block*, which is no pair |
| **C** | **Compare every accepted item; as soon as a recipe leaves a choice, the amounts have to mirror each other** | Finds the packing pairs and leaves the slabs alone |

### Rule

A recipe is a *conversion* when it has one output and at least one item that can fill **every** input slot on
its own (its *accepted* items). A recipe that accepts its own product is none.

Two conversions are a pair when each accepts the product of the other, and

- if both accept a single item: the amounts cancel out, exactly as before (this includes *18 → 2* against
  *1 → 9*, and *1 → 1* pairs, which only Drop both removes; *1 → 1* variant swaps, which
  accept several items, are never removed);
- otherwise: one takes exactly what the other gives, in both directions, and the two amounts differ.

What happens to a pair does not change: Keep compressing drops the recipe that yields more than it takes,
Drop both drops both.

### Effect

Measured with the saved crafting table recipes of a Project Infinity world (13,260 recipes, item
substitution on): 77 more unpacking recipes are recognized, all *1 → 9*, for example iron, gold, diamond,
emerald and lapis blocks. `minecraft:quartz_slab` stays; with approach B vanilla alone would lose four slab
recipes. The analysis of this catalog takes about 55 ms instead of 40 ms, once per expansion. With item
substitution off every slot of a crafting table recipe has one item, so nothing changes for these recipes.
Input slots of machine (processing) recipes keep all accepted items until the player picks one in the
ingredient menu, so the rule applies to them with substitution off as well.

## Part 2: the short message

### Behavior

- A list button in the left toolbar of the confirmation screen switches between *list* and *short message*.
  It works with and without a Tianshu router.
- In the short mode an order that cannot be crafted shows, in place of the table:

  ```text
  ┌──────────────────────────────────────────┐
  │      Not enough resources to craft       │
  │             64× Iron Ingot               │
  │  The list button on the left shows what  │
  │               is missing.                │
  └──────────────────────────────────────────┘
  ```

- Orders that can be crafted and running calculations look as before. So do the title, the status line and
  the buttons below the table.
- The state is stored in the client config `aeallpattern-client.toml`, `craftConfirm.shortMissingMessage`,
  default `false`.

### How it works

- The client does not know what was ordered: AE2 keeps item and amount on the server, and the plan it sends
  does not mark them. `CraftConfirmMenuMixin` remembers both when the calculation starts and sends them
  through one more `@GuiSync` field (48). They arrive before the plan. Without them, for example when another
  mod starts the calculation itself, the message names no item.
- AE2 does not skip an unknown field, so an older client could not read the rest of the update. The network
  protocol therefore goes from 6 to 7: client and server need the same version, as with every beta so far.
- On the client, the call that draws the table gets an empty list. AE2 then also forgets the entry under the
  mouse, so no tooltip and no recipe key work on a hidden item. The message is drawn in a box of its own,
  which stays readable with dark resource packs.
- The box is centered on the table and never higher than it. AE2 always shows five rows; UELM lets the
  player choose and starts with two, right above the CPU button. Where the space is too low, the hint is
  left out first, then the end of a long item name.
- The hook wraps the call (`@WrapOperation`) instead of replacing it. In Project Infinity, AE2 Crafting Time
  changes an argument of the same call, and Applied Enhancements, Neo ECO and ExtendedAE Plus add to the
  same screen; none of them uses a sync field in this menu.
- Both client hooks are optional (`require = 0`). If another AE2 build draws its table differently, the button
  has no effect there, but the game still starts.

## Testing

- Unit tests for the rule, for the text of the message and for the config default.
- GameTests for the synchronized order and for the rule on real recipes that accept several items.
- The production client test in CI runs with AE2 and with UELM: it opens the real screen, switches the message
  on and off, checks that the box is drawn and covers no button, and keeps a picture.
