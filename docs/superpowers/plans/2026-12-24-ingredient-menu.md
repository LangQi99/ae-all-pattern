# Ingredient Menu Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Players choose the ingredient of a recipe in the aggregate pattern itself, for one recipe or for the whole pattern.

**Architecture:** The choice is stored in the pattern item next to its rules. The server applies it on top of the cached catalog view, so the screen, the search and the published pattern all read the same leading ingredient. A new window in the existing right-click dialog edits it; the server validates every key.

**Tech Stack:** Java 17, Minecraft 1.20.1, Forge 47, AE2 15.4.x, JUnit 5, Forge GameTests.

**Spec:** [docs/superpowers/specs/2026-12-24-ingredient-menu-design.md](../specs/2026-12-24-ingredient-menu-design.md)

`MAIN` = `src/main/java/io/github/langqi99/aeallpattern`, `TEST` = `src/test/java/io/github/langqi99/aeallpattern`.

## Global Constraints

- No new dependency and no new mixin. Only APIs that exist on Forge 47.1.25 and AE2 15.4.
- Saved patterns, selections, pins, rules, per-recipe options and catalogs stay valid. Stored catalogs are never changed by a preference or a choice.
- A recipe whose ingredients do not change publishes the same virtual pattern id as before. Running jobs depend on it.
- The server decides. The client sends recipe ids and item keys, never recipes, and the server checks every key against the candidates of that recipe.
- The product of a recipe never leads its own ingredient.
- Visible text only through language keys, in `en_us.json`, `de_de.json` and `zh_cn.json`.
- Test first: every new test must fail for the expected reason before the code exists.
- Comments and Javadoc in English, short, and about the reason. Four spaces, lines up to 120 characters, imports instead of qualified names in new files.

## Review Focus

- The mod of a chosen item is removed: the ingredient falls back to the automatic item, and all other settings of the pattern stay (tasks 2 and 3).
- A rescan or a datapack changes a recipe so that it no longer accepts the chosen item: the choice is ignored, the window shows the automatic item, nothing fails (task 3).
- Two patterns of one catalog, or a pattern that left the hand while the window was open: a choice never reaches the other pattern (tasks 3 and 4).
- An ingredient with a thousand candidates: every packet stays small and the window opens at once (task 4).
- The smallest GUI height (240 pixels), long names and German texts: nothing overlaps or is cut off (task 5).

---

### Task 1: One place decides the leading ingredient

The review of the preference feature found recipes whose pattern uses another item than the screen shows, and expansions that outlive a refreshed catalog. The menu relies on "the screen shows what the pattern uses", so this comes first. The published patterns stay as they are wherever no entry of the preference matches; the screen follows them.

**Files:**
- Create: `MAIN/aggregate/TagOrder.java`, `TEST/aggregate/TagOrderTest.java`
- Modify: `MAIN/aggregate/IngredientPreference.java`, `MAIN/aggregate/PreferredRecipes.java`, `MAIN/aggregate/AggregateInputSlot.java`, `MAIN/aggregate/AggregatePatternLibrary.java`, `MAIN/aggregate/AggregatePatternExpander.java`, `MAIN/machine/PackagedCraftingAdapter.java`, `MAIN/config/AeAllPatternCommonConfig.java` (comment text only)
- Test: `TEST/aggregate/IngredientPreferenceTest.java`, `TEST/aggregate/PreferredRecipesTest.java`, `TEST/aggregate/AggregateInputSlotTest.java`, `MAIN/gametest/CoreGameTests.java`

**Interfaces:**
- Produces:
  - `public <T> Optional<T> IngredientPreference.automatic(Collection<T> accepted, Function<? super T, ResourceLocation> id, Comparator<? super T> rest, Predicate<ResourceLocation> products)`
  - `public static ItemStack AggregatePatternExpander.leadingItem(List<ItemStack> accepted, int position, AggregateRecipe aggregate)`, which replaces `preferredItem`. `position` counts the non-empty ingredients of the recipe from 0. Empty stack only for an empty list.
  - `PreferredRecipes.view(...)` keeps its signature. In every slot it returns, the first alternative is the item the published pattern leads with, also with an empty preference.
  - `AggregateInputSlot.resolve(level)` starts with the primary of the slot whenever that item is still a member of the tag.

**Rule (`automatic`):**
1. Preference not empty: the best listed candidate that is not a product (as `leading` does today).
2. Preference not empty, nothing listed: the smallest candidate by `rest` that is not a product.
3. Preference empty, or every candidate is a product: the smallest candidate by `rest`, product or not. This is the choice of version 0.2.10.

`rest` compares registry id, then NBT text, exactly like `AggregatePatternExpander.itemIdentity` (`id + "*" + tag`).

**Where the view applies it:**

| Kind of recipe | Slot | Candidate that leads |
| --- | --- | --- |
| crafting | several alternatives | `automatic` |
| processing | item tag | `automatic` over the members of the tag |
| processing | list without a tag | `leading`, else the stored first candidate |
| stonecutting, smithing | any | `leading`, else the stored first candidate |

The existing guards stay: results that copy input data, and a processing slot whose stored candidate is also a product, keep the stored candidate. Slots without a change return the same object.

- [ ] **Step 1: Write the failing unit tests**

`IngredientPreferenceTest`, new test `automaticPicksListedThenFirstIdAndSkipsProducts` with the declared list `minecraft:glass, botania:bifrost_perm, ae2:quartz_glass`:

| Entries | Products | Expected |
| --- | --- | --- |
| `minecraft` | none | `minecraft:glass` |
| `thermal` | none | `ae2:quartz_glass` |
| `thermal` | `ae2:quartz_glass` | `botania:bifrost_perm` |
| `minecraft` | `minecraft:glass` | `ae2:quartz_glass` |
| `minecraft` | all three | `ae2:quartz_glass` |
| (empty list) | `ae2:quartz_glass` | `ae2:quartz_glass` |

`PreferredRecipesTest`, preference `botania` unless stated:
- `unlistedCraftingSlotLeadsWithTheFirstId`: crafting slot with alternatives oak, birch, acacia planks gives acacia, oak, birch. The same with an empty preference.
- `unlistedTagSlotLeadsWithTheFirstMember`: processing tag slot with stored oak planks x3 and members oak, birch, acacia gives acacia x3 and keeps the tag. The same with an empty preference.
- `unlistedListsOfOtherRecipesStayAsStored`: processing, stonecutting and smithing slots with the list oak, acacia return the same object, also with an empty preference.
- `anUnlistedProductDoesNotLead`: crafting slot acacia, birch, oak with product acacia planks gives birch first; with an empty preference acacia stays first and the object is the same.
- `aFreshToolAsResultIsNoCopy`: smithing recipe with result `new ItemStack(Items.IRON_SWORD)` (it carries `{Damage:0}`), a slot with gold ingot and diamond, preference `minecraft:diamond`: diamond leads.
- Existing `unlistedCandidatesAndAnAlreadyLeadingOneChangeNothing`: the second half now expects black stained glass because it is the smallest id, still the same object.

`AggregateInputSlotTest`: replace `withoutAListedMemberTheOrderStaysAlphabetical` by `theLeadingCandidateOfTheSlotIsFirstEvenWhenUnlisted`: leading warped planks with preference `botania` gives warped planks first, the rest by id.

`TagOrderTest`:
- `onlyTheBrokenForgeVersionsAreRandom`: `TagOrder.of` returns `DECLARED` for `47.1.25`, `47.1.35`, `47.2.6`, `47.4.20`, `48.0.1` and for unreadable text (`""`, `"dev"`), and `RANDOM` for `47.1.36`, `47.1.99`, `47.2.0`, `47.2.5`.
- `randomTagsFallBackToTheRegistryOrder`: with `TagOrder.RANDOM` and entry `minecraft`, `leading` and `order` give plain glass before black stained glass for both orders of the declared list. With `TagOrder.DECLARED` the declared order decides.

- [ ] **Step 2: Run them, expect compile errors for the new names, then failing assertions once empty versions exist**

Run: `./gradlew test --offline --tests '*IngredientPreferenceTest' --tests '*PreferredRecipesTest' --tests '*AggregateInputSlotTest' --tests '*TagOrderTest'`

- [ ] **Step 3: Implement the rule, the view and the tag order**

- `TagOrder` is a package-private enum `DECLARED, RANDOM` with `static TagOrder of(String forgeVersion)`, `static TagOrder current()` and `<T> Collection<T> stable(Collection<T> declared, Function<? super T, ResourceLocation> id)`. Forge 47.1.36 to 47.2.5 collect tags in a hash set ([issue 9774](https://github.com/MinecraftForge/MinecraftForge/issues/9774)), so the order of a tag differs after every start there. `RANDOM.stable` sorts by the numeric id in `BuiltInRegistries.ITEM` (plain glass before stained glass, oak before the other planks); that order is saved with the world. `current()` reads `FMLLoader.versionInfo()` once and falls back to `DECLARED` when it is null, as in unit tests.
- `IngredientPreference` keeps a `TagOrder` and passes `declared` through `stable` at the start of `leading` and `order`. `of(entries)` uses `TagOrder.current()`; a package-private `of(entries, tagOrder)` serves the tests.
- `PreferredRecipes` follows the table above. `resultCopiesInputs` treats a result whose NBT equals that of `new ItemStack(item)` as a result without data.
- `AggregateInputSlot.orderedMembers` always moves the leading candidate of the slot to the front when it is a member. Remove `IngredientPreference.prefers` if nothing uses it any more.
- `AggregatePatternLibrary.preferredRecipes` builds and caches the view for an empty preference too.

- [ ] **Step 4: Run the unit tests of step 2 again, expect all green**

- [ ] **Step 5: Write the failing GameTests in `CoreGameTests`**

- `unlistedIngredientIsTheSameOnScreenAndInThePattern`: AE2 recipe `ae2:network/parts/terminals` as a crafting recipe with four slots in this order: formation core, the list `ae2:monitor, ae2:semi_dark_monitor, ae2:dark_monitor`, logic processor, annihilation core; product `ae2:terminal`. For each preference the set of leading inputs of the only child equals the set of inputs of the tile, and it contains `ae2:dark_monitor` for `minecraft` and for the empty list, `ae2:monitor` for `ae2`. With `allowItemSubstitutions` off, the input of the panel accepts exactly this one item.
- `selectionScreenShowsTheUsedIngredient`: also compare the tile with `leadingInput` of the only child.
- `craftingPatternUsesTheIngredientTheScreenShows`: correct its comment. JEI scans keep the order of the recipe viewer, they do not sort.
- `catalogRefreshDropsRunningExpansionWithTheSameIds`: like `catalogRefreshDropsRunningExpansionOfOldCatalog`, but both catalogs use the same pattern ids, so the content hash stays equal. The finished children must use raw gold, and the callback of the first request must run.
- `mePackagingProviderUsesThePreferredIngredient` (profile with the PackagedAuto addons): add a second catalog whose only slot is `AggregateInputSlot.exact(acacia planks x5)`, as old catalogs store it. With `minecraft` the package uses oak planks, the first planks of the tag.

- [ ] **Step 6: Run the GameTests, expect these to fail with "another ingredient" or "recipes of the old one"**

- [ ] **Step 7: Implement the pattern side**

- `leadingItem` looks at the slot at `position` first, then at the other slots: the first slot with alternatives whose primary is in `accepted` decides. Compare by item only when the slot has a tag (tag members carry no NBT, a fresh tool in `accepted` carries `{Damage:0}`), otherwise with `AEItemKey.matches(ItemStack)`. Slots without alternatives are skipped, because old catalogs store no alternatives. If no slot decides, use `automatic` with all products of the recipe.
- `craftingGrid` passes the number of non-empty ingredients before this one as `position`.
- `PackagedCraftingAdapter.layout` still sorts and cuts `inputAlternatives`, because fingerprints depend on it. `RecipeLayout` also keeps the untouched candidates in declared order, and `specializedRecipeInfo` passes those to `leadingItem`.
- Expansions: `clearCaches` starts a new epoch. A running job of an older epoch is never joined and never cached; `tickServer` drops it and runs its callbacks, as it does today for an older recipe generation (every new generation calls `clearCaches`, so the epoch replaces that check).

- [ ] **Step 8: Update the comment of `ingredientPreference` in `AeAllPatternCommonConfig`**

It says: exact ids beat mod ids, then the earlier entry wins. If no entry matches or the list is empty, crafting recipes and item tags use the alphabetically first id, as before 0.2.11, and other recipes the first item they list.

- [ ] **Step 9: Run all unit tests and the GameTests of the minimal and the PackagedAuto profile, expect all green**

- [ ] **Step 10: Commit** as `fix(ingredients): show the ingredient the pattern uses when no entry matches`

---

### Task 2: Store the choices in the pattern

**Files:**
- Create: `MAIN/aggregate/rules/IngredientChoices.java`, `TEST/aggregate/rules/IngredientChoicesTest.java`
- Modify: `MAIN/aggregate/rules/AggregatePatternRules.java`
- Test: `TEST/aggregate/rules/AggregatePatternRulesTest.java`, `TEST/aggregate/rules/CompiledRulesTest.java`

**Interfaces:**
- Produces:

```java
/** The items a player picked as ingredients of one aggregate pattern. */
public record IngredientChoices(List<AEItemKey> everywhere, Map<String, List<AEItemKey>> byRecipe) {
    public static final int MAX_ITEMS = 256;
    public static final IngredientChoices EMPTY;
    public boolean isEmpty();
    /** Items picked for this recipe alone, latest first; empty when there are none. */
    public List<AEItemKey> forRecipe(String recipeId);
    /** Replaces the item of one ingredient; {@code accepted} tells which items it allows, null clears. */
    public IngredientChoices withRecipeChoice(String recipeId, @Nullable AEItemKey item, Predicate<AEItemKey> accepted);
    public IngredientChoices withPatternChoice(@Nullable AEItemKey item, Predicate<AEItemKey> accepted);
    public IngredientChoices reconciled(Collection<String> currentIds);
    /** The bare item when the key is that of a new stack, which can carry data such as {@code Damage: 0}. */
    public static AEItemKey plain(AEItemKey item);
}
```

- `AggregatePatternRules` gets the fifth component `IngredientChoices ingredients` and `AggregatePatternRules withIngredients(IngredientChoices)`. The constructors with three and four arguments stay and mean "no choices".

**Rules:**
- Both `with...Choice` methods first remove every item of that list that `accepted` allows, then put `plain(item)` in front. They return `this` when the list does not change. A recipe without items has no entry.
- A list keeps the first `MAX_ITEMS` items. Lists and maps are immutable copies that keep their order, and recipe ids pass the same check as in the other maps of the rules.
- `plain` compares the whole key with `AEItemKey.of(new ItemStack(item))`, because some mods also give every new stack Forge capabilities.
- Two optional fields next to the existing ones, written only when not empty: `ingredients`, a list of `AEItemKey.toTag()`, and `recipe_ingredients`, a list of `{id, items}`. Use `StrictFields.optional`.
- `AEItemKey.fromTag` returns null for an item that does not exist. Skip such items, and drop a recipe entry that has none left.
- Every method of `AggregatePatternRules` that builds a new instance keeps the choices. `reconciled` drops the choices of missing recipes and keeps the pattern-wide list. `isEmpty()` counts the choices. `hasRulesOrOptions()` and `CompiledRules.stableHash()` do not: they end up in the id of every recipe of the pattern.

- [ ] **Step 1: Write the failing tests**

`IngredientChoicesTest`, `planks` accepts oak, birch and spruce planks:

| Test | Start | Action | Expected |
| --- | --- | --- | --- |
| `aPickReplacesTheItemOfTheSameIngredient` | everywhere oak planks, glass | pattern pick birch planks, `planks` | birch planks, glass |
| `clearingRemovesEveryItemOfTheIngredient` | everywhere oak planks, glass, birch planks | pattern pick null, `planks` | glass |
| `recipesHaveTheirOwnItems` | empty | recipe `a` pick birch planks | `forRecipe("a")` is birch planks, `forRecipe("b")` and everywhere are empty |
| `theLastClearedItemLeavesNothingBehind` | recipe `a` birch planks | recipe `a` pick null, `planks` | equals `EMPTY` |
| `anUnchangedPickReturnsTheSameObject` | everywhere birch planks | pattern pick birch planks, `planks` | same object |
| `aFreshToolIsStoredWithoutData` | empty | pattern pick `AEItemKey.of(new ItemStack(Items.IRON_PICKAXE))` | `AEItemKey.of(Items.IRON_PICKAXE)`; a pickaxe with damage 5 keeps its data |
| `theOldestItemsLeaveAtTheLimit` | empty | 257 pattern picks of different items, each accepting only itself | 256 items, the last pick first, the first pick gone |

`AggregatePatternRulesTest`:
- `ingredientChoicesRoundTrip`: choices for the pattern and for two recipes, one item with a text tag (a potion, because JSON does not keep number types), through `NbtOps` and `JsonOps`.
- `oldRulesHaveNoIngredientFields`: rules without choices encode to a tag without the two fields, and a tag without them decodes to `IngredientChoices.EMPTY`.
- `itemsOfRemovedModsAreSkipped`: `removedmod:planks` next to birch planks in both fields; only birch planks remain, a recipe with nothing else disappears, and the manual states of the same tag are still there.
- `everyEditKeepsTheIngredients`: `withManual`, `withoutManual`, `withoutAllManual`, `withRuleAdded`, `withRuleReplaced`, `withRuleRemoved`, `withRuleMoved` and `withRecipeOptions`.
- `reconcileDropsTheIngredientsOfMissingRecipes`: the pattern-wide list stays; the same object comes back when nothing is missing.
- `ingredientsAreContentButNoRules`: `isEmpty()` is false, `hasRulesOrOptions()` is false.

`CompiledRulesTest`: `stableHashIgnoresIngredients`.

- [ ] **Step 2: Run them, expect failures because the class is missing or does nothing**

Run: `./gradlew test --offline --tests '*IngredientChoicesTest' --tests '*AggregatePatternRulesTest' --tests '*CompiledRulesTest'`

- [ ] **Step 3: Implement**

- [ ] **Step 4: Run the tests of step 2 and then all unit tests, expect all green**

- [ ] **Step 5: Commit** as `feat(ingredients): store ingredient choices in the pattern`

---

### Task 3: Patterns use the chosen ingredient

**Files:**
- Modify: `MAIN/aggregate/AggregateInputSlot.java`, `MAIN/aggregate/PreferredRecipes.java`, `MAIN/aggregate/AggregatePatternLibrary.java`, `MAIN/aggregate/AggregatePatternExpander.java`, `MAIN/aggregate/AggregatePatternSelectionMenu.java` (`catalog()` only), `MAIN/machine/PackagedCraftingAdapter.java`
- Test: `TEST/aggregate/PreferredRecipesTest.java`, `TEST/aggregate/AggregateInputSlotTest.java`, `MAIN/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `IngredientChoices` and `AggregatePatternRules.ingredients()` from task 2, the view and `leadingItem` from task 1.
- Produces:
  - `AggregateInputSlot` with a fourth component `boolean chosen`: the player picked the primary. The constructors with two and three arguments mean false. It is not part of `CODEC` and `STREAM_CODEC`; `withViewerCatalyst` keeps it.
  - `AggregateInputSlot onlyChosen()`: a chosen slot reduced to its primary, without tag; any other slot unchanged.
  - `static List<AEItemKey> PreferredRecipes.choosable(AggregateRecipe recipe, int slot, Function<ResourceLocation, List<Item>> tagMembers)`: the items a player may pick, as `IngredientChoices.plain` keys without repeats, in the order of the view, without products, at most `AggregateInputSlot.configuredAlternativeLimit()`. Empty when there are fewer than two, when an alternative is not an item, and for the ingredients the view never changes (results that copy input data, a processing slot whose primary is a product).
  - `static List<AggregateRecipe> PreferredRecipes.withChoices(List<AggregateRecipe> view, IngredientChoices choices, Function<ResourceLocation, List<Item>> tagMembers)`
  - `Optional<List<AggregateRecipe>> AggregatePatternLibrary.preferredRecipes(MinecraftServer server, UUID libraryId, IngredientChoices choices)`. The method without choices stays and returns the automatic view.

**Rules:**
- An ingredient takes the first item of `forRecipe(patternId)` that is `choosable`, else the first item of `everywhere` that is, else it stays as in the view. Compare `IngredientChoices.plain` on both sides.
- The chosen alternative moves to the front and keeps its amount; the others keep their order. A tag slot stores the chosen item with the amount of the slot and keeps its tag. Such slots have `chosen = true`, also when the item already led.
- Recipes without a matching choice are the same objects as in the view.
- A catalog has up to 13,000 recipes with 550,000 candidates. Look candidates up in a hash map from item to rank and do not build lists for slots without a match. Without pattern-wide items, only recipes with an own entry are touched.
- The library keeps the last 32 results per cached view (synchronized, least recently used leaves). They disappear with the view. Empty choices return the view itself.
- `resolveContext` loads the rules with the ids of the automatic view and then asks for the recipes with the choices. `CacheKey` gets the choices. The suffix of the virtual id does not.
- Picking the item that already leads gives the same definition as before, so running jobs keep their pattern. Only a machine recipe with substitution off gets a new one, because it accepts fewer items then.
- `configuredProcessingInputs`: with `allowItemSubstitutions` off, apply `onlyChosen` after the input filters and before splitting, tag resolution and swapping.
- `PackagedCraftingAdapter.packageRecipeInfos` reads the choices with `ModDataComponents.getAggregatePatternRules` (null means none), without writing to the item.

- [ ] **Step 1: Write the failing unit tests**

`PreferredRecipesTest`:
- `theRecipeChoiceBeatsThePatternChoice`: list slot oak, birch, spruce; everywhere spruce, recipe `a` birch: recipe `a` leads with birch, recipe `b` with spruce, both `chosen`; a recipe with a glass slot is the same object.
- `aTagSlotTakesTheChosenMember`: keeps tag, amount and `viewerCatalyst`.
- `productsAndUnknownItemsAreNeverChosen`: a choice that is the product, and one the slot does not accept, leave the same object.
- `recordedAndCopiedIngredientsHaveNoChoice`: `choosable` is empty for a trim recipe with several additions and for a processing slot whose primary is an output.
- `choosableItemsKeepTheOrderAndSkipProducts`, `aSingleCandidateIsNoChoice`, `fluidsAreNoChoice`.
- `aFreshToolMatchesTheSameToolFromATag`: the list holds `new ItemStack(Items.IRON_PICKAXE)`, the choice is `AEItemKey.of(Items.IRON_PICKAXE)`.

`AggregateInputSlotTest`: `onlyAChosenSlotIsNarrowed`; `theChoiceIsNotSaved` (encode and decode with `CODEC` gives `chosen = false`).

- [ ] **Step 2: Run them, expect failures**

- [ ] **Step 3: Implement the slot, the view and the library**

- [ ] **Step 4: Write the failing GameTests** (preference `minecraft` through `withPreference`)

- `chosenIngredientChangesOnlyItsRecipe`: chest and barrel recipes in one pattern; own choice birch planks for the chest: the chest child leads with birch, the barrel child has the same definition as before, the chest child another one.
- `patternChoiceReachesEveryRecipeThatAcceptsIt`: pattern-wide birch planks: chest (crafting) and the planks machine recipe lead with birch; an own choice of spruce for the chest wins there; removing the choices gives the first definitions back.
- `choosingTheLeadingItemKeepsTheDefinition`: pattern-wide oak planks, which lead anyway: chest and planks machine recipe keep the definitions they have without a choice. With substitution off the machine recipe gets another one.
- `withoutSubstitutionOnlyTheChoiceIsUsed`: `allowItemSubstitutions` off. Chest and machine recipe with a choice accept birch planks and reject oak planks (`IInput.isValid`); a machine recipe without a choice still accepts both. With substitution on, birch is first and oak is accepted.
- `patternsOfOneCatalogChooseSeparately`: two items with the same reference, one with a choice.
- `aChoiceTheRecipeNoLongerAcceptsIsIgnored`: own choice stone for the chest: same definition as without a choice.
- `choicesSurviveSavingTheItem`: `ItemStack.of(stack.save(new CompoundTag()))` publishes the same children.
- `selectionScreenShowsTheChosenIngredient`: the tile of `filterSelectionMenu` and a search for `birch` in the inputs follow the choice.
- `mePackagingProviderUsesTheChosenIngredient` (PackagedAuto profile): next to the existing packaging test, with an own choice.

- [ ] **Step 5: Run them, expect failures; implement the readers; run the minimal and the PackagedAuto profile and all unit tests, expect all green**

- [ ] **Step 6: Commit** as `feat(ingredients): let the chosen ingredient lead the pattern`

---

### Task 4: Menu and network

**Files:**
- Create: `MAIN/aggregate/IngredientRow.java`, `MAIN/network/AggregateIngredientsRequestPayload.java`, `MAIN/network/AggregateIngredientRowPayload.java`, `MAIN/network/AggregateIngredientChoicePayload.java`, `TEST/aggregate/IngredientRowTest.java`, `TEST/network/AggregateIngredientPayloadsTest.java`
- Modify: `MAIN/aggregate/AggregatePatternSelectionMenu.java`, `MAIN/network/BindingNetwork.java`, `MAIN/network/AggregateSearchResultPayload.java`, `MAIN/client/ClientNetworkHandlers.java`
- Test: `MAIN/gametest/CoreGameTests.java`

**Interfaces:**
- Consumes: `PreferredRecipes.choosable`, `AggregatePatternLibrary.preferredRecipes(server, id)`, `IngredientChoices`.
- Produces:

```java
/** One ingredient in the recipe window. Slots that accept the same items form one row. */
public record IngredientRow(
        int slot,                          // first input slot of the row
        GenericStack automatic,            // what leads without a choice, a plain key; the amount is the sum of all slots
        List<AEItemKey> candidates,        // empty when there is nothing to choose
        @Nullable AEItemKey recipeChoice,  // current own choice of the recipe
        @Nullable AEItemKey patternChoice) {
    public static final int MAX_ROWS = 30;
    public enum Source { RECIPE, PATTERN, AUTOMATIC }
    public boolean choosable();
    public AEKey shown();                  // own choice, else the choice of the pattern, else automatic
    public Source source();
    public IngredientRow choose(AEItemKey item, boolean wholePattern);
    public IngredientRow clear(boolean wholePattern);
}
```

  - `AggregateIngredientsRequestPayload(UUID requestId, String patternId)`, client to server.
  - `AggregateIngredientRowPayload(UUID requestId, int index, int count, @Nullable IngredientRow row)`, server to client, one packet per row; `count` 0 with a null row means that the recipe is unknown.
  - `AggregateIngredientChoicePayload(String patternId, List<Change> changes)` with `Change(int slot, @Nullable AEItemKey recipeChoice, @Nullable AEItemKey patternChoice)`, client to server, 1 to `MAX_ROWS` changes.
  - Menu, server side: `List<IngredientRow> ingredientRows(String patternId)`, `void sendIngredients(ServerPlayer, UUID requestId, String patternId)`, `void setIngredients(ServerPlayer, String patternId, List<Change> changes)`.
  - Menu, client side: `void receiveIngredient(UUID requestId, int index, int count, @Nullable IngredientRow row)`, `@Nullable List<IngredientRow> ingredients(UUID requestId)` (null until every row of that request has arrived).
  - `TileState` with a last component `boolean ownIngredients`: the recipe has own choices that apply.

**Rules:**
- `choose(item, true)` sets the choice of the pattern and removes the own one; `choose(item, false)` sets only the own one. `clear(true)` removes both, `clear(false)` only the own one.
- Rows follow the order of the slots. If there are more than `MAX_ROWS`, choosable rows come first and the rest is cut. Rows are grouped by the set of accepted items; slots without a choice are grouped by their leading key.
- `setIngredients` works on the rows it computes itself. A change for an unknown slot or with an item outside the candidates is ignored; the other changes still count. `patternChoice` touches the pattern-wide list only when it differs from the current one of that row. All changes go through one `applyRules`.
- The menu writes only to the pattern it was opened with. `applyRules` drops the edit when the held item belongs to another catalog, or when its stored rules (none counts as `EMPTY`) are not the ones the menu holds, both reconciled with the current catalog. This also protects the edits that exist today; without it, a pattern that was swapped into the hand would get all rules of the other one. A rescan while the window is open reconciles only the item, so comparing the plain values would block every later click.
- Follow `AggregateRecipeOptionsPayload` for decoding: client requests decode to null when malformed. Items use `AEItemKey.writeToPacket` and `fromPacket`.
- `PROTOCOL` becomes `"6"`; the new payloads are registered after the existing ones.

- [ ] **Step 1: Write the failing unit tests**

- `IngredientRowTest`: the four transitions above with `shown` and `source` after each; `clear(false)` shows the choice of the pattern again; a row without candidates is not choosable.
- `AggregateIngredientPayloadsTest`: round trips of the request and the choice payload, null choices included; blank id, no changes, 31 changes, a negative slot and a cut-off buffer decode to null.

- [ ] **Step 2: Run them, expect failures; implement `IngredientRow` and the payloads; run again, expect green**

- [ ] **Step 3: Write the failing GameTests**

- `recipeWindowListsTheIngredients`: a piston-like crafting recipe (three slots of planks, redstone): two rows, planks with amount 3, all planks as candidates and oak leading; redstone without candidates. An unknown id gives no rows.
- `ingredientRowsSurviveTheNetwork`: encode and decode `AggregateIngredientRowPayload` with a fluid row, a row with 1,024 candidates (below 32 KiB) and the empty answer.
- `choosingInTheMenuChangesTileAndPattern`: `setIngredients` with an own choice: the tile leads with it and has `ownIngredients`, the child of the held item uses it, the rows report `RECIPE`. Then `clear(false)`: the tile has no mark and the rules of the item are gone.
- `choosingForTheWholePatternReachesOtherRecipes`: the second recipe shows `PATTERN`, its tile has no mark.
- `invalidIngredientChangesAreIgnored`: an item that is no candidate, the product, slot 99, an unknown recipe id: the item stack is unchanged. One valid change next to an invalid one is applied.
- `aRescanKeepsTheOpenMenuUsable`: the pattern has a manual state for a recipe that the catalog loses while the menu is open (`library.replace`, `clearCaches`, one expansion of the held item): a tile click afterwards still changes the item.
- `aMenuWithoutItsPatternChangesNothing`: before `setIngredients` and before a tile click, the pattern in the hand is replaced by a pattern of another catalog, and in a second round by a pattern of the same catalog that has its own rules: the new pattern stays unchanged both times.
- `searchPagesCarryTheIngredientMark`: `AggregateSearchResultPayload` round trip with `ownIngredients`.

- [ ] **Step 4: Run them, expect failures; implement menu, handlers and registration; run all unit tests and the minimal profile, expect all green**

- [ ] **Step 5: Commit** as `feat(ingredients): choose ingredients through the pattern menu`

---

### Task 5: Screens

**Files:**
- Create: `MAIN/client/IngredientSlotButton.java`, `MAIN/client/IngredientPickerScreen.java`, `MAIN/client/IngredientMenuClientTest.java`
- Modify: `MAIN/client/RuleEditorScreen.java`, `MAIN/client/AggregatePatternSelectionScreen.java`, `MAIN/client/ClientEvents.java`, `src/main/resources/assets/aeallpattern/lang/{en_us,de_de,zh_cn}.json`, `.github/workflows/build.yml` (upload `production-client/screenshots/**`)
- Test: `TEST/registry/LangFilesTest.java` (exists), the production client job

**Interfaces:**
- Consumes: everything task 4 produces.
- Produces: the finished feature.

**Recipe window** (`RuleEditorScreen` in recipe mode):
- Sends one request when it opens, not again after a resize. Until the rows are there, the line shows `…`.
- Label "Ingredients" at y 24, then slots of 18 pixels with a pitch of 20, 15 per line, at most two lines. The options and buttons move down by the height of this block. Everything fits into 240 pixels, also with two lines.
- A slot draws `AEKeyRendering.drawInGui` and the amount as text (`AEKey.formatAmount` with `AmountFormat.SLOT`; nothing for 1). A choosable slot has the frame colour `0xFF2F929D` and a small arrow, other slots have `0xFF777789`.
- Tooltip: the lines of `AEKeyRendering.getTooltip`, then for choosable slots where the item comes from (`from_recipe`, `from_pattern`, `automatic`) and `choose`.
- Changes stay in the window. "Save" sends the options if they changed and the changed rows if there are any, "Reset" sets the options to default and every row to its state from the server without the own choice, "Cancel" and Escape discard.

**Picker** (`IngredientPickerScreen`, opened with a row and a callback that receives the new row):
- Panel of 212 x 216 pixels in the style of the recipe window: title, search box, grid of 10 columns and 6 rows of 18 pixels with the scroll bar and wheel rules of `SelectionGridScroll`, then the two scopes (`AggregateSearchModeButton`), then "Automatic" and "Cancel".
- The search uses `AggregatePatternSearch.SearchQuery` with one `cachingNameLookup()` per screen, so `@mod` and tags work as in the main search. No hit shows `gui.aeallpattern.aggregate_selection.search_no_results`.
- The scope starts at "whole pattern" when the row's source is `PATTERN`, else at "this recipe". The shown item is marked with the frame and fill of a selected tile.
- A left click on an item calls the callback with `row.choose(item, wholePattern)` and returns to the recipe window; "Automatic" does the same with `row.clear(wholePattern)`. Escape and "Cancel" return without a change.
- Items show their tooltip. The search box has the focus when the screen opens.

**Tile:** the corner mark for own options also appears for `ownIngredients`, and the tooltip gets the line `own_ingredients`. The last line of every tile tooltip is `open_recipe` in dark grey, because nothing else in the game says that a right-click opens the window.

**Count at the bottom of the recipes tab:** when `selected_count` does not fit, show only the numbers (`2 / 2`). At 426 x 240 GUI pixels the German text is cut to "Ausgewählt 2 /", which reads like a wrong number.

**Texts**, prefix `gui.aeallpattern.aggregate_rules.`:

| Key | English | German | Chinese |
| --- | --- | --- | --- |
| `editor.ingredients` | Ingredients | Zutaten | 原料 |
| `editor.ingredient.choose` | Click to choose another item | Klicken, um einen anderen Gegenstand zu wählen | 点击选择其他物品 |
| `editor.ingredient.from_recipe` | Chosen for this recipe | Für dieses Rezept gewählt | 为此配方选择 |
| `editor.ingredient.from_pattern` | Chosen for the whole pattern | Für das ganze Muster gewählt | 为整张样板选择 |
| `editor.ingredient.automatic` | Automatic | Automatisch | 自动 |
| `editor.ingredient.automatic.tooltip` | Removes the choice. The server's list then decides which item leads. | Entfernt die Wahl. Dann entscheidet die Liste des Servers, welcher Gegenstand vorne steht. | 清除选择，之后由服务端列表决定首选物品。 |
| `editor.ingredient.title` | Choose ingredient | Zutat wählen | 选择原料 |
| `editor.ingredient.search_hint` | Search items… | Gegenstände suchen… | 搜索物品… |
| `editor.ingredient.scope_recipe` | This recipe | Dieses Rezept | 此配方 |
| `editor.ingredient.scope_recipe.tooltip` | Changes only this recipe | Ändert nur dieses Rezept | 仅更改此配方 |
| `editor.ingredient.scope_pattern` | Whole pattern | Ganzes Muster | 整张样板 |
| `editor.ingredient.scope_pattern.tooltip` | Changes every recipe of this pattern that accepts the item and has no choice of its own | Ändert jedes Rezept dieses Musters, das den Gegenstand annimmt und keine eigene Wahl hat | 更改此样板中所有接受该物品且没有单独选择的配方 |
| `own_ingredients` | Own ingredient choice | Eigene Zutatenwahl | 已自选原料 |
| `open_recipe` | Right-click: ingredients and options | Rechtsklick: Zutaten und Optionen | 右键：原料与选项 |

The existing German text of `editor.reset_recipe` becomes "Zurücksetzen": "Auf Standard zurücksetzen" does not fit the button.

- [ ] **Step 1: Write the client test**

`IngredientMenuClientTest.tick(Minecraft)` runs in the screen smoke test after `ProductionScreenSmokeTest` (`ClientEvents.runClientSmokeTest`), with the real client and its integrated server. It gives the player a pattern with a chest and a barrel recipe, opens the management screen through the item, switches to the recipes, right-clicks the chest tile, waits for the rows, opens the planks, searches `birch`, clicks the item, saves, and waits until the tile leads with birch planks. Then it checks on the server that the held item publishes a chest pattern that leads with birch planks and an unchanged barrel pattern. It clicks through `mouseClicked` and `keyPressed` at real positions and takes the screenshots `aap-recipe-window.png`, `aap-ingredient-picker.png` and `aap-ingredient-tile.png`. It ends with `INGREDIENT_MENU_CLIENT_TEST_PASSED`, or with an exception after 1,200 ticks.

- [ ] **Step 2: Build the screens and texts**

- [ ] **Step 3: Run the unit tests (`LangFilesTest` checks that all languages have the same keys) and compile, expect green**

- [ ] **Step 4: The controller runs the client test and looks at the screenshots in English and German**

- [ ] **Step 5: Commit** as `feat(ingredients): add the ingredient picker to the recipe window`

---

### Task 6: Documentation and version

**Files:** `CHANGELOG.md`, `README.md`, `gradle.properties` (`mod_version=0.2.11-beta.2`), `docs/product/{limitations,support-matrix,feature-ideas}.md`, `docs/operations/troubleshooting.md`, `docs/architecture/performance-and-cache.md`, the guide page `aggregate_patterns.md` in three languages, the tooltip `gui.aeallpattern.aggregate_config.allow_item_substitutions.tooltip` in three languages.

- [ ] **Step 1:** Changelog: the menu, protocol 6, screen and pattern now agree on unlisted ingredients, replaced catalogs, random tags on Forge 47.1.36 to 47.2.5.
- [ ] **Step 2:** Limitations: remove "not per pattern or recipe"; add running jobs, the older-version note, and that machine recipes without a choice ignore the substitution option.
- [ ] **Step 3:** Guide and README: how to open the window, the three levels, what substitution does.
- [ ] **Step 4:** `python tools/check_docs.py`, expect `Documentation check passed`.
- [ ] **Step 5: Commit** as `docs(ingredients): describe the ingredient menu`
