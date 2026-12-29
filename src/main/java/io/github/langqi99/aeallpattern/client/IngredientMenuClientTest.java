package io.github.langqi99.aeallpattern.client;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateInputSlot;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Opt-in check of the ingredient menu with the real client and its integrated server. */
final class IngredientMenuClientTest {
    private static final int TIMEOUT_TICKS = 1_200;
    /** Frames between a click and the next step, so that every screen is drawn before it is judged. */
    private static final int SETTLE_TICKS = 10;
    /** Matches neither recipe, so the rules with it change nothing for the steps before them. */
    private static final String NO_RECIPE = "zzz";

    private enum Step {
        GIVE_PATTERN, USE_PATTERN, SHOW_RECIPES, OPEN_RECIPE, WAIT_ROWS, OPEN_PICKER, SEARCH, PICK, SAVE,
        WAIT_TILE, CHECK_SERVER, COVER_SEARCH, UNCOVER, NEW_RULE, WRITE_RULE, SAVE_RULE, RULE_LIMIT, PASS, DONE
    }

    private static Step step = Step.GIVE_PATTERN;
    private static int ticks;
    private static int stepTicks;
    private static CompletableFuture<?> serverAction;
    /** The published barrel pattern before the choice; the server thread writes it. */
    private static volatile Object barrelBefore;

    private IngredientMenuClientTest() {
    }

    static boolean tick(Minecraft minecraft) {
        if (step == Step.DONE) {
            return true;
        }
        require(++ticks < TIMEOUT_TICKS, "the ingredient menu test got stuck");
        if (serverAction != null) {
            if (!serverAction.isDone()) {
                return false;
            }
            serverAction.join();
            serverAction = null;
        }
        if (++stepTicks < SETTLE_TICKS) {
            return false;
        }
        switch (step) {
            case GIVE_PATTERN -> {
                minecraft.player.closeContainer();
                givePattern(minecraft);
                next(Step.USE_PATTERN);
            }
            case USE_PATTERN -> {
                if (minecraft.player.getMainHandItem().is(ModItems.AGGREGATE_PATTERN.get())) {
                    minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
                    next(Step.SHOW_RECIPES);
                }
            }
            case SHOW_RECIPES -> {
                if (minecraft.screen instanceof AggregatePatternSelectionScreen screen) {
                    // The second side tab holds the recipes.
                    click(screen.getGuiLeft() - 11, screen.getGuiTop() + 43, 0);
                    next(Step.OPEN_RECIPE);
                }
            }
            case OPEN_RECIPE -> {
                if (minecraft.screen instanceof AggregatePatternSelectionScreen screen
                        && screen.getMenu().entries().size() == 2) {
                    int tile = chestTile(screen);
                    require(!leading(screen, tile).equals(birch()), "birch planks lead before the choice");
                    click(tileX(screen, tile), screen.getGuiTop() + 67, 1);
                    next(Step.WAIT_ROWS);
                }
            }
            case WAIT_ROWS -> {
                if (minecraft.screen instanceof RuleEditorScreen && slot(minecraft) != null) {
                    next(Step.OPEN_PICKER);
                }
            }
            case OPEN_PICKER -> {
                screenshot(minecraft, "aap-recipe-window.png");
                // After a key, Minecraft gives the focus of a new screen away once more.
                minecraft.setLastInputType(InputType.KEYBOARD_TAB);
                click(slot(minecraft));
                next(Step.SEARCH);
            }
            case SEARCH -> {
                require(minecraft.screen instanceof IngredientPickerScreen, "the planks did not open the picker");
                // Before typing, so that the picture shows the whole grid with the marked item.
                screenshot(minecraft, "aap-ingredient-picker.png");
                // The name in the language of the client, which is what the search matches.
                type(minecraft, birch().getDisplayName().getString());
                next(Step.PICK);
            }
            case PICK -> {
                IngredientPickerScreen picker = (IngredientPickerScreen) minecraft.screen;
                int index = picker.shown().indexOf(birch());
                require(index >= 0 && index < IngredientPickerScreen.COLUMNS, "the search did not narrow to birch");
                click(picker.cellX(index) + 9, picker.cellY(index) + 9, 0);
                next(Step.SAVE);
            }
            case SAVE -> {
                require(minecraft.screen instanceof RuleEditorScreen, "picking did not return to the recipe window");
                require(slot(minecraft).row().shown().equals(birch()), "the window does not show the picked item");
                click(button(minecraft, "gui.aeallpattern.aggregate_rules.editor.save"));
                next(Step.WAIT_TILE);
            }
            case WAIT_TILE -> {
                if (minecraft.screen instanceof AggregatePatternSelectionScreen screen
                        && screen.getMenu().entries().size() == 2
                        && leading(screen, chestTile(screen)).equals(birch())) {
                    next(Step.CHECK_SERVER);
                }
            }
            case CHECK_SERVER -> {
                screenshot(minecraft, "aap-ingredient-tile.png");
                checkPublished(minecraft);
                next(Step.COVER_SEARCH);
            }
            case COVER_SEARCH -> {
                // The answer to the new search arrives while the recipe window covers the tiles.
                AggregatePatternSelectionScreen screen = (AggregatePatternSelectionScreen) minecraft.screen;
                click(button(minecraft, "gui.aeallpattern.aggregate_selection.search_scope_input"));
                click(tileX(screen, chestTile(screen)), screen.getGuiTop() + 67, 1);
                next(Step.UNCOVER);
            }
            case UNCOVER -> {
                require(minecraft.screen instanceof RuleEditorScreen, "the recipe window did not open");
                minecraft.screen.onClose();
                require(button(minecraft, "gui.aeallpattern.aggregate_rules.reset_manual").active,
                        "the answer behind the recipe window was lost");
                next(Step.NEW_RULE);
            }
            case NEW_RULE -> {
                // The third side tab holds the rules; the pattern came with all but one of them.
                AggregatePatternSelectionScreen screen = (AggregatePatternSelectionScreen) minecraft.screen;
                click(screen.getGuiLeft() - 11, screen.getGuiTop() + 67, 0);
                click(button(minecraft, "gui.aeallpattern.aggregate_rules.new_rule"));
                next(Step.WRITE_RULE);
            }
            case WRITE_RULE -> {
                require(minecraft.screen instanceof RuleEditorScreen, "the rule editor did not open");
                type(minecraft, NO_RECIPE);
                next(Step.SAVE_RULE);
            }
            case SAVE_RULE -> {
                AbstractWidget save = button(minecraft, "gui.aeallpattern.aggregate_rules.editor.save");
                if (save.active) {
                    click(save);
                    next(Step.RULE_LIMIT);
                }
            }
            case RULE_LIMIT -> {
                if (minecraft.screen instanceof AggregatePatternSelectionScreen screen
                        && screen.getMenu().rules().size() == AggregatePatternRules.MAX_RULES) {
                    require(tooltips(minecraft, button(minecraft, "gui.aeallpattern.aggregate_rules.new_rule"))
                                    .contains(Component.translatable("gui.aeallpattern.aggregate_rules.limit_reached",
                                            AggregatePatternRules.MAX_RULES)),
                            "the button does not say why no further rule fits");
                    next(Step.PASS);
                }
            }
            case PASS -> {
                AeAllPattern.LOGGER.info("INGREDIENT_MENU_CLIENT_TEST_PASSED");
                next(Step.DONE);
            }
            default -> {
            }
        }
        return false;
    }

    private static void givePattern(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        require(server != null, "the test needs the integrated server");
        var playerId = minecraft.player.getUUID();
        serverAction = server.submit(() -> {
            AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                    server, ResourceLocation.fromNamespaceAndPath("minecraft", "crafting_table"), "block.minecraft.crafting_table",
                    List.of(crafting("chest", Items.CHEST, planks(8)), crafting("barrel", Items.BARREL, planks(6))));
            ItemStack pattern = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            pattern.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
            AggregatePatternRules rules = new AggregatePatternRules(
                    Collections.nCopies(AggregatePatternRules.MAX_RULES - 1, new RecipeRule(
                            NO_RECIPE, AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE)),
                    Map.of(), Map.of());
            ModDataComponents.setAggregatePatternRules(pattern, rules);
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            player.setItemInHand(InteractionHand.MAIN_HAND, pattern);
            barrelBefore = published(player, Items.BARREL).getDefinition();
        });
    }

    /** The choice has to reach the chest of the held pattern and leave the barrel alone. */
    private static void checkPublished(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        var playerId = minecraft.player.getUUID();
        serverAction = server.submit(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            IPatternDetails chest = published(player, Items.CHEST);
            require(chest.getInputs()[0].getPossibleInputs()[0].what().equals(birch()),
                    "the published chest does not lead with birch planks");
            require(published(player, Items.BARREL).getDefinition().equals(barrelBefore),
                    "the choice changed the barrel pattern");
        });
    }

    private static IPatternDetails published(ServerPlayer player, Item product) {
        return AggregatePatternExpander.expand(player.getMainHandItem(), player.level()).stream()
                .filter(pattern -> pattern.getOutputs().getFirst().what().equals(AEItemKey.of(product)))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("the pattern does not publish " + product));
    }

    private static AEKey birch() {
        return AEItemKey.of(Items.BIRCH_PLANKS);
    }

    private static int chestTile(AggregatePatternSelectionScreen screen) {
        List<AggregatePatternSelectionMenu.Entry> entries = screen.getMenu().entries();
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).outputs().getFirst().what().equals(AEItemKey.of(Items.CHEST))) {
                return index;
            }
        }
        throw new IllegalStateException("the chest recipe has no tile");
    }

    private static AEKey leading(AggregatePatternSelectionScreen screen, int tile) {
        return screen.getMenu().entries().get(tile).inputs().getFirst().what();
    }

    private static int tileX(AggregatePatternSelectionScreen screen, int tile) {
        return screen.getGuiLeft() + 21 + tile * 28;
    }

    private static IngredientSlotButton slot(Minecraft minecraft) {
        return minecraft.screen.children().stream()
                .filter(child -> child instanceof IngredientSlotButton button && button.active)
                .map(IngredientSlotButton.class::cast)
                .findFirst()
                .orElse(null);
    }

    private static AbstractWidget button(Minecraft minecraft, String key) {
        Component label = Component.translatable(key);
        return minecraft.screen.children().stream()
                .filter(child -> child instanceof AbstractWidget widget && widget.getMessage().equals(label))
                .map(AbstractWidget.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no button " + key));
    }

    private static List<AggregateInputSlot> planks(int count) {
        return Collections.nCopies(count, new AggregateInputSlot(
                List.of(new GenericStack(AEItemKey.of(Items.ACACIA_PLANKS), 1)),
                Optional.of(ResourceLocation.fromNamespaceAndPath("minecraft", "planks"))));
    }

    private static AggregateRecipe crafting(String name, Item product, List<AggregateInputSlot> slots) {
        return new AggregateRecipe("ingredient-menu-" + name, ResourceLocation.fromNamespaceAndPath("minecraft", name),
                AggregatePatternKind.CRAFTING, slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                List.of(new GenericStack(AEItemKey.of(product), 1)), 0, 1, false);
    }

    /** Nothing but a focused text box takes letters. */
    private static void type(Minecraft minecraft, String text) {
        text.chars().forEach(letter -> require(
                minecraft.screen.charTyped((char) letter, 0), "the text box has no focus"));
    }

    /** Draws the screen once with the mouse on the widget and collects the tooltips of one line. */
    private static List<Component> tooltips(Minecraft minecraft, AbstractWidget widget) {
        TooltipCollector graphics = new TooltipCollector(minecraft);
        minecraft.screen.render(graphics, widget.getX() + 2, widget.getY() + 2, 0);
        return graphics.found;
    }

    private static final class TooltipCollector extends GuiGraphics {
        private final List<Component> found = new ArrayList<>();

        private TooltipCollector(Minecraft minecraft) {
            super(minecraft, minecraft.renderBuffers().bufferSource());
        }

        @Override
        public void renderTooltip(Font font, Component text, int x, int y) {
            found.add(text);
        }
    }

    private static void click(AbstractWidget widget) {
        click(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, 0);
    }

    private static void click(double x, double y, int button) {
        require(Minecraft.getInstance().screen.mouseClicked(x, y, button),
                "nothing reacted to the click at " + x + ", " + y);
    }

    private static void next(Step following) {
        step = following;
        stepTicks = 0;
    }

    private static void screenshot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> AeAllPattern.LOGGER.info("Ingredient menu screenshot: {}", message.getString()));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message + " (step " + step + ")");
        }
    }
}
