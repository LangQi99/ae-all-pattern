package io.github.langqi99.aeallpattern.aggregate;
import io.github.langqi99.aeallpattern.network.BindingNetwork;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.aggregate.filter.ExclusionReason;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterResult;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRulesStore;
import io.github.langqi99.aeallpattern.aggregate.rules.CompiledRules;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import io.github.langqi99.aeallpattern.aggregate.rules.ManualState;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleEvaluator;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import io.github.langqi99.aeallpattern.network.AggregateIngredientChoicePayload.Change;
import io.github.langqi99.aeallpattern.network.AggregateIngredientRowPayload;
import io.github.langqi99.aeallpattern.network.AggregateRuleEditPayload;
import io.github.langqi99.aeallpattern.network.AggregateRulePreviewResultPayload;
import io.github.langqi99.aeallpattern.network.AggregateRulesSyncPayload;
import io.github.langqi99.aeallpattern.network.AggregateSearchResultPayload;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import io.github.langqi99.aeallpattern.registry.ModMenus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Server-authoritative pattern picker for one held aggregate pattern. The server owns the rules,
 * manual tile states and per-recipe options; the client keeps an optimistic copy of the visible
 * tiles so clicks feel instant, exactly like the option menu.
 */
public final class AggregatePatternSelectionMenu extends AbstractContainerMenu {
    /** Tile index of {@link #clickTile} that resets the manual states of the current view. */
    public static final int RESET_MANUAL = -1;
    /** clickMenuButton only carries option toggles; tile clicks travel as their own payload. */
    private static final int OPTION_BUTTON_BASE = -100;
    private static final int OPTION_FLAG_MASK = (1 << AggregatePatternOptions.FLAG_BITS) - 1;

    /** The default logical page is 1024; transport splits it into smaller safe packets. */
    public static final int DEFAULT_UI_PAGE_SIZE = 1024;
    public static final int MAX_SYNCED_ENTRIES = 16384;

    private static final int MAX_STACKS_PER_LIST = 81;

    private final Inventory inventory;
    @Nullable
    private final InteractionHand hand;
    /** Catalog of the pattern the menu was opened with; the hand may hold another one later. */
    @Nullable
    private final UUID libraryId;
    private List<Entry> entries;
    private List<TileState> tileStates;
    /** Server: the authoritative rules. Client: only the rule list from the last rules sync. */
    private AggregatePatternRules rules;
    /** Client: catalog match count per rule from the last rules sync. */
    private List<Integer> ruleMatchCounts = List.of();
    /** Client: a rule row edit was sent and its rules sync has not arrived, so row indices may be stale. */
    private boolean ruleEditPending;
    @Nullable
    private UUID previewRequestId;
    private int previewCount = -1;
    /** Client: the recipe window request whose rows are arriving, and the rows so far. */
    @Nullable
    private UUID ingredientRequestId;
    private IngredientRow[] receivedRows = new IngredientRow[0];
    private Consumer<AggregateSearchResultPayload> searchResultReceiver = payload -> { };
    private boolean filteredView;
    private String currentSearchText = "";
    private AggregateSearchMode currentSearchMode = AggregateSearchMode.OUTPUTS;
    private int totalEntryCount;
    private int selectedEntryCount;
    private int optionFlags;
    private final RecipeFilterCounters filterCounters = new RecipeFilterCounters();
    /** A completion callback is registered for the filter analysis; avoids stacking callbacks. */
    private boolean filterRefreshPending;
    private boolean closed;
    /** Last search sent to the client, re-issued when the exclusion marks of its entries change. */
    @Nullable
    private SearchRequest lastSearch;

    private record SearchRequest(String text, AggregateSearchMode mode, int pageIndex, UUID requestId) {
    }

    /** Client-side summary of one child pattern inside the aggregate; {@code excludedBy} is null when kept. */
    public record Entry(String patternId, List<GenericStack> inputs, List<GenericStack> outputs,
            @Nullable ExclusionReason excludedBy) {
        public Entry(String patternId, List<GenericStack> inputs, List<GenericStack> outputs) {
            this(patternId, inputs, outputs, null);
        }

        public Entry {
            patternId = patternId == null ? "" : patternId;
            inputs = List.copyOf(inputs == null ? List.of() : inputs);
            outputs = List.copyOf(outputs == null ? List.of() : outputs);
        }
    }

    /**
     * Rule outcome of one visible tile: whether the recipe is published, its manual state, what
     * decided it ({@code ruleIndex} is -1 unless {@code decider == RULE}), its own options, and the
     * first exclude rule matching it regardless of its manual state ({@code excludingRule}, -1 when
     * the rules alone publish it), which lets the client predict the next tile click.
     * {@code ownIngredients} is set when the recipe has own ingredient choices that apply.
     */
    public record TileState(boolean published, ManualState manual, RuleEvaluator.Decider decider, int ruleIndex,
            OptionOverrides recipeOptions, int excludingRule, boolean ownIngredients) {
        public TileState {
            if (manual == null || decider == null) {
                throw new IllegalArgumentException("tile state needs a manual state and a decider");
            }
            recipeOptions = recipeOptions == null ? OptionOverrides.NONE : recipeOptions;
            excludingRule = Math.max(-1, excludingRule);
        }

        /** Rebuilds a tile state whose decider is implied by the manual state and rule index. */
        public static TileState of(boolean published, ManualState manual, int ruleIndex, OptionOverrides recipeOptions) {
            int excludingRule = manual == ManualState.FOLLOW && !published ? ruleIndex : -1;
            return of(published, manual, ruleIndex, recipeOptions, excludingRule, false);
        }

        public static TileState of(boolean published, ManualState manual, int ruleIndex, OptionOverrides recipeOptions,
                int excludingRule, boolean ownIngredients) {
            RuleEvaluator.Decider decider = manual != ManualState.FOLLOW
                    ? RuleEvaluator.Decider.MANUAL
                    : ruleIndex >= 0 ? RuleEvaluator.Decider.RULE : RuleEvaluator.Decider.NONE;
            return new TileState(published, manual, decider, decider == RuleEvaluator.Decider.RULE ? ruleIndex : -1,
                    recipeOptions, excludingRule, ownIngredients);
        }

        /** Whether the rules alone, ignoring the manual state, publish the recipe. */
        public boolean rulesPublish() {
            return excludingRule < 0;
        }

        /**
         * The state after one tile click, as the server's cycledManual decides it: FOLLOW
         * becomes the forced opposite of the rules, a forced state the rules disagree with returns
         * to FOLLOW, and one they agree with flips. Publication always flips.
         */
        public TileState clicked() {
            boolean nowPublished = !published;
            if (manual != ManualState.FOLLOW && (manual == ManualState.FORCED_ON) != rulesPublish()) {
                return new TileState(nowPublished, ManualState.FOLLOW,
                        nowPublished ? RuleEvaluator.Decider.NONE : RuleEvaluator.Decider.RULE,
                        nowPublished ? -1 : excludingRule, recipeOptions, excludingRule, ownIngredients);
            }
            return new TileState(nowPublished, nowPublished ? ManualState.FORCED_ON : ManualState.FORCED_OFF,
                    RuleEvaluator.Decider.MANUAL, -1, recipeOptions, excludingRule, ownIngredients);
        }
    }

    public AggregatePatternSelectionMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        // Forge 1.20.1 caps the extra open-screen buffer. Recipe entries and the full
        // rules can both grow beyond that cap, so the opening packet only identifies
        // the held item. The screen immediately requests its first bounded result page.
        this(id, inventory, data.readEnum(InteractionHand.class), List.of(), AggregatePatternRules.EMPTY);
    }

    public AggregatePatternSelectionMenu(
            int id,
            Inventory inventory,
            @Nullable InteractionHand hand,
            List<Entry> entries,
            AggregatePatternRules rules) {
        super(ModMenus.AGGREGATE_PATTERN_SELECTION.get(), id);
        this.inventory = inventory;
        this.hand = hand;
        AggregatePatternRef ref = ModDataComponents.getAggregatePattern(stack());
        this.libraryId = ref == null ? null : ref.libraryId();
        this.entries = List.copyOf(entries);
        this.rules = rules == null ? AggregatePatternRules.EMPTY : rules;
        optionFlags = currentOptions().flags();
        this.tileStates = computeTileStates(this.entries, catalogById());
        this.totalEntryCount = this.entries.size();
        this.selectedEntryCount = (int) this.tileStates.stream().filter(TileState::published).count();
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return IntDataSlots.low(
                        inventory.player.level().isClientSide() ? optionFlags : currentOptions().flags());
            }

            @Override
            public void set(int value) {
                optionFlags = IntDataSlots.join(value, IntDataSlots.high(optionFlags)) & OPTION_FLAG_MASK;
            }
        });
        // Upper half of the option flags; values travel as shorts, so one slot cannot hold all bits.
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return IntDataSlots.high(
                        inventory.player.level().isClientSide() ? optionFlags : currentOptions().flags());
            }

            @Override
            public void set(int value) {
                optionFlags = IntDataSlots.join(IntDataSlots.low(optionFlags), value) & OPTION_FLAG_MASK;
            }
        });
        filterCounters.slots().forEach(this::addDataSlot);
        refreshFilterCounters();
    }

    public RecipeFilterCounters filterCounters() {
        return filterCounters;
    }

    /**
     * Server side: the held pattern's filter analysis without blocking, or {@code null} while it is
     * not ready; {@link #onFilterReady} then runs once the scheduled expansion completes.
     */
    @Nullable
    private RecipeSetFilterResult currentFilterResult() {
        ItemStack stack = stack();
        if (!isSelectable(stack)) {
            return RecipeSetFilterResult.EMPTY;
        }
        RecipeSetFilterResult result = AggregatePatternExpander.cachedFilterResult(
                stack, inventory.player.level(), filterRefreshPending ? null : this::onFilterReady);
        if (result == null) {
            filterRefreshPending = true;
        }
        return result;
    }

    /** Server side: recomputes the synced counters; previous values stay while the analysis is not ready. */
    private void refreshFilterCounters() {
        if (inventory.player.level().isClientSide()) {
            return;
        }
        RecipeSetFilterResult result = currentFilterResult();
        if (result != null) {
            filterCounters.update(result);
        }
    }

    /**
     * Server side, after rules or options changed or the analysis arrived: refreshes the counters
     * and re-issues the last search when the exclusion marks of its entries changed.
     *
     * @return whether the last search was re-issued
     */
    private boolean refreshFilterState() {
        if (inventory.player.level().isClientSide()) {
            return false;
        }
        RecipeSetFilterResult result = currentFilterResult();
        if (result == null) {
            return false;
        }
        filterCounters.update(result);
        if (lastSearch != null && inventory.player instanceof ServerPlayer player
                && entries.stream().anyMatch(entry -> entry.excludedBy() != result.reason(entry.patternId()))) {
            reissueLastSearch(player);
            return true;
        }
        return false;
    }

    private void onFilterReady() {
        filterRefreshPending = false;
        if (!closed) {
            refreshFilterState();
        }
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        closed = true;
    }

    public static int optionButtonId(int optionIndex) {
        return OPTION_BUTTON_BASE - optionIndex;
    }

    public AggregatePatternOptions getOptions() {
        return AggregatePatternOptions.fromFlags(optionFlags);
    }

    public static List<Entry> entriesFromRecipes(List<AggregateRecipe> recipes) {
        return entriesFromRecipes(recipes, 0);
    }

    public static List<Entry> entriesFromRecipes(List<AggregateRecipe> recipes, int pageIndex) {
        return entriesFromRecipes(recipes, pageIndex, RecipeSetFilterResult.EMPTY);
    }

    public static List<Entry> entriesFromRecipes(
            List<AggregateRecipe> recipes, int pageIndex, RecipeSetFilterResult filter) {
        int pageSize = uiPageSize();
        int from = (int) Math.min(recipes.size(), (long) Math.max(0, pageIndex) * pageSize);
        int to = Math.min(recipes.size(), from + pageSize);
        List<Entry> entries = new ArrayList<>(to - from);
        for (AggregateRecipe recipe : recipes.subList(from, to)) {
            entries.add(new Entry(
                    recipe.patternId(),
                    recipe.inputs().stream().limit(MAX_STACKS_PER_LIST).toList(),
                    recipe.outputs().stream().limit(MAX_STACKS_PER_LIST).toList(),
                    filter.reason(recipe.patternId())));
        }
        return List.copyOf(entries);
    }

    public static int pageCount(int entryCount) {
        int pageSize = uiPageSize();
        return Math.max(1, (Math.max(0, entryCount) + pageSize - 1) / pageSize);
    }

    public static int uiPageSize() {
        return Math.min(MAX_SYNCED_ENTRIES, AeAllPatternCommonConfig.SELECTION_DISPLAY_LIMIT.get());
    }

    public List<Entry> entries() {
        return entries;
    }

    /** Client-side replacement of the visible entries after a search result arrives. */
    public void updateEntries(
            List<Entry> entries,
            List<TileState> tileStates,
            boolean filteredView,
            int totalEntryCount,
            int selectedEntryCount) {
        this.entries = List.copyOf(entries);
        this.tileStates = List.copyOf(tileStates);
        this.filteredView = filteredView;
        this.totalEntryCount = Math.max(0, totalEntryCount);
        this.selectedEntryCount = io.github.langqi99.aeallpattern.util.CompatMath.clamp(selectedEntryCount, 0, this.totalEntryCount);
    }

    /** Client side: names the receiver of search results, which has to get them behind another window too. */
    public void setSearchResultReceiver(Consumer<AggregateSearchResultPayload> receiver) {
        searchResultReceiver = receiver;
    }

    public void receiveSearchResult(AggregateSearchResultPayload payload) {
        searchResultReceiver.accept(payload);
    }

    /** Client side: stores the rule list and catalog match counts of the last rules sync. */
    public void setRules(List<RecipeRule> rules, List<Integer> matchCounts) {
        this.rules = new AggregatePatternRules(rules, Map.of(), Map.of());
        this.ruleMatchCounts = List.copyOf(matchCounts);
        this.ruleEditPending = false;
    }

    /** Client side: blocks further rule row buttons until the next {@link #setRules}. */
    public void markRuleEditPending() {
        ruleEditPending = true;
    }

    public boolean isRuleEditPending() {
        return ruleEditPending;
    }

    /** Client side: stores the answer to a rule preview request. */
    public void setPreviewCount(UUID requestId, int count) {
        this.previewRequestId = requestId;
        this.previewCount = count;
    }

    /** The preview count answered for {@code requestId}, or null when that answer has not arrived. */
    @Nullable
    public Integer previewCount(UUID requestId) {
        return requestId != null && requestId.equals(previewRequestId) ? previewCount : null;
    }

    /**
     * Server side: the ingredients of one recipe with the choices that apply to them; empty when the
     * recipe is unknown.
     */
    public List<IngredientRow> ingredientRows(String patternId) {
        ItemStack stack = stack();
        MinecraftServer server = inventory.player.level().getServer();
        AggregatePatternRef ref = isSelectable(stack) ? ModDataComponents.getAggregatePattern(stack) : null;
        if (server == null || ref == null) {
            return List.of();
        }
        // The view without choices, so that every row knows its automatic item.
        return AggregatePatternLibrary.get(server).preferredRecipes(server, ref.libraryId()).orElseGet(List::of)
                .stream()
                .filter(recipe -> recipe.patternId().equals(patternId))
                .findFirst()
                .map(recipe -> IngredientRow.of(recipe, rules.ingredients(), tagMembers(server)))
                .orElseGet(List::of);
    }

    /** Server side: answers a recipe window request with one packet per ingredient. */
    public void sendIngredients(ServerPlayer player, UUID requestId, String patternId) {
        if (player.level().isClientSide()) {
            return;
        }
        List<IngredientRow> rows = ingredientRows(patternId);
        if (rows.isEmpty()) {
            BindingNetwork.sendToPlayer(player, new AggregateIngredientRowPayload(requestId, 0, 0, null));
        }
        for (int index = 0; index < rows.size(); index++) {
            BindingNetwork.sendToPlayer(player,
                    new AggregateIngredientRowPayload(requestId, index, rows.size(), rows.get(index)));
        }
    }

    /**
     * Server side: sets the wanted choices of some ingredients of one recipe. The client is not
     * trusted: a change for an unknown row or with an item its ingredient rejects is ignored.
     */
    public void setIngredients(ServerPlayer player, String patternId, List<Change> changes) {
        if (player.level().isClientSide()) {
            return;
        }
        Map<Integer, IngredientRow> rows = new HashMap<>();
        ingredientRows(patternId).forEach(row -> rows.put(row.slot(), row));
        IngredientChoices choices = rules.ingredients();
        for (Change change : changes) {
            IngredientRow row = rows.get(change.slot());
            if (row == null || !row.choosable()) {
                continue;
            }
            Set<AEItemKey> candidates = Set.copyOf(row.candidates());
            Predicate<AEItemKey> accepted = item -> candidates.contains(IngredientChoices.plain(item));
            AEItemKey own = change.recipeChoice() == null ? null : IngredientChoices.plain(change.recipeChoice());
            AEItemKey all = change.patternChoice() == null ? null : IngredientChoices.plain(change.patternChoice());
            if (own != null && !candidates.contains(own) || all != null && !candidates.contains(all)) {
                continue;
            }
            // Only what differs is written: writing a pick again would move it ahead of later picks.
            if (!Objects.equals(own, row.recipeChoice())) {
                choices = choices.withRecipeChoice(patternId, own, accepted);
            }
            if (!Objects.equals(all, row.patternChoice())) {
                choices = choices.withPatternChoice(all, accepted);
            }
        }
        AggregatePatternRules updated = rules.withIngredients(choices);
        if (updated != rules) {
            applyRules(updated);
        }
    }

    /** Client side: stores one row of the answer to a recipe window request. */
    public void receiveIngredient(UUID requestId, int index, int count, @Nullable IngredientRow row) {
        if (!requestId.equals(ingredientRequestId) || receivedRows.length != count) {
            ingredientRequestId = requestId;
            receivedRows = new IngredientRow[count];
        }
        if (row != null) {
            receivedRows[index] = row;
        }
    }

    /** The rows answered for {@code requestId}, or null until all of them have arrived. */
    @Nullable
    public List<IngredientRow> ingredients(UUID requestId) {
        if (!requestId.equals(ingredientRequestId) || Arrays.stream(receivedRows).anyMatch(Objects::isNull)) {
            return null;
        }
        return List.of(receivedRows);
    }

    public List<RecipeRule> rules() {
        return rules.rules();
    }

    /** Server: the complete rules of the held pattern. Client: only the synced rule list. */
    public AggregatePatternRules patternRules() {
        return rules;
    }

    public List<Integer> ruleMatchCounts() {
        return ruleMatchCounts;
    }

    /**
     * Server-side search across the aggregate's complete recipe list, not just the synced
     * subset. Replaces the local entry table and streams the filtered result back in bounded
     * pages so the client picker can search every stored pattern.
     */
    public void applySearch(
            ServerPlayer player,
            String searchText,
            AggregateSearchMode searchMode,
            int requestedPageIndex,
            UUID requestId) {
        ItemStack stack = stack();
        if (!isSelectable(stack) || player.level().isClientSide()) {
            return;
        }
        List<AggregateRecipe> recipes = catalog();
        // Search runs over the complete recipe list with no cap: the user wants to search
        // every stored pattern, not just the initially synced subset.
        Function<AEKey, String> names = AggregatePatternSearch.cachingNameLookup();
        List<AggregateRecipe> filteredRecipes = AggregatePatternSearch.filterRecipes(
                recipes, searchText, searchMode, Integer.MAX_VALUE, names);
        int resultPageCount = pageCount(filteredRecipes.size());
        int resultPageIndex = io.github.langqi99.aeallpattern.util.CompatMath.clamp(requestedPageIndex, 0, resultPageCount - 1);
        // Never expands here: until the analysis is ready entries go out unmarked and the search
        // is re-issued from onFilterReady once it arrives.
        RecipeSetFilterResult filter = currentFilterResult();
        List<Entry> filtered = entriesFromRecipes(
                filteredRecipes, resultPageIndex, filter == null ? RecipeSetFilterResult.EMPTY : filter);
        int pageFrom = (int) Math.min(filteredRecipes.size(), (long) resultPageIndex * uiPageSize());
        CompiledRules compiled = CompiledRules.of(rules, names);
        AggregatePatternOptions base = currentOptions();
        List<TileState> states = new ArrayList<>(filtered.size());
        int published = 0;
        for (int index = 0; index < filteredRecipes.size(); index++) {
            AggregateRecipe recipe = filteredRecipes.get(index);
            RuleEvaluator.Resolution resolution = compiled.resolve(recipe, base);
            if (resolution.published()) {
                published++;
            }
            if (index >= pageFrom && index < pageFrom + filtered.size()) {
                states.add(tileState(recipe, resolution, compiled));
            }
        }
        this.entries = List.copyOf(filtered);
        this.tileStates = List.copyOf(states);
        this.filteredView = !searchText.isBlank();
        this.currentSearchText = searchText;
        this.currentSearchMode = searchMode;
        this.lastSearch = new SearchRequest(searchText, searchMode, resultPageIndex, requestId);
        this.totalEntryCount = filteredRecipes.size();
        this.selectedEntryCount = published;
        int chunkCount = Math.max(1, (filtered.size() + AggregateSearchResultPayload.MAX_ENTRIES_PER_PAGE - 1)
                / AggregateSearchResultPayload.MAX_ENTRIES_PER_PAGE);
        for (int chunkIndex = 0; chunkIndex < chunkCount; chunkIndex++) {
            int from = chunkIndex * AggregateSearchResultPayload.MAX_ENTRIES_PER_PAGE;
            int to = Math.min(filtered.size(), from + AggregateSearchResultPayload.MAX_ENTRIES_PER_PAGE);
            BindingNetwork.sendToPlayer(player, new AggregateSearchResultPayload(
                    requestId,
                    chunkIndex,
                    chunkCount,
                    resultPageIndex,
                    resultPageCount,
                    totalEntryCount,
                    selectedEntryCount,
                    filtered.subList(from, to),
                    tileStates.subList(from, to)));
        }
    }

    private void reissueLastSearch(ServerPlayer player) {
        if (lastSearch != null) {
            applySearch(player, lastSearch.text(), lastSearch.mode(), lastSearch.pageIndex(), lastSearch.requestId());
        }
    }

    public int totalRecipeCount() {
        return totalEntryCount;
    }

    /** Rule outcome of the visible tile at {@code index}, or null when out of range. */
    @Nullable
    public TileState tileState(int index) {
        return index >= 0 && index < tileStates.size() ? tileStates.get(index) : null;
    }

    public long selectedCount() {
        return selectedEntryCount;
    }

    public ItemStack stack() {
        return hand == null ? ItemStack.EMPTY : inventory.player.getItemInHand(hand);
    }

    /** Option toggles only; tile clicks and the manual reset go through {@link #clickTile}. */
    @Override
    public boolean clickMenuButton(@NotNull Player player, int id) {
        int optionIndex = OPTION_BUTTON_BASE - id;
        if (optionIndex >= AggregatePatternConfigMenu.TOGGLE_SPLIT_SAME_ITEMS
                && optionIndex <= AggregatePatternConfigMenu.TOGGLE_SKIP_HIDDEN_RECIPES) {
            return toggleOption(player, optionIndex);
        }
        return false;
    }

    /**
     * Clicks the visible tile at {@code index}, or resets the manual states of the current view
     * for {@link #RESET_MANUAL}. The client only applies an optimistic update to the visible page;
     * the authoritative manual states stay in this server-side menu and every search page
     * includes the tile states.
     */
    public boolean clickTile(Player player, int index) {
        if (player.level().isClientSide()) {
            return clickClientEntry(index);
        }
        if (!isSelectable(stack())) {
            return false;
        }

        AggregatePatternRules updated;
        if (index == RESET_MANUAL) {
            updated = filteredView ? rules.withoutManual(searchHitIds()) : rules.withoutAllManual();
        } else if (index >= 0 && index < entries.size()) {
            updated = cycledManual(entries.get(index).patternId());
        } else {
            return false;
        }
        applyRules(updated);
        return true;
    }

    /**
     * Every click flips publication: FOLLOW becomes the forced opposite of the rules, a forced
     * state the rules disagree with returns to FOLLOW, and one they agree with is flipped.
     */
    private AggregatePatternRules cycledManual(String patternId) {
        ManualState current = rules.manualState(patternId);
        AggregateRecipe recipe = catalogById().get(patternId);
        CompiledRules compiled = CompiledRules.of(rules);
        boolean byRules = recipe == null || RuleEvaluator.wouldPublishByRules(
                rules, index -> compiled.matches(index, recipe));
        if (current == ManualState.FOLLOW) {
            return rules.withManual(patternId, byRules ? ManualState.FORCED_OFF : ManualState.FORCED_ON);
        }
        boolean forcedOn = current == ManualState.FORCED_ON;
        if (forcedOn != byRules) {
            return rules.withManual(patternId, ManualState.FOLLOW);
        }
        return rules.withManual(patternId, forcedOn ? ManualState.FORCED_OFF : ManualState.FORCED_ON);
    }

    private boolean clickClientEntry(int id) {
        if (id == RESET_MANUAL) {
            return true; // the server answers with refreshed pages
        }
        if (id < 0 || id >= entries.size() || id >= tileStates.size()) {
            return false;
        }
        List<TileState> updatedStates = new ArrayList<>(tileStates);
        TileState clicked = updatedStates.get(id).clicked();
        boolean published = clicked.published();
        updatedStates.set(id, clicked);
        tileStates = List.copyOf(updatedStates);
        selectedEntryCount = io.github.langqi99.aeallpattern.util.CompatMath.clamp(
                selectedEntryCount + (published ? 1 : -1), 0, totalEntryCount);
        return true;
    }

    /** Ids of every catalog recipe matching the current search, across all result pages. */
    private List<String> searchHitIds() {
        return AggregatePatternSearch.filterRecipes(catalog(), currentSearchText, currentSearchMode, Integer.MAX_VALUE)
                .stream()
                .map(AggregateRecipe::patternId)
                .toList();
    }

    /** Server side: applies one edit to the rule list and answers with a fresh rules sync. */
    public void editRule(ServerPlayer player, AggregateRuleEditPayload edit) {
        if (player.level().isClientSide() || !isSelectable(stack())) {
            return;
        }
        int index = edit.index();
        AggregatePatternRules updated = switch (edit.op()) {
            case ADD -> edit.rule() == null ? rules : rules.withRuleAdded(edit.rule());
            case REPLACE -> edit.rule() == null ? rules : rules.withRuleReplaced(index, edit.rule());
            case DELETE -> rules.withRuleRemoved(index);
            case MOVE_UP -> rules.withRuleMoved(index, -1);
            case MOVE_DOWN -> rules.withRuleMoved(index, 1);
        };
        if (updated != rules) {
            applyRules(updated);
        }
        sendRulesSync(player);
    }

    /** Server side: sets the own options of one catalog recipe; unknown ids are ignored. */
    public void setRecipeOptions(ServerPlayer player, String patternId, OptionOverrides overrides) {
        if (player.level().isClientSide() || !isSelectable(stack()) || overrides == null
                || !catalogById().containsKey(patternId)) {
            return;
        }
        applyRules(rules.withRecipeOptions(patternId, overrides));
    }

    /** Server side: answers how many catalog recipes a rule query would match; -1 for an invalid query. */
    public int previewRule(ServerPlayer player, UUID requestId, String query, AggregateSearchMode scope) {
        int count = ruleMatchCount(catalog(), query, scope, AggregatePatternSearch.cachingNameLookup());
        BindingNetwork.sendToPlayer(player, new AggregateRulePreviewResultPayload(requestId, count));
        return count;
    }

    /** Server side: sends the rule list with the catalog match count of every rule. */
    public void sendRulesSync(ServerPlayer player) {
        List<Integer> counts = new ArrayList<>(rules.rules().size());
        List<AggregateRecipe> recipes = catalog();
        Function<AEKey, String> names = AggregatePatternSearch.cachingNameLookup();
        for (RecipeRule rule : rules.rules()) {
            counts.add(ruleMatchCount(recipes, rule.query(), rule.scope(), names));
        }
        BindingNetwork.sendToPlayer(player, new AggregateRulesSyncPayload(rules.rules(), counts));
    }

    private static int ruleMatchCount(List<AggregateRecipe> recipes, @Nullable String query,
            @Nullable AggregateSearchMode scope, Function<AEKey, String> names) {
        if (query == null || query.isBlank() || query.length() > RecipeRule.MAX_QUERY_LENGTH || scope == null) {
            return -1;
        }
        return AggregatePatternSearch.filterRecipes(recipes, query, scope, Integer.MAX_VALUE, names).size();
    }

    /**
     * Whether the held item is still the pattern this menu edits: same catalog and the same stored
     * rules. Both sides are reconciled, because a rescan reconciles only the item. Loading also
     * reads a legacy selection that waited for the catalog, so no edit replaces it unseen.
     */
    private boolean holdsOwnPattern(ItemStack stack, Set<String> currentIds) {
        AggregatePatternRef ref = ModDataComponents.getAggregatePattern(stack);
        if (ref == null || !ref.libraryId().equals(libraryId)) {
            return false;
        }
        // On a copy, because loading writes to the item and this one may be another pattern.
        return AggregatePatternRulesStore.load(stack.copy(), currentIds).equals(rules.reconciled(currentIds));
    }

    /**
     * Server side, after every mutation: stores the reconciled rules on the held item, refreshes
     * counters and marks, and re-issues the last search.
     */
    private void applyRules(AggregatePatternRules updated) {
        ItemStack stack = stack();
        if (!isSelectable(stack)) {
            return;
        }
        Set<String> currentIds = catalogById().keySet();
        // Without a catalog new rules would replace an old selection that waits for its migration.
        if (currentIds.isEmpty() || !holdsOwnPattern(stack, currentIds)) {
            return;
        }
        rules = updated.reconciled(currentIds);
        AggregatePatternRulesStore.save(stack, rules, currentIds);
        inventory.setChanged();
        // The rules are part of the analysis input, so counters and marks follow them.
        boolean reissued = refreshFilterState();
        if (!reissued) {
            if (lastSearch != null && inventory.player instanceof ServerPlayer player) {
                reissueLastSearch(player);
            } else {
                tileStates = computeTileStates(entries, catalogById());
                selectedEntryCount = (int) tileStates.stream().filter(TileState::published).count();
            }
        }
        broadcastChanges();
    }

    private List<TileState> computeTileStates(List<Entry> entries, Map<String, AggregateRecipe> recipes) {
        CompiledRules compiled = CompiledRules.of(rules);
        AggregatePatternOptions base = currentOptions();
        List<TileState> states = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            AggregateRecipe recipe = recipes.get(entry.patternId());
            if (recipe == null) {
                ManualState manual = rules.manualState(entry.patternId());
                states.add(TileState.of(manual != ManualState.FORCED_OFF, manual, -1,
                        rules.recipeOptions().get(entry.patternId()), -1, false));
            } else {
                states.add(tileState(recipe, compiled.resolve(recipe, base), compiled));
            }
        }
        return List.copyOf(states);
    }

    private TileState tileState(AggregateRecipe recipe, RuleEvaluator.Resolution resolution, CompiledRules compiled) {
        String patternId = recipe.patternId();
        ManualState manual = rules.manualState(patternId);
        int excludingRule;
        if (manual == ManualState.FOLLOW) {
            excludingRule = resolution.published() ? -1 : resolution.ruleIndex();
        } else {
            // Forced tiles hide the rule outcome; only these need the extra rule check.
            excludingRule = RuleEvaluator.excludingRule(rules, index -> compiled.matches(index, recipe));
        }
        return new TileState(resolution.published(), manual, resolution.decider(),
                resolution.ruleIndex(), rules.recipeOptions().get(patternId), excludingRule, hasOwnIngredients(recipe));
    }

    /** Server side: whether an own choice of the recipe applies; a pick it rejects does not count. */
    private boolean hasOwnIngredients(AggregateRecipe recipe) {
        MinecraftServer server = inventory.player.level().getServer();
        // Only recipes with a stored pick are worth resolving their candidates.
        return server != null && !rules.ingredients().forRecipe(recipe.patternId()).isEmpty()
                && IngredientRow.of(recipe, rules.ingredients(), tagMembers(server)).stream()
                        .anyMatch(row -> row.recipeChoice() != null);
    }

    private static Function<ResourceLocation, List<Item>> tagMembers(MinecraftServer server) {
        return tag -> AggregatePatternLibrary.tagMembers(server, tag);
    }

    /** Server side: the complete recipe catalog of the held pattern; empty on the client. */
    private List<AggregateRecipe> catalog() {
        ItemStack stack = stack();
        MinecraftServer server = inventory.player.level().getServer();
        if (server == null || !isSelectable(stack)) {
            return List.of();
        }
        AggregatePatternRef ref = ModDataComponents.getAggregatePattern(stack);
        if (ref == null) {
            return List.of();
        }
        return AggregatePatternLibrary.get(server)
                .preferredRecipes(server, ref.libraryId(), rules.ingredients()).orElseGet(List::of);
    }

    /** In catalog order, which the ids stored on the item follow. */
    private Map<String, AggregateRecipe> catalogById() {
        List<AggregateRecipe> recipes = catalog();
        Map<String, AggregateRecipe> byId = new LinkedHashMap<>(Math.max(16, recipes.size() * 2));
        for (AggregateRecipe recipe : recipes) {
            byId.putIfAbsent(recipe.patternId(), recipe);
        }
        return byId;
    }

    private boolean toggleOption(Player player, int optionIndex) {
        ItemStack stack = stack();
        if (!isSelectable(stack)) {
            return false;
        }
        if (player.level().isClientSide()) {
            optionFlags = AggregatePatternConfigMenu.applyOptionButton(
                    AggregatePatternOptions.fromFlags(optionFlags), optionIndex).flags();
            return true;
        }
        if (!holdsOwnPattern(stack, catalogById().keySet())) {
            return false;
        }
        AggregatePatternOptions updated = AggregatePatternConfigMenu.applyOptionButton(options(stack), optionIndex);
        optionFlags = updated.flags();
        ModDataComponents.setAggregatePatternOptions(stack, updated);
        player.getInventory().setChanged();
        refreshFilterState();
        broadcastChanges();
        return true;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return hand != null && isSelectable(player.getItemInHand(hand));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        return ItemStack.EMPTY;
    }

    private static boolean isSelectable(ItemStack stack) {
        return stack.is(ModItems.AGGREGATE_PATTERN.get())
                && ModDataComponents.hasAggregatePattern(stack);
    }

    private static AggregatePatternOptions options(ItemStack stack) {
        AggregatePatternOptions options = ModDataComponents.getAggregatePatternOptions(stack);
        return options == null ? AggregatePatternOptions.DEFAULT : options;
    }

    private AggregatePatternOptions currentOptions() {
        return options(stack());
    }

}
