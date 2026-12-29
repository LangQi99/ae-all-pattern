package io.github.langqi99.aeallpattern.client;

import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/** Option row that cycles Default (null), On, Off; used by the rule and per-recipe option editor. */
public final class TriStateOptionButton extends AbstractButton {
    /** Instead of the word, which would leave long labels no room in the narrow editor columns. */
    private static final String DEFAULT_SIGN = "–";

    private final Component label;
    private final Component details;
    private final Consumer<Boolean> onChange;
    @Nullable
    private Boolean value;

    public TriStateOptionButton(
            int x, int y, int width, Component label, Component details,
            @Nullable Boolean initial, Consumer<Boolean> onChange) {
        super(x, y, width, 17, label);
        this.label = label;
        this.details = details;
        this.value = initial;
        this.onChange = onChange;
        refreshTooltip();
    }

    /** The button may cut the label and shows only a sign for the default, so the tooltip has both in full. */
    private void refreshTooltip() {
        setTooltip(Tooltip.create(label.copy().append(": ").append(stateName()).append("\n").append(details)));
    }

    private Component stateName() {
        return Component.translatable("gui.aeallpattern.aggregate_rules.editor."
                + (value == null ? "default" : value ? "on" : "off"));
    }

    @Nullable
    public Boolean value() {
        return value;
    }

    /** Default -> On -> Off -> Default. */
    @Nullable
    static Boolean next(@Nullable Boolean current) {
        if (current == null) {
            return Boolean.TRUE;
        }
        return current ? Boolean.FALSE : null;
    }

    @Override
    public void onPress() {
        value = next(value);
        refreshTooltip();
        onChange.accept(value);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int background = isHoveredOrFocused() ? 0xFFE7E7EE
                : value == null ? 0xFFB8B8C3 : value ? 0xFFC7DFE2 : 0xFFE2CDCD;
        int outline = value == null ? 0xFF777789 : value ? 0xFF2F929D : 0xFF9D2F2F;
        graphics.fill(getX(), getY(), getX() + width, getY() + height - 1, background);
        graphics.renderOutline(getX(), getY(), width, height - 1, outline);
        var font = Minecraft.getInstance().font;
        Component state = value == null ? Component.literal(DEFAULT_SIGN) : stateName();
        int color = value == null ? 0xFF666674 : 0xFF303044;
        int labelWidth = Math.max(0, width - 12 - font.width(state));
        String full = label.getString();
        String visible = font.width(full) <= labelWidth
                ? full
                : font.plainSubstrByWidth(full, Math.max(0, labelWidth - font.width("…"))) + "…";
        graphics.drawString(font, visible, getX() + 4, getY() + 4, color, false);
        graphics.drawString(font, state, getX() + width - 4 - font.width(state), getY() + 4, color, false);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
