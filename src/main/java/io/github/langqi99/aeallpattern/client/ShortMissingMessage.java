package io.github.langqi99.aeallpattern.client;

import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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

    private ShortMissingMessage() {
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

    /** Draws the message in a box of its own around the given point, so that every texture pack keeps it readable. */
    public static void draw(GuiGraphics graphics, Font font, @Nullable GenericStack order, int centerX, int centerY) {
        List<FormattedCharSequence> message = font.split(text(order), MAX_TEXT_WIDTH);
        List<FormattedCharSequence> hint = font.split(
                Component.translatable("gui.aeallpattern.short_missing.hint"), MAX_TEXT_WIDTH);
        int width = Math.max(widest(font, message), widest(font, hint)) + 2 * PADDING;
        int height = (message.size() + hint.size()) * LINE_HEIGHT + GAP + 2 * PADDING;
        int left = centerX - width / 2;
        int top = centerY - height / 2;
        graphics.fill(left, top, left + width, top + height, 0xDD3B2510);
        graphics.renderOutline(left, top, width, height, 0xFFE09A3E);
        int y = drawCentered(graphics, font, message, centerX, top + PADDING + 1, 0xFFFFD27A);
        drawCentered(graphics, font, hint, centerX, y + GAP, 0xFFD0B48C);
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
