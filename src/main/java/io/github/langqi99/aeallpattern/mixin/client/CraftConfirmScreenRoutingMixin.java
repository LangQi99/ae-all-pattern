package io.github.langqi99.aeallpattern.mixin.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import appeng.client.gui.widgets.ITooltip;
import appeng.client.gui.me.crafting.CraftConfirmScreen;
import appeng.client.gui.me.crafting.CraftConfirmTableRenderer;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingPlanSummary;
import appeng.menu.me.crafting.CraftingPlanSummaryEntry;
import appeng.api.stacks.GenericStack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import io.github.langqi99.aeallpattern.client.RoutingOptionButton;
import io.github.langqi99.aeallpattern.client.RoutingPolicyEditor;
import io.github.langqi99.aeallpattern.client.RoutingPolicyPanelBackground;
import io.github.langqi99.aeallpattern.client.RoutingQualificationButton;
import io.github.langqi99.aeallpattern.client.RoutingTooltipArea;
import io.github.langqi99.aeallpattern.client.ShortMissingButton;
import io.github.langqi99.aeallpattern.client.ShortMissingMessage;
import io.github.langqi99.aeallpattern.config.AeAllPatternClientConfig;
import io.github.langqi99.aeallpattern.tianshu.CraftConfirmRoutingMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds a compact, temporary route-policy popover to AE's native confirmation screen, and a button that
 * replaces the list of missing ingredients with a short message.
 */
@Mixin(value = CraftConfirmScreen.class, remap = false)
public abstract class CraftConfirmScreenRoutingMixin extends AEBaseScreen<CraftConfirmMenu> {
    @Unique
    private static final int AEALLPATTERN_PANEL_WIDTH = 184;
    @Unique
    private static final int AEALLPATTERN_PANEL_HEIGHT = 154;
    /** Where AE's table starts; it has three columns, and a cell with its border measures 68 x 23 px. */
    @Unique
    private static final int AEALLPATTERN_TABLE_X = 9;
    @Unique
    private static final int AEALLPATTERN_TABLE_Y = 19;

    @Unique
    private RoutingOptionButton aeallpattern$routeButton;
    @Unique
    private RoutingPolicyPanelBackground aeallpattern$panel;
    @Unique
    private RoutingPolicyEditor aeallpattern$editor;
    @Unique
    private AETextField aeallpattern$priorityField;
    @Unique
    private RoutingTooltipArea aeallpattern$feasibilityHelp;
    @Unique
    private RoutingQualificationButton aeallpattern$byproductOrders;
    @Unique
    private RoutingQualificationButton aeallpattern$amplifyingCycles;
    @Unique
    private boolean aeallpattern$expanded;
    @Unique
    private boolean aeallpattern$syncingPriority;

    protected CraftConfirmScreenRoutingMixin(
            CraftConfirmMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void aeallpattern$addRouteToolbarButton(
            CraftConfirmMenu menu,
            Inventory playerInventory,
            Component title,
            ScreenStyle style,
            CallbackInfo ci) {
        aeallpattern$routeButton = addToLeftToolbar(new RoutingOptionButton(
                () -> Icon.WRENCH,
                ignored -> aeallpattern$expanded = !aeallpattern$expanded,
                null,
                () -> aeallpattern$routingMenu().aeallpattern$isRoutingAvailable()
                        ? List.of(
                                Component.translatable("gui.aeallpattern.routing.order_settings"),
                                Component.translatable("gui.aeallpattern.routing.order_settings_hint"))
                        : List.of(
                                Component.translatable("gui.aeallpattern.routing.order_settings"),
                                Component.translatable("gui.aeallpattern.routing.order_settings_unavailable"))));
        addToLeftToolbar(new ShortMissingButton());
    }

    @Unique
    private boolean aeallpattern$showsShortMissing() {
        CraftingPlanSummary plan = menu.getPlan();
        return plan != null && plan.isSimulation() && AeAllPatternClientConfig.shortMissingMessage();
    }

    // Both hooks are optional: if another AE2 build draws its table differently, the button has no
    // effect there, but the game still starts.
    @WrapOperation(
            method = "drawFG",
            at = @At(
                    value = "INVOKE",
                    target = "Lappeng/client/gui/me/crafting/CraftConfirmTableRenderer;render("
                            + "Lnet/minecraft/client/gui/GuiGraphics;IILjava/util/List;I)V"),
            require = 0)
    private void aeallpattern$drawShortMissing(
            CraftConfirmTableRenderer table,
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            List<CraftingPlanSummaryEntry> entries,
            int scroll,
            Operation<Void> original) {
        if (!aeallpattern$showsShortMissing()) {
            original.call(table, graphics, mouseX, mouseY, entries, scroll);
            return;
        }
        // Drawing an empty table makes AE forget the hovered item, so no tooltip and no recipe key
        // of a viewer reaches the hidden list.
        original.call(table, graphics, mouseX, mouseY, List.of(), scroll);
        // AE2 shows five rows, UELM two or more depending on its terminal style: with nothing to list,
        // the number of rows "off-screen" is minus the number of rows shown.
        int rows = -table.getScrollableRows(0);
        ShortMissingMessage.draw(graphics, font, aeallpattern$routingMenu().aeallpattern$getRequestedStack(),
                new Rect2i(AEALLPATTERN_TABLE_X, AEALLPATTERN_TABLE_Y, 3 * 68, rows * 23));
    }

    @ModifyArg(
            method = "updateBeforeRender",
            at = @At(value = "INVOKE", target = "Lappeng/client/gui/widgets/Scrollbar;setRange(III)V"),
            index = 1,
            require = 0)
    private int aeallpattern$nothingToScroll(int rows) {
        return aeallpattern$showsShortMissing() ? 0 : rows;
    }

    @Inject(method = "updateBeforeRender", at = @At("HEAD"))
    private void aeallpattern$createRouteEditor(CallbackInfo ci) {
        if (aeallpattern$panel != null) {
            return;
        }

        int panelX = getGuiLeft() + (imageWidth - AEALLPATTERN_PANEL_WIDTH) / 2;
        int panelY = getGuiTop() + (imageHeight - AEALLPATTERN_PANEL_HEIGHT) / 2;
        aeallpattern$panel = addRenderableWidget(new RoutingPolicyPanelBackground(
                panelX, panelY, AEALLPATTERN_PANEL_WIDTH, AEALLPATTERN_PANEL_HEIGHT));

        aeallpattern$priorityField = new AETextField(style, font, panelX + 137, panelY + 3, 40, 12);
        aeallpattern$priorityField.setBordered(false);
        aeallpattern$priorityField.setMaxLength(3);
        aeallpattern$priorityField.setValue(Integer.toString(aeallpattern$policy().aggregatePriority()));
        aeallpattern$priorityField.setResponder(this::aeallpattern$priorityChanged);
        aeallpattern$priorityField.setTooltipMessage(List.of(
                Component.translatable("gui.aeallpattern.routing.aggregate_priority"),
                Component.translatable("gui.aeallpattern.routing.priority_semantics")));
        addRenderableWidget(aeallpattern$priorityField);

        aeallpattern$feasibilityHelp = addRenderableWidget(new RoutingTooltipArea(
                panelX + 4,
                panelY + 20,
                AEALLPATTERN_PANEL_WIDTH - 8,
                14,
                () -> List.of(
                        Component.translatable("gui.aeallpattern.routing.feasible"),
                        Component.translatable("gui.aeallpattern.routing.feasible_details"),
                        Component.translatable("gui.aeallpattern.routing.feasible_locked"))));

        aeallpattern$byproductOrders = addRenderableWidget(new RoutingQualificationButton(
                panelX + 4,
                panelY + 37,
                AEALLPATTERN_PANEL_WIDTH - 8,
                () -> aeallpattern$policy().allowByproductOrders(),
                enabled -> aeallpattern$update(aeallpattern$policy().withByproductOrders(enabled))));

        aeallpattern$amplifyingCycles = addRenderableWidget(new RoutingQualificationButton(
                panelX + 4,
                panelY + 54,
                AEALLPATTERN_PANEL_WIDTH - 8,
                "gui.aeallpattern.routing.amplifying_cycles",
                () -> aeallpattern$policy().allowAmplifyingCycles(),
                enabled -> aeallpattern$update(aeallpattern$policy().withAmplifyingCycles(enabled))));

        aeallpattern$editor = addRenderableWidget(new RoutingPolicyEditor(
                panelX + 4,
                panelY + 71,
                AEALLPATTERN_PANEL_WIDTH - 8,
                this::aeallpattern$policy,
                this::aeallpattern$update));
    }

    @Inject(method = "updateBeforeRender", at = @At("TAIL"))
    private void aeallpattern$syncRouteEditor(CallbackInfo ci) {
        if (aeallpattern$routeButton == null || aeallpattern$panel == null) {
            return;
        }
        aeallpattern$layoutPopup();
        boolean available = aeallpattern$routingMenu().aeallpattern$isRoutingAvailable();
        aeallpattern$routeButton.visible = true;
        aeallpattern$routeButton.active = available;
        boolean showPanel = available && aeallpattern$expanded;
        aeallpattern$panel.visible = showPanel;
        aeallpattern$priorityField.visible = showPanel;
        aeallpattern$feasibilityHelp.visible = showPanel;
        aeallpattern$byproductOrders.visible = showPanel;
        aeallpattern$amplifyingCycles.visible = showPanel;
        aeallpattern$editor.visible = showPanel;
        if (!showPanel) {
            aeallpattern$priorityField.setFocused(false);
        } else if (!aeallpattern$priorityField.isFocused()) {
            String expected = Integer.toString(aeallpattern$policy().aggregatePriority());
            if (!expected.equals(aeallpattern$priorityField.getValue())) {
                aeallpattern$syncingPriority = true;
                aeallpattern$priorityField.setValue(expected);
                aeallpattern$syncingPriority = false;
            }
        }
    }

    @Unique
    private void aeallpattern$layoutPopup() {
        int panelX = getGuiLeft() + (imageWidth - AEALLPATTERN_PANEL_WIDTH) / 2;
        int panelY = getGuiTop() + (imageHeight - AEALLPATTERN_PANEL_HEIGHT) / 2;
        aeallpattern$panel.setX(panelX);
        aeallpattern$panel.setY(panelY);
        aeallpattern$priorityField.setX(panelX + 137);
        aeallpattern$priorityField.setY(panelY + 3);
        aeallpattern$feasibilityHelp.setX(panelX + 4);
        aeallpattern$feasibilityHelp.setY(panelY + 20);
        aeallpattern$byproductOrders.setX(panelX + 4);
        aeallpattern$byproductOrders.setY(panelY + 37);
        aeallpattern$amplifyingCycles.setX(panelX + 4);
        aeallpattern$amplifyingCycles.setY(panelY + 54);
        aeallpattern$editor.setX(panelX + 4);
        aeallpattern$editor.setY(panelY + 71);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        aeallpattern$renderByproductWarning(graphics);
        if (!aeallpattern$expanded || !aeallpattern$routingMenu().aeallpattern$isRoutingAvailable()
                || aeallpattern$panel == null) {
            return;
        }

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 600.0F);
        try {
            graphics.fill(
                    getGuiLeft() + 1,
                    getGuiTop() + 1,
                    getGuiLeft() + imageWidth - 1,
                    getGuiTop() + imageHeight - 1,
                    0x72000000);
            aeallpattern$panel.render(graphics, mouseX, mouseY, partialTick);
            aeallpattern$priorityField.render(graphics, mouseX, mouseY, partialTick);
            aeallpattern$feasibilityHelp.render(graphics, mouseX, mouseY, partialTick);
            aeallpattern$byproductOrders.render(graphics, mouseX, mouseY, partialTick);
            aeallpattern$amplifyingCycles.render(graphics, mouseX, mouseY, partialTick);
            aeallpattern$editor.render(graphics, mouseX, mouseY, partialTick);

            if (!aeallpattern$renderTooltip(graphics, mouseX, mouseY, aeallpattern$editor)
                    && !aeallpattern$renderTooltip(graphics, mouseX, mouseY, aeallpattern$byproductOrders)
                    && !aeallpattern$renderTooltip(graphics, mouseX, mouseY, aeallpattern$amplifyingCycles)
                    && !aeallpattern$renderTooltip(graphics, mouseX, mouseY, aeallpattern$feasibilityHelp)) {
                aeallpattern$renderTooltip(graphics, mouseX, mouseY, aeallpattern$priorityField);
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    @Unique
    private void aeallpattern$renderByproductWarning(GuiGraphics graphics) {
        GenericStack warning = aeallpattern$routingMenu().aeallpattern$getByproductWarning();
        if (warning == null || warning.what() == null || warning.amount() <= 0) {
            return;
        }
        int kinds = aeallpattern$routingMenu().aeallpattern$getByproductWarningKinds();
        Component text = kinds > 1
                ? Component.translatable(
                        "gui.aeallpattern.routing.byproduct_warning_many",
                        warning.what().getDisplayName(), warning.amount(), kinds)
                : Component.translatable(
                        "gui.aeallpattern.routing.byproduct_warning",
                        warning.what().getDisplayName(), warning.amount());
        int x = getGuiLeft() + (imageWidth - font.width(text)) / 2;
        int y = getGuiTop() + imageHeight - 45;
        graphics.fill(x - 5, y - 3, x + font.width(text) + 5, y + 11, 0xDD3B2510);
        graphics.renderOutline(x - 5, y - 3, font.width(text) + 10, 14, 0xFFE09A3E);
        graphics.drawString(font, text, x, y, 0xFFFFD27A, false);
    }

    @Unique
    private boolean aeallpattern$renderTooltip(
            GuiGraphics graphics, int mouseX, int mouseY, ITooltip tooltip) {
        Rect2i area = tooltip.getTooltipArea();
        if (!tooltip.isTooltipAreaVisible()
                || mouseX < area.getX() || mouseX >= area.getX() + area.getWidth()
                || mouseY < area.getY() || mouseY >= area.getY() + area.getHeight()) {
            return false;
        }
        List<Component> lines = tooltip.getTooltipMessage();
        if (lines.isEmpty()) {
            return false;
        }
        drawTooltip(graphics, mouseX, mouseY, lines);
        return true;
    }

    @Unique
    private void aeallpattern$priorityChanged(String text) {
        if (aeallpattern$syncingPriority || text == null || !text.matches("-?\\d{1,2}")) {
            return;
        }
        try {
            int value = Integer.parseInt(text);
            if (value >= CraftingRoutePolicy.MIN_PRIORITY && value <= CraftingRoutePolicy.MAX_PRIORITY
                    && value != aeallpattern$policy().aggregatePriority()) {
                aeallpattern$update(aeallpattern$policy().withAggregatePriority(value));
            }
        } catch (NumberFormatException ignored) {
            // A partial edit such as just '-' is allowed until it becomes valid.
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && aeallpattern$editor != null && aeallpattern$editor.visible
                && aeallpattern$editor.beginHandleDrag(mouseX, mouseY)) {
            return true;
        }
        if (aeallpattern$expanded && aeallpattern$panel != null) {
            if (aeallpattern$routeButton.isMouseOver(mouseX, mouseY)) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            if (!aeallpattern$isInsidePanel(mouseX, mouseY)) {
                aeallpattern$expanded = false;
                return true;
            }
            if (aeallpattern$editor.visible && aeallpattern$editor.isMouseOver(mouseX, mouseY)) {
                // Dispatch directly so AE's crafting table and tooltip layer
                // cannot consume a row click before it toggles the criterion.
                return aeallpattern$editor.mouseClicked(mouseX, mouseY, button);
            }
            if (aeallpattern$byproductOrders.visible
                    && aeallpattern$byproductOrders.isMouseOver(mouseX, mouseY)) {
                return aeallpattern$byproductOrders.mouseClicked(mouseX, mouseY, button);
            }
            if (aeallpattern$amplifyingCycles.visible
                    && aeallpattern$amplifyingCycles.isMouseOver(mouseX, mouseY)) {
                return aeallpattern$amplifyingCycles.mouseClicked(mouseX, mouseY, button);
            }
            if (aeallpattern$priorityField.visible
                    && aeallpattern$priorityField.isMouseOver(mouseX, mouseY)) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Unique
    private boolean aeallpattern$isInsidePanel(double mouseX, double mouseY) {
        return mouseX >= aeallpattern$panel.getX()
                && mouseX < aeallpattern$panel.getX() + aeallpattern$panel.getWidth()
                && mouseY >= aeallpattern$panel.getY()
                && mouseY < aeallpattern$panel.getY() + aeallpattern$panel.getHeight();
    }

    // This overrides Minecraft's input handler and is renamed in production Forge.
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, remap = true)
    private void aeallpattern$closePopupWithEscape(
            int keyCode, int scanCode, int p_keyPressed_3_, CallbackInfoReturnable<Boolean> cir) {
        if (aeallpattern$expanded && keyCode == 256) {
            aeallpattern$expanded = false;
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseDragged(
            double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && aeallpattern$editor != null
                && aeallpattern$editor.dragHandle(mouseX, mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && aeallpattern$editor != null && aeallpattern$editor.endHandleDrag()) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Unique
    private void aeallpattern$update(CraftingRoutePolicy policy) {
        aeallpattern$routingMenu().aeallpattern$updateRoutePolicy(policy);
    }

    @Unique
    private CraftingRoutePolicy aeallpattern$policy() {
        return aeallpattern$routingMenu().aeallpattern$getRoutePolicy();
    }

    @Unique
    private CraftConfirmRoutingMenu aeallpattern$routingMenu() {
        return (CraftConfirmRoutingMenu) menu;
    }
}
