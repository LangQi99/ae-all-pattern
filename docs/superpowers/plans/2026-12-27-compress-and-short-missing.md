# Compressed Variants and Short Message Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** "Keep compressing" recognizes unpacking recipes that accept several items, and a button in AE's confirmation screen replaces the list of missing items with one sentence.

**Architecture:** `RecipeSetFilter` stays a pure analysis; only its pair search changes. The ordered item travels in one more `@GuiSync` field of `CraftConfirmMenuMixin`; the client mixin of the confirmation screen hides the table and draws a box whose text comes from a small, testable class.

**Tech Stack:** Java 17, Minecraft 1.20.1 Forge 47.x, AE2 15.4.10 to 15.5.5 (UELM), MixinExtras, JUnit 5, Minecraft GameTest.

**Spec:** `docs/superpowers/specs/2026-12-27-compress-and-short-missing-design.md`

## Global Constraints

- Work branch `claude/compress-and-short-missing`, pull request to `LangQi99/ae-all-pattern`, base `mc/1.20.1`.
- No new dependency and no new mixin class. Saved patterns, selections and catalogs stay valid.
- The exclusion reasons, counters and settings of the recipe set rules keep their names and meaning.
- `@GuiSync` number 48; numbers 40 to 47 are taken. Network protocol `7`.
- Client config key `craftConfirm.shortMissingMessage`, default `false`.
- Lang keys in `en_us`, `de_de` and `zh_cn`; guide pages in all three languages.
- Commit messages: Conventional Commits, English. Version `0.2.12-beta.1`.

`MAIN` is `src/main/java/io/github/langqi99/aeallpattern`, `TEST` is `src/test/java/io/github/langqi99/aeallpattern`.

## Review Focus

1. A chisel mod makes a recipe *any variant → this variant* for hundreds of blocks: nothing is dropped, and the analysis stays fast. (Task 1)
2. Another mod's variant leads the slot, so the leading item is not the product of the packing recipe. (Task 1)
3. The order can be crafted, or is still being calculated, while the button is on: the screen looks as before. (Task 2)
4. A fluid or a chemical is ordered: the amount is shown in its unit, not in thousands of millibuckets. (Task 2)
5. A long item name: the text wraps inside the box and never leaves the table. (Task 2)

### Task 1: pairs with several accepted items

**Files:** `MAIN/aggregate/filter/RecipeSetFilter.java`, `TEST/aggregate/filter/RecipeSetFilterTest.java`, `MAIN/gametest/CoreGameTests.java`

- [ ] Write failing unit tests: a block with variants against 9 ingots under Keep compressing and Drop both; a variant in front; 9 slots that accept several ingots; slots that share only the right item.
- [ ] Write the guards, which pass before and after: *3 → 6* against *2 → 1* with variants, *1 → 1* with variants under Drop both, *any variant → this variant* for 600 variants within two seconds, slots without a common item, product among the accepted items.
- [ ] Replace `Conversion` with the accepted items, the product and both amounts, index by product, and compare as described in the spec.
- [ ] GameTest: a crafting pattern whose unpacking recipe accepts a tag loses that recipe under Keep compressing and still offers the packing recipe.

### Task 2: the short message

**Files:** `MAIN/config/AeAllPatternClientConfig.java` (new), `MAIN/client/ShortMissingMessage.java` (new), `MAIN/client/ShortMissingButton.java` (new), `MAIN/mixin/CraftConfirmMenuMixin.java`, `MAIN/tianshu/CraftConfirmRoutingMenu.java`, `MAIN/mixin/client/CraftConfirmScreenRoutingMixin.java`, `MAIN/network/BindingNetwork.java`, `MAIN/AeAllPattern.java`, lang files, tests next to them

**Interfaces:**
- `CraftConfirmRoutingMenu.aeallpattern$getRequestedStack(): GenericStack`, null when unknown.
- `AeAllPatternClientConfig.shortMissingMessage(): boolean` and `setShortMissingMessage(boolean)`; both work while no config is loaded (default, no write).
- `ShortMissingMessage.text(GenericStack requested): Component` and `ShortMissingMessage.draw(GuiGraphics, Font, GenericStack requested, int centerX, int centerY)`.

- [ ] Failing tests: config default, text for an item, for a fluid and without an order, GameTest for the synchronized order next to `craftingConfirmationSyncsRoutingAvailabilityAndPolicy`.
- [ ] Remember item and amount in the existing wrapper around `beginCraftingCalculation`; protocol 7.
- [ ] Button, hidden table, message, scrollbar range 0.
- [ ] Extend `ProductionScreenSmokeTest`: after the routing checks, press the button, check that the list is gone and the item is known, keep `aap-short-missing.png`, press again and check that the list is back.

### Task 3: texts, documentation, version

- [ ] Lang tooltip of the reversible rule, guide pages, README (English and Chinese), support matrix, limitations, roadmap, documentation index, changelog, `mod_version`, issue template. `python tools/check_docs.py` passes.

### Task 4: review and pull request

- [ ] Fresh reviewer for the whole branch, fixes test-first, push, pull request, CI, JAR for the player.
