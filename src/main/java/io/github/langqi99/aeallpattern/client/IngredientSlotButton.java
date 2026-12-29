package io.github.langqi99.aeallpattern.client;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;

/** One ingredient of a recipe: the leading item with its amount; clickable when there is a choice. */
final class IngredientSlotButton extends AbstractButton {
    static final int SIZE = 18;
    private static final String KEY = "gui.aeallpattern.aggregate_rules.editor.ingredient.";

    private final IngredientRow row;
    private final Runnable open;

    IngredientSlotButton(int x, int y, IngredientRow row, Runnable open) {
        super(x, y, SIZE, SIZE, row.shown().getDisplayName());
        this.row = row;
        this.open = open;
        this.active = row.choosable();
        setTooltip(Tooltip.create(details(row)));
    }

    IngredientRow row() {
        return row;
    }

    private static Component details(IngredientRow row) {
        MutableComponent text = Component.empty();
        for (Component line : AEKeyRendering.getTooltip(row.shown())) {
            if (!text.getSiblings().isEmpty()) {
                text.append("\n");
            }
            text.append(line);
        }
        if (row.choosable()) {
            String source = switch (row.source()) {
                case RECIPE -> "from_recipe";
                case PATTERN -> "from_pattern";
                case AUTOMATIC -> "automatic";
            };
            text.append("\n").append(Component.translatable(KEY + source).withStyle(ChatFormatting.GRAY));
            text.append("\n").append(Component.translatable(KEY + "choose").withStyle(ChatFormatting.DARK_GRAY));
        }
        return text;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int background = active && isHoveredOrFocused() ? 0xFFE7E7EE : 0xFFB8B8C3;
        graphics.fill(getX(), getY(), getX() + width, getY() + height, background);
        graphics.renderOutline(getX(), getY(), width, height,
                row.choosable() ? AggregatePatternSelectionScreen.SELECTED_OUTLINE : RuleEditorScreen.PANEL_OUTLINE);
        Minecraft minecraft = Minecraft.getInstance();
        AEKey key = row.shown();
        AEKeyRendering.drawInGui(minecraft, graphics, getX() + 1, getY() + 1, key);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300); // above the item icon
        if (row.choosable()) {
            // A tab of the frame in the top right corner with an arrow pointing down.
            int x = getX() + width - 8;
            int y = getY() + 1;
            graphics.fill(x, y, x + 7, y + 5, AggregatePatternSelectionScreen.SELECTED_OUTLINE);
            for (int step = 0; step < 3; step++) {
                graphics.fill(x + 1 + step, y + 1 + step, x + 6 - step, y + 2 + step,
                        AggregatePatternSelectionScreen.PANEL_INNER);
            }
        }
        long amount = row.automatic().amount();
        if (amount != 1) {
            String text = key.formatAmount(amount, AmountFormat.SLOT);
            float scale = Math.min(1.0F, (width - 2.0F) / minecraft.font.width(text));
            graphics.pose().translate(getX() + width - 1, getY() + height - 1, 0);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(minecraft.font, text, -minecraft.font.width(text) + 1, -8, 0xFFFFFFFF, true);
        }
        graphics.pose().popPose();
    }

    @Override
    public void onPress() {
        open.run();
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
