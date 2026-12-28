package io.github.langqi99.aeallpattern.client;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.Icon;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternConfigMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.ManualState;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleEvaluator;
import io.github.langqi99.aeallpattern.network.AggregateSearchPayload;
import io.github.langqi99.aeallpattern.network.AggregateSearchResultPayload;
import io.github.langqi99.aeallpattern.network.AggregateTileClickPayload;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

/**
 * Unified editor for one aggregate pattern item. The settings tab edits encoding options, the
 * recipes tab pins published child patterns on or off without changing their original order,
 * and the rules tab manages the ordered exclusion and option rules.
 */
public final class AggregatePatternSelectionScreen extends AbstractContainerScreen<AggregatePatternSelectionMenu> {
    private static final int DEFAULT_COLUMNS = 11;
    private static final int MIN_COLUMNS = 8;
    private static final int MAX_COLUMNS = 12;
    private static final int MIN_VISIBLE_ROWS = 5;
    private static final int MAX_VISIBLE_ROWS = 6;
    private static final float SCREEN_WIDTH_RATIO = 0.55F;
    private static final float SCREEN_HEIGHT_RATIO = 0.80F;
    // Grid starts 8 px from the left; after its final cell we keep the scrollbar
    // and an AE-like 9 px right inset instead of the old fixed-layout dead space.
    private static final int NON_GRID_WIDTH = 24;
    private static final int SLOT_SIZE = 26;
    private static final int SLOT_PITCH = 28;
    private static final int GRID_LEFT = 8;
    private static final int SIDE_TAB_WIDTH = 22;
    private static final int SIDE_TAB_HEIGHT = 24;
    private static final int SEARCH_TOP = 30;
    private static final int GRID_TOP = 54;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int SCROLLBAR_GAP = 2;
    private static final int RIGHT_PADDING = 12;
    private static final int BOTTOM_AREA = 44;
    private static final float ICON_SCALE = 0.75F;
    private static final int INPUT_ICON_XY = 2;
    private static final int OUTPUT_ICON_XY = 12;
    private static final int SEARCH_BOX_HEIGHT = 16;
    private static final int BOTTOM_BUTTON_MIN_WIDTH = 50;
    private static final int ALL_BUTTON_HEIGHT = 18;
    private static final int PAGE_BUTTON_SIZE = 18;
    private static final int PAGE_LABEL_WIDTH = 48;
    private static final int PAGE_CONTROL_GAP = 2;

    static final int SELECTED_FILL = 0xFFC7DFE2;
    static final int SELECTED_FILL_HOVER = 0xFFD9EEF0;
    static final int SELECTED_OUTLINE = 0xFF2F929D;
    static final int UNSELECTED_FILL = 0xFFADB1C2;
    static final int UNSELECTED_FILL_HOVER = 0xFFC2C5D2;
    static final int UNSELECTED_OUTLINE = 0xFF77798B;
    private static final int PANEL_BG = 0xFFC9CAD4;
    private static final int PANEL_BORDER = 0xFF454559;
    static final int PANEL_INNER = 0xFFF0F0F5;
    static final int COUNT_TEXT = 0xFF67677A;
    static final int SCROLLBAR_TRACK = 0xFFA7A9B8;
    static final int SCROLLBAR_THUMB = 0xFF686A7D;
    private static final int SEARCH_FILL = 0xFFAEB3C7;
    private static final int SEARCH_OUTLINE = 0xFF686A7D;
    private static final int MARKER_RULE_EXCLUDED = 0xFFC03030;
    private static final int MARKER_FORCED_ON = 0xFF20C8D8;
    private static final int MARKER_FORCED_OFF = 0xFF8A8A96;
    private static final int MARKER_RECIPE_OPTIONS = 0xFFD08A20;
    private static final String RULES_KEY = "gui.aeallpattern.aggregate_rules.";
    /** Tooltip lines that fit into 240 GUI pixels, the smallest screen height. */
    private static final int MAX_TOOLTIP_LINES = 23;

    /** Side tabs top to bottom. */
    private enum MainTab {
        SETTINGS,
        RECIPES,
        RULES
    }

    private Button allButton;
    private Button searchToRuleButton;
    private Button newRuleButton;
    private RulesTabPanel rulesPanel;
    private Button previousPageButton;
    private Button nextPageButton;
    private EditBox searchBox;
    private int searchFieldWidth;
    private final List<AggregateConfigOptionButton> optionButtons = new ArrayList<>();
    private final List<AbstractWidget> settingsWidgets = new ArrayList<>();
    private final List<AggregateSearchModeButton> searchModeButtons = new ArrayList<>();
    private AggregateSearchMode searchMode = AggregateSearchMode.OUTPUTS;
    private MainTab mainTab = MainTab.SETTINGS;
    private boolean searchDirty;
    private long lastSearchAt;
    private UUID pendingRequestId;
    private boolean searchPending;
    private final Map<Integer, List<AggregatePatternSelectionMenu.Entry>> pendingPages = new HashMap<>();
    private final Map<Integer, List<AggregatePatternSelectionMenu.TileState>> pendingTileStates = new HashMap<>();
    private int currentResultPage;
    private int resultPageCount = 1;
    private boolean initialPageRequested;
    /** First visible grid row; the grid scrolls by whole rows so columns stay put. */
    private int scrollRow;
    private boolean draggingScrollbar;
    private int columns = DEFAULT_COLUMNS;
    private int visibleRows = MIN_VISIBLE_ROWS;

    public AggregatePatternSelectionScreen(
            AggregatePatternSelectionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 354;
        imageHeight = GRID_TOP + visibleRows * SLOT_PITCH - 1 + BOTTOM_AREA;
        titleLabelX = 30;
        titleLabelY = 10;
        menu.setSearchResultReceiver(this::receiveSearchResult);
    }

    @Override
    protected void init() {
        String retainedSearch = searchBox == null ? "" : searchBox.getValue();
        int firstVisibleEntry = scrollRow * columns;
        updateAdaptiveDimensions();
        super.init();
        optionButtons.clear();
        settingsWidgets.clear();
        searchModeButtons.clear();
        // A resize can change the column count; keep the first visible recipe near the top.
        scrollRow = SelectionGridScroll.rowForEntry(firstVisibleEntry, columns);
        int outputWidth = searchModeButtonWidth("output");
        int inputWidth = searchModeButtonWidth("input");
        int allWidth = searchModeButtonWidth("all");
        // Keep the original search row: 10 px side insets, 4 px before scopes, 2 px between scopes.
        searchFieldWidth = imageWidth - 28 - outputWidth - inputWidth - allWidth;
        int modeX = leftPos + 10 + searchFieldWidth + 4;
        addSearchModeButton(AggregateSearchMode.OUTPUTS, modeX, outputWidth, "output");
        modeX += outputWidth + 2;
        addSearchModeButton(AggregateSearchMode.INPUTS, modeX, inputWidth, "input");
        modeX += inputWidth + 2;
        addSearchModeButton(AggregateSearchMode.ALL, modeX, allWidth, "all");
        int boxX = leftPos + 14;
        searchBox = addRenderableWidget(new EditBox(
                font,
                boxX,
                topPos + SEARCH_TOP,
                searchFieldWidth - 8,
                SEARCH_BOX_HEIGHT,
                searchHint()));
        searchBox.setMaxLength(64);
        searchBox.setBordered(false);
        searchBox.setTextColor(0xFF303044);
        searchBox.setTextColorUneditable(0xFF303044);
        searchBox.setTextShadow(false);
        // Draw the hint ourselves below without the vanilla EditBox shadow.
        searchBox.setHint(Component.empty());
        searchBox.setValue(retainedSearch);
        searchBox.setResponder(text -> {
            searchDirty = true;
            pendingRequestId = null;
            currentResultPage = 0;
            scrollRow = 0;
            clampScroll();
        });
        int buttonY = topPos + imageHeight - 24;
        Component resetLabel = Component.translatable(RULES_KEY + "reset_manual");
        Component searchToRuleLabel = Component.translatable(RULES_KEY + "search_to_rule");
        // Both buttons share the space left of the page controls; long labels scroll inside them.
        int bottomSpace = pageControlsStartX() - 4 - 8 - 2;
        int resetWidth = Math.max(BOTTOM_BUTTON_MIN_WIDTH, font.width(resetLabel) + 10);
        int searchToRuleWidth = Math.max(BOTTOM_BUTTON_MIN_WIDTH, font.width(searchToRuleLabel) + 10);
        if (resetWidth + searchToRuleWidth > bottomSpace) {
            resetWidth = Math.max(BOTTOM_BUTTON_MIN_WIDTH, bottomSpace * resetWidth / (resetWidth + searchToRuleWidth));
            searchToRuleWidth = Math.max(BOTTOM_BUTTON_MIN_WIDTH, bottomSpace - resetWidth);
        }
        allButton = addRenderableWidget(Button.builder(resetLabel, button -> onAllButtonClick())
                .bounds(leftPos + 8, buttonY, resetWidth, ALL_BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable(RULES_KEY + "reset_manual.tooltip")))
                .build());
        searchToRuleButton = addRenderableWidget(Button.builder(searchToRuleLabel, button -> openSearchAsRule())
                .bounds(leftPos + 8 + resetWidth + 2, buttonY, searchToRuleWidth, ALL_BUTTON_HEIGHT)
                .build());
        Component newRuleLabel = Component.translatable(RULES_KEY + "new_rule");
        newRuleButton = addRenderableWidget(Button.builder(newRuleLabel, button -> openNewRule())
                .bounds(leftPos + 8, buttonY, Math.max(BOTTOM_BUTTON_MIN_WIDTH, font.width(newRuleLabel) + 10),
                        ALL_BUTTON_HEIGHT)
                .build());
        if (rulesPanel == null) {
            rulesPanel = new RulesTabPanel(this, menu, font);
        }
        rulesPanel.setBounds(leftPos + 8, topPos + SEARCH_TOP, imageWidth - 16, buttonY - 4 - (topPos + SEARCH_TOP));
        int pageX = leftPos + pageControlsStartX();
        previousPageButton = addRenderableWidget(Button.builder(
                        Component.literal("‹"), button -> requestResultPage(currentResultPage - 1))
                .bounds(pageX, buttonY, PAGE_BUTTON_SIZE, PAGE_BUTTON_SIZE)
                .build());
        nextPageButton = addRenderableWidget(Button.builder(
                        Component.literal("›"), button -> requestResultPage(currentResultPage + 1))
                .bounds(pageX + PAGE_BUTTON_SIZE + PAGE_CONTROL_GAP + PAGE_LABEL_WIDTH + PAGE_CONTROL_GAP,
                        buttonY,
                        PAGE_BUTTON_SIZE,
                        PAGE_BUTTON_SIZE)
                .build());
        addConfigOptions();
        updatePageVisibility();
        updateAllButton();
        updateRuleButtons();
        updatePageButtons();
        clampScroll();
        if (!initialPageRequested) {
            initialPageRequested = true;
            requestResultPage(0);
        }
    }

    private int searchModeButtonWidth(String suffix) {
        return Math.max(24, font.width(Component.translatable(
                "gui.aeallpattern.aggregate_selection.search_scope_" + suffix)) + 8);
    }

    private void addSearchModeButton(AggregateSearchMode mode, int x, int width, String suffix) {
        String labelKey = "gui.aeallpattern.aggregate_selection.search_scope_" + suffix;
        String tooltipKey = "gui.aeallpattern.aggregate_selection.search_by_" + suffix + ".tooltip";
        searchModeButtons.add(addRenderableWidget(new AggregateSearchModeButton(
                x, topPos + SEARCH_TOP - 1, width,
                Component.translatable(labelKey), Component.translatable(tooltipKey),
                () -> searchMode == mode, () -> setSearchMode(mode))));
    }

    private void setSearchMode(AggregateSearchMode mode) {
        if (searchMode == mode) {
            return;
        }
        searchMode = mode;
        searchBox.setMessage(searchHint());
        searchDirty = false;
        currentResultPage = 0;
        scrollRow = 0;
        draggingScrollbar = false;
        requestResultPage(0);
    }

    private Component searchHint() {
        String suffix = switch (searchMode) {
            case INPUTS -> "_input";
            case OUTPUTS -> "_output";
            case ALL -> "";
        };
        return Component.translatable("gui.aeallpattern.aggregate_selection.search_hint" + suffix);
    }

    private void addConfigOptions() {
        int optionGap = 2;
        int optionWidth = (imageWidth - 24 - optionGap) / 2;
        int rightX = 12 + optionWidth + optionGap;
        addOption(12, 35, optionWidth,
                "gui.aeallpattern.aggregate_config.split_same_items",
                "gui.aeallpattern.aggregate_config.split_same_items.tooltip",
                () -> menu.getOptions().splitSameItems(),
                AggregatePatternConfigMenu.TOGGLE_SPLIT_SAME_ITEMS);
        addOption(rightX, 35, optionWidth,
                "gui.aeallpattern.aggregate_config.ignore_output_nbt",
                "gui.aeallpattern.aggregate_config.ignore_output_nbt.tooltip",
                () -> menu.getOptions().ignoreOutputComponents(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_OUTPUT_COMPONENTS);
        addOption(12, 53, optionWidth,
                "gui.aeallpattern.aggregate_config.skip_probabilistic_main",
                "gui.aeallpattern.aggregate_config.skip_probabilistic_main.tooltip",
                () -> menu.getOptions().skipProbabilisticMainOutput(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_PROBABILISTIC_MAIN_OUTPUT);
        addOption(rightX, 53, optionWidth,
                "gui.aeallpattern.aggregate_config.ignore_probabilistic_byproducts",
                "gui.aeallpattern.aggregate_config.ignore_probabilistic_byproducts.tooltip",
                () -> menu.getOptions().ignoreProbabilisticByproducts(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_PROBABILISTIC_BYPRODUCTS);
        addOption(12, 71, optionWidth,
                "gui.aeallpattern.aggregate_config.allow_item_substitutions",
                "gui.aeallpattern.aggregate_config.allow_item_substitutions.tooltip",
                () -> menu.getOptions().allowItemSubstitutions(),
                AggregatePatternConfigMenu.TOGGLE_ALLOW_ITEM_SUBSTITUTIONS);
        addOption(rightX, 71, optionWidth,
                "gui.aeallpattern.aggregate_config.allow_fluid_substitutions",
                "gui.aeallpattern.aggregate_config.allow_fluid_substitutions.tooltip",
                () -> menu.getOptions().allowFluidSubstitutions(),
                AggregatePatternConfigMenu.TOGGLE_ALLOW_FLUID_SUBSTITUTIONS);
        addOption(12, 89, optionWidth,
                "gui.aeallpattern.aggregate_config.remove_input_fluids",
                "gui.aeallpattern.aggregate_config.remove_input_fluids.tooltip",
                () -> menu.getOptions().removeInputFluids(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_FLUIDS);
        addOption(rightX, 89, optionWidth,
                "gui.aeallpattern.aggregate_config.remove_output_fluids",
                "gui.aeallpattern.aggregate_config.remove_output_fluids.tooltip",
                () -> menu.getOptions().removeOutputFluids(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_OUTPUT_FLUIDS);
        addOption(12, 107, optionWidth,
                "gui.aeallpattern.aggregate_config.remove_input_chemicals",
                "gui.aeallpattern.aggregate_config.remove_input_chemicals.tooltip",
                () -> menu.getOptions().removeInputChemicals(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_CHEMICALS);
        addOption(rightX, 107, optionWidth,
                "gui.aeallpattern.aggregate_config.remove_output_chemicals",
                "gui.aeallpattern.aggregate_config.remove_output_chemicals.tooltip",
                () -> menu.getOptions().removeOutputChemicals(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_OUTPUT_CHEMICALS);
        addOption(12, 125, optionWidth,
                "gui.aeallpattern.aggregate_config.remove_processing_catalysts",
                "gui.aeallpattern.aggregate_config.remove_processing_catalysts.tooltip",
                () -> menu.getOptions().removeProcessingCatalysts(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_PROCESSING_CATALYSTS);
        addOption(rightX, 125, optionWidth,
                "gui.aeallpattern.aggregate_config.swap_first_and_last_inputs",
                "gui.aeallpattern.aggregate_config.swap_first_and_last_inputs.tooltip",
                () -> menu.getOptions().swapFirstAndLastInputs(),
                AggregatePatternConfigMenu.TOGGLE_SWAP_FIRST_AND_LAST_INPUTS);
        addOption(12, 143, optionWidth,
                "gui.aeallpattern.aggregate_config.skip_durability_consuming_recipes",
                "gui.aeallpattern.aggregate_config.skip_durability_consuming_recipes.tooltip",
                () -> menu.getOptions().skipDurabilityConsumingRecipes(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_DURABILITY_CONSUMING_RECIPES);
        addOption(rightX, 143, optionWidth,
                "gui.aeallpattern.aggregate_config.ignore_input_nbt",
                "gui.aeallpattern.aggregate_config.ignore_input_nbt.tooltip",
                () -> menu.getOptions().ignoreInputComponents(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_INPUT_COMPONENTS);
        addReversibleButton(12, 161, optionWidth);
        addOption(rightX, 161, optionWidth,
                "gui.aeallpattern.aggregate_config.merge_duplicate_recipes",
                "gui.aeallpattern.aggregate_config.merge_duplicate_recipes.tooltip",
                () -> menu.getOptions().recipeFilters().mergeDuplicates(),
                AggregatePatternConfigMenu.TOGGLE_MERGE_DUPLICATE_RECIPES);
        addOption(12, 179, optionWidth,
                "gui.aeallpattern.aggregate_config.skip_hidden_recipes",
                "gui.aeallpattern.aggregate_config.skip_hidden_recipes.tooltip",
                () -> menu.getOptions().recipeFilters().skipHidden(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_HIDDEN_RECIPES);
    }

    private void addReversibleButton(int x, int y, int width) {
        settingsWidgets.add(addRenderableWidget(new AggregateConfigStepButton(
                leftPos + x, topPos + y, width,
                () -> Component.translatable("gui.aeallpattern.aggregate_config.reversible_recipes")
                        .append(": ").append(Component.translatable(AggregatePatternConfigScreen.reversibleKey(
                                menu.getOptions().recipeFilters().reversible()))),
                Component.translatable("gui.aeallpattern.aggregate_config.reversible_recipes.tooltip"),
                () -> toggleOption(AggregatePatternConfigMenu.CYCLE_REVERSIBLE_RECIPES),
                () -> toggleOption(AggregatePatternConfigMenu.CYCLE_REVERSIBLE_RECIPES))));
    }

    /** Uses a bounded share of the screen instead of growing to nearly full-screen. */
    private void updateAdaptiveDimensions() {
        int targetWidth = Math.round(width * SCREEN_WIDTH_RATIO);
        columns = Math.clamp((targetWidth - NON_GRID_WIDTH) / SLOT_PITCH, MIN_COLUMNS, MAX_COLUMNS);
        int targetHeight = Math.round(height * SCREEN_HEIGHT_RATIO);
        visibleRows = Math.clamp(
                (targetHeight - GRID_TOP - BOTTOM_AREA + 1) / SLOT_PITCH,
                MIN_VISIBLE_ROWS,
                MAX_VISIBLE_ROWS);
        imageWidth = NON_GRID_WIDTH + columns * SLOT_PITCH;
        imageHeight = GRID_TOP + visibleRows * SLOT_PITCH - 1 + BOTTOM_AREA;
    }

    private void addOption(
            int x,
            int y,
            int width,
            String labelKey,
            String tooltipKey,
            java.util.function.BooleanSupplier enabled,
            int toggleIndex) {
        optionButtons.add(addRenderableWidget(new AggregateConfigOptionButton(
                leftPos + x,
                topPos + y,
                width,
                Component.translatable(labelKey),
                Component.translatable(tooltipKey),
                enabled,
                () -> toggleOption(toggleIndex))));
    }

    private void toggleOption(int optionIndex) {
        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        int id = AggregatePatternSelectionMenu.optionButtonId(optionIndex);
        menu.clickMenuButton(minecraft.player, id);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void setMainTab(MainTab tab) {
        if (mainTab == tab) {
            return;
        }
        mainTab = tab;
        draggingScrollbar = false;
        updatePageVisibility();
    }

    private boolean recipesTab() {
        return mainTab == MainTab.RECIPES;
    }

    private void updatePageVisibility() {
        boolean recipes = recipesTab();
        boolean settings = mainTab == MainTab.SETTINGS;
        if (searchBox != null) {
            searchBox.visible = recipes;
            if (!recipes) {
                searchBox.setFocused(false);
            }
        }
        if (allButton != null) {
            allButton.visible = recipes;
        }
        if (searchToRuleButton != null) {
            searchToRuleButton.visible = recipes;
        }
        if (newRuleButton != null) {
            newRuleButton.visible = mainTab == MainTab.RULES;
        }
        if (previousPageButton != null) {
            previousPageButton.visible = recipes && resultPageCount > 1;
        }
        if (nextPageButton != null) {
            nextPageButton.visible = recipes && resultPageCount > 1;
        }
        optionButtons.forEach(button -> button.visible = settings);
        settingsWidgets.forEach(widget -> widget.visible = settings);
        searchModeButtons.forEach(button -> button.visible = recipes);
    }

    /** Opens the rule editor prefilled with the current search text and scope. */
    private void openSearchAsRule() {
        if (searchBox == null || searchBox.getValue().isBlank()
                || menu.rules().size() >= AggregatePatternRules.MAX_RULES) {
            return;
        }
        RuleEditorScreen.openForRule(
                this, -1, searchBox.getValue().trim(), searchMode, RuleAction.EXCLUDE, OptionOverrides.NONE);
    }

    private void openNewRule() {
        if (menu.rules().size() >= AggregatePatternRules.MAX_RULES) {
            return;
        }
        RuleEditorScreen.openForRule(this, -1, "", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE);
    }

    private void updateRuleButtons() {
        if (searchToRuleButton != null) {
            searchToRuleButton.active = searchBox != null && !searchBox.getValue().isBlank()
                    && menu.rules().size() < AggregatePatternRules.MAX_RULES;
        }
        if (newRuleButton != null) {
            newRuleButton.active = menu.rules().size() < AggregatePatternRules.MAX_RULES;
        }
    }

    private void onAllButtonClick() {
        if (searchDirty || searchPending || minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        clickTile(AggregatePatternSelectionMenu.RESET_MANUAL);
    }

    private void onSlotClick(int entryIndex) {
        if (searchDirty || searchPending || minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        clickTile(entryIndex);
    }

    /** Optimistic local update plus a tile-click payload; menu button ids cannot reach every tile. */
    private void clickTile(int index) {
        if (menu.clickTile(minecraft.player, index)) {
            PacketDistributor.sendToServer(new AggregateTileClickPayload(index));
        }
        clampScroll();
    }

    private void clampScroll() {
        scrollRow = SelectionGridScroll.clampRow(scrollRow, menu.entries().size(), columns, visibleRows);
    }

    private int visibleSlots() {
        return columns * visibleRows;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        if (mainTab == MainTab.RULES && rulesPanel != null) {
            return rulesPanel.mouseScrolled(mouseX, mouseY, scrollY);
        }
        if (recipesTab() && scrollY != 0) {
            scrollRow = SelectionGridScroll.scrollByWheel(
                    scrollRow, scrollY, hasShiftDown(), menu.entries().size(), columns, visibleRows);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (MainTab tab : MainTab.values()) {
                if (inMainTab(mouseX, mouseY, tab.ordinal())) {
                    setMainTab(tab);
                    return true;
                }
            }
        }
        if (mainTab == MainTab.RULES && rulesPanel != null && rulesPanel.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (recipesTab() && button == 0 && inScrollbarArea(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return true;
        }
        if (recipesTab() && (button == 0 || button == 1)) {
            int slotIndex = slotIndexAt(mouseX, mouseY);
            if (slotIndex >= 0) {
                int entryIndex = visibleOrderIndex(slotIndex);
                if (entryIndex >= 0) {
                    if (button == 0) {
                        onSlotClick(entryIndex);
                    } else {
                        openRecipeOptions(entryIndex);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Right-click on a tile: edits the own option overrides of that recipe. */
    private void openRecipeOptions(int entryIndex) {
        AggregatePatternSelectionMenu.TileState state = menu.tileState(entryIndex);
        AggregatePatternSelectionMenu.Entry entry = menu.entries().get(entryIndex);
        Component title = Component.translatable(RULES_KEY + "editor.title_recipe")
                .append(": ")
                .append(entryName(entry));
        RuleEditorScreen.openForRecipe(
                this, entry.patternId(), title, state == null ? OptionOverrides.NONE : state.recipeOptions());
    }

    private static Component entryName(AggregatePatternSelectionMenu.Entry entry) {
        return entry.outputs().isEmpty()
                ? Component.literal(entry.patternId())
                : entry.outputs().getFirst().what().getDisplayName();
    }

    private boolean inMainTab(double mouseX, double mouseY, int index) {
        int x = leftPos - SIDE_TAB_WIDTH;
        int y = topPos + 7 + index * SIDE_TAB_HEIGHT;
        return mouseX >= x && mouseX < x + SIDE_TAB_WIDTH
                && mouseY >= y && mouseY < y + SIDE_TAB_HEIGHT;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // Debounce typing, then let the server filter the complete recipe list.
        if (recipesTab() && searchDirty && searchBox != null
                && System.currentTimeMillis() - lastSearchAt > 250) {
            searchDirty = false;
            lastSearchAt = System.currentTimeMillis();
            requestResultPage(0);
        }
    }

    private void requestResultPage(int pageIndex) {
        if (searchBox == null) {
            return;
        }
        pendingRequestId = UUID.randomUUID();
        searchPending = true;
        pendingPages.clear();
        pendingTileStates.clear();
        updatePageButtons();
        updateAllButton();
        PacketDistributor.sendToServer(new AggregateSearchPayload(
                pendingRequestId, searchBox.getValue(), searchMode, Math.max(0, pageIndex)));
    }

    /** Called on the render thread when a search result page arrives, also behind the rule editor. */
    private void receiveSearchResult(AggregateSearchResultPayload payload) {
        if (!payload.requestId().equals(pendingRequestId)) {
            return; // stale response from an earlier query
        }
        pendingPages.put(payload.chunkIndex(), payload.entries());
        pendingTileStates.put(payload.chunkIndex(), payload.tileStates());
        if (pendingPages.size() < payload.chunkCount()) {
            return;
        }
        List<AggregatePatternSelectionMenu.Entry> flat = new ArrayList<>(payload.chunkCount() * 64);
        List<AggregatePatternSelectionMenu.TileState> tileStates = new ArrayList<>(payload.chunkCount() * 64);
        for (int index = 0; index < payload.chunkCount(); index++) {
            flat.addAll(pendingPages.get(index));
            tileStates.addAll(pendingTileStates.get(index));
        }
        pendingPages.clear();
        pendingTileStates.clear();
        currentResultPage = payload.resultPageIndex();
        resultPageCount = payload.resultPageCount();
        menu.updateEntries(
                flat,
                tileStates,
                searchBox != null && !searchBox.getValue().isBlank(),
                payload.totalResults(),
                payload.selectedResults());
        // The server re-sends the current page unasked, under the same request id, after every change.
        boolean requested = searchPending;
        searchPending = false;
        scrollRow = SelectionGridScroll.rowAfterResult(
                scrollRow, requested, menu.entries().size(), columns, visibleRows);
        updatePageButtons();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == 256) { // ESC drops focus instead of closing while typing
                searchBox.setFocused(false);
                return true;
            }
            searchBox.keyPressed(keyCode, scanCode, modifiers);
            // Printable keys are inserted later through charTyped, so EditBox returns false
            // here. Still consume them to keep inventory-key bindings (normally E) from
            // reaching AbstractContainerScreen and closing the picker while typing.
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean inScrollbarArea(double mouseX, double mouseY) {
        if (!recipesTab() || menu.entries().size() <= visibleSlots()) {
            return false;
        }
        int trackX = leftPos + GRID_LEFT + columns * SLOT_PITCH - 1 + SCROLLBAR_GAP;
        int trackY = topPos + GRID_TOP;
        return mouseX >= trackX && mouseX < trackX + SCROLLBAR_WIDTH
                && mouseY >= trackY && mouseY < trackY + visibleRows * SLOT_PITCH - 1;
    }

    /** Maps a mouse Y position to a scroll offset so the thumb follows the cursor while dragging. */
    private void scrollToMouse(double mouseY) {
        int total = menu.entries().size();
        if (total <= visibleSlots()) {
            return;
        }
        int trackY = topPos + GRID_TOP;
        int trackHeight = visibleRows * SLOT_PITCH - 1;
        int thumbHeight = thumbHeight(trackHeight, total);
        double relative = (mouseY - trackY - thumbHeight / 2.0) / Math.max(1.0, trackHeight - thumbHeight);
        scrollRow = SelectionGridScroll.rowForThumb(relative, total, columns, visibleRows);
    }

    private int slotIndexAt(double mouseX, double mouseY) {
        int gridRight = leftPos + GRID_LEFT + columns * SLOT_PITCH - 1;
        int gridBottom = topPos + GRID_TOP + visibleRows * SLOT_PITCH - 1;
        if (mouseX < leftPos + GRID_LEFT || mouseX > gridRight
                || mouseY < topPos + GRID_TOP || mouseY > gridBottom) {
            return -1;
        }
        int col = (int) ((mouseX - leftPos - GRID_LEFT) / SLOT_PITCH);
        int row = (int) ((mouseY - topPos - GRID_TOP) / SLOT_PITCH);
        if (col < 0 || col >= columns || row < 0 || row >= visibleRows) {
            return -1;
        }
        int cellX = leftPos + GRID_LEFT + col * SLOT_PITCH;
        int cellY = topPos + GRID_TOP + row * SLOT_PITCH;
        if (mouseX > cellX + SLOT_SIZE || mouseY > cellY + SLOT_SIZE) {
            return -1;
        }
        return row * columns + col;
    }

    private int visibleOrderIndex(int slotIndex) {
        int target = scrollRow * columns + slotIndex;
        return target < menu.entries().size() ? target : -1;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderMainTabs(graphics, mouseX, mouseY);
        if (recipesTab()) {
            renderGrid(graphics, mouseX, mouseY);
            renderScrollbar(graphics, menu.entries().size());
            updateAllButton();
            updatePageButtons();
        } else if (mainTab == MainTab.RULES && rulesPanel != null) {
            rulesPanel.render(graphics, mouseX, mouseY);
        }
        updateRuleButtons();
        renderHoveredTooltip(graphics, mouseX, mouseY);
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        List<AggregatePatternSelectionMenu.Entry> entries = menu.entries();

        if (entries.isEmpty()) {
            graphics.drawCenteredString(
                    font,
                    Component.translatable(searchBox != null && !searchBox.getValue().isBlank()
                            ? "gui.aeallpattern.aggregate_selection.search_no_results"
                            : "gui.aeallpattern.aggregate_selection.empty"),
                    leftPos + imageWidth / 2,
                    topPos + GRID_TOP + 50,
                    0xFF67677A);
            return;
        }
        int hoveredSlot = slotIndexAt(mouseX, mouseY);
        for (int slotIndex = 0; slotIndex < visibleSlots(); slotIndex++) {
            int entryIndex = scrollRow * columns + slotIndex;
            if (entryIndex >= entries.size()) {
                break;
            }
            int col = slotIndex % columns;
            int row = slotIndex / columns;
            int cellX = leftPos + GRID_LEFT + col * SLOT_PITCH;
            int cellY = topPos + GRID_TOP + row * SLOT_PITCH;
            AggregatePatternSelectionMenu.Entry entry = entries.get(entryIndex);
            AggregatePatternSelectionMenu.TileState state = menu.tileState(entryIndex);
            boolean enabled = state != null && state.published();
            boolean hovered = slotIndex == hoveredSlot;

            int fill = enabled
                    ? (hovered ? SELECTED_FILL_HOVER : SELECTED_FILL)
                    : (hovered ? UNSELECTED_FILL_HOVER : UNSELECTED_FILL);
            int outline = enabled ? SELECTED_OUTLINE : UNSELECTED_OUTLINE;

            graphics.fill(cellX, cellY, cellX + SLOT_SIZE, cellY + SLOT_SIZE, fill);
            graphics.renderOutline(cellX, cellY, SLOT_SIZE, SLOT_SIZE, outline);

            boolean ruleExcluded = isRuleExcluded(state);
            boolean excluded = entry.excludedBy() != null || ruleExcluded;
            float alpha = excluded ? 0.25F : (enabled ? 1.0F : 0.45F);
            renderHalfIcon(graphics, primaryInput(entry), cellX + INPUT_ICON_XY, cellY + INPUT_ICON_XY, alpha);
            renderHalfIcon(graphics, primaryOutput(entry), cellX + OUTPUT_ICON_XY, cellY + OUTPUT_ICON_XY, alpha);
            if (excluded) {
                // Filtered or rule-excluded patterns are not published: wash the tile out.
                graphics.fill(cellX, cellY, cellX + SLOT_SIZE, cellY + SLOT_SIZE, 0x88ADB1C2);
            }

            // Diagonal separator: top-left half shows the input, bottom-right half the output.
            for (int step = 0; step < SLOT_SIZE; step++) {
                int px = cellX + step;
                int py = cellY + SLOT_SIZE - 1 - step;
                graphics.fill(px, py, px + 1, py + 1, outline);
            }
            renderTileMarkers(graphics, state, ruleExcluded, cellX, cellY);
        }
    }

    private static boolean isRuleExcluded(AggregatePatternSelectionMenu.TileState state) {
        return state != null && !state.published() && state.decider() == RuleEvaluator.Decider.RULE;
    }

    /** Corner markers: red = excluded by a rule, pin = manual state, gear = own options or ingredients. */
    private static void renderTileMarkers(
            GuiGraphics graphics, AggregatePatternSelectionMenu.TileState state, boolean ruleExcluded,
            int cellX, int cellY) {
        if (state == null) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300); // above the item icons
        if (ruleExcluded) {
            graphics.fill(cellX + SLOT_SIZE - 6, cellY + 1, cellX + SLOT_SIZE - 1, cellY + 6, MARKER_RULE_EXCLUDED);
        }
        if (state.manual() != ManualState.FOLLOW) {
            int color = state.manual() == ManualState.FORCED_ON ? MARKER_FORCED_ON : MARKER_FORCED_OFF;
            graphics.fill(cellX + 1, cellY + 1, cellX + 5, cellY + 5, 0xFF303044);
            graphics.fill(cellX + 2, cellY + 2, cellX + 4, cellY + 4, color);
        }
        if (!state.recipeOptions().isEmpty() || state.ownIngredients()) {
            graphics.fill(cellX + 1, cellY + SLOT_SIZE - 5, cellX + 5, cellY + SLOT_SIZE - 1, 0xFF303044);
            graphics.fill(cellX + 2, cellY + SLOT_SIZE - 4, cellX + 4, cellY + SLOT_SIZE - 2, MARKER_RECIPE_OPTIONS);
        }
        graphics.pose().popPose();
    }

    /** Renders an item icon at 75% size so one input and one output share a single slot. */
    private static void renderHalfIcon(GuiGraphics graphics, ItemStack icon, int x, int y, float alpha) {
        if (icon.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(ICON_SCALE, ICON_SCALE, 1.0F);
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.renderItem(icon, 0, 0);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        graphics.pose().popPose();
    }

    private void renderScrollbar(GuiGraphics graphics, int total) {
        if (total <= visibleSlots()) {
            return;
        }
        int trackX = leftPos + GRID_LEFT + columns * SLOT_PITCH - 1 + SCROLLBAR_GAP;
        int trackY = topPos + GRID_TOP;
        int trackHeight = visibleRows * SLOT_PITCH - 1;
        graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + trackHeight, SCROLLBAR_TRACK);
        int thumbHeight = thumbHeight(trackHeight, total);
        int thumbY = trackY + SelectionGridScroll.thumbOffset(
                scrollRow, trackHeight, thumbHeight, total, columns, visibleRows);
        graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbHeight, SCROLLBAR_THUMB);
    }

    /** Thumb size follows the share of rows that are visible. */
    private int thumbHeight(int trackHeight, int total) {
        int rows = Math.max(1, SelectionGridScroll.totalRows(total, columns));
        return Math.min(trackHeight, Math.max(12, trackHeight * visibleRows / rows));
    }

    private void renderMainTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        renderMainTab(graphics, MainTab.SETTINGS.ordinal(), Icon.COG, mainTab == MainTab.SETTINGS, mouseX, mouseY);
        renderMainTab(graphics, MainTab.RECIPES.ordinal(), Icon.PATTERN_ACCESS_SHOW, recipesTab(), mouseX, mouseY);
        renderMainTab(graphics, MainTab.RULES.ordinal(), Icon.STORAGE_FILTER_EXTRACTABLE_ONLY,
                mainTab == MainTab.RULES, mouseX, mouseY);
    }

    private void renderMainTab(
            GuiGraphics graphics, int index, Icon icon, boolean active, int mouseX, int mouseY) {
        int x = leftPos - SIDE_TAB_WIDTH;
        int y = topPos + 7 + index * SIDE_TAB_HEIGHT;
        Icon background = active
                ? Icon.TOOLBAR_BUTTON_BACKGROUND_FOCUS
                : inMainTab(mouseX, mouseY, index)
                        ? Icon.TOOLBAR_BUTTON_BACKGROUND_HOVER
                        : Icon.TOOLBAR_BUTTON_BACKGROUND;
        background.getBlitter().dest(x, y, SIDE_TAB_WIDTH, SIDE_TAB_HEIGHT).blit(graphics);
        icon.getBlitter().dest(x + 2, y + 3, 18, 18).blit(graphics);
    }

    private boolean isPublished(int entryIndex) {
        AggregatePatternSelectionMenu.TileState state = menu.tileState(entryIndex);
        return state != null && state.published();
    }

    private void updateAllButton() {
        if (allButton != null) {
            allButton.active = !searchDirty && !searchPending && menu.totalRecipeCount() > 0;
        }
    }

    private int pageControlsStartX() {
        int controlsWidth = PAGE_BUTTON_SIZE * 2 + PAGE_LABEL_WIDTH + PAGE_CONTROL_GAP * 2;
        return imageWidth - 8 - controlsWidth;
    }

    private void updatePageButtons() {
        boolean visible = recipesTab() && resultPageCount > 1;
        if (previousPageButton != null) {
            previousPageButton.visible = visible;
            previousPageButton.active = !searchDirty && !searchPending && currentResultPage > 0;
        }
        if (nextPageButton != null) {
            nextPageButton.visible = visible;
            nextPageButton.active = !searchDirty
                    && !searchPending
                    && currentResultPage + 1 < resultPageCount;
        }
    }

    private void renderHoveredTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (inMainTab(mouseX, mouseY, 0)) {
            graphics.renderTooltip(
                    font,
                    Component.translatable("gui.aeallpattern.aggregate_management.settings_tab"),
                    mouseX,
                    mouseY);
            return;
        }
        if (inMainTab(mouseX, mouseY, 1)) {
            graphics.renderTooltip(
                    font,
                    Component.translatable("gui.aeallpattern.aggregate_management.patterns_tab"),
                    mouseX,
                    mouseY);
            return;
        }
        if (inMainTab(mouseX, mouseY, 2)) {
            graphics.renderTooltip(font, Component.translatable(RULES_KEY + "tab"), mouseX, mouseY);
            return;
        }
        if (mainTab == MainTab.RULES) {
            renderRulesTooltip(graphics, mouseX, mouseY);
            return;
        }
        // The settings page owns its widget tooltips. Pattern cells only exist on the
        // selection page, even though their coordinates overlap the settings controls.
        if (!recipesTab()) {
            return;
        }
        int slotIndex = slotIndexAt(mouseX, mouseY);
        if (slotIndex < 0) {
            return;
        }
        int entryIndex = visibleOrderIndex(slotIndex);
        if (entryIndex < 0) {
            return;
        }
        AggregatePatternSelectionMenu.Entry entry = menu.entries().get(entryIndex);
        List<Component> lines = new ArrayList<>();
        lines.add(entryName(entry));
        lines.add(Component.translatable("gui.aeallpattern.aggregate_selection.inputs")
                .withStyle(ChatFormatting.GRAY));
        entry.inputs().stream().limit(9).forEach(stack ->
                lines.add(Component.literal("  " + describe(stack)).withStyle(ChatFormatting.DARK_GRAY)));
        if (entry.inputs().size() > 9) {
            lines.add(Component.literal("  +" + (entry.inputs().size() - 9))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(Component.translatable("gui.aeallpattern.aggregate_selection.outputs")
                .withStyle(ChatFormatting.GRAY));
        entry.outputs().stream().limit(5).forEach(stack ->
                lines.add(Component.literal("  " + describe(stack)).withStyle(ChatFormatting.DARK_GRAY)));
        if (entry.outputs().size() > 5) {
            lines.add(Component.literal("  +" + (entry.outputs().size() - 5))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(Component.translatable(isPublished(entryIndex)
                        ? "gui.aeallpattern.aggregate_selection.selected"
                        : "gui.aeallpattern.aggregate_selection.unselected")
                .withStyle(isPublished(entryIndex) ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        if (entry.excludedBy() != null) {
            lines.add(Component.translatable("gui.aeallpattern.selection.excluded_by."
                            + entry.excludedBy().name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(ChatFormatting.GOLD));
        }
        addRuleTooltipLines(lines, menu.tileState(entryIndex));
        // The hint is the one line that can go when long ingredient lists fill the screen.
        if (lines.size() < MAX_TOOLTIP_LINES) {
            lines.add(Component.translatable(RULES_KEY + "open_recipe").withStyle(ChatFormatting.DARK_GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    /** What decided the tile (a rule or a manual pin) and how many own options it has. */
    private void addRuleTooltipLines(List<Component> lines, AggregatePatternSelectionMenu.TileState state) {
        if (state == null) {
            return;
        }
        if (state.decider() == RuleEvaluator.Decider.MANUAL && state.manual() != ManualState.FOLLOW) {
            boolean on = state.manual() == ManualState.FORCED_ON;
            lines.add(Component.translatable(RULES_KEY + (on ? "manual_on" : "manual_off"))
                    .withStyle(on ? ChatFormatting.AQUA : ChatFormatting.GRAY));
        } else if (state.decider() == RuleEvaluator.Decider.RULE) {
            List<RecipeRule> rules = menu.rules();
            String query = state.ruleIndex() >= 0 && state.ruleIndex() < rules.size()
                    ? rules.get(state.ruleIndex()).query()
                    : "?";
            lines.add(Component.translatable(RULES_KEY + "rule_decided", "#" + (state.ruleIndex() + 1), query)
                    .withStyle(state.published() ? ChatFormatting.BLUE : ChatFormatting.RED));
        }
        if (!state.recipeOptions().isEmpty()) {
            lines.add(Component.translatable(RULES_KEY + "recipe_options", state.recipeOptions().count())
                    .withStyle(ChatFormatting.GOLD));
        }
        if (state.ownIngredients()) {
            lines.add(Component.translatable(RULES_KEY + "own_ingredients").withStyle(ChatFormatting.GOLD));
        }
    }

    private void renderRulesTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (newRuleButton != null && !newRuleButton.active && newRuleButton.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font,
                    Component.translatable(RULES_KEY + "limit_reached", AggregatePatternRules.MAX_RULES),
                    mouseX, mouseY);
            return;
        }
        Component query = rulesPanel == null ? null : rulesPanel.tooltip(mouseX, mouseY);
        if (query != null) {
            graphics.renderTooltip(font, query, mouseX, mouseY);
        }
    }

    private static String describe(GenericStack stack) {
        AEKey key = stack.what();
        String name = key == null ? "?" : key.getDisplayName().getString();
        return name + " x" + stack.amount();
    }

    private static ItemStack primaryOutput(AggregatePatternSelectionMenu.Entry entry) {
        if (entry.outputs().isEmpty()) {
            return ItemStack.EMPTY;
        }
        AEKey key = entry.outputs().getFirst().what();
        return key.wrapForDisplayOrFilter();
    }

    private static ItemStack primaryInput(AggregatePatternSelectionMenu.Entry entry) {
        if (entry.inputs().isEmpty()) {
            return ItemStack.EMPTY;
        }
        AEKey key = entry.inputs().getFirst().what();
        return key.wrapForDisplayOrFilter();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, PANEL_BORDER);
        graphics.renderOutline(leftPos + 3, topPos + 3, imageWidth - 6, imageHeight - 6, PANEL_INNER);
        if (recipesTab()) {
            int searchX = leftPos + 10;
            int searchY = topPos + SEARCH_TOP - 2;
            graphics.fill(searchX, searchY, searchX + searchFieldWidth,
                    searchY + SEARCH_BOX_HEIGHT + 4, SEARCH_FILL);
            graphics.renderOutline(searchX, searchY, searchFieldWidth,
                    SEARCH_BOX_HEIGHT + 4, searchBox != null && searchBox.isFocused()
                            ? SELECTED_OUTLINE : SEARCH_OUTLINE);
        }

        ItemStack machine = machineStack();
        if (!machine.isEmpty()) {
            graphics.renderItem(machine, leftPos + 10, topPos + 7);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFF3A3A50, false);

        if (mainTab == MainTab.RULES) {
            return;
        }
        if (mainTab == MainTab.SETTINGS) {
            if (AggregatePatternConfigScreen.anyFilterRuleOn(menu.getOptions())) {
                int lineY = 199;
                for (var line : font.split(AggregatePatternConfigScreen.filterStatus(menu.filterCounters()),
                        imageWidth - 24).stream().limit(2).toList()) {
                    graphics.drawString(font, line, 12, lineY, 0xFF3A3A50, false);
                    lineY += 9;
                }
            }
            graphics.drawString(
                    font,
                    Component.translatable("gui.aeallpattern.aggregate_config.hint"),
                    12,
                    imageHeight - 18,
                    0xFF67677A,
                    false);
            return;
        }

        String count = Component.translatable(
                        "gui.aeallpattern.aggregate_selection.selected_count",
                        menu.selectedCount(), menu.totalRecipeCount())
                .getString();
        if (searchBox != null && searchBox.getValue().isEmpty()) {
            graphics.drawString(
                    font,
                    font.plainSubstrByWidth(searchHint().getString(), searchBox.getWidth()),
                    14,
                    SEARCH_TOP + 4,
                    0xFF67677A,
                    false);
        }
        int countX = searchToRuleButton != null
                ? (searchToRuleButton.getX() - leftPos + searchToRuleButton.getWidth() + 8)
                : 82;
        boolean showPagination = resultPageCount > 1;
        int countRight = showPagination ? pageControlsStartX() - 4 : imageWidth - 8;
        int countWidth = Math.max(0, countRight - countX);
        if (font.width(count) > countWidth) {
            // A cut sentence would read like a wrong number.
            count = menu.selectedCount() + " / " + menu.totalRecipeCount();
        }
        String visibleCount = font.plainSubstrByWidth(count, countWidth);
        graphics.drawString(font, visibleCount, countX, imageHeight - 18, COUNT_TEXT, false);

        if (showPagination) {
            String page = (currentResultPage + 1) + " / " + resultPageCount;
            int pageLabelX = pageControlsStartX() + PAGE_BUTTON_SIZE + PAGE_CONTROL_GAP;
            graphics.drawCenteredString(
                    font,
                    page,
                    pageLabelX + PAGE_LABEL_WIDTH / 2,
                    imageHeight - 18,
                    0xFF4B4B61);
        }
    }

    private ItemStack machineStack() {
        AggregatePatternRef ref = menu.stack().get(ModDataComponents.AGGREGATE_PATTERN.get());
        if (ref == null) {
            return ItemStack.EMPTY;
        }
        return BuiltInRegistries.BLOCK.get(ref.catalystId()).asItem().getDefaultInstance();
    }
}
