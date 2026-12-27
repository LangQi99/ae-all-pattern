package io.github.langqi99.aeallpattern.client;

import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

/** What the crafting confirmation shows in place of AE's list of missing ingredients. */
public final class ShortMissingMessage {
    /** Fits, with the padding, into the three columns of AE's table. */
    private static final int MAX_TEXT_WIDTH = 188;
    private static final int LINE_HEIGHT = 11;
    private static final int PADDING = 6;
    private static final int GAP = 4;
    static final int BOX_COLOR = 0xFF3B2510;

    private ShortMissingMessage() {
    }

    /** What the box says: the sentence with the ordered item, and below it how to get the list back. */
    record Lines<T>(List<T> message, List<T> hint) {
        /** Leaves out the hint, and then the end of a long name, when the box would be higher than the table. */
        static <T> Lines<T> fit(List<T> message, List<T> hint, int tableHeight) {
            var all = new Lines<>(message, hint);
            if (all.boxHeight() <= tableHeight) {
                return all;
            }
            int lines = Math.max(1, (tableHeight - 2 * PADDING) / LINE_HEIGHT);
            return new Lines<>(message.subList(0, Math.min(lines, message.size())), List.of());
        }

        int boxHeight() {
            return (message.size() + hint.size()) * LINE_HEIGHT + (hint.isEmpty() ? 0 : GAP) + 2 * PADDING;
        }
    }

    /** {@code order} is null when another mod started the calculation, so that the item is unknown. */
    static Component text(@Nullable GenericStack order) {
        if (order == null) {
            return Component.translatable("gui.aeallpattern.short_missing.message_unknown");
        }
        return Component.translatable("gui.aeallpattern.short_missing.message",
                Component.literal(amount(order)).append(order.what().getDisplayName()));
    }

    /** What stands in front of the name: items are counted ("64× "), fluids bring a unit ("2 B "). */
    static String amount(GenericStack order) {
        String separator = order.what().getUnitSymbol() == null ? "× " : " ";
        return order.what().formatAmount(order.amount(), AmountFormat.FULL) + separator;
    }

    /** Draws the message in a box of its own on AE's table, so that every texture pack keeps it readable. */
    public static void draw(GuiGraphics graphics, Font font, @Nullable GenericStack order, Rect2i table) {
        var lines = Lines.fit(
                font.split(text(order), MAX_TEXT_WIDTH),
                font.split(Component.translatable("gui.aeallpattern.short_missing.hint"), MAX_TEXT_WIDTH),
                table.getHeight());
        int width = Math.max(widest(font, lines.message()), widest(font, lines.hint())) + 2 * PADDING;
        int height = lines.boxHeight();
        int centerX = table.getX() + table.getWidth() / 2;
        int left = centerX - width / 2;
        int top = table.getY() + (table.getHeight() - height) / 2;
        graphics.fill(left, top, left + width, top + height, BOX_COLOR);
        graphics.renderOutline(left, top, width, height, 0xFFE09A3E);
        int y = drawCentered(graphics, font, lines.message(), centerX, top + PADDING + 1, 0xFFFFD27A);
        drawCentered(graphics, font, lines.hint(), centerX, y + GAP, 0xFFD0B48C);
    }

    private static int widest(Font font, List<FormattedCharSequence> lines) {
        return lines.stream().mapToInt(font::width).max().orElse(0);
    }

    private static int drawCentered(
            GuiGraphics graphics, Font font, List<FormattedCharSequence> lines, int centerX, int y, int color) {
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, centerX - font.width(line) / 2, y, color, false);
            y += LINE_HEIGHT;
        }
        return y;
    }
}
