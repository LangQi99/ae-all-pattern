package io.github.langqi99.aeallpattern.client;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.github.langqi99.aeallpattern.network.AggregateRuleEditPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Rules tab of {@link AggregatePatternSelectionScreen}: the ordered rule list with per-row move,
 * edit and delete buttons. A plain helper owned by the screen, which forwards render, mouse and
 * scroll events to it while the tab is active. Every row action goes to the server as an
 * {@link AggregateRuleEditPayload}; the list redraws from the rules sync the server answers with.
 */
final class RulesTabPanel {
    private static final String KEY = "gui.aeallpattern.aggregate_rules.";
    /** Two text lines: beside scope, action and match count nothing is left for the query in a small window. */
    private static final int ROW_HEIGHT = 27;
    private static final int ROW_BUTTON_Y = 2;
    private static final int QUERY_Y = 4;
    private static final int DETAILS_Y = 16;
    private static final int ROW_BUTTON_SIZE = 12;
    private static final int ROW_BUTTON_GAP = 2;
    private static final String[] ROW_BUTTON_GLYPHS = {"▲", "▼", "✎", "✕"};
    private static final int BUTTON_UP = 0;
    private static final int BUTTON_DOWN = 1;
    private static final int BUTTON_EDIT = 2;
    private static final int BUTTON_DELETE = 3;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int TEXT_GAP = 6;

    private static final int ROW_FILL = 0xFFB8B8C3;
    private static final int ROW_FILL_ALT = 0xFFC0C0CA;
    private static final int ROW_FILL_HOVER = 0xFFD0D0DA;
    private static final int BUTTON_FILL = 0xFFD6D6DE;
    private static final int BUTTON_FILL_HOVER = 0xFFE7E7EE;
    private static final int BUTTON_FILL_INACTIVE = 0xFFA4A4B0;
    private static final int OUTLINE = 0xFF777789;
    private static final int TEXT = 0xFF303044;
    private static final int TEXT_DIM = 0xFF5A5A6E;
    private static final int TEXT_INACTIVE = 0xFF808090;
    private static final int TEXT_EXCLUDE = 0xFF9D2F2F;
    private static final int TEXT_OPTIONS = 0xFF2F6F9D;
    private static final int SCROLLBAR_TRACK = 0xFFA7A9B8;
    private static final int SCROLLBAR_THUMB = 0xFF686A7D;

    private final AggregatePatternSelectionScreen screen;
    private final AggregatePatternSelectionMenu menu;
    private final Font font;
    private int x;
    private int y;
    private int width;
    private int height;
    private int scrollRow;

    RulesTabPanel(AggregatePatternSelectionScreen screen, AggregatePatternSelectionMenu menu, Font font) {
        this.screen = screen;
        this.menu = menu;
        this.font = font;
    }

    /** Sets the list area in absolute GUI coordinates; called from the screen's {@code init}. */
    void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        clampScroll();
    }

    private int visibleRows() {
        return Math.max(1, height / ROW_HEIGHT);
    }

    private void clampScroll() {
        int max = Math.max(0, menu.rules().size() - visibleRows());
        scrollRow = Math.max(0, Math.min(scrollRow, max));
    }

    private boolean hasScrollbar() {
        return menu.rules().size() > visibleRows();
    }

    private int rowRight() {
        return x + width - SCROLLBAR_WIDTH - 2;
    }

    private int buttonX(int button) {
        int buttonsWidth = ROW_BUTTON_GLYPHS.length * ROW_BUTTON_SIZE + (ROW_BUTTON_GLYPHS.length - 1) * ROW_BUTTON_GAP;
        return rowRight() - 3 - buttonsWidth + button * (ROW_BUTTON_SIZE + ROW_BUTTON_GAP);
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY) {
        clampScroll();
        List<RecipeRule> rules = menu.rules();
        if (rules.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable(KEY + "empty"),
                    x + width / 2, y + height / 2 - 4, 0xFF67677A);
            return;
        }
        int hoveredRow = rowAt(mouseX, mouseY);
        int rows = Math.min(visibleRows(), rules.size() - scrollRow);
        for (int visible = 0; visible < rows; visible++) {
            int index = scrollRow + visible;
            renderRow(graphics, index, rules.get(index), y + visible * ROW_HEIGHT, index == hoveredRow,
                    mouseX, mouseY);
        }
        if (hasScrollbar()) {
            int trackX = x + width - SCROLLBAR_WIDTH;
            int trackHeight = visibleRows() * ROW_HEIGHT - 1;
            graphics.fill(trackX, y, trackX + SCROLLBAR_WIDTH, y + trackHeight, SCROLLBAR_TRACK);
            int thumbHeight = Math.max(12, trackHeight * visibleRows() / rules.size());
            int maxScroll = rules.size() - visibleRows();
            int thumbY = y + (trackHeight - thumbHeight) * scrollRow / Math.max(1, maxScroll);
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbHeight, SCROLLBAR_THUMB);
        }
    }

    private void renderRow(
            GuiGraphics graphics, int index, RecipeRule rule, int rowY, boolean hovered, int mouseX, int mouseY) {
        int fill = hovered ? ROW_FILL_HOVER : index % 2 == 0 ? ROW_FILL : ROW_FILL_ALT;
        graphics.fill(x, rowY, rowRight(), rowY + ROW_HEIGHT - 1, fill);

        int textX = x + 3;
        graphics.drawString(font, "#" + (index + 1), textX, rowY + QUERY_Y, TEXT_DIM, false);
        int queryX = textX + font.width("#" + menu.rules().size()) + TEXT_GAP;
        graphics.drawString(font, truncate(rule.query(), buttonX(0) - TEXT_GAP - queryX),
                queryX, rowY + QUERY_Y, TEXT, false);

        Component scope = scopeLabel(rule.scope());
        graphics.drawString(font, scope, textX, rowY + DETAILS_Y, TEXT_DIM, false);
        graphics.drawString(font, actionLabel(rule), textX + font.width(scope) + TEXT_GAP, rowY + DETAILS_Y,
                rule.action() == RuleAction.EXCLUDE ? TEXT_EXCLUDE : TEXT_OPTIONS, false);
        Component count = Component.translatable(KEY + "matches", countText(index));
        graphics.drawString(font, count, rowRight() - 3 - font.width(count), rowY + DETAILS_Y, TEXT_DIM, false);

        int buttonY = rowY + ROW_BUTTON_Y;
        for (int button = 0; button < ROW_BUTTON_GLYPHS.length; button++) {
            int bx = buttonX(button);
            boolean active = buttonActive(index, button);
            boolean over = mouseX >= bx && mouseX < bx + ROW_BUTTON_SIZE
                    && mouseY >= buttonY && mouseY < buttonY + ROW_BUTTON_SIZE;
            int buttonFill = !active ? BUTTON_FILL_INACTIVE : over ? BUTTON_FILL_HOVER : BUTTON_FILL;
            graphics.fill(bx, buttonY, bx + ROW_BUTTON_SIZE, buttonY + ROW_BUTTON_SIZE, buttonFill);
            graphics.renderOutline(bx, buttonY, ROW_BUTTON_SIZE, ROW_BUTTON_SIZE, OUTLINE);
            String glyph = ROW_BUTTON_GLYPHS[button];
            graphics.drawString(font, glyph, bx + (ROW_BUTTON_SIZE - font.width(glyph) + 1) / 2, buttonY + 2,
                    active ? TEXT : TEXT_INACTIVE, false);
        }
    }

    private String truncate(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static Component scopeLabel(AggregateSearchMode scope) {
        String suffix = switch (scope) {
            case OUTPUTS -> "output";
            case INPUTS -> "input";
            case ALL -> "all";
        };
        return Component.translatable("gui.aeallpattern.aggregate_selection.search_scope_" + suffix);
    }

    private static Component actionLabel(RecipeRule rule) {
        return rule.action() == RuleAction.EXCLUDE
                ? Component.translatable(KEY + "action_exclude")
                : Component.translatable(KEY + "options_changed", rule.overrides().count());
    }

    /** Catalog match count from the last rules sync; "?" while unknown or for an invalid query. */
    private String countText(int index) {
        List<Integer> counts = menu.ruleMatchCounts();
        if (index >= counts.size() || counts.get(index) < 0) {
            return "?";
        }
        return String.valueOf(counts.get(index));
    }

    private boolean buttonActive(int index, int button) {
        return switch (button) {
            case BUTTON_UP -> index > 0;
            case BUTTON_DOWN -> index < menu.rules().size() - 1;
            default -> true;
        };
    }

    /** Rule index under the mouse, or -1. */
    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= rowRight() || mouseY < y) {
            return -1;
        }
        int visible = (int) ((mouseY - y) / ROW_HEIGHT);
        if (visible >= visibleRows()) {
            return -1;
        }
        int index = scrollRow + visible;
        return index < menu.rules().size() ? index : -1;
    }

    /** Row button under the mouse for the given row, or -1. */
    private int buttonAt(int index, double mouseX, double mouseY) {
        int buttonY = y + (index - scrollRow) * ROW_HEIGHT + ROW_BUTTON_Y;
        if (mouseY < buttonY || mouseY >= buttonY + ROW_BUTTON_SIZE) {
            return -1;
        }
        for (int button = 0; button < ROW_BUTTON_GLYPHS.length; button++) {
            int bx = buttonX(button);
            if (mouseX >= bx && mouseX < bx + ROW_BUTTON_SIZE) {
                return button;
            }
        }
        return -1;
    }

    boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return false;
        }
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        int button = buttonAt(index, mouseX, mouseY);
        if (button < 0 || menu.isRuleEditPending() || !buttonActive(index, button)) {
            return button >= 0;
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        RecipeRule rule = menu.rules().get(index);
        switch (button) {
            case BUTTON_UP -> send(AggregateRuleEditPayload.Op.MOVE_UP, index);
            case BUTTON_DOWN -> send(AggregateRuleEditPayload.Op.MOVE_DOWN, index);
            case BUTTON_EDIT -> RuleEditorScreen.openForRule(
                    screen, index, rule.query(), rule.scope(), rule.action(), rule.overrides());
            case BUTTON_DELETE -> send(AggregateRuleEditPayload.Op.DELETE, index);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void send(AggregateRuleEditPayload.Op op, int index) {
        menu.markRuleEditPending();
        PacketDistributor.sendToServer(new AggregateRuleEditPayload(op, index, null));
    }

    boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta == 0 || mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) {
            return false;
        }
        scrollRow -= (int) Math.signum(delta);
        clampScroll();
        return true;
    }

    /** Full query of the hovered row while the mouse is over its text, or null. */
    @Nullable
    Component tooltip(int mouseX, int mouseY) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0 || mouseX >= buttonX(0)) {
            return null;
        }
        return Component.literal(menu.rules().get(index).query());
    }
}
