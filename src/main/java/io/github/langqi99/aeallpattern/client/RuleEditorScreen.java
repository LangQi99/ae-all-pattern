package io.github.langqi99.aeallpattern.client;

import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.github.langqi99.aeallpattern.network.AggregateIngredientChoicePayload;
import io.github.langqi99.aeallpattern.network.AggregateIngredientsRequestPayload;
import io.github.langqi99.aeallpattern.network.AggregateRecipeOptionsPayload;
import io.github.langqi99.aeallpattern.network.AggregateRuleEditPayload;
import io.github.langqi99.aeallpattern.network.AggregateRulePreviewPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/**
 * Sub-screen of the aggregate pattern screen: edits one rule (query, scope, action, option
 * overrides) or the ingredients and own option overrides of one recipe. Closing returns to the same
 * parent screen.
 */
public final class RuleEditorScreen extends Screen {
    /** Option labels by bit index 0-13 of {@code AggregatePatternOptions.flags()}. */
    private static final String[] OPTION_KEYS = {
            "split_same_items",
            "ignore_output_nbt",
            "skip_probabilistic_main",
            "ignore_probabilistic_byproducts",
            "remove_processing_catalysts",
            "allow_item_substitutions",
            "allow_fluid_substitutions",
            "remove_input_fluids",
            "remove_output_fluids",
            "remove_input_chemicals",
            "remove_output_chemicals",
            "swap_first_and_last_inputs",
            "skip_durability_consuming_recipes",
            "ignore_input_nbt"
    };
    private static final long PREVIEW_DEBOUNCE_MS = 300;
    /** The narrowest window the game allows; wider ones give the option labels more room. */
    private static final int MIN_PANEL_WIDTH = 320;
    private static final int MAX_PANEL_WIDTH = 420;
    /** Three option columns at an 18 px pitch keep both modes within 240 GUI px (auto scale, 1080p). */
    private static final int OPTION_COLUMNS = 3;
    private static final int ROW = 18;
    private static final String KEY = "gui.aeallpattern.aggregate_rules.editor.";
    static final int PANEL_FILL = 0xFFC6C6D0;
    static final int PANEL_OUTLINE = 0xFF777789;
    static final int TEXT_COLOR = 0xFF303044;
    private static final int TITLE_TOOLTIP_WIDTH = 200;
    private static final int INGREDIENT_LABEL_Y = 24;
    private static final int INGREDIENTS_Y = 35;
    private static final int INGREDIENT_PITCH = 20;
    /** As many as fit between the insets; two lines hold the most rows the server sends. */
    private static final int INGREDIENT_COLUMNS = 15;

    private final AggregatePatternSelectionScreen parent;
    private final boolean recipeMode;
    private final int ruleIndex;
    @Nullable
    private final String patternId;
    private String query;
    private AggregateSearchMode scope;
    private RuleAction action;
    private OptionOverrides overrides;
    private final OptionOverrides openedOverrides;
    private final UUID ingredientRequestId = UUID.randomUUID();
    /** The ingredients as the server sent them; null until its answer is there. */
    @Nullable
    private List<IngredientRow> serverRows;
    /** The ingredients as edited in this window. */
    private final List<IngredientRow> rows = new ArrayList<>();

    private final Tooltip noOptionsTooltip = Tooltip.create(Component.translatable(KEY + "no_options"));
    private EditBox queryBox;
    private Button saveButton;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int countY;

    private boolean previewDirty;
    private long lastChangeAt;
    @Nullable
    private UUID previewRequestId;

    private RuleEditorScreen(
            AggregatePatternSelectionScreen parent, Component title, boolean recipeMode, int ruleIndex,
            @Nullable String patternId, String query, AggregateSearchMode scope, RuleAction action,
            OptionOverrides overrides) {
        super(title);
        this.parent = parent;
        this.recipeMode = recipeMode;
        this.ruleIndex = ruleIndex;
        this.patternId = patternId;
        this.query = query;
        this.scope = scope;
        this.action = action;
        this.overrides = overrides;
        this.openedOverrides = overrides;
        this.previewDirty = !recipeMode && !query.isBlank();
    }

    /** Opens the rule editor; {@code index} is -1 for a new rule. */
    public static void openForRule(
            AggregatePatternSelectionScreen parent, int index, String query, AggregateSearchMode scope,
            RuleAction action, OptionOverrides overrides) {
        Component title = Component.translatable(index < 0 ? KEY + "title_new" : KEY + "title_edit");
        Minecraft.getInstance().setScreen(new RuleEditorScreen(
                parent, title, false, index, null, query, scope, action, overrides));
    }

    /** Opens the editor for the ingredients and own option overrides of one recipe. */
    public static void openForRecipe(
            AggregatePatternSelectionScreen parent, String patternId, Component title, OptionOverrides current) {
        RuleEditorScreen screen = new RuleEditorScreen(
                parent, title, true, -1, patternId, "", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS,
                current);
        // Asked here and not in init(), which runs again after every resize and after the picker.
        PacketDistributor.sendToServer(new AggregateIngredientsRequestPayload(screen.ingredientRequestId, patternId));
        Minecraft.getInstance().setScreen(screen);
    }

    private boolean showOptions() {
        return recipeMode || action == RuleAction.SET_OPTIONS;
    }

    @Override
    protected void init() {
        panelWidth = Math.clamp(width - 8, MIN_PANEL_WIDTH, MAX_PANEL_WIDTH);
        left = (width - panelWidth) / 2;
        int queryY = 24;
        int scopeY = queryY + 24;
        int actionY = scopeY + 24;
        countY = actionY + 24;
        int lines = ingredientLines();
        int recipeOptionsY = lines == 0 ? 28 : INGREDIENTS_Y + lines * INGREDIENT_PITCH + 4;
        int optionsY = recipeMode ? recipeOptionsY : countY + 14;
        int optionRows = (OPTION_KEYS.length + OPTION_COLUMNS - 1) / OPTION_COLUMNS;
        int buttonsY = optionsY + (showOptions() ? optionRows * ROW : 0) + 6;
        panelHeight = buttonsY + 28;
        top = Math.max(4, (height - panelHeight) / 2);
        if (!recipeMode) {
            queryBox = addRenderableWidget(new EditBox(
                    font, left + 10, top + queryY, panelWidth - 20, 18, Component.translatable(KEY + "query_hint")));
            queryBox.setMaxLength(RecipeRule.MAX_QUERY_LENGTH);
            queryBox.setHint(Component.translatable(KEY + "query_hint"));
            queryBox.setValue(query);
            queryBox.setResponder(text -> {
                query = text;
                markPreviewDirty();
            });
            int scopeWidth = (panelWidth - 20 - 4) / 3;
            addScopeButton(AggregateSearchMode.OUTPUTS, 0, top + scopeY, scopeWidth, "output");
            addScopeButton(AggregateSearchMode.INPUTS, 1, top + scopeY, scopeWidth, "input");
            addScopeButton(AggregateSearchMode.ALL, 2, top + scopeY, scopeWidth, "all");
            addRenderableWidget(Button.builder(actionLabel(), button -> {
                        action = action == RuleAction.EXCLUDE ? RuleAction.SET_OPTIONS : RuleAction.EXCLUDE;
                        rebuildWidgets();
                    })
                    .bounds(left + 10, top + actionY, panelWidth - 20, 18).build());
        }
        addIngredientSlots();
        if (showOptions()) {
            addOptionButtons(top + optionsY);
        }
        int buttonWidth = recipeMode ? (panelWidth - 20 - 8) / 3 : (panelWidth - 20 - 4) / 2;
        int bx = left + 10;
        if (recipeMode) {
            Button reset = addRenderableWidget(Button.builder(
                            Component.translatable(KEY + "reset_recipe"), button -> resetRecipe())
                    .bounds(bx, top + buttonsY, buttonWidth, 20).build());
            // Without the ingredients there is nothing to take their own choices from.
            reset.active = serverRows != null;
            bx += buttonWidth + 4;
        }
        saveButton = addRenderableWidget(Button.builder(Component.translatable(KEY + "save"), button -> save())
                .bounds(bx, top + buttonsY, buttonWidth, 20).build());
        bx += buttonWidth + 4;
        addRenderableWidget(Button.builder(Component.translatable(KEY + "cancel"), button -> onClose())
                .bounds(bx, top + buttonsY, buttonWidth, 20).build());
        updateSaveButton();
    }

    /** Minecraft calls this after init(); after a key it would give the focus to the next widget. */
    @Override
    protected void setInitialFocus() {
        if (queryBox == null) {
            super.setInitialFocus();
        } else {
            setInitialFocus(queryBox);
        }
    }

    /** Lines of ingredient slots; one while the answer is pending, none for a recipe without any. */
    private int ingredientLines() {
        if (!recipeMode) {
            return 0;
        }
        return serverRows == null ? 1 : (rows.size() + INGREDIENT_COLUMNS - 1) / INGREDIENT_COLUMNS;
    }

    private void addIngredientSlots() {
        for (int index = 0; index < rows.size(); index++) {
            int rowIndex = index;
            addRenderableWidget(new IngredientSlotButton(
                    left + 10 + index % INGREDIENT_COLUMNS * INGREDIENT_PITCH,
                    top + INGREDIENTS_Y + index / INGREDIENT_COLUMNS * INGREDIENT_PITCH,
                    rows.get(index),
                    () -> minecraft.setScreen(new IngredientPickerScreen(
                            this, rows.get(rowIndex), picked -> rows.set(rowIndex, picked)))));
        }
    }

    private void resetRecipe() {
        overrides = OptionOverrides.NONE;
        rows.clear();
        serverRows.forEach(row -> rows.add(row.clear(false)));
        rebuildWidgets();
    }

    private Component actionLabel() {
        return Component.translatable(KEY + "action").append(": ").append(Component.translatable(
                action == RuleAction.EXCLUDE ? KEY + "action_exclude" : KEY + "action_set_options"));
    }

    private void addScopeButton(AggregateSearchMode mode, int slot, int y, int width, String suffix) {
        addRenderableWidget(new AggregateSearchModeButton(
                left + 10 + slot * (width + 2), y, width,
                Component.translatable("gui.aeallpattern.aggregate_selection.search_scope_" + suffix),
                Component.translatable("gui.aeallpattern.aggregate_selection.search_by_" + suffix + ".tooltip"),
                () -> scope == mode,
                () -> {
                    if (scope != mode) {
                        scope = mode;
                        markPreviewDirty();
                    }
                }));
    }

    private void addOptionButtons(int startY) {
        int columnWidth = (panelWidth - 20 - 2 * (OPTION_COLUMNS - 1)) / OPTION_COLUMNS;
        for (int bit = 0; bit < OPTION_KEYS.length; bit++) {
            int bitIndex = bit;
            String base = "gui.aeallpattern.aggregate_config." + OPTION_KEYS[bit];
            addRenderableWidget(new TriStateOptionButton(
                    left + 10 + (bit % OPTION_COLUMNS) * (columnWidth + 2), startY + (bit / OPTION_COLUMNS) * ROW,
                    columnWidth,
                    Component.translatable(base), Component.translatable(base + ".tooltip"),
                    overrides.get(bit), value -> overrides = overrides.with(bitIndex, value)));
        }
    }

    private void markPreviewDirty() {
        previewRequestId = null;
        previewDirty = true;
        lastChangeAt = System.currentTimeMillis();
        updateSaveButton();
    }

    @Override
    public void tick() {
        super.tick();
        if (recipeMode && serverRows == null) {
            serverRows = parent.getMenu().ingredients(ingredientRequestId);
            if (serverRows != null) {
                rows.addAll(serverRows);
                rebuildWidgets();
            }
        }
        if (!recipeMode && previewDirty && System.currentTimeMillis() - lastChangeAt >= PREVIEW_DEBOUNCE_MS) {
            previewDirty = false;
            if (!query.isBlank()) {
                previewRequestId = UUID.randomUUID();
                PacketDistributor.sendToServer(new AggregateRulePreviewPayload(previewRequestId, query, scope));
            }
        }
        updateSaveButton();
    }

    /** Preview answer for the latest request, or null while pending or when there is no query. */
    @Nullable
    private Integer previewCount() {
        if (previewRequestId == null) {
            return null;
        }
        return parent.getMenu().previewCount(previewRequestId);
    }

    private void updateSaveButton() {
        if (saveButton == null) {
            return;
        }
        if (recipeMode) {
            saveButton.active = true;
            return;
        }
        // Such a rule would be saved and do nothing.
        boolean noOptions = action == RuleAction.SET_OPTIONS && overrides.isEmpty();
        saveButton.setTooltip(noOptions ? noOptionsTooltip : null);
        Integer count = previewCount();
        saveButton.active = !query.isBlank() && !previewDirty && count != null && count >= 0 && !noOptions;
    }

    private void save() {
        if (recipeMode) {
            if (!overrides.equals(openedOverrides)) {
                PacketDistributor.sendToServer(new AggregateRecipeOptionsPayload(patternId, overrides));
            }
            List<AggregateIngredientChoicePayload.Change> changes = ingredientChanges();
            if (!changes.isEmpty()) {
                PacketDistributor.sendToServer(new AggregateIngredientChoicePayload(patternId, changes));
            }
        } else {
            RecipeRule rule = new RecipeRule(query, scope, action, overrides);
            PacketDistributor.sendToServer(new AggregateRuleEditPayload(
                    ruleIndex < 0 ? AggregateRuleEditPayload.Op.ADD : AggregateRuleEditPayload.Op.REPLACE,
                    ruleIndex, rule));
        }
        onClose();
    }

    /** The rows that differ from what the server sent. */
    private List<AggregateIngredientChoicePayload.Change> ingredientChanges() {
        List<AggregateIngredientChoicePayload.Change> changes = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            IngredientRow row = rows.get(index);
            if (!row.equals(serverRows.get(index))) {
                changes.add(new AggregateIngredientChoicePayload.Change(
                        row.slot(), row.recipeChoice(), row.patternChoice()));
            }
        }
        return changes;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, PANEL_FILL);
        graphics.renderOutline(left, top, panelWidth, panelHeight, PANEL_OUTLINE);
        String visibleTitle = titleIsCut()
                ? font.plainSubstrByWidth(title.getString(), titleWidth() - font.width("…")) + "…"
                : title.getString();
        graphics.drawString(font, visibleTitle, left + 10, top + 9, TEXT_COLOR, false);
        if (!recipeMode) {
            graphics.drawString(font, countLine(), left + 10, top + countY + 4, TEXT_COLOR, false);
        }
        if (ingredientLines() > 0) {
            graphics.drawString(font, Component.translatable(KEY + "ingredients"),
                    left + 10, top + INGREDIENT_LABEL_Y, TEXT_COLOR, false);
            if (serverRows == null) {
                graphics.drawString(font, "…", left + 10, top + INGREDIENTS_Y + 5, TEXT_COLOR, false);
            }
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (titleIsCut() && mouseX >= left + 10 && mouseX < left + 10 + titleWidth()
                && mouseY >= top + 6 && mouseY < top + 20) {
            graphics.renderTooltip(font, font.split(title, TITLE_TOOLTIP_WIDTH), mouseX, mouseY);
        }
    }

    private int titleWidth() {
        return panelWidth - 20;
    }

    /** A recipe title ends in an item name, which can be longer than the window. */
    private boolean titleIsCut() {
        return font.width(title) > titleWidth();
    }

    private Component countLine() {
        if (query.isBlank()) {
            return Component.empty();
        }
        Integer count = previewCount();
        if (previewDirty || count == null) {
            return Component.translatable(KEY + "live_count", "…");
        }
        if (count < 0) {
            return Component.translatable(KEY + "invalid_query");
        }
        return Component.translatable(KEY + "live_count", count);
    }
}
