package io.github.langqi99.aeallpattern.client;

import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/** Compact AE-style value row: left click steps up, right click steps down. */
public final class AggregateConfigStepButton extends AbstractWidget {
    private final Supplier<Component> label;
    private final Runnable increase;
    private final Runnable decrease;

    public AggregateConfigStepButton(
            int x, int y, int width, Supplier<Component> label, Component details,
            Runnable increase, Runnable decrease) {
        super(x, y, width, 17, label.get());
        this.label = label;
        this.increase = increase;
        this.decrease = decrease;
        setTooltip(Tooltip.create(details));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(getX(), getY(), getX() + width, getY() + height - 1, isHovered() ? 0xFFE7E7EE : 0xFFC7C7D2);
        graphics.renderOutline(getX(), getY(), width, height - 1, 0xFF777789);
        var font = Minecraft.getInstance().font;
        String text = label.get().getString();
        int available = width - 8;
        String visible = font.width(text) <= available
                ? text
                : font.plainSubstrByWidth(text, Math.max(0, available - font.width("…"))) + "…";
        graphics.drawString(font, visible, getX() + (width - font.width(visible)) / 2, getY() + 4, 0xFF303044, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!active || !visible || (button != 0 && button != 1) || !isMouseOver(mouseX, mouseY)) {
            return false;
        }
        playDownSound(Minecraft.getInstance().getSoundManager());
        (button == 0 ? increase : decrease).run();
        return true;
    }

    @Override
    protected void updateWidgetNarration(net.minecraft.client.gui.narration.@NotNull NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
