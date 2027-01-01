package io.github.langqi99.aeallpattern.gametest;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.core.definitions.AEBlocks;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.ae.RestoredJobPatterns;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternConfigMenu;
import io.github.langqi99.aeallpattern.aggregate.IntDataSlots;
import io.github.langqi99.aeallpattern.binding.*;
import io.github.langqi99.aeallpattern.linker.*;
import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import io.github.langqi99.aeallpattern.recipe.*;
import io.github.langqi99.aeallpattern.registry.ModBlocks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AeAllPattern.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LinkerOperationGameTests {
    private record Fixture(PatternLinkerBlockEntity linker, FurnaceBlockEntity furnace,
                           BindingRecord binding, RecipeSnapshot recipe) {}

    private static Fixture setup(GameTestHelper helper) {
        BlockPos linkerPos = new BlockPos(1, 1, 1);
        BlockPos furnacePos = new BlockPos(3, 1, 1);
        helper.setBlock(linkerPos, ModBlocks.PATTERN_LINKER.get());
        helper.setBlock(linkerPos.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(furnacePos, Blocks.FURNACE);
        var level = helper.getLevel();
        var linker = (PatternLinkerBlockEntity) level.getBlockEntity(helper.absolutePos(linkerPos));
        var furnace = (FurnaceBlockEntity) level.getBlockEntity(helper.absolutePos(furnacePos));
        var adapter = MachineAdapterRegistry.find(level, furnace).orElseThrow();
        var binding = new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(level.dimension(), linker.getBlockPos()), GlobalPos.of(level.dimension(), furnace.getBlockPos()),
                Direction.NORTH, BlockEntityFingerprint.of(linker), BlockEntityFingerprint.of(furnace),
                adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime());
        BindingSavedData.get(level.getServer()).put(binding);
        var recipe = new RecipeSnapshot(ResourceLocation.fromNamespaceAndPath("aeallpattern", "linker_test"),
                new ItemStack(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT),
                new RecipeFingerprint(adapter.id().toString(), "test", "raw_iron", "iron", 1), 200);
        return new Fixture(linker, furnace, binding, recipe);
    }

    private static void enqueue(IncomingBuffer buffer, Fixture f, int count) {
        for (int i = 0; i < count; i++) {
            buffer.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)),
                    new ItemStack(Items.IRON_INGOT), 200, true);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void linkerSettingsDefaultsMenuPermissionsAndPersistence(GameTestHelper helper) {
        var f = setup(helper);
        helper.assertTrue(f.linker.getOperationOptions().equals(LinkerOperationOptions.DEFAULT), "wrong defaults");
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.setPos(f.linker.getBlockPos().getCenter());
        f.linker.setOwner(player);
        var menu = new AggregatePatternConfigMenu(1, player.getInventory(), f.linker.getBlockPos());
        for (int id = 100; id <= 102; id++) {
            helper.assertTrue(menu.clickMenuButton(player, id), "operation toggle rejected");
        }
        var expected = new LinkerOperationOptions(true, false, false);
        helper.assertTrue(f.linker.getOperationOptions().equals(expected), "toggles changed wrong bits");
        // Option flags span two shorts (slots 0 and 3); operations use slot 1.
        int allOptionFlags = 16383 | (1 << 14) | (1 << 16) | (1 << 17);
        menu.setData(0, IntDataSlots.low(allOptionFlags));
        menu.setData(3, IntDataSlots.high(allOptionFlags));
        menu.setData(1, 6);
        helper.assertTrue(menu.getOptions().flags() == allOptionFlags && menu.getOperationOptions().flags() == 6,
                "network synchronization mixed operation and pattern flags");
        var saved = f.linker.saveWithFullMetadata(helper.getLevel().registryAccess());
        var restored = (PatternLinkerBlockEntity) BlockEntity.loadStatic(f.linker.getBlockPos(),
                f.linker.getBlockState(), saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.getOperationOptions().equals(expected), "settings lost on load");
        saved.remove("LinkerOperations");
        var legacy = (PatternLinkerBlockEntity) BlockEntity.loadStatic(f.linker.getBlockPos(),
                f.linker.getBlockState(), saved, helper.getLevel().registryAccess());
        helper.assertTrue(legacy.getOperationOptions().equals(LinkerOperationOptions.DEFAULT), "legacy defaults incorrect");
        helper.assertTrue(legacy.getDispatchSettings().equals(LinkerDispatchSettings.DEFAULT),
                "linker without dispatch tags must keep today's speed");

        // Max/tick 64 -> 32 -> 16, interval 1 -> 2 -> 5; both clamp at their ends.
        for (int id : new int[]{AggregatePatternConfigMenu.DECREASE_LINKER_BATCH_LIMIT,
                AggregatePatternConfigMenu.DECREASE_LINKER_BATCH_LIMIT,
                AggregatePatternConfigMenu.INCREASE_LINKER_BATCH_LIMIT,
                AggregatePatternConfigMenu.DECREASE_LINKER_BATCH_LIMIT,
                AggregatePatternConfigMenu.INCREASE_LINKER_DISPATCH_INTERVAL,
                AggregatePatternConfigMenu.INCREASE_LINKER_DISPATCH_INTERVAL,
                AggregatePatternConfigMenu.DECREASE_LINKER_DISPATCH_INTERVAL,
                AggregatePatternConfigMenu.INCREASE_LINKER_DISPATCH_INTERVAL}) {
            helper.assertTrue(menu.clickMenuButton(player, id), "dispatch setting button rejected");
        }
        var dispatch = new LinkerDispatchSettings(16, 5);
        helper.assertTrue(f.linker.getDispatchSettings().equals(dispatch),
                "dispatch buttons stepped wrong: " + f.linker.getDispatchSettings());
        menu.setData(2, dispatch.pack());
        helper.assertTrue(menu.getDispatchSettings().equals(dispatch), "dispatch settings did not sync");
        var reloaded = (PatternLinkerBlockEntity) BlockEntity.loadStatic(f.linker.getBlockPos(),
                f.linker.getBlockState(), f.linker.saveWithFullMetadata(helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        helper.assertTrue(reloaded.getDispatchSettings().equals(dispatch), "dispatch settings lost on load");
        helper.assertTrue(reloaded.getOperationOptions().equals(expected),
                "dispatch settings disturbed the operation flags");
        helper.assertFalse(menu.clickMenuButton(player, 107), "unknown button accepted");
        var stranger = helper.makeMockPlayer(GameType.CREATIVE);
        stranger.setPos(f.linker.getBlockPos().getCenter());
        helper.assertFalse(menu.clickMenuButton(stranger, 100), "non-owner changed settings");
        player.setPos(f.linker.getBlockPos().getCenter().add(100, 0, 0));
        helper.assertFalse(menu.clickMenuButton(player, 100), "remote player changed settings");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void blockingWaitsForInputsButNotFuelOrOutputs(GameTestHelper helper) {
        var f = setup(helper);
        var buffer = new IncomingBuffer();
        enqueue(buffer, f, 1);
        f.linker.setOperationOptions(new LinkerOperationOptions(true, true, false));
        f.furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 8 && buffer.recoverableDrops().size() == 1,
                "blocking inserted into occupied input or lost queued material");
        f.furnace.setItem(0, ItemStack.EMPTY);
        f.furnace.setItem(1, new ItemStack(Items.COAL));
        f.furnace.setItem(2, new ItemStack(Items.IRON_INGOT));
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1 && buffer.recoverableDrops().isEmpty(),
                "fuel/output wrongly prevented dispatch");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void smartBatchRampsAndFallsBackWithoutDuplicatingInputs(GameTestHelper helper) {
        var f = setup(helper);
        f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
        var buffer = new IncomingBuffer();
        enqueue(buffer, f, 9);
        for (int expected : new int[]{1, 3, 7}) {
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(f.furnace.getItem(0).getCount() == expected, "dispatch did not ramp 1/2/4");
        }
        f.furnace.setItem(0, new ItemStack(Items.RAW_IRON, 64));
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(buffer.recoverableDrops().size() == 2, "full machine lost input");
        f.linker.setOperationOptions(new LinkerOperationOptions(false, false, false));
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(buffer.recoverableDrops().size() == 2, "disabled batching lost queued material");
        f.furnace.setItem(0, ItemStack.EMPTY);
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1 && buffer.recoverableDrops().size() == 1,
                "disabled batching should deliver exactly one craft per tick");
        f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
        buffer.resetDispatchBudgets();
        f.furnace.setItem(0, ItemStack.EMPTY);
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1 && buffer.recoverableDrops().isEmpty(),
                "reenabling should restart at one without discarding queued work");
        helper.assertFalse(buffer.canAccept(f.binding.bindingId(), "different_recipe", true), "mixed recipe accepted in batch");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void finishedMachineTakesTheNextStepWithoutWaitingForTheTimer(GameTestHelper helper) {
        var f = setup(helper);
        f.linker.setOperationOptions(new LinkerOperationOptions(false, false, false));
        var buffer = new IncomingBuffer();
        enqueue(buffer, f, 1);
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1, "craft was not handed to the machine");
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertFalse(buffer.canAccept(f.binding.bindingId(), "next_step", true),
                "machine still holding its input took a different recipe");

        // The machine consumed its input, but the output has not left the machine yet.
        f.furnace.setItem(0, ItemStack.EMPTY);
        f.furnace.setItem(2, new ItemStack(Items.IRON_INGOT));
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertFalse(buffer.canAccept(f.binding.bindingId(), "next_step", true),
                "released a craft whose output is still in the machine");

        // Output returned: the craft is done long before its 240-tick timer.
        f.furnace.setItem(2, ItemStack.EMPTY);
        buffer.tick(helper.getLevel(), f.linker);
        helper.assertTrue(buffer.canAccept(f.binding.bindingId(), "next_step", true),
                "finished machine still waited for the fixed timer");
        helper.assertFalse(buffer.hasWork(f.binding.bindingId()), "finished craft still counted as work");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void parallelQueueIsBoundedAndSurvivesReload(GameTestHelper helper) {
        var f = setup(helper);
        var buffer = new IncomingBuffer();
        enqueue(buffer, f, 64);
        helper.assertFalse(buffer.canAccept(f.binding.bindingId(), "iron", true), "unbounded queue");
        helper.assertTrue(buffer.canAccept(UUID.randomUUID(), "iron", true),
                "a full machine blocked another machine; the limit is per machine");
        var saved = new net.minecraft.nbt.CompoundTag();
        buffer.save(saved, helper.getLevel().registryAccess());
        var restored = new IncomingBuffer();
        restored.load(saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.recoverableDrops().stream().mapToInt(ItemStack::getCount).sum() == 64,
                "reload lost or duplicated buffered items");
        helper.assertTrue(restored.removeBinding(f.binding.bindingId()).stream().mapToInt(ItemStack::getCount).sum() == 64,
                "unbind lost queued items");
        helper.assertTrue(restored.canAccept(f.binding.bindingId(), "iron", true), "unbind did not free capacity");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismBlockingExcludesPowerAndOutputSlots(GameTestHelper helper) throws ReflectiveOperationException {
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("mekanism", "energized_smelter"));
        if (block == Blocks.AIR) { helper.succeed(); return; }
        var f = setup(helper);
        helper.setBlock(new BlockPos(3, 1, 1), block);
        var target = helper.getLevel().getBlockEntity(f.furnace.getBlockPos());
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), target).orElseThrow();
        var slots = (List<?>) target.getClass().getMethod("getInventorySlots", Direction.class).invoke(target, new Object[]{null});
        Object input = null;
        for (Object slot : slots) {
            if (slot.getClass().getSimpleName().equals("InputInventorySlot")) input = slot;
            if (slot.getClass().getSimpleName().equals("OutputInventorySlot"))
                slot.getClass().getMethod("setStack", ItemStack.class).invoke(slot, new ItemStack(Items.IRON_INGOT));
            if (slot.getClass().getSimpleName().equals("EnergyInventorySlot"))
                slot.getClass().getMethod("setStack", ItemStack.class).invoke(slot, new ItemStack(Items.REDSTONE));
        }
        helper.assertTrue(input != null, "Mekanism fixture has no input slot");
        helper.assertFalse(adapter.isInputBlocked(helper.getLevel(), f.binding), "Mekanism fuel/output blocked dispatch");
        input.getClass().getMethod("setStack", ItemStack.class).invoke(input, new ItemStack(Items.RAW_IRON));
        helper.assertTrue(adapter.isInputBlocked(helper.getLevel(), f.binding), "Mekanism occupied input was ignored");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismFactoryInputsSpreadOverProcessSlots(GameTestHelper helper) throws ReflectiveOperationException {
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("mekanism", "basic_smelting_factory"));
        if (block == Blocks.AIR) { helper.succeed(); return; }
        var f = setup(helper);
        helper.setBlock(new BlockPos(3, 1, 1), block);
        var level = helper.getLevel();
        var target = level.getBlockEntity(f.furnace.getBlockPos());
        var adapter = MachineAdapterRegistry.find(level, target).orElseThrow();
        var binding = new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(level.dimension(), f.linker.getBlockPos()), GlobalPos.of(level.dimension(), target.getBlockPos()),
                Direction.NORTH, BlockEntityFingerprint.of(f.linker), BlockEntityFingerprint.of(target),
                adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime());
        for (int craft = 0; craft < 3; craft++) {
            helper.assertTrue(adapter.insert(level, binding, new ItemStack(Items.RAW_IRON)), "factory rejected input");
        }
        var slots = (List<?>) target.getClass().getMethod("getInventorySlots", Direction.class).invoke(target, new Object[]{null});
        int used = 0;
        for (Object slot : slots) {
            boolean input = false;
            for (Class<?> type = slot.getClass(); type != null; type = type.getSuperclass()) {
                input |= type.getSimpleName().equals("InputInventorySlot");
            }
            if (input && !(Boolean) slot.getClass().getMethod("isEmpty").invoke(slot)) used++;
        }
        helper.assertTrue(used == 3, "factory inputs stacked into " + used + " of 3 process slots");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void providerAppliesSettingsAndAcceptsActualNbtVariants(GameTestHelper helper) {
        var f = setup(helper);
        helper.runAfterDelay(10, () -> {
            var buffer = new IncomingBuffer();
            var provider = new io.github.langqi99.aeallpattern.ae.VirtualCraftingProvider(f.linker, buffer);
            provider.refresh();
            var strict = provider.getAvailablePatterns().stream().filter(pattern ->
                    pattern.getInputs().length == 1
                    && pattern.getInputs()[0].getPossibleInputs()[0].what() instanceof AEItemKey key
                    && key.getItem() == Items.RAW_IRON).findFirst().orElseThrow();
            ItemStack named = new ItemStack(Items.RAW_IRON);
            named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Named ore"));
            KeyCounter counter = new KeyCounter();
            counter.add(AEItemKey.of(named), 1);
            helper.assertFalse(provider.pushPattern(strict, new KeyCounter[]{counter}), "strict provider accepted NBT variant");
            f.linker.setPatternOptions(io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions.fromFlags(
                    io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions.DEFAULT.flags() | 8192));
            provider.refresh();
            var relaxed = provider.getAvailablePatterns().stream().filter(pattern ->
                    pattern.getInputs().length == 1 && pattern.getInputs()[0].isValid(AEItemKey.of(named), helper.getLevel()))
                    .findFirst().orElseThrow();
            helper.assertFalse(strict.equals(relaxed), "pattern settings did not invalidate virtual definition");
            helper.assertFalse(provider.pushPattern(strict, new KeyCounter[]{counter}), "stale pattern accepted");
            f.linker.setOperationOptions(new LinkerOperationOptions(true, true, false));
            f.furnace.setItem(0, new ItemStack(Items.RAW_IRON));
            helper.assertFalse(provider.pushPattern(relaxed, new KeyCounter[]{counter}), "blocking provider accepted busy input");
            helper.assertTrue(counter.get(AEItemKey.of(named)) == 1, "rejected push consumed material");
            f.furnace.setItem(0, ItemStack.EMPTY);
            helper.assertTrue(provider.pushPattern(relaxed, new KeyCounter[]{counter}), "valid NBT payload rejected");
            helper.assertTrue(AEItemKey.of(buffer.recoverableDrops().get(0)).equals(AEItemKey.of(named)),
                    "provider stripped accepted NBT");
            f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
            helper.assertTrue(provider.pushPattern(relaxed, new KeyCounter[]{counter}), "parallel mode rejected same-pattern queue");
            f.linker.setOperationOptions(new LinkerOperationOptions(false, false, false));
            helper.assertTrue(provider.pushPattern(relaxed, new KeyCounter[]{counter}), "disabled batching incorrectly enabled blocking");
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(f.furnace.getItem(0).getCount() == 1, "disabled batching dispatched more than one craft");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void sameRecipeMachinesShareOneRequest(GameTestHelper helper) {
        var f = setup(helper);
        BlockPos secondPos = new BlockPos(3, 1, 3);
        helper.setBlock(secondPos, Blocks.FURNACE);
        var level = helper.getLevel();
        var second = (FurnaceBlockEntity) level.getBlockEntity(helper.absolutePos(secondPos));
        var adapter = MachineAdapterRegistry.find(level, second).orElseThrow();
        BindingSavedData.get(level.getServer()).put(new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(level.dimension(), f.linker.getBlockPos()), GlobalPos.of(level.dimension(), second.getBlockPos()),
                Direction.NORTH, BlockEntityFingerprint.of(f.linker), BlockEntityFingerprint.of(second),
                adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime()));
        helper.runAfterDelay(10, () -> {
            f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
            var buffer = new IncomingBuffer();
            var provider = new io.github.langqi99.aeallpattern.ae.VirtualCraftingProvider(f.linker, buffer);
            provider.refresh();
            var ironPatterns = provider.getAvailablePatterns().stream().filter(pattern ->
                    pattern.getInputs().length == 1
                    && pattern.getInputs()[0].getPossibleInputs()[0].what() instanceof AEItemKey key
                    && key.getItem() == Items.RAW_IRON).toList();
            helper.assertTrue(ironPatterns.size() == 2, "expected one raw iron pattern per furnace");
            var requested = ironPatterns.getFirst();
            for (int push = 0; push < 4; push++) {
                KeyCounter counter = new KeyCounter();
                counter.add(AEItemKey.of(Items.RAW_IRON), 1);
                helper.assertTrue(provider.pushPattern(requested, new KeyCounter[]{counter}), "push rejected");
            }
            buffer.tick(level, f.linker);
            int first = f.furnace.getItem(0).getCount();
            int other = second.getItem(0).getCount();
            helper.assertTrue(first > 0 && other > 0,
                    "one pattern's crafts were not spread over both furnaces: " + first + "/" + other);
            helper.assertTrue(buffer.recoverableDrops().stream().mapToInt(ItemStack::getCount).sum() + first + other == 4,
                    "load balancing lost or duplicated input: " + first + "/" + other + " + " + buffer.recoverableDrops());
            helper.succeed();
        });
    }

    /** Any bound machine with the recipe can do the work of another one, whose chunk may load much later. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void taskGoesOnInAnotherMachineAndReturns(GameTestHelper helper) {
        var f = setup(helper);
        BlockPos secondPos = new BlockPos(3, 1, 3);
        helper.setBlock(secondPos, Blocks.FURNACE);
        var level = helper.getLevel();
        var second = level.getBlockEntity(helper.absolutePos(secondPos));
        var adapter = MachineAdapterRegistry.find(level, second).orElseThrow();
        var bindings = BindingSavedData.get(level.getServer());
        bindings.put(new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(level.dimension(), f.linker.getBlockPos()), GlobalPos.of(level.dimension(), second.getBlockPos()),
                Direction.NORTH, BlockEntityFingerprint.of(f.linker), BlockEntityFingerprint.of(second),
                adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime()));
        helper.runAfterDelay(10, () -> {
            f.linker.refreshPatterns();
            var crafting = (CraftingService) Objects.requireNonNull(f.linker.getMainNode().getGrid()).getCraftingService();
            var both = rawIronPatterns(crafting);
            helper.assertTrue(both.size() == 2, "expected one raw iron pattern per furnace, got " + both.size());
            bindings.remove(f.binding.bindingId());
            f.linker.refreshPatterns();
            var left = rawIronPatterns(crafting);
            helper.assertTrue(left.size() == 1, "the unbound furnace still offers its recipe");
            var other = left.getFirst();
            var own = both.stream().filter(pattern -> !pattern.equals(other)).findFirst().orElseThrow();

            Map<IPatternDetails, Long> tasks = new HashMap<>(Map.of(own, 3L));
            var restored = new RestoredJobPatterns();
            restored.restore(tasks, crafting, 0);
            helper.assertTrue(tasks.equals(Map.of(own, 3L)), "the own machine had no time to appear");
            restored.restore(tasks, crafting, 600);
            helper.assertTrue(tasks.equals(Map.of(other, 3L)), "the task waits for a machine that is gone");

            bindings.put(f.binding);
            f.linker.refreshPatterns();
            restored.restore(tasks, crafting, 620);
            helper.assertTrue(tasks.equals(Map.of(own, 3L)), "the task did not return to its own machine");
            helper.succeed();
        });
    }

    private static List<IPatternDetails> rawIronPatterns(CraftingService crafting) {
        return crafting.getCraftingFor(AEItemKey.of(Items.IRON_INGOT)).stream()
                .filter(pattern -> pattern.getInputs()[0].getPossibleInputs()[0].what().equals(AEItemKey.of(Items.RAW_IRON)))
                .toList();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void autoReturnHonorsToggleFullStorageAndOwnedRecovery(GameTestHelper helper) {
        var f = setup(helper);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(f.linker.getMainNode().isOnline(), "linker offline");
            KeyCounter stored = new KeyCounter();
            boolean[] accepting = {false, false};
            MEStorage storage = new MEStorage() {
                @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
                    if (!accepting[mode == Actionable.SIMULATE ? 0 : 1]) return 0;
                    if (mode == Actionable.MODULATE) stored.add(key, amount);
                    return amount;
                }
                @Override public void getAvailableStacks(KeyCounter out) { out.addAll(stored); }
                @Override public Component getDescription() { return Component.literal("Linker return test"); }
            };
            f.linker.getMainNode().getGrid().getStorageService().addGlobalStorageProvider(mounts -> mounts.mount(storage));
            var buffer = new IncomingBuffer();
            f.furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 4));
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(f.furnace.getItem(2).getCount() == 4, "full network pulled output");
            accepting[0] = true;
            f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(f.furnace.getItem(2).getCount() == 4, "disabled return still extracted");
            f.linker.setOperationOptions(LinkerOperationOptions.DEFAULT);
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(f.furnace.getItem(2).isEmpty() && buffer.recoverableDrops().size() == 1,
                    "simulate/commit rejection lost recovered output");
            accepting[1] = true;
            f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
            buffer.tick(helper.getLevel(), f.linker);
            helper.assertTrue(stored.get(AEItemKey.of(Items.IRON_INGOT)) == 4 && buffer.recoverableDrops().isEmpty(),
                    "already-owned recovery stranded when auto-return was disabled");
            helper.succeed();
        });
    }

    private static BindingRecord bindSecondFurnace(GameTestHelper helper, Fixture f, BlockPos pos) {
        helper.setBlock(pos, Blocks.FURNACE);
        var level = helper.getLevel();
        var furnace = (FurnaceBlockEntity) level.getBlockEntity(helper.absolutePos(pos));
        var adapter = MachineAdapterRegistry.find(level, furnace).orElseThrow();
        var binding = new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(level.dimension(), f.linker.getBlockPos()), GlobalPos.of(level.dimension(), furnace.getBlockPos()),
                Direction.NORTH, BlockEntityFingerprint.of(f.linker), BlockEntityFingerprint.of(furnace),
                adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime());
        BindingSavedData.get(level.getServer()).put(binding);
        return binding;
    }

    private static ItemStack named(String name) {
        ItemStack stack = new ItemStack(Items.RAW_IRON);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    /** Queue entries in order: "A" for plain raw iron, otherwise the entry's custom name. */
    private static List<String> queueLabels(IncomingBuffer buffer) {
        return buffer.recoverableDrops().stream()
                .map(stack -> stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "A")
                .toList();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bufferDispatchKeepsQueueOrder(GameTestHelper helper) {
        var f = setup(helper);
        var b = bindSecondFurnace(helper, f, new BlockPos(3, 1, 3));
        var blockedFurnace = (FurnaceBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(3, 1, 3)));
        // Raw iron cannot go into a furnace whose input holds cobblestone: every B attempt is refused.
        blockedFurnace.setItem(0, new ItemStack(Items.COBBLESTONE));
        var level = helper.getLevel();
        f.linker.setOperationOptions(LinkerOperationOptions.DEFAULT);
        var buffer = new IncomingBuffer();
        ItemStack ingot = new ItemStack(Items.IRON_INGOT);
        buffer.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
        buffer.enqueue(b, "iron", f.recipe, List.of(named("B1")), ingot, 200, true);
        buffer.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
        buffer.enqueue(b, "iron", f.recipe, List.of(named("B2")), ingot, 200, true);
        buffer.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);

        // Ramp starts at 1: the first A entry goes, B is blocked, later A entries wait for the next round.
        buffer.tick(level, f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1, "first round dispatched " + f.furnace.getItem(0));
        helper.assertTrue(queueLabels(buffer).equals(List.of("B1", "A", "B2", "A")),
                "queue order after first round: " + queueLabels(buffer));
        // Ramp doubles to 2: both remaining A entries go in one round, removed from the middle and the end.
        buffer.tick(level, f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 3, "second round dispatched " + f.furnace.getItem(0));
        helper.assertTrue(queueLabels(buffer).equals(List.of("B1", "B2")),
                "queue order after second round: " + queueLabels(buffer));
        helper.assertTrue(buffer.load(f.binding.bindingId()) == 3 && buffer.load(b.bindingId()) == 2,
                "work counters drifted: " + buffer.load(f.binding.bindingId()) + "/" + buffer.load(b.bindingId()));

        // Blocking mode: a machine with an in-flight craft is busy and takes nothing more.
        f.furnace.setItem(0, ItemStack.EMPTY);
        var serial = new IncomingBuffer();
        serial.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
        serial.enqueue(f.binding, "iron", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
        serial.enqueue(b, "iron", f.recipe, List.of(named("B1")), ingot, 200, true);
        f.linker.setOperationOptions(new LinkerOperationOptions(true, true, false));
        serial.tick(level, f.linker);
        helper.assertTrue(f.furnace.getItem(0).getCount() == 1 && queueLabels(serial).equals(List.of("A", "B1")),
                "blocking first round: " + f.furnace.getItem(0) + " " + queueLabels(serial));
        // Input consumed but output waiting: the craft stays in flight and the input is not blocked,
        // so only the busy check keeps the second A entry back.
        f.furnace.setItem(0, ItemStack.EMPTY);
        f.furnace.setItem(2, new ItemStack(Items.IRON_INGOT));
        serial.tick(level, f.linker);
        helper.assertTrue(f.furnace.getItem(0).isEmpty() && queueLabels(serial).equals(List.of("A", "B1")),
                "busy machine took another craft: " + f.furnace.getItem(0) + " " + queueLabels(serial));
        f.linker.setOperationOptions(LinkerOperationOptions.DEFAULT);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void isBusyMatchesRouteScan(GameTestHelper helper) {
        var f = setup(helper);
        var b = bindSecondFurnace(helper, f, new BlockPos(3, 1, 3));
        helper.runAfterDelay(10, () -> {
            var buffer = new IncomingBuffer();
            var provider = new io.github.langqi99.aeallpattern.ae.VirtualCraftingProvider(f.linker, buffer);
            helper.assertTrue(provider.isBusy(), "provider without routes reported free");
            provider.refresh();
            var patterns = provider.getAvailablePatterns();
            helper.assertFalse(patterns.isEmpty(), "no patterns published");
            String keyA = routeKey(patterns, f.binding.bindingId());
            String keyB = routeKey(patterns, b.bindingId());
            ItemStack ingot = new ItemStack(Items.IRON_INGOT);
            java.util.function.Supplier<Boolean> check = () -> {
                boolean parallel = f.linker.getOperationOptions().allowsParallelQueue();
                // The pre-cache expression, evaluated over every published route.
                boolean expected = patterns.stream().allMatch(pattern -> {
                    var key = ((io.github.langqi99.aeallpattern.ae.VirtualPatternDetails) pattern).key();
                    return !buffer.canAccept(key.bindingId(), key.recipe().stableKey(), parallel);
                });
                boolean actual = provider.isBusy();
                helper.assertTrue(actual == expected && provider.isBusy() == expected,
                        "isBusy " + actual + " but route scan says " + expected + " (parallel=" + parallel + ")");
                return actual;
            };
            var parallelOptions = new LinkerOperationOptions(false, true, false);
            var blockingOptions = new LinkerOperationOptions(true, true, false);
            f.linker.setOperationOptions(parallelOptions);
            helper.assertFalse(check.get(), "empty buffer busy");
            f.linker.setOperationOptions(blockingOptions);
            helper.assertFalse(check.get(), "empty buffer busy in blocking mode");

            // One same-recipe craft per machine: free in parallel mode, busy in blocking mode.
            buffer.enqueue(f.binding, keyA, f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            check.get();
            buffer.enqueue(b, keyB, f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            helper.assertTrue(check.get(), "both machines working but not busy in blocking mode");
            f.linker.setOperationOptions(parallelOptions);
            helper.assertFalse(check.get(), "parallel option change not seen by isBusy");

            // Fill A to the cap; put a foreign recipe on B: every route refuses.
            for (int i = 1; i < 64; i++) {
                buffer.enqueue(f.binding, keyA, f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            }
            helper.assertFalse(check.get(), "B still takes its recipe");
            buffer.removeBinding(b.bindingId());
            helper.assertFalse(check.get(), "B free again");
            buffer.enqueue(b, "foreign_recipe", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            helper.assertTrue(check.get(), "full and mixed machines reported free");

            buffer.removeBinding(b.bindingId());
            helper.assertFalse(check.get(), "removed work still counted");
            buffer.tick(helper.getLevel(), f.linker);
            check.get();
            buffer.clear();
            helper.assertFalse(check.get(), "cleared buffer busy");
            var saved = new net.minecraft.nbt.CompoundTag();
            buffer.enqueue(f.binding, keyA, f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            buffer.enqueue(b, "foreign_recipe", f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            buffer.save(saved, helper.getLevel().registryAccess());
            buffer.clear();
            check.get();
            buffer.load(saved, helper.getLevel().registryAccess());
            f.linker.setOperationOptions(blockingOptions);
            helper.assertTrue(check.get(), "reloaded work not seen by isBusy");
            f.linker.setOperationOptions(LinkerOperationOptions.DEFAULT);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void isBusyFollowsRouteSetChanges(GameTestHelper helper) {
        var f = setup(helper);
        helper.runAfterDelay(10, () -> {
            f.linker.setOperationOptions(new LinkerOperationOptions(false, true, false));
            var buffer = new IncomingBuffer();
            var provider = new io.github.langqi99.aeallpattern.ae.VirtualCraftingProvider(f.linker, buffer);
            provider.refresh();
            String keyA = routeKey(provider.getAvailablePatterns(), f.binding.bindingId());
            ItemStack ingot = new ItemStack(Items.IRON_INGOT);
            for (int i = 0; i < 64; i++) {
                buffer.enqueue(f.binding, keyA, f.recipe, List.of(new ItemStack(Items.RAW_IRON)), ingot, 200, true);
            }
            java.util.function.BooleanSupplier routeScan = () -> provider.getAvailablePatterns().stream().allMatch(pattern -> {
                var key = ((io.github.langqi99.aeallpattern.ae.VirtualPatternDetails) pattern).key();
                return !buffer.canAccept(key.bindingId(), key.recipe().stableKey(), true);
            });
            // Only machine full: busy, and the answer is cached.
            helper.assertTrue(provider.isBusy() && provider.isBusy() && routeScan.getAsBoolean(), "full machine not busy");
            // Bind a free machine: same buffer, new route set, the cached answer must flip.
            var second = bindSecondFurnace(helper, f, new BlockPos(3, 1, 3));
            provider.refresh();
            helper.assertFalse(routeScan.getAsBoolean(), "second machine published no route");
            helper.assertFalse(provider.isBusy(), "new free machine hidden by cached busy answer");
            helper.assertFalse(provider.isBusy(), "cached answer after rebind");
            // Unbind it again: busy again without any buffer change.
            BindingSavedData.get(helper.getLevel().getServer()).remove(second.bindingId());
            provider.refresh();
            helper.assertTrue(routeScan.getAsBoolean() && provider.isBusy(), "unbound machine still counted as free");
            f.linker.setOperationOptions(LinkerOperationOptions.DEFAULT);
            helper.succeed();
        });
    }

    private static String routeKey(List<appeng.api.crafting.IPatternDetails> patterns, UUID bindingId) {
        return patterns.stream()
                .map(pattern -> ((io.github.langqi99.aeallpattern.ae.VirtualPatternDetails) pattern).key())
                .filter(key -> key.bindingId().equals(bindingId))
                .map(key -> key.recipe().stableKey())
                .findFirst().orElseThrow();
    }
}
