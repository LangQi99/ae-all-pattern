package io.github.langqi99.aeallpattern.aggregate;

import io.github.langqi99.aeallpattern.aggregate.filter.RecipeFilterOptions;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterResult;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import io.github.langqi99.aeallpattern.registry.ModMenus;
import io.github.langqi99.aeallpattern.linker.PatternLinkerBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import io.github.langqi99.aeallpattern.network.FriendlyStreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Server-authoritative editor for the aggregate pattern held by the player. */
public final class AggregatePatternConfigMenu extends AbstractContainerMenu {
    public static final int TOGGLE_SPLIT_SAME_ITEMS = 0;
    public static final int TOGGLE_IGNORE_OUTPUT_COMPONENTS = 1;
    public static final int TOGGLE_SKIP_PROBABILISTIC_MAIN_OUTPUT = 2;
    public static final int TOGGLE_IGNORE_PROBABILISTIC_BYPRODUCTS = 3;
    public static final int TOGGLE_REMOVE_PROCESSING_CATALYSTS = 4;
    public static final int TOGGLE_ALLOW_ITEM_SUBSTITUTIONS = 5;
    public static final int TOGGLE_ALLOW_FLUID_SUBSTITUTIONS = 6;
    public static final int TOGGLE_REMOVE_INPUT_FLUIDS = 7;
    public static final int TOGGLE_REMOVE_OUTPUT_FLUIDS = 8;
    public static final int TOGGLE_REMOVE_INPUT_CHEMICALS = 9;
    public static final int TOGGLE_REMOVE_OUTPUT_CHEMICALS = 10;
    public static final int TOGGLE_SWAP_FIRST_AND_LAST_INPUTS = 11;
    public static final int TOGGLE_SKIP_DURABILITY_CONSUMING_RECIPES = 12;
    public static final int TOGGLE_IGNORE_INPUT_COMPONENTS = 13;
    public static final int CYCLE_REVERSIBLE_RECIPES = 14;
    public static final int TOGGLE_MERGE_DUPLICATE_RECIPES = 15;
    public static final int TOGGLE_SKIP_HIDDEN_RECIPES = 16;
    private static final int LAST_OPTION_BUTTON = TOGGLE_SKIP_HIDDEN_RECIPES;
    private static final int OPTION_FLAG_MASK = (1 << AggregatePatternOptions.FLAG_BITS) - 1;
    public static final int TOGGLE_LINKER_BLOCKING = 100;
    public static final int TOGGLE_LINKER_SMART_BATCHING = 101;
    public static final int TOGGLE_LINKER_AUTO_RETURN = 102;
    public static final int INCREASE_LINKER_BATCH_LIMIT = 103;
    public static final int DECREASE_LINKER_BATCH_LIMIT = 104;
    public static final int INCREASE_LINKER_DISPATCH_INTERVAL = 105;
    public static final int DECREASE_LINKER_DISPATCH_INTERVAL = 106;

    private final Inventory inventory;
    @Nullable
    private final InteractionHand hand;
    @Nullable
    private final BlockPos linkerPos;
    private int optionFlags;
    private int operationFlags;
    private int dispatchSettings;
    private final RecipeFilterCounters filterCounters = new RecipeFilterCounters();
    /** A completion callback is registered for the filter analysis; avoids stacking callbacks. */
    private boolean filterRefreshPending;
    private boolean closed;

    public AggregatePatternConfigMenu(int id, Inventory inventory, FriendlyByteBuf data) {
        this(id, inventory, readTarget(data));
    }

    public AggregatePatternConfigMenu(int id, Inventory inventory, InteractionHand hand) {
        this(id, inventory, new Target(hand, null));
    }

    public AggregatePatternConfigMenu(int id, Inventory inventory, BlockPos linkerPos) {
        this(id, inventory, new Target(null, linkerPos.immutable()));
    }

    private AggregatePatternConfigMenu(int id, Inventory inventory, Target target) {
        super(ModMenus.AGGREGATE_PATTERN_CONFIG.get(), id);
        this.inventory = inventory;
        this.hand = target.hand;
        this.linkerPos = target.linkerPos;
        optionFlags = currentOptions().flags();
        operationFlags = currentOperations().flags();
        dispatchSettings = currentDispatchSettings().pack();
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return IntDataSlots.low(
                        inventory.player.level().isClientSide() ? optionFlags : currentOptions().flags());
            }

            @Override
            public void set(int value) {
                optionFlags = IntDataSlots.join(value, IntDataSlots.high(optionFlags)) & OPTION_FLAG_MASK;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return inventory.player.level().isClientSide() ? operationFlags : currentOperations().flags();
            }
            @Override
            public void set(int value) { operationFlags = value & 7; }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return inventory.player.level().isClientSide() ? dispatchSettings : currentDispatchSettings().pack();
            }
            @Override
            public void set(int value) { dispatchSettings = value; }
        });
        // Upper half of the option flags; values travel as shorts, so one slot cannot hold all bits.
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return IntDataSlots.high(
                        inventory.player.level().isClientSide() ? optionFlags : currentOptions().flags());
            }

            @Override
            public void set(int value) {
                optionFlags = IntDataSlots.join(IntDataSlots.low(optionFlags), value) & OPTION_FLAG_MASK;
            }
        });
        filterCounters.slots().forEach(this::addDataSlot);
        refreshFilterCounters();
    }

    public RecipeFilterCounters filterCounters() {
        return filterCounters;
    }

    /**
     * Server side: recomputes the synced counters without blocking; a Linker has no recipe set
     * filters, so they stay 0. While the analysis is not ready the previous values stay and the
     * counters refresh once the scheduled expansion completes.
     */
    private void refreshFilterCounters() {
        if (inventory.player.level().isClientSide()) {
            return;
        }
        ItemStack stack = stack();
        if (linkerPos != null || !isConfigurable(stack)) {
            filterCounters.update(RecipeSetFilterResult.EMPTY);
            return;
        }
        RecipeSetFilterResult result = AggregatePatternExpander.cachedFilterResult(
                stack, inventory.player.level(), filterRefreshPending ? null : this::onFilterReady);
        if (result == null) {
            filterRefreshPending = true;
        } else {
            filterCounters.update(result);
        }
    }

    /** Completion callback of the scheduled expansion; data slots sync on the next broadcast. */
    private void onFilterReady() {
        filterRefreshPending = false;
        if (!closed) {
            refreshFilterCounters();
        }
    }

    @Override
    public void removed(@NotNull Player player) {
        super.removed(player);
        closed = true;
    }

    public AggregatePatternOptions getOptions() {
        return AggregatePatternOptions.fromFlags(optionFlags);
    }

    public io.github.langqi99.aeallpattern.linker.LinkerOperationOptions getOperationOptions() {
        return io.github.langqi99.aeallpattern.linker.LinkerOperationOptions.fromFlags(operationFlags);
    }

    public io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings getDispatchSettings() {
        return io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings.unpack(dispatchSettings);
    }

    private io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings currentDispatchSettings() {
        if (linkerPos != null && inventory.player.level().getBlockEntity(linkerPos)
                instanceof PatternLinkerBlockEntity linker) return linker.getDispatchSettings();
        return io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings.DEFAULT;
    }

    private io.github.langqi99.aeallpattern.linker.LinkerOperationOptions currentOperations() {
        if (linkerPos != null && inventory.player.level().getBlockEntity(linkerPos)
                instanceof PatternLinkerBlockEntity linker) return linker.getOperationOptions();
        return io.github.langqi99.aeallpattern.linker.LinkerOperationOptions.DEFAULT;
    }

    public ItemStack stack() {
        return hand == null ? ItemStack.EMPTY : inventory.player.getItemInHand(hand);
    }

    public boolean isLinkerConfiguration() {
        return linkerPos != null;
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int id) {
        if (!stillValid(player)) return false;
        if (id >= TOGGLE_LINKER_BLOCKING && id <= TOGGLE_LINKER_AUTO_RETURN) {
            if (linkerPos == null) return false;
            int mask = 1 << (id - TOGGLE_LINKER_BLOCKING);
            if (player.level().isClientSide()) {
                operationFlags ^= mask;
                return true;
            }
            PatternLinkerBlockEntity linker = linker(player);
            if (linker == null) return false;
            operationFlags = linker.getOperationOptions().flags() ^ mask;
            linker.setOperationOptions(getOperationOptions());
            broadcastChanges();
            return true;
        }
        if (id >= INCREASE_LINKER_BATCH_LIMIT && id <= DECREASE_LINKER_DISPATCH_INTERVAL) {
            if (linkerPos == null) return false;
            if (player.level().isClientSide()) {
                dispatchSettings = stepDispatch(getDispatchSettings(), id).pack();
                return true;
            }
            PatternLinkerBlockEntity linker = linker(player);
            if (linker == null) return false;
            var updated = stepDispatch(linker.getDispatchSettings(), id);
            dispatchSettings = updated.pack();
            linker.setDispatchSettings(updated);
            broadcastChanges();
            return true;
        }
        if (id < TOGGLE_SPLIT_SAME_ITEMS || id > LAST_OPTION_BUTTON) {
            return false;
        }
        // Recipe set filters only exist on aggregate patterns, not on a Linker's pattern options.
        if (id >= CYCLE_REVERSIBLE_RECIPES && linkerPos != null) {
            return false;
        }
        ItemStack stack = stack();
        if (linkerPos == null && !isConfigurable(stack)) {
            return false;
        }
        if (player.level().isClientSide()) {
            optionFlags = applyOptionButton(AggregatePatternOptions.fromFlags(optionFlags), id).flags();
            return true;
        }
        if (linkerPos != null) {
            PatternLinkerBlockEntity linker = linker(player);
            if (linker == null) {
                return false;
            }
            AggregatePatternOptions updated = applyOptionButton(linker.getPatternOptions(), id);
            optionFlags = updated.flags();
            linker.setPatternOptions(updated);
        } else {
            AggregatePatternOptions updated = applyOptionButton(options(stack), id);
            optionFlags = updated.flags();
            ModDataComponents.setAggregatePatternOptions(stack, updated);
            player.getInventory().setChanged();
            refreshFilterCounters();
        }
        broadcastChanges();
        return true;
    }

    /**
     * Applies one option button (shared with the selection menu): ids 0-13 and 15-16 flip a boolean,
     * id 14 steps the reversible recipe mode.
     */
    public static AggregatePatternOptions applyOptionButton(AggregatePatternOptions current, int id) {
        RecipeFilterOptions filters = current.recipeFilters();
        return switch (id) {
            case CYCLE_REVERSIBLE_RECIPES -> current.withRecipeFilters(new RecipeFilterOptions(
                    filters.reversible().next(), filters.mergeDuplicates(), filters.skipHidden()));
            case TOGGLE_MERGE_DUPLICATE_RECIPES -> current.withRecipeFilters(new RecipeFilterOptions(
                    filters.reversible(), !filters.mergeDuplicates(), filters.skipHidden()));
            case TOGGLE_SKIP_HIDDEN_RECIPES -> current.withRecipeFilters(new RecipeFilterOptions(
                    filters.reversible(), filters.mergeDuplicates(), !filters.skipHidden()));
            default -> AggregatePatternOptions.fromFlags(current.flags() ^ (1 << id));
        };
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        if (linkerPos != null) {
            return player.distanceToSqr(linkerPos.getCenter()) <= 64
                    && player.level().getBlockEntity(linkerPos) instanceof PatternLinkerBlockEntity linker
                    && (player.level().isClientSide() || linker.isOwnedBy(player));
        }
        return hand != null && isConfigurable(player.getItemInHand(hand));
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        return ItemStack.EMPTY;
    }

    private static boolean isConfigurable(ItemStack stack) {
        return stack.is(ModItems.AGGREGATE_PATTERN.get())
                && ModDataComponents.hasAggregatePattern(stack);
    }

    private static AggregatePatternOptions options(ItemStack stack) {
        AggregatePatternOptions options = ModDataComponents.getAggregatePatternOptions(stack);
        return options == null ? AggregatePatternOptions.DEFAULT : options;
    }

    private AggregatePatternOptions currentOptions() {
        if (linkerPos != null
                && inventory.player.level().getBlockEntity(linkerPos) instanceof PatternLinkerBlockEntity linker) {
            return linker.getPatternOptions();
        }
        return options(stack());
    }

    @Nullable
    private PatternLinkerBlockEntity linker(Player player) {
        if (linkerPos == null || player.distanceToSqr(linkerPos.getCenter()) > 64
                || !(player.level().getBlockEntity(linkerPos) instanceof PatternLinkerBlockEntity linker)
                || !linker.isOwnedBy(player)) {
            return null;
        }
        return linker;
    }

    private static Target readTarget(FriendlyByteBuf data) {
        return data.readBoolean()
                ? new Target(null, data.readBlockPos())
                : new Target(data.readEnum(InteractionHand.class), null);
    }

    private static io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings stepDispatch(
            io.github.langqi99.aeallpattern.linker.LinkerDispatchSettings settings, int id) {
        return switch (id) {
            case INCREASE_LINKER_BATCH_LIMIT -> settings.stepBatchLimit(true);
            case DECREASE_LINKER_BATCH_LIMIT -> settings.stepBatchLimit(false);
            case INCREASE_LINKER_DISPATCH_INTERVAL -> settings.stepDispatchInterval(true);
            default -> settings.stepDispatchInterval(false);
        };
    }

    private record Target(@Nullable InteractionHand hand, @Nullable BlockPos linkerPos) {
    }
}
