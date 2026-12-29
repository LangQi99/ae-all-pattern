package io.github.langqi99.aeallpattern.client;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSearch;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/**
 * Picks the item of one ingredient from its candidates, for the recipe or for the whole pattern.
 * The result goes back to the recipe window, which saves it.
 */
final class IngredientPickerScreen extends Screen {
    static final int COLUMNS = 10;
    private static final int VISIBLE_ROWS = 6;
    private static final int CELL = 18;
    private static final int PANEL_WIDTH = 212;
    private static final int PANEL_HEIGHT = 216;
    private static final int INSET = 12;
    private static final int CONTENT_WIDTH = PANEL_WIDTH - 2 * INSET;
    private static final int SEARCH_Y = 22;
    private static final int GRID_Y = 44;
    private static final int SCOPE_Y = 160;
    private static final int BUTTONS_Y = 188;
    private static final int SCROLLBAR_X = INSET + COLUMNS * CELL + 2;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final String KEY = "gui.aeallpattern.aggregate_rules.editor.ingredient.";

    private final Screen parent;
    private final IngredientRow row;
    private final Consumer<IngredientRow> onPick;
    private final Function<AEKey, String> names = AggregatePatternSearch.cachingNameLookup();
    private boolean wholePattern;
    private String search = "";
    private List<AEItemKey> shown;
    private EditBox searchBox;
    private int scrollRow;
    private boolean draggingScrollbar;
    private int left;
    private int top;

    IngredientPickerScreen(Screen parent, IngredientRow row, Consumer<IngredientRow> onPick) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
        this.row = row;
        this.onPick = onPick;
        this.wholePattern = row.source() == IngredientRow.Source.PATTERN;
        this.shown = row.candidates();
        int markedRow = SelectionGridScroll.rowForEntry(shown.indexOf(row.shown()), COLUMNS);
        if (markedRow >= VISIBLE_ROWS) {
            scrollRow = SelectionGridScroll.clampRow(
                    markedRow - VISIBLE_ROWS / 2, shown.size(), COLUMNS, VISIBLE_ROWS);
        }
    }

    /** The candidates that match the search, in the order of the grid. */
    List<AEItemKey> shown() {
        return shown;
    }

    /** Left edge of the cell of a shown item; only meaningful while that item is scrolled into view. */
    int cellX(int index) {
        return left + INSET + index % COLUMNS * CELL;
    }

    int cellY(int index) {
        return top + GRID_Y + (index / COLUMNS - scrollRow) * CELL;
    }

    @Override
    protected void init() {
        left = (width - PANEL_WIDTH) / 2;
        top = Math.max(4, (height - PANEL_HEIGHT) / 2);
        Component hint = Component.translatable(KEY + "search_hint");
        searchBox = addRenderableWidget(new EditBox(
                font, left + INSET, top + SEARCH_Y, CONTENT_WIDTH, 16, hint));
        searchBox.setMaxLength(64);
        searchBox.setHint(hint);
        searchBox.setValue(search);
        searchBox.setResponder(this::filter);
        int half = (CONTENT_WIDTH - 2) / 2;
        addScopeButton(false, left + INSET, half, "scope_recipe");
        addScopeButton(true, left + INSET + half + 2, half, "scope_pattern");
        addRenderableWidget(Button.builder(
                        Component.translatable(KEY + "automatic"), button -> pick(row.clear(wholePattern)))
                .bounds(left + INSET, top + BUTTONS_Y, half, 20)
                .tooltip(Tooltip.create(Component.translatable(KEY + "automatic.tooltip")))
                .build());
        addRenderableWidget(Button.builder(
                        Component.translatable("gui.aeallpattern.aggregate_rules.editor.cancel"), button -> onClose())
                .bounds(left + INSET + half + 2, top + BUTTONS_Y, half, 20)
                .build());
    }

    /** Minecraft calls this after init(); after a key it would give the focus to the next widget. */
    @Override
    protected void setInitialFocus() {
        setInitialFocus(searchBox);
    }

    private void addScopeButton(boolean whole, int x, int width, String name) {
        addRenderableWidget(new AggregateSearchModeButton(
                x, top + SCOPE_Y, width,
                Component.translatable(KEY + name), Component.translatable(KEY + name + ".tooltip"),
                () -> wholePattern == whole, () -> wholePattern = whole));
    }

    private void filter(String text) {
        search = text;
        var query = AggregatePatternSearch.SearchQuery.parse(text);
        shown = row.candidates().stream().filter(item -> query.matches(item, names)).toList();
        scrollRow = 0;
    }

    private void pick(IngredientRow picked) {
        onPick.accept(picked);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int itemAt(double mouseX, double mouseY) {
        double x = mouseX - left - INSET;
        double y = mouseY - top - GRID_Y;
        if (x < 0 || y < 0 || x >= COLUMNS * CELL || y >= VISIBLE_ROWS * CELL) {
            return -1;
        }
        int index = (scrollRow + (int) y / CELL) * COLUMNS + (int) x / CELL;
        return index < shown.size() ? index : -1;
    }

    private boolean scrollable() {
        return shown.size() > COLUMNS * VISIBLE_ROWS;
    }

    private int thumbHeight() {
        int track = VISIBLE_ROWS * CELL;
        return Math.max(12, track * VISIBLE_ROWS / SelectionGridScroll.totalRows(shown.size(), COLUMNS));
    }

    private void scrollToMouse(double mouseY) {
        int thumb = thumbHeight();
        double relative = (mouseY - top - GRID_Y - thumb / 2.0) / Math.max(1, VISIBLE_ROWS * CELL - thumb);
        scrollRow = SelectionGridScroll.rowForThumb(relative, shown.size(), COLUMNS, VISIBLE_ROWS);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (scrollable() && mouseX >= left + SCROLLBAR_X && mouseX < left + SCROLLBAR_X + SCROLLBAR_WIDTH
                    && mouseY >= top + GRID_Y && mouseY < top + GRID_Y + VISIBLE_ROWS * CELL) {
                draggingScrollbar = true;
                scrollToMouse(mouseY);
                return true;
            }
            int index = itemAt(mouseX, mouseY);
            if (index >= 0) {
                pick(row.choose(shown.get(index), wholePattern));
                return true;
            }
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        // A click on a scope takes the focus; typing should still search.
        setFocused(searchBox);
        return handled;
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
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollRow = SelectionGridScroll.scrollByWheel(
                scrollRow, scrollY, hasShiftDown(), shown.size(), COLUMNS, VISIBLE_ROWS);
        return true;
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, RuleEditorScreen.PANEL_FILL);
        graphics.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, RuleEditorScreen.PANEL_OUTLINE);
        graphics.drawString(font, title, left + INSET, top + 8, RuleEditorScreen.TEXT_COLOR, false);
        renderGrid(graphics, itemAt(mouseX, mouseY));
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int hovered = itemAt(mouseX, mouseY);
        if (hovered >= 0) {
            graphics.renderComponentTooltip(font, AEKeyRendering.getTooltip(shown.get(hovered)), mouseX, mouseY);
        }
    }

    private void renderGrid(GuiGraphics graphics, int hovered) {
        if (shown.isEmpty()) {
            Component none = Component.translatable(KEY + "no_results");
            graphics.drawString(font, none, left + (PANEL_WIDTH - font.width(none)) / 2,
                    top + GRID_Y + VISIBLE_ROWS * CELL / 2 - 4, AggregatePatternSelectionScreen.COUNT_TEXT, false);
            return;
        }
        int first = scrollRow * COLUMNS;
        int end = Math.min(shown.size(), first + COLUMNS * VISIBLE_ROWS);
        AEKey marked = row.shown();
        for (int index = first; index < end; index++) {
            AEItemKey item = shown.get(index);
            int x = cellX(index);
            int y = cellY(index);
            boolean selected = item.equals(marked);
            int fill = selected
                    ? (index == hovered ? AggregatePatternSelectionScreen.SELECTED_FILL_HOVER
                            : AggregatePatternSelectionScreen.SELECTED_FILL)
                    : (index == hovered ? AggregatePatternSelectionScreen.UNSELECTED_FILL_HOVER
                            : AggregatePatternSelectionScreen.UNSELECTED_FILL);
            graphics.fill(x, y, x + CELL, y + CELL, fill);
            graphics.renderOutline(x, y, CELL, CELL, selected
                    ? AggregatePatternSelectionScreen.SELECTED_OUTLINE
                    : AggregatePatternSelectionScreen.UNSELECTED_OUTLINE);
            AEKeyRendering.drawInGui(minecraft, graphics, x + 1, y + 1, item);
        }
        if (scrollable()) {
            int x = left + SCROLLBAR_X;
            int y = top + GRID_Y;
            int track = VISIBLE_ROWS * CELL;
            graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + track, AggregatePatternSelectionScreen.SCROLLBAR_TRACK);
            int thumb = thumbHeight();
            int thumbY = y + SelectionGridScroll.thumbOffset(
                    scrollRow, track, thumb, shown.size(), COLUMNS, VISIBLE_ROWS);
            graphics.fill(x, thumbY, x + SCROLLBAR_WIDTH, thumbY + thumb,
                    AggregatePatternSelectionScreen.SCROLLBAR_THUMB);
        }
    }
}
