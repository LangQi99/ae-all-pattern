package io.github.langqi99.aeallpattern.gametest;

import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.google.common.collect.Iterables;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.ae.UniversalAggregatePublication;
import io.github.langqi99.aeallpattern.aggregate.*;
import io.github.langqi99.aeallpattern.compat.AggregateSmartDoubling;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicyContext;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Uses actual addon inventories, not a mocked slot filter. */
@GameTestHolder(AeAllPattern.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProviderCompatibilityGameTests {
    private static final BlockPos ECO_RESTART = new BlockPos(1032, 80, 1032);
    private static final BlockPos ALLOY_RESTART = new BlockPos(40, 80, 8);
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> RESTART_TICKET =
            net.minecraft.server.level.TicketType.create("aeallpattern_restart_test",
                    java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));

    static void prepareRestartChunk(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        var chunk = new net.minecraft.world.level.ChunkPos(pos);
        // Runtime-only ticket: verify must exercise a cold load, not a saved /forceload.
        level.getChunkSource().addRegionTicket(RESTART_TICKET, chunk, 2, chunk, true);
        // FULL alone is not BLOCK_TICKING. Minecraft's ticking future needs the full 3x3
        // neighbourhood. The chunk's entities, without which no block entity ticks, are only
        // loaded once the full 5x5 neighbourhood is there. Generate all of it before starting the
        // fixture's timed assertions: the test server does not wait between its ticks.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.getChunk(chunk.x + dx, chunk.z + dz);
            }
        }
    }

    static void assertRestartChunkTicking(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        var chunk = new net.minecraft.world.level.ChunkPos(pos);
        helper.assertTrue(!level.getForcedChunks().contains(chunk.toLong()),
                "Restart fixture must not use a persisted forced-chunk ticket");
        helper.assertTrue(level.getChunkSource().isPositionTicking(chunk.toLong()),
                "Restart fixture chunk has not reached BLOCK_TICKING: " + chunk);
    }
    @net.minecraft.gametest.framework.BeforeBatch(batch = "provider_compat")
    public static void coldExpansion(net.minecraft.server.level.ServerLevel level) {
        AggregatePatternExpander.setSynchronous(false);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "provider_compat")
    public static void restoreExpansionMode(net.minecraft.server.level.ServerLevel level) {
        AggregatePatternExpander.setSynchronous(true);
    }

    private static ResourceLocation id(String value) { return ResourceLocation.parse(value); }

    private static ItemStack craftingAggregate(GameTestHelper helper) {
        return craftingAggregate(helper, "");
    }

    private static ItemStack craftingAggregate(GameTestHelper helper, String salt) {
        var recipes = List.of(new AggregateRecipe("compat-planks" + salt, id("minecraft:oak_planks"),
                AggregatePatternKind.CRAFTING,
                List.of(new GenericStack(AEItemKey.of(Items.OAK_LOG), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.OAK_PLANKS), 4)), 1),
                new AggregateRecipe("compat-birch-planks" + salt, id("minecraft:birch_planks"),
                        AggregatePatternKind.CRAFTING,
                        List.of(new GenericStack(AEItemKey.of(Items.BIRCH_LOG), 1)),
                        List.of(new GenericStack(AEItemKey.of(Items.BIRCH_PLANKS), 4)), 1));
        var ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(), id("minecraft:crafting_table"),
                "block.minecraft.crafting_table", recipes);
        var stack = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        stack.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
        return stack;
    }

    /** Default batch: it needs the synchronous expansion and adds a recipe for the length of one tick. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void advancedProviderAcceptsARecipeWithAnEmptyCandidate(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(id("advanced_ae:small_adv_pattern_provider"));
        if (block.isEmpty()) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get());
        helper.runAfterDelay(10, () -> {
            Object provider = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
            CoreGameTests.withRecipe(helper.getLevel().getServer(), CoreGameTests.emptyCandidateRecipe(), () -> {
                try {
                    Object logic = provider.getClass().getMethod("getLogic").invoke(provider);
                    var inventory = (InternalInventory) logic.getClass().getMethod("getPatternInv").invoke(logic);
                    var update = logic.getClass().getMethod("updatePatterns");
                    inventory.setItemDirect(0,
                            CoreGameTests.emptyCandidateAggregate(helper, "empty_candidate_advanced"));
                    update.invoke(logic);
                    var patterns = (List<?>) logic.getClass().getMethod("getAvailablePatterns").invoke(logic);
                    helper.assertTrue(patterns.size() == 2, "not every recipe was published: " + patterns.size());
                    inventory.setItemDirect(0, ItemStack.EMPTY);
                    update.invoke(logic);
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            });
            helper.succeed();
        });
    }

    /**
     * AE2 and Tianshu should plan one 64x craft with Smart Doubling enabled.
     * The provider must accept the batch and leave recipes that reuse an input unscaled.
     */
    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 400)
    public static void smartDoublingScalesAggregateChildren(GameTestHelper helper) {
        Class<?> holder;
        try {
            holder = Class.forName("com.extendedae_plus.api.smartDoubling.ISmartDoublingHolder");
        } catch (ClassNotFoundException absent) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, appeng.core.definitions.AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(pos.south(), appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(pos.above(), net.minecraft.world.level.block.Blocks.CHEST);
        helper.runAfterDelay(10, () -> {
            try {
                var provider = (appeng.blockentity.crafting.PatternProviderBlockEntity)
                        helper.getLevel().getBlockEntity(helper.absolutePos(pos));
                var logic = provider.getLogic();
                helper.assertTrue(holder.isInstance(logic), "ExtendedAE Plus did not extend the provider logic");
                var recipes = List.of(new AggregateRecipe("sd-aggregate-stone", id("minecraft:furnace"),
                        AggregatePatternKind.PROCESSING,
                        List.of(new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)),
                        List.of(new GenericStack(AEItemKey.of(Items.STONE), 1)), 1),
                        new AggregateRecipe("sd-reuse-redstone", id("minecraft:furnace"),
                                AggregatePatternKind.PROCESSING,
                                List.of(new GenericStack(AEItemKey.of(Items.REDSTONE), 1),
                                        new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)),
                                List.of(new GenericStack(AEItemKey.of(Items.REDSTONE), 2)), 1));
                var ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                        helper.getLevel().getServer(), id("minecraft:furnace"),
                        "block.minecraft.furnace", recipes);
                var stack = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
                stack.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
                logic.getPatternInv().setItemDirect(0, stack);
                provider.setChanged();
                waitForAggregateChild(helper, provider, 0);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    private static void waitForAggregateChild(GameTestHelper helper,
            appeng.blockentity.crafting.PatternProviderBlockEntity provider, int attempts)
            throws ReflectiveOperationException {
        var logic = provider.getLogic();
        var grid = provider.getMainNode().getGrid();
        if (logic.getAvailablePatterns().size() == 2 && grid != null
                && grid.getCraftingService().isCraftable(AEItemKey.of(Items.STONE))) {
            setSmartDoubling(logic, false);
            planStone(helper, provider, false, false);
            return;
        }
        helper.assertTrue(attempts < 60, "aggregate child was never published to the grid");
        helper.runAfterDelay(4, () -> {
            try { waitForAggregateChild(helper, provider, attempts + 1); }
            catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    /** The button in the provider screen changes this setting. */
    @SuppressWarnings("unchecked")
    static void setSmartDoubling(appeng.helpers.patternprovider.PatternProviderLogic logic, boolean on)
            throws ReflectiveOperationException {
        var setting = (appeng.api.config.Setting<appeng.api.config.YesNo>)
                Class.forName("com.extendedae_plus.api.config.EAPSettings").getField("SMART_DOUBLING").get(null);
        logic.getConfigManager().putSetting(setting, on ? appeng.api.config.YesNo.YES : appeng.api.config.YesNo.NO);
    }

    private static void planStone(GameTestHelper helper,
            appeng.blockentity.crafting.PatternProviderBlockEntity provider, boolean smart, boolean routed) {
        var service = provider.getMainNode().getGrid().getCraftingService();
        var requester = new appeng.api.networking.crafting.ICraftingSimulationRequester() {
            @Override
            public appeng.api.networking.security.IActionSource getActionSource() {
                return appeng.api.networking.security.IActionSource.ofMachine(provider);
            }

            @Override
            public appeng.api.networking.IGridNode getGridNode() {
                return provider.getMainNode().getNode();
            }
        };
        Supplier<Future<ICraftingPlan>> order = () -> service.beginCraftingCalculation(
                helper.getLevel(), requester, AEItemKey.of(Items.STONE), 64,
                appeng.api.networking.crafting.CalculationStrategy.REPORT_MISSING_ITEMS);
        var future = routed ? CraftingRoutePolicyContext.withPolicy(CraftingRoutePolicy.DEFAULT, order) : order.get();
        awaitStonePlan(helper, provider, smart, routed, future, 0);
    }

    private static void awaitStonePlan(GameTestHelper helper,
            appeng.blockentity.crafting.PatternProviderBlockEntity provider, boolean smart, boolean routed,
            Future<ICraftingPlan> future, int attempts) {
        if (!future.isDone()) {
            helper.assertTrue(attempts < 60, "crafting calculation timed out");
            helper.runAfterDelay(2, () -> awaitStonePlan(helper, provider, smart, routed, future, attempts + 1));
            return;
        }
        try {
            var times = future.get().patternTimes();
            helper.assertTrue(times.size() == 1, "expected one planned pattern, got " + times);
            var entry = times.entrySet().iterator().next();
            long perCraft = entry.getKey().getOutputs().getFirst().amount();
            long crafts = entry.getValue();
            if (!smart) {
                helper.assertTrue(perCraft == 1 && crafts == 64,
                        "Smart Doubling off must plan 64 single crafts, got " + crafts + " x " + perCraft);
                setSmartDoubling(provider.getLogic(), true);
                planStone(helper, provider, true, false);
                return;
            }
            helper.assertTrue(perCraft == 64 && crafts == 1,
                    (routed ? "Tianshu" : "AE2") + " must plan one 64x craft with Smart Doubling, got "
                            + crafts + " x " + perCraft);
            if (!routed) {
                planStone(helper, provider, true, true);
                return;
            }
            // A single redstone can seed every run. Scaling would demand 64 before the first run.
            var gain = provider.getLogic().getAvailablePatterns().stream()
                    .filter(p -> p.getPrimaryOutput().what().equals(AEItemKey.of(Items.REDSTONE)))
                    .findFirst().orElseThrow();
            var serial = AggregateSmartDoubling.split(Map.of(gain, 64L), provider.getMainNode().getGrid());
            helper.assertTrue(serial.getOrDefault(gain, 0L) == 64L,
                    "Smart Doubling must preserve single-seed crafts, got " + serial);
            var service = (appeng.me.service.CraftingService) provider.getMainNode().getGrid().getCraftingService();
            helper.assertTrue(Iterables.contains(service.getProviders(entry.getKey()), provider.getLogic()),
                    "the crafting CPU does not find the provider of the scaled aggregate pattern");
            // The provider must accept the scaled pattern and hand all inputs to the chest.
            var inputs = entry.getKey().getInputs();
            var holders = new appeng.api.stacks.KeyCounter[inputs.length];
            for (int i = 0; i < inputs.length; i++) {
                holders[i] = new appeng.api.stacks.KeyCounter();
                holders[i].add(inputs[i].getPossibleInputs()[0].what(), inputs[i].getMultiplier());
            }
            helper.assertTrue(provider.getLogic().pushPattern(entry.getKey(), holders),
                    "provider rejected the scaled aggregate pattern");
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)
                    helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, 2, 1)));
            helper.assertTrue(chest.countItem(Items.COBBLESTONE) == 64,
                    "scaled push did not deliver 64 cobblestone: " + chest.countItem(Items.COBBLESTONE));
            helper.succeed();
        } catch (java.util.concurrent.ExecutionException | InterruptedException | ReflectiveOperationException e) {
            helper.fail("crafting calculation failed: " + e);
        }
    }

    /** MEGA only lets processing patterns into its slots; the mixin on that filter adds the aggregate pattern. */
    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 100)
    public static void megaProviderAcceptsAggregatesButNoOtherItems(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(id("megacells:mega_pattern_provider"));
        if (block.isEmpty()) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get());
        helper.runAfterDelay(10, () -> {
            var provider = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
            var logic = ((appeng.helpers.patternprovider.PatternProviderLogicHost) provider).getLogic();
            var slots = logic.getPatternInv();
            helper.assertFalse(slots.insertItem(0, new ItemStack(Items.STONE), false).isEmpty(),
                    "MEGA accepted an unrelated item");
            helper.assertTrue(slots.insertItem(0, craftingAggregate(helper), false).isEmpty(),
                    "MEGA rejected the aggregate pattern");
            helper.runAfterDelay(10, () -> {
                int published = logic.getAvailablePatterns().size();
                helper.assertTrue(published == 2, "MEGA did not publish both recipes: " + published);
                helper.succeed();
            });
        });
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 100)
    public static void ecoPublishesAggregateAndDoesNotDuplicateOnRefresh(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(id("neoecoae:crafting_pattern_bus"));
        if (block.isEmpty()) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get());
        helper.runAfterDelay(10, () -> {
            try {
                Object bus = helper.getBlockEntity(pos);
                var field = bus.getClass().getDeclaredField("inventory");
                field.setAccessible(true);
                var inventory = (InternalInventory) field.get(bus);
                var aggregate = craftingAggregate(helper);
                helper.assertTrue(inventory.isItemValid(0, aggregate), "ECO rejected aggregate slot insertion");
                inventory.setItemDirect(0, aggregate);
                var update = bus.getClass().getDeclaredMethod("updatePatternDetails");
                update.setAccessible(true);
                update.invoke(bus);
                helper.runAfterDelay(10, () -> {
                    try {
                        var patterns = (List<?>) bus.getClass().getMethod("getAvailablePatterns").invoke(bus);
                        helper.assertTrue(patterns.size() == 2, "ECO did not publish every child exactly once: " + patterns.size());
                        update.invoke(bus);
                        helper.runAfterDelay(10, () -> {
                            try {
                                var again = (List<?>) bus.getClass().getMethod("getAvailablePatterns").invoke(bus);
                                helper.assertTrue(again.size() == 2, "ECO duplicated aggregate children on refresh");
                                inventory.setItemDirect(0, ItemStack.EMPTY);
                                update.invoke(bus);
                                helper.runAfterDelay(10, () -> {
                                    try {
                                        helper.assertTrue(((List<?>) bus.getClass().getMethod("getAvailablePatterns").invoke(bus)).isEmpty(),
                                                "ECO retained a removed aggregate");
                                        helper.succeed();
                                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                                });
                            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                        });
                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                });
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 100)
    public static void ecoColdCallbackSkipsDestroyedNode(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(id("neoecoae:crafting_pattern_bus"));
        if (block.isEmpty()) { helper.succeed(); return; }
        try {
            Class.forName("cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusCatalog");
        } catch (ClassNotFoundException legacy) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get());
        helper.runAfterDelay(10, () -> {
            try {
                var bus = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
                var field = bus.getClass().getDeclaredField("inventory");
                field.setAccessible(true);
                var inventory = (InternalInventory) field.get(bus);
                inventory.setItemDirect(0, craftingAggregate(helper));
                var node = (appeng.api.networking.IManagedGridNode) bus.getClass().getMethod("getMainNode").invoke(bus);
                node.destroy();
                var update = bus.getClass().getDeclaredMethod("updatePatternDetails");
                update.setAccessible(true);
                update.invoke(bus);
                helper.runAfterDelay(10, () -> {
                    helper.assertTrue(node.getNode() == null, "Test did not destroy the ECO node");
                    helper.assertTrue(inventory.getStackInSlot(0).is(ModItems.AGGREGATE_PATTERN.get()),
                            "Deferred refresh lost the aggregate inventory");
                    helper.succeed();
                });
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 60)
    public static void alloyAssemblyAcceptsAggregateButRejectsUnrelatedItems(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(id("useless_mod:me_pattern_assembly"));
        if (block.isEmpty()) { helper.succeed(); return; }
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get());
        helper.runAfterDelay(5, () -> {
            try {
                Object assembly = helper.getBlockEntity(pos);
                Object inventory = assembly.getClass().getMethod("getPatterns").invoke(assembly);
                var valid = inventory.getClass().getMethod("isItemValid", int.class, ItemStack.class);
                var aggregate = craftingAggregate(helper);
                helper.assertTrue((boolean) valid.invoke(inventory, 0, aggregate), "Alloy assembly rejected aggregate");
                helper.assertTrue(!(boolean) valid.invoke(inventory, 0, new ItemStack(Items.DIRT)), "Alloy assembly accepted dirt");
                var insert = inventory.getClass().getMethod("insertItem", int.class, ItemStack.class, boolean.class);
                helper.assertTrue(((ItemStack) insert.invoke(inventory, 0, aggregate, false)).isEmpty(),
                        "Alloy assembly did not accept aggregate through real insertion path");
                helper.succeed();
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 600)
    public static void ecoAggregateSurvivesRealServerRestart(GameTestHelper helper) {
        String phase = System.getProperty("aeallpattern.persistencePhase", "");
        var block = BuiltInRegistries.BLOCK.getOptional(id("neoecoae:crafting_pattern_bus"));
        if (phase.isEmpty() || block.isEmpty()) { helper.succeed(); return; }
        var level = helper.getLevel();
        prepareRestartChunk(helper, ECO_RESTART);
        helper.startSequence()
                .thenWaitUntil(() -> assertRestartChunkTicking(helper, ECO_RESTART))
                .thenExecute(() -> {
                    if (phase.equals("seed")) {
                        level.setBlockAndUpdate(ECO_RESTART, block.get().defaultBlockState());
                        level.setBlockAndUpdate(ECO_RESTART.south(), appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
                    }
                })
                .thenWaitUntil(() -> {
                    assertRestartChunkTicking(helper, ECO_RESTART);
                    var bus = level.getBlockEntity(ECO_RESTART);
                    helper.assertTrue(bus != null && !bus.isRemoved(), "ECO bus missing or removed on restart");
                    try {
                        var node = (appeng.api.networking.IManagedGridNode) bus.getClass().getMethod("getMainNode").invoke(bus);
                        helper.assertTrue(node.getNode() != null, "ECO onReady has not created its AE node in a ticking chunk");
                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                })
                .thenExecute(() -> {
                    try {
                        var bus = level.getBlockEntity(ECO_RESTART);
                        helper.assertTrue(bus != null, "ECO bus missing on restart");
                        var field = bus.getClass().getDeclaredField("inventory");
                        field.setAccessible(true);
                        var inventory = (InternalInventory) field.get(bus);
                        if (phase.equals("seed")) {
                            inventory.setItemDirect(0, craftingAggregate(helper, "-eco-restart"));
                            bus.setChanged();
                        }
                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                })
                // Verify must not touch the inventory or call a refresh method.
                .thenWaitUntil(() -> {
                    try {
                        assertRestartChunkTicking(helper, ECO_RESTART);
                        var bus = level.getBlockEntity(ECO_RESTART);
                        helper.assertTrue(bus != null && !bus.isRemoved(), "ECO bus unloaded during verification");
                        var field = bus.getClass().getDeclaredField("inventory");
                        field.setAccessible(true);
                        var inventory = (InternalInventory) field.get(bus);
                        helper.assertTrue(inventory.getStackInSlot(0).is(ModItems.AGGREGATE_PATTERN.get()),
                                "ECO lost aggregate on restart");
                        var patterns = (List<?>) bus.getClass().getMethod("getAvailablePatterns").invoke(bus);
                        helper.assertTrue(patterns.size() == 2, "ECO needs reinsertion after restart: " + patterns.size());
                        var node = (appeng.api.networking.IManagedGridNode) bus.getClass().getMethod("getMainNode").invoke(bus);
                        helper.assertTrue(node.getGrid() != null
                                        && node.getGrid().getCraftingService().isCraftable(AEItemKey.of(Items.BIRCH_PLANKS)),
                                "ECO restored local patterns but did not republish them to AE; node="
                                        + (node.getNode() != null) + ", active=" + node.isActive()
                                        + ", online=" + node.isOnline() + ", grid=" + (node.getGrid() != null));
                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                })
                .thenExecute(() -> AeAllPattern.LOGGER.info("ECO_RESTART_{}_PASSED", phase))
                .thenSucceed();
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 600)
    public static void vanillaAsyncAggregateSurvivesRestart(GameTestHelper helper) {
        String phase = System.getProperty("aeallpattern.persistencePhase", "");
        if (phase.isEmpty()) { helper.succeed(); return; }
        var pos = new BlockPos(1096, 80, 1032);
        var level = helper.getLevel();
        prepareRestartChunk(helper, pos);
        helper.startSequence()
                .thenWaitUntil(() -> assertRestartChunkTicking(helper, pos))
                .thenExecute(() -> {
                    if (phase.equals("seed")) {
                        level.setBlockAndUpdate(pos, appeng.core.definitions.AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
                        level.setBlockAndUpdate(pos.south(), appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
                    }
                })
                .thenWaitUntil(() -> {
                    assertRestartChunkTicking(helper, pos);
                    var provider = (appeng.blockentity.crafting.PatternProviderBlockEntity) level.getBlockEntity(pos);
                    helper.assertTrue(provider != null && !provider.isRemoved(), "Vanilla provider lost on restart");
                    helper.assertTrue(provider.getMainNode().getNode() != null,
                            "Vanilla onReady has not created its AE node in a ticking chunk");
                })
                .thenExecute(() -> {
                    var provider = (appeng.blockentity.crafting.PatternProviderBlockEntity) level.getBlockEntity(pos);
                    helper.assertTrue(provider != null, "Vanilla provider lost on restart");
                    if (phase.equals("seed")) {
                        provider.getLogic().getPatternInv().setItemDirect(0, craftingAggregate(helper, "-vanilla-restart"));
                        provider.setChanged();
                    }
                })
                .thenWaitUntil(() -> {
                    assertRestartChunkTicking(helper, pos);
                    var provider = (appeng.blockentity.crafting.PatternProviderBlockEntity) level.getBlockEntity(pos);
                    helper.assertTrue(provider != null && !provider.isRemoved(), "Vanilla provider unloaded during verification");
                    helper.assertTrue(provider.getLogic().getAvailablePatterns().size() == 2,
                            "Vanilla provider needs reinsertion after cold asynchronous load");
                    var grid = provider.getMainNode().getGrid();
                    helper.assertTrue(grid != null && grid.getCraftingService().isCraftable(AEItemKey.of(Items.BIRCH_PLANKS)),
                            "Vanilla provider did not republish to the AE network after cold load");
                })
                .thenExecute(() -> AeAllPattern.LOGGER.info("VANILLA_ASYNC_RESTART_{}_PASSED", phase))
                .thenSucceed();
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 160)
    public static void formedAlloyPublishesAggregateAndSurvivesRestart(GameTestHelper helper) {
        var coreBlock = BuiltInRegistries.BLOCK.getOptional(id("useless_mod:multiblock_alloy_furnace_core"));
        if (coreBlock.isEmpty()) { helper.succeed(); return; }
        String phase = System.getProperty("aeallpattern.persistencePhase", "");
        var level = helper.getLevel();
        BlockPos corePos = phase.isEmpty() ? helper.absolutePos(new BlockPos(3, 1, 3)) : ALLOY_RESTART;
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL,
                new net.minecraft.world.level.ChunkPos(corePos), 3, corePos, true);
        level.getChunkAt(corePos);
        try {
            var structure = Class.forName("com.sorrowmist.useless.content.blocks.multiblock.OmniversalAlloyFurnaceStructure");
            var direction = net.minecraft.core.Direction.NORTH;
            var transform = structure.getMethod("toWorld", BlockPos.class, net.minecraft.core.Direction.class, BlockPos.class);
            BlockPos assemblyPos = (BlockPos) transform.invoke(null, corePos, direction, new BlockPos(-1, 0, 0));
            if (!phase.equals("verify")) {
                for (Object entry : (List<?>) structure.getMethod("entries").invoke(null)) {
                    BlockPos local = (BlockPos) entry.getClass().getMethod("localPos").invoke(entry);
                    String part = entry.getClass().getMethod("part").invoke(entry).toString();
                    String blockId = switch (part) {
                        case "CORE" -> "useless_mod:multiblock_alloy_furnace_core";
                        case "COIL" -> "useless_mod:useless_coil_tier_1";
                        case "AIR" -> "minecraft:air";
                        default -> local.equals(new BlockPos(-1, 0, 0)) ? "useless_mod:me_pattern_assembly"
                                : local.equals(new BlockPos(1, 0, 0)) ? "useless_mod:omniversal_mold_hub"
                                : "useless_mod:omniversal_furnace_casing";
                    };
                    var state = BuiltInRegistries.BLOCK.getOptional(id(blockId)).orElseThrow().defaultBlockState();
                    if (part.equals("CORE")) state = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, direction);
                    level.setBlockAndUpdate((BlockPos) transform.invoke(null, corePos, direction, local), state);
                }
                // The assembly is at the west edge, so this does not replace a structure block.
                level.setBlockAndUpdate(assemblyPos.west(), appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
            }
            helper.runAfterDelay(20, () -> {
                try {
                    Object core = level.getBlockEntity(corePos);
                    helper.assertTrue((boolean) core.getClass().getMethod("canPublishPatterns").invoke(core), "Alloy fixture did not form");
                    Object assembly = level.getBlockEntity(assemblyPos);
                    Object inventory = assembly.getClass().getMethod("getPatterns").invoke(assembly);
                    if (!phase.equals("verify")) {
                        // Seed may be rerun against the same dedicated fixture directory.
                        inventory.getClass().getMethod("setStackInSlot", int.class, ItemStack.class)
                                .invoke(inventory, 0, ItemStack.EMPTY);
                        var insert = inventory.getClass().getMethod("insertItem", int.class, ItemStack.class, boolean.class);
                        helper.assertTrue(((ItemStack) insert.invoke(inventory, 0, craftingAggregate(helper), false)).isEmpty(), "Alloy rejected aggregate");
                    }
                    var stored = new appeng.api.stacks.KeyCounter();
                    var assemblyNode = (appeng.api.networking.IManagedGridNode) assembly.getClass().getMethod("getMainNode").invoke(assembly);
                    assemblyNode.getGrid().getStorageService().addGlobalStorageProvider(mounts -> mounts.mount(new appeng.api.storage.MEStorage() {
                        @Override public long insert(appeng.api.stacks.AEKey key, long amount,
                                appeng.api.config.Actionable mode, appeng.api.networking.security.IActionSource source) {
                            if (mode == appeng.api.config.Actionable.MODULATE) stored.add(key, amount);
                            return amount;
                        }
                        @Override public void getAvailableStacks(appeng.api.stacks.KeyCounter out) { out.addAll(stored); }
                        @Override public net.minecraft.network.chat.Component getDescription() {
                            return net.minecraft.network.chat.Component.literal("Alloy regression output sink");
                        }
                    }));
                    helper.runAfterDelay(30, () -> {
                        try {
                            var patterns = (List<?>) core.getClass().getMethod("getAvailablePatterns").invoke(core);
                            helper.assertTrue(patterns.size() == 2, "Formed alloy did not publish every child exactly once: " + patterns.size());
                            var node = (appeng.api.networking.IManagedGridNode) assembly.getClass().getMethod("getMainNode").invoke(assembly);
                            helper.assertTrue(node.getGrid() != null && node.getGrid().getCraftingService().isCraftable(AEItemKey.of(Items.OAK_PLANKS)),
                                    "Alloy aggregate not craftable in AE network");
                            // Exercise real dispatch, not only slot acceptance and publication.
                            IPatternDetails first = (IPatternDetails) patterns.get(0);
                            var expectedOutput = first.getPrimaryOutput();
                            long before = stored.get(expectedOutput.what());
                            var inputs = first.getInputs();
                            var holders = new appeng.api.stacks.KeyCounter[inputs.length];
                            for (int i = 0; i < inputs.length; i++) {
                                holders[i] = new appeng.api.stacks.KeyCounter();
                                var possible = inputs[i].getPossibleInputs()[0];
                                holders[i].add(possible.what(), inputs[i].getMultiplier());
                            }
                            boolean accepted = (boolean) core.getClass().getMethod("pushPattern",
                                    IPatternDetails.class, appeng.api.stacks.KeyCounter[].class)
                                    .invoke(core, first, holders);
                            helper.assertTrue(accepted, "Alloy refused the published child at dispatch");
                            for (var holder : holders) helper.assertTrue(holder.isEmpty(), "Alloy did not consume owned inputs");
                            helper.runAfterDelay(10, () -> {
                                helper.assertTrue(stored.get(expectedOutput.what()) - before == expectedOutput.amount(),
                                        "Alloy output was lost or duplicated");
                                AeAllPattern.LOGGER.info("ALLOY_RESTART_{}_PASSED", phase);
                                helper.succeed();
                            });
                        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    });
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            });
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    // --- Universal provider fallback (copy-logic hosts without a compat layer, N5) ---

    private static final BlockPos FALLBACK_ENERGY = new BlockPos(1, 1, 1);

    /** Aggregate with its own catalyst so parallel tests never replace each other's library entry. */
    private static ItemStack fallbackAggregate(GameTestHelper helper, String name) {
        var recipes = List.of(new AggregateRecipe(name + "-oak", id("minecraft:oak_planks"),
                        AggregatePatternKind.CRAFTING,
                        List.of(new GenericStack(AEItemKey.of(Items.OAK_LOG), 1)),
                        List.of(new GenericStack(AEItemKey.of(Items.OAK_PLANKS), 4)), 1),
                new AggregateRecipe(name + "-birch", id("minecraft:birch_planks"),
                        AggregatePatternKind.CRAFTING,
                        List.of(new GenericStack(AEItemKey.of(Items.BIRCH_LOG), 1)),
                        List.of(new GenericStack(AEItemKey.of(Items.BIRCH_PLANKS), 4)), 1));
        var server = helper.getLevel().getServer();
        var ref = AggregatePatternLibrary.get(server).put(server,
                id(AeAllPattern.MOD_ID + ":" + name), "block.aeallpattern." + name, recipes);
        var stack = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        stack.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
        return stack;
    }

    private static appeng.api.networking.IGridNode energyNode(GameTestHelper helper) {
        var cell = helper.getLevel().getBlockEntity(helper.absolutePos(FALLBACK_ENERGY));
        var node = cell instanceof appeng.me.helpers.IGridConnectedBlockEntity host ? host.getMainNode().getNode() : null;
        helper.assertTrue(node != null && node.isActive(), "creative energy cell grid is not ready yet");
        return node;
    }

    private static FakeCopyLogicProvider copyLogicHost(GameTestHelper helper, ItemStack aggregate, int offset) {
        var provider = new FakeCopyLogicProvider(helper.getLevel());
        provider.setPattern(aggregate);
        provider.connect(helper.absolutePos(FALLBACK_ENERGY.above(offset)), energyNode(helper));
        return provider;
    }

    private static boolean holdsMarker(List<IPatternDetails> patterns) {
        return patterns.stream().anyMatch(AggregatePatternMarkerDetails.class::isInstance);
    }

    private static void assertChildrenPublished(GameTestHelper helper, FakeCopyLogicProvider provider) {
        helper.assertTrue(provider != null, "copy-logic host was not set up");
        var grid = provider.mainNode().getGrid();
        helper.assertTrue(grid != null, "copy-logic host is not on a grid");
        var crafting = grid.getCraftingService();
        for (var output : List.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS)) {
            var patterns = crafting.getCraftingFor(AEItemKey.of(output));
            helper.assertTrue(patterns.size() == 1,
                    "expected exactly one published child for " + output + ", got " + patterns);
            helper.assertTrue(patterns.stream().noneMatch(AggregatePatternMarkerDetails.class::isInstance),
                    "grid still publishes the aggregate marker for " + output);
        }
        var own = provider.ownPatterns();
        helper.assertTrue(own.size() == 2 && !holdsMarker(own),
                "host list was not rewritten to the children: " + own);
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 200)
    public static void fallbackPublishesChildrenForCopyLogicProvider(GameTestHelper helper) {
        helper.setBlock(FALLBACK_ENERGY, appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block());
        FakeCopyLogicProvider[] provider = new FakeCopyLogicProvider[1];
        helper.startSequence()
                .thenWaitUntil(() -> energyNode(helper))
                .thenExecute(() -> provider[0] = copyLogicHost(helper, fallbackAggregate(helper, "fallback_publish"), 1))
                .thenWaitUntil(() -> assertChildrenPublished(helper, provider[0]))
                .thenExecute(() -> {
                    var crafting = provider[0].mainNode().getGrid().getCraftingService();
                    for (var output : List.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS)) {
                        var child = crafting.getCraftingFor(AEItemKey.of(output)).iterator().next();
                        // Real dispatch path: the host's own contains check must accept the child.
                        helper.assertTrue(provider[0].pushPattern(child, new appeng.api.stacks.KeyCounter[0]),
                                "copy-logic host refused a child published by the fallback: " + child);
                    }
                    helper.assertTrue(provider[0].patternInputs().contains(AEItemKey.of(Items.BIRCH_LOG)),
                            "host patternInputs were not filled with the children's inputs");
                    helper.assertTrue(!io.github.langqi99.aeallpattern.compat.CompatReport.snapshot().unsupportedHosts()
                                    .contains(FakeCopyLogicProvider.class.getName()),
                            "copy-logic host was reported as unsupported");
                    provider[0].destroy();
                    AeAllPattern.LOGGER.info("FALLBACK_PUBLISH_COPY_LOGIC_PASSED");
                })
                .thenSucceed();
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 300)
    public static void fallbackRefreshesOnceAfterColdExpansion(GameTestHelper helper) {
        helper.setBlock(FALLBACK_ENERGY, appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block());
        boolean previousMode = AggregatePatternExpander.isSynchronous();
        FakeCopyLogicProvider[] hosts = new FakeCopyLogicProvider[2];
        int[] baseline = new int[2];
        Runnable restore = () -> AggregatePatternExpander.setSynchronous(previousMode);
        // The batch already runs cold; set it explicitly so the test holds outside the batch too.
        // Every step restores the previous mode on failure, the last one on success.
        helper.startSequence()
                .thenWaitUntil(() -> energyNode(helper))
                .thenExecute(guarded(restore, () -> {
                    AggregatePatternExpander.setSynchronous(false);
                    hosts[0] = copyLogicHost(helper, fallbackAggregate(helper, "fallback_cold_refresh"), 1);
                    var deselected = fallbackAggregate(helper, "fallback_cold_deselected");
                    deselected.set(ModDataComponents.AGGREGATE_PATTERN_SELECTION.get(), AggregatePatternSelection.NONE_ENABLED);
                    hosts[1] = copyLogicHost(helper, deselected, 2);
                    // Every mount of this tick happened synchronously; count refreshes from here.
                    baseline[0] = hosts[0].availablePatternReads();
                    baseline[1] = hosts[1].availablePatternReads();
                    helper.assertTrue(holdsMarker(hosts[0].ownPatterns()),
                            "cold expansion removed the marker before the completion refresh");
                }))
                .thenWaitUntil(() -> assertChildrenPublished(helper, hosts[0]))
                .thenExecute(guarded(restore, () -> helper.assertTrue(
                        hosts[0].availablePatternReads() - baseline[0] == 1,
                        "expected exactly one refresh after the cold expansion, got "
                                + (hosts[0].availablePatternReads() - baseline[0]))))
                .thenIdle(100)
                .thenExecute(guarded(restore, () -> {
                    helper.assertTrue(hosts[0].availablePatternReads() - baseline[0] == 1,
                            "completed aggregate kept refreshing its host");
                    helper.assertTrue(hosts[1].availablePatternReads() == baseline[1],
                            "fully deselected aggregate refreshed its host "
                                    + (hosts[1].availablePatternReads() - baseline[1]) + " times");
                    var crafting = hosts[1].mainNode().getGrid().getCraftingService();
                    helper.assertTrue(!crafting.isCraftable(AEItemKey.of(Items.STONE)),
                            "placeholder stand-in pattern reached the grid");
                    // All children stay craftable after the refresh (D2: none lost).
                    assertChildrenPublished(helper, hosts[0]);
                    hosts[0].destroy();
                    hosts[1].destroy();
                    restore.run();
                    AeAllPattern.LOGGER.info("FALLBACK_REFRESH_ONCE_PASSED");
                }))
                .thenSucceed();
    }

    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 100)
    public static void fallbackDisabledByConfigKeepsOldBehavior(GameTestHelper helper) {
        helper.setBlock(FALLBACK_ENERGY, appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.startSequence().thenWaitUntil(() -> energyNode(helper)).thenExecute(() -> {
            FakeCopyLogicProvider provider;
            // Mounting is synchronous, so the fallback is off only within this tick and never
            // leaks into the other fallback tests of the batch. The real config option is not
            // touched: its file watcher could reload the disabled value after the reset.
            UniversalAggregatePublication.overrideEnabledForTests(false);
            try {
                provider = copyLogicHost(helper, fallbackAggregate(helper, "fallback_disabled"), 1);
            } finally {
                UniversalAggregatePublication.overrideEnabledForTests(null);
            }
            var crafting = provider.mainNode().getGrid().getCraftingService();
            var published = crafting.getCraftingFor(AEItemKey.of(Items.OAK_PLANKS));
            helper.assertTrue(published.size() == 1
                            && published.iterator().next() instanceof AggregatePatternMarkerDetails,
                    "disabled fallback must publish the single marker as before: " + published);
            helper.assertTrue(!crafting.isCraftable(AEItemKey.of(Items.BIRCH_PLANKS)),
                    "disabled fallback still published the other children");
            helper.assertTrue(holdsMarker(provider.ownPatterns()) && provider.ownPatterns().size() == 1,
                    "disabled fallback changed the host list: " + provider.ownPatterns());
            provider.destroy();
            AeAllPattern.LOGGER.info("FALLBACK_DISABLED_BY_CONFIG_PASSED");
        }).thenSucceed();
    }

    /** Restores global test state when an assertion of a sequence step fails. */
    private static Runnable guarded(Runnable restore, Runnable step) {
        return () -> {
            try {
                step.run();
            } catch (RuntimeException | Error failure) {
                restore.run();
                throw failure;
            }
        };
    }
}
