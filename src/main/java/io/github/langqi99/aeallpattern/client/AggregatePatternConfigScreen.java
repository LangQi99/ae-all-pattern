package io.github.langqi99.aeallpattern.client;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternConfigMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.RecipeFilterCounters;
import io.github.langqi99.aeallpattern.aggregate.filter.ReversibleMode;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Compact AE-colored editor for one held aggregate pattern. */
public final class AggregatePatternConfigScreen extends AbstractContainerScreen<AggregatePatternConfigMenu> {
    public AggregatePatternConfigScreen(
            AggregatePatternConfigMenu menu,
            Inventory inventory,
            Component title) {
        super(menu, inventory, title);
        imageWidth = 354;
        imageHeight = menu.isLinkerConfiguration() ? 226 : 242;
        titleLabelX = 34;
        titleLabelY = 10;
    }

    @Override
    protected void init() {
        super.init();
        if (menu.isLinkerConfiguration()) {
            addOperation(12, 38, "blocking", () -> menu.getOperationOptions().blocking(),
                    AggregatePatternConfigMenu.TOGGLE_LINKER_BLOCKING);
            addOperation(178, 38, "smart_batching", () -> menu.getOperationOptions().smartBatching(),
                    AggregatePatternConfigMenu.TOGGLE_LINKER_SMART_BATCHING);
            addOperation(12, 56, "auto_return", () -> menu.getOperationOptions().autoReturn(),
                    AggregatePatternConfigMenu.TOGGLE_LINKER_AUTO_RETURN);
            // Both share the free half-row next to auto-return (178..342).
            addRenderableWidget(new AggregateConfigStepButton(
                    leftPos + 178, topPos + 56, 80,
                    () -> Component.translatable("gui.aeallpattern.linker_config.batch_limit",
                            menu.getDispatchSettings().batchLimit()),
                    Component.translatable("gui.aeallpattern.linker_config.batch_limit.tooltip"),
                    () -> toggle(AggregatePatternConfigMenu.INCREASE_LINKER_BATCH_LIMIT),
                    () -> toggle(AggregatePatternConfigMenu.DECREASE_LINKER_BATCH_LIMIT)));
            addRenderableWidget(new AggregateConfigStepButton(
                    leftPos + 262, topPos + 56, 80,
                    () -> Component.translatable("gui.aeallpattern.linker_config.dispatch_interval",
                            menu.getDispatchSettings().dispatchInterval()),
                    Component.translatable("gui.aeallpattern.linker_config.dispatch_interval.tooltip"),
                    () -> toggle(AggregatePatternConfigMenu.INCREASE_LINKER_DISPATCH_INTERVAL),
                    () -> toggle(AggregatePatternConfigMenu.DECREASE_LINKER_DISPATCH_INTERVAL)));
        }
        addOption(12, 38, 164,
                "gui.aeallpattern.aggregate_config.split_same_items",
                "gui.aeallpattern.aggregate_config.split_same_items.tooltip",
                () -> menu.getOptions().splitSameItems(),
                AggregatePatternConfigMenu.TOGGLE_SPLIT_SAME_ITEMS);
        addOption(178, 38, 164,
                "gui.aeallpattern.aggregate_config.ignore_output_nbt",
                "gui.aeallpattern.aggregate_config.ignore_output_nbt.tooltip",
                () -> menu.getOptions().ignoreOutputComponents(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_OUTPUT_COMPONENTS);
        addOption(12, 56, 164,
                "gui.aeallpattern.aggregate_config.skip_probabilistic_main",
                "gui.aeallpattern.aggregate_config.skip_probabilistic_main.tooltip",
                () -> menu.getOptions().skipProbabilisticMainOutput(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_PROBABILISTIC_MAIN_OUTPUT);
        addOption(178, 56, 164,
                "gui.aeallpattern.aggregate_config.ignore_probabilistic_byproducts",
                "gui.aeallpattern.aggregate_config.ignore_probabilistic_byproducts.tooltip",
                () -> menu.getOptions().ignoreProbabilisticByproducts(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_PROBABILISTIC_BYPRODUCTS);
        addOption(12, 74, 164,
                "gui.aeallpattern.aggregate_config.allow_item_substitutions",
                "gui.aeallpattern.aggregate_config.allow_item_substitutions.tooltip",
                () -> menu.getOptions().allowItemSubstitutions(),
                AggregatePatternConfigMenu.TOGGLE_ALLOW_ITEM_SUBSTITUTIONS);
        addOption(178, 74, 164,
                "gui.aeallpattern.aggregate_config.allow_fluid_substitutions",
                "gui.aeallpattern.aggregate_config.allow_fluid_substitutions.tooltip",
                () -> menu.getOptions().allowFluidSubstitutions(),
                AggregatePatternConfigMenu.TOGGLE_ALLOW_FLUID_SUBSTITUTIONS);
        addOption(12, 92, 164,
                "gui.aeallpattern.aggregate_config.remove_input_fluids",
                "gui.aeallpattern.aggregate_config.remove_input_fluids.tooltip",
                () -> menu.getOptions().removeInputFluids(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_FLUIDS);
        addOption(178, 92, 164,
                "gui.aeallpattern.aggregate_config.remove_output_fluids",
                "gui.aeallpattern.aggregate_config.remove_output_fluids.tooltip",
                () -> menu.getOptions().removeOutputFluids(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_OUTPUT_FLUIDS);
        addOption(12, 110, 164,
                "gui.aeallpattern.aggregate_config.remove_input_chemicals",
                "gui.aeallpattern.aggregate_config.remove_input_chemicals.tooltip",
                () -> menu.getOptions().removeInputChemicals(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_CHEMICALS);
        addOption(178, 110, 164,
                "gui.aeallpattern.aggregate_config.remove_output_chemicals",
                "gui.aeallpattern.aggregate_config.remove_output_chemicals.tooltip",
                () -> menu.getOptions().removeOutputChemicals(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_OUTPUT_CHEMICALS);
        addOption(12, 128, 164,
                "gui.aeallpattern.aggregate_config.remove_processing_catalysts",
                "gui.aeallpattern.aggregate_config.remove_processing_catalysts.tooltip",
                () -> menu.getOptions().removeProcessingCatalysts(),
                AggregatePatternConfigMenu.TOGGLE_REMOVE_PROCESSING_CATALYSTS);
        addOption(178, 128, 164,
                "gui.aeallpattern.aggregate_config.swap_first_and_last_inputs",
                "gui.aeallpattern.aggregate_config.swap_first_and_last_inputs.tooltip",
                () -> menu.getOptions().swapFirstAndLastInputs(),
                AggregatePatternConfigMenu.TOGGLE_SWAP_FIRST_AND_LAST_INPUTS);
        addOption(12, 146, 164,
                "gui.aeallpattern.aggregate_config.skip_durability_consuming_recipes",
                "gui.aeallpattern.aggregate_config.skip_durability_consuming_recipes.tooltip",
                () -> menu.getOptions().skipDurabilityConsumingRecipes(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_DURABILITY_CONSUMING_RECIPES);
        addOption(178, 146, 164,
                "gui.aeallpattern.aggregate_config.ignore_input_nbt",
                "gui.aeallpattern.aggregate_config.ignore_input_nbt.tooltip",
                () -> menu.getOptions().ignoreInputComponents(),
                AggregatePatternConfigMenu.TOGGLE_IGNORE_INPUT_COMPONENTS);
        if (menu.isLinkerConfiguration()) {
            return;
        }
        addRenderableWidget(new AggregateConfigStepButton(
                leftPos + 12, topPos + 164, 164,
                () -> Component.translatable("gui.aeallpattern.aggregate_config.reversible_recipes")
                        .append(": ").append(Component.translatable(reversibleKey(menu.getOptions().recipeFilters().reversible()))),
                Component.translatable("gui.aeallpattern.aggregate_config.reversible_recipes.tooltip"),
                () -> toggle(AggregatePatternConfigMenu.CYCLE_REVERSIBLE_RECIPES),
                () -> toggle(AggregatePatternConfigMenu.CYCLE_REVERSIBLE_RECIPES)));
        addOption(178, 164, 164,
                "gui.aeallpattern.aggregate_config.merge_duplicate_recipes",
                "gui.aeallpattern.aggregate_config.merge_duplicate_recipes.tooltip",
                () -> menu.getOptions().recipeFilters().mergeDuplicates(),
                AggregatePatternConfigMenu.TOGGLE_MERGE_DUPLICATE_RECIPES);
        addOption(12, 182, 164,
                "gui.aeallpattern.aggregate_config.skip_hidden_recipes",
                "gui.aeallpattern.aggregate_config.skip_hidden_recipes.tooltip",
                () -> menu.getOptions().recipeFilters().skipHidden(),
                AggregatePatternConfigMenu.TOGGLE_SKIP_HIDDEN_RECIPES);
    }

    /** True when any recipe set rule is on, i.e. when the status line has something to report. */
    static boolean anyFilterRuleOn(AggregatePatternOptions options) {
        var filters = options.recipeFilters();
        return filters.reversible() != ReversibleMode.OFF || filters.mergeDuplicates() || filters.skipHidden();
    }

    static Component filterStatus(RecipeFilterCounters counters) {
        return Component.translatable("gui.aeallpattern.aggregate_config.filter_status",
                counters.droppedReversible(), counters.mergedDuplicates(), counters.skippedHidden(),
                counters.cycleGroups(), counters.recipesInCycles());
    }

    static String reversibleKey(ReversibleMode mode) {
        return switch (mode) {
            case OFF -> "gui.aeallpattern.aggregate_config.off";
            case KEEP_COMPRESSING -> "gui.aeallpattern.aggregate_config.keep_compressing";
            case DROP_BOTH -> "gui.aeallpattern.aggregate_config.drop_both";
        };
    }

    private void addOption(
            int x,
            int y,
            int width,
            String labelKey,
            String tooltipKey,
            java.util.function.BooleanSupplier enabled,
            int toggleId) {
        addRenderableWidget(new AggregateConfigOptionButton(
                leftPos + x,
                topPos + y + (menu.isLinkerConfiguration() ? 40 : 0),
                width,
                Component.translatable(labelKey),
                Component.translatable(tooltipKey),
                enabled,
                () -> toggle(toggleId)));
    }

    private void toggle(int id) {
        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        menu.clickMenuButton(minecraft.player, id);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void addOperation(int x, int y, String key, java.util.function.BooleanSupplier enabled, int id) {
        addRenderableWidget(new AggregateConfigOptionButton(
                leftPos + x, topPos + y, 164,
                Component.translatable("gui.aeallpattern.linker_config." + key),
                Component.translatable("gui.aeallpattern.linker_config." + key + ".tooltip"),
                enabled, () -> toggle(id)));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFFD8D8E2);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF4B4B61);
        graphics.renderOutline(leftPos + 3, topPos + 3, imageWidth - 6, imageHeight - 6, 0xFFF2F2F7);
        graphics.fill(leftPos + 8, topPos + 31, leftPos + imageWidth - 8, topPos + 32, 0xFF777789);
        if (menu.isLinkerConfiguration()) {
            graphics.fill(leftPos + 8, topPos + 75, leftPos + imageWidth - 8, topPos + 76, 0xFF777789);
        }

        ItemStack machine = machineStack();
        if (!machine.isEmpty()) {
            graphics.renderItem(machine, leftPos + 10, topPos + 7);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFF3A3A50, false);
        if (!menu.isLinkerConfiguration() && anyFilterRuleOn(menu.getOptions())) {
            int lineY = 202;
            for (var line : font.split(filterStatus(menu.filterCounters()), imageWidth - 24).stream().limit(2).toList()) {
                graphics.drawString(font, line, 12, lineY, 0xFF3A3A50, false);
                lineY += 9;
            }
        }
        graphics.drawString(
                font,
                Component.translatable(menu.isLinkerConfiguration()
                        ? "gui.aeallpattern.linker_config.hint"
                        : "gui.aeallpattern.aggregate_config.hint"),
                12,
                imageHeight - 16,
                0xFF67677A,
                false);
    }

    private ItemStack machineStack() {
        if (menu.isLinkerConfiguration()) {
            return new ItemStack(ModItems.PATTERN_LINKER.get());
        }
        AggregatePatternRef ref = menu.stack().get(ModDataComponents.AGGREGATE_PATTERN.get());
        if (ref == null) {
            return ItemStack.EMPTY;
        }
        var block = BuiltInRegistries.BLOCK.get(ref.catalystId());
        return block.asItem().getDefaultInstance();
    }
}
