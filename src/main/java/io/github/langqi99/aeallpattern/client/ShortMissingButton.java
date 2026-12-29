package io.github.langqi99.aeallpattern.client;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.IconButton;
import io.github.langqi99.aeallpattern.config.AeAllPatternClientConfig;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Switches the crafting confirmation between AE's list of missing ingredients and a short message. */
public final class ShortMissingButton extends IconButton {
    public ShortMissingButton() {
        super(button -> AeAllPatternClientConfig.setShortMissingMessage(
                !AeAllPatternClientConfig.shortMissingMessage()));
    }

    @Override
    protected Icon getIcon() {
        // AE2 for 1.21.1 no longer draws WHITELIST and BLACKLIST.
        return AeAllPatternClientConfig.shortMissingMessage()
                ? Icon.STORAGE_FILTER_EXTRACTABLE_NONE
                : Icon.STORAGE_FILTER_EXTRACTABLE_ONLY;
    }

    @Override
    public List<Component> getTooltipMessage() {
        return List.of(
                Component.translatable("gui.aeallpattern.short_missing.title"),
                Component.translatable(AeAllPatternClientConfig.shortMissingMessage()
                        ? "gui.aeallpattern.short_missing.as_message"
                        : "gui.aeallpattern.short_missing.as_list"));
    }
}
