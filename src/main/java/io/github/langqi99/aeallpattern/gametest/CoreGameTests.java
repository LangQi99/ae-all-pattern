package io.github.langqi99.aeallpattern.gametest;

import appeng.api.networking.IGrid;
import appeng.api.networking.GridFlags;
import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.*;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.menu.ISubMenu;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.inv.ListCraftingInventory;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import java.util.stream.Stream;
import java.util.Arrays;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternData;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternConfigMenu;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDecoder;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternEditPolicy;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import io.github.langqi99.aeallpattern.aggregate.AggregateInputSlot;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderExpansion;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRulesStore;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import io.github.langqi99.aeallpattern.aggregate.rules.ManualState;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import io.github.langqi99.aeallpattern.aggregate.rules.RecipeRule;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleAction;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleEvaluator;
import io.github.langqi99.aeallpattern.network.AggregateIngredientChoicePayload.Change;
import io.github.langqi99.aeallpattern.network.AggregateIngredientRowPayload;
import io.github.langqi99.aeallpattern.network.AggregateRuleEditPayload;
import io.github.langqi99.aeallpattern.network.AggregateTileClickPayload;
import io.github.langqi99.aeallpattern.network.AggregateSearchResultPayload;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSearch;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderRefreshService;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.aggregate.AggregateSearchMode;
import io.github.langqi99.aeallpattern.aggregate.IngredientPreference;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import io.github.langqi99.aeallpattern.aggregate.filter.ExclusionReason;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeFilterOptions;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterResult;
import io.github.langqi99.aeallpattern.aggregate.filter.ReversibleMode;
import io.github.langqi99.aeallpattern.network.AggregateSearchPayload;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.binding.BindingSavedData;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.linker.IncomingBuffer;
import io.github.langqi99.aeallpattern.linker.PatternLinkerBlockEntity;
import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import io.github.langqi99.aeallpattern.registry.ModBlocks;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import io.github.langqi99.aeallpattern.tianshu.TianshuPatternSelectorBlock;
import io.github.langqi99.aeallpattern.tianshu.TianshuPatternSelectorBlockEntity;
import io.github.langqi99.aeallpattern.tianshu.TianshuRoutingPolicies;
import io.github.langqi99.aeallpattern.tianshu.TianshuRoutingMenu;
import io.github.langqi99.aeallpattern.tianshu.CraftConfirmRoutingMenu;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.ByproductPlanWarnings;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicyContext;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.RoutingPatternMetadata;

import java.util.*;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.NotNull;

@SuppressWarnings("DataFlowIssue")
@GameTestHolder(AeAllPattern.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoreGameTests {
    private static final String PERSISTENCE_PHASE_PROPERTY = "aeallpattern.persistencePhase";
    private static final BlockPos RESTART_PROVIDER_POS = new BlockPos(8, 80, 8);
    private static final BlockPos RESTART_ENERGY_POS = RESTART_PROVIDER_POS.south();
    private static final ResourceLocation RESTART_MACHINE_ID =
            new ResourceLocation(AeAllPattern.MOD_ID, "restart_persistence_machine");
    private static final ResourceLocation RESTART_RECIPE_ID =
            new ResourceLocation(AeAllPattern.MOD_ID, "restart_persistence_recipe");

    static {
        // GameTests assert full publication immediately after updatePatterns, so the scheduled
        // expansion path must behave synchronously here. The scheduled-modes test toggles it.
        AggregatePatternExpander.setSynchronous(true);
    }

    private CoreGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ciDependencyProfileIsActuallyLoaded(GameTestHelper helper) {
        String expectedAe2Version = System.getProperty("aeallpattern.expectedAe2Version", "");
        if (!expectedAe2Version.isEmpty()) {
            String actualAe2Version = ModList.get().getModContainerById("ae2").orElseThrow()
                    .getModInfo().getVersion().toString();
            assertValueEqual(helper, actualAe2Version, expectedAe2Version,
                    "CI profile loaded the wrong AE2 implementation");
        }
        for (String modId : configuredModIds("aeallpattern.expectedTestMods")) {
            helper.assertTrue(ModList.get().isLoaded(modId),
                    "CI profile expected mod '" + modId + "' but it was not loaded");
        }
        for (String modId : configuredModIds("aeallpattern.forbiddenTestMods")) {
            helper.assertFalse(ModList.get().isLoaded(modId),
                    "CI profile forbids mod '" + modId + "' but it was loaded");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void loadedCompatibilityMixinTargetsTransformCleanly(GameTestHelper helper) {
        Map<String, List<String>> targets = Map.ofEntries(
                Map.entry("advanced_ae", List.of(
                        "net.pedroksl.advanced_ae.gui.patternencoder.AdvPatternEncoderMenu",
                        "net.pedroksl.advanced_ae.common.logic.AdvCraftingCPULogic",
                        "net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic")),
                Map.entry("ae2cs", List.of(
                        "io.github.lounode.ae2cs.common.me.logic.IntegratedInterfaceLogic",
                        "io.github.lounode.ae2cs.common.me.logic.MirrorPatternProviderLogic")),
                Map.entry("megacells", List.of(
                        "gripe._90.megacells.block.MEGAPatternProviderBlock")),
                Map.entry("neoecoae", List.of(
                        "cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingPatternBusBlockEntity")),
                Map.entry("expatternprovider", List.of(
                        "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern",
                        "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern$Filter")),
                Map.entry("extendedae_plus", List.of(
                        "com.extendedae_plus.content.matrix.PatternCorePlusBlockEntity$Filter",
                        "com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster")),
                Map.entry("ae2lt", List.of(
                        "com.moakiee.ae2lt.blockentity.MatrixPatternStorageBlockEntity",
                        "com.moakiee.ae2lt.blockentity.PigmeePatternProviderBlockEntity",
                        "com.moakiee.ae2lt.logic.OverloadedProviderPatternCatalog")),
                Map.entry("ae2ltpp", List.of(
                        "com.moakiee.ae2lt.packaged.patternprovider.StablePatternProviderLogic")),
                Map.entry("packagedauto", List.of(
                        "thelm.packagedauto.integration.appeng.blockentity.AEPackagingProviderBlockEntity",
                        "thelm.packagedauto.inventory.PackagingProviderItemHandler")),
                Map.entry("useless_mod", List.of(
                        "com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.AdvancedAlloyFurnaceAeManager")));

        ClassLoader loader = CoreGameTests.class.getClassLoader();
        for (Map.Entry<String, List<String>> entry : targets.entrySet()) {
            if (!ModList.get().isLoaded(entry.getKey())) {
                continue;
            }
            for (String className : entry.getValue()) {
                try {
                    Class.forName(className, false, loader);
                } catch (ClassNotFoundException | LinkageError error) {
                    helper.fail("Compatibility target failed to load for " + entry.getKey()
                            + ": " + className + " (" + error + ")");
                    return;
                }
            }
        }
        helper.succeed();
    }

    /** Both blocks drop nothing without the right tool, so a pickaxe has to be the right one. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aPickaxeMinesTheBlocksOfThisMod(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "aap-mining-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
        for (Block block : List.of(ModBlocks.PATTERN_LINKER.get(), ModBlocks.TIANSHU_PATTERN_SELECTOR.get())) {
            helper.setBlock(pos, block);
            helper.assertTrue(player.gameMode.destroyBlock(helper.absolutePos(pos)), "could not mine " + block);
            helper.assertItemEntityPresent(block.asItem(), pos, 2.0);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void linkerCreatesChannelNode(GameTestHelper helper) {
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, ModBlocks.PATTERN_LINKER.get());
        helper.runAfterDelay(2, () -> {
            PatternLinkerBlockEntity linker = Objects.requireNonNull(blockEntity(helper, pos),
                    "linker block entity was not created");
            helper.assertTrue(linker.getMainNode().getNode() != null, "managed grid node was not created");
            helper.assertTrue(linker.getMainNode().getNode().hasFlag(GridFlags.REQUIRE_CHANNEL),
                    "linker must consume a channel");
            assertValueEqual(helper, linker.getMainNode().getNode().getIdlePowerUsage(), 2.0,
                    "unexpected idle power usage");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void linkerPatternOptionsPersistAndMenuToggles(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.PATTERN_LINKER.get());
        PatternLinkerBlockEntity linker = Objects.requireNonNull(blockEntity(helper, pos));
        var player = helper.makeMockPlayer();
        player.setPos(linker.getBlockPos().getCenter());
        linker.setOwner(player);

        AggregatePatternConfigMenu menu = new AggregatePatternConfigMenu(
                1, player.getInventory(), linker.getBlockPos());
        helper.assertTrue(menu.stillValid(player), "owner could not configure a nearby linker");
        helper.assertTrue(menu.clickMenuButton(
                        player, AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_FLUIDS),
                "linker option button was rejected");
        helper.assertTrue(linker.getPatternOptions().removeInputFluids(),
                "linker did not store the configured aggregate option");
        helper.assertTrue(menu.clickMenuButton(
                        player, AggregatePatternConfigMenu.TOGGLE_IGNORE_INPUT_COMPONENTS),
                "linker rejected ignore-input-NBT toggle");
        helper.assertTrue(linker.getPatternOptions().ignoreInputComponents(),
                "linker did not store ignore-input-NBT");

        var saved = linker.saveWithFullMetadata();
        BlockEntity restored = BlockEntity.loadStatic(
                linker.getBlockPos(), helper.getBlockState(pos), saved);
        helper.assertTrue(restored instanceof PatternLinkerBlockEntity restoredLinker
                        && restoredLinker.getPatternOptions().removeInputFluids()
                        && restoredLinker.getPatternOptions().ignoreInputComponents(),
                "linker pattern options did not survive block entity persistence");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void tianshuRouterPublishesRoutingWithoutCraftingCpu(GameTestHelper helper) {
        BlockPos selectorPos = new BlockPos(1, 1, 1);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        helper.setBlock(selectorPos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());

        helper.runAfterDelay(10, () -> {
            TianshuPatternSelectorBlockEntity selector = Objects.requireNonNull(blockEntity(helper, selectorPos),
                    "Tianshu router block entity was not created");
            helper.assertTrue(selector.isRouterOnline(), "powered Tianshu router did not come online");
            helper.assertTrue(
                    Objects.requireNonNull(selector.getGrid()).getCraftingService().getCpus().isEmpty(),
                    "Tianshu router must not register as an AE crafting CPU");
            helper.assertTrue(
                    TianshuRoutingPolicies.isAvailable(Objects.requireNonNull(selector.getGrid())),
                    "online Tianshu router was not discoverable by route planning");
            helper.assertTrue(
                    helper.getBlockState(selectorPos).getValue(TianshuPatternSelectorBlock.ACTIVE),
                    "online Tianshu router did not switch to its active model");
            helper.assertTrue(selector.getRoutingPolicy().allowAmplifyingCycles(),
                    "new Tianshu router did not enable amplifying cycles by default");
            var player = helper.makeMockPlayer();
            player.setPos(selector.getBlockPos().getCenter());
            TianshuRoutingMenu menu = new TianshuRoutingMenu(
                    1, player.getInventory(), selector);
            menu.updatePolicy(menu.getPolicy().withAmplifyingCycles(false));
            helper.assertTrue(!selector.getRoutingPolicy().allowAmplifyingCycles(),
                    "Tianshu menu did not apply the disabled amplifying-cycle option to the router");
            var saved = selector.saveWithFullMetadata();
            BlockEntity restored = BlockEntity.loadStatic(
                    selector.getBlockPos(), helper.getBlockState(selectorPos), saved);
            helper.assertTrue(restored instanceof TianshuPatternSelectorBlockEntity restoredRouter
                            && !restoredRouter.getRoutingPolicy().allowAmplifyingCycles(),
                    "Tianshu amplifying-cycle option did not survive block entity persistence");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void tianshuRouterSupportsVerticalFacing(GameTestHelper helper) {
        var base = ModBlocks.TIANSHU_PATTERN_SELECTOR.get().defaultBlockState();
        helper.assertTrue(base.setValue(TianshuPatternSelectorBlock.FACING, Direction.UP)
                        .getValue(TianshuPatternSelectorBlock.FACING) == Direction.UP,
                "Tianshu router rejected upward facing");
        helper.assertTrue(base.setValue(TianshuPatternSelectorBlock.FACING, Direction.DOWN)
                        .getValue(TianshuPatternSelectorBlock.FACING) == Direction.DOWN,
                "Tianshu router rejected downward facing");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void craftingConfirmationSyncsRoutingAvailabilityAndPolicy(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            Player player = helper.makeMockPlayer();
            TestCraftingMenuHost host = new TestCraftingMenuHost(
                    router.getType(), router.getBlockPos(), router.getBlockState(),
                    router.getMainNode().getNode());
            CraftConfirmMenu serverMenu = new CraftConfirmMenu(1, player.getInventory(), host);
            CraftConfirmMenu remoteMenu = new CraftConfirmMenu(1, player.getInventory(), null);
            CraftConfirmRoutingMenu serverRouting = (CraftConfirmRoutingMenu) serverMenu;
            CraftConfirmRoutingMenu remoteRouting = (CraftConfirmRoutingMenu) remoteMenu;
            helper.assertTrue(serverRouting.aeallpattern$isRoutingAvailable(),
                    "opening AE confirmation left an online router unavailable until planJob");
            helper.assertTrue(planMenuJob(serverMenu, AEItemKey.of(Items.EMERALD), 1,
                            CalculationStrategy.REPORT_MISSING_ITEMS),
                    "AE confirmation refused the routing synchronization test order");
            helper.assertTrue(serverRouting.aeallpattern$isRoutingAvailable(),
                    "server confirmation did not discover the online router");
            helper.assertTrue(!remoteRouting.aeallpattern$isRoutingAvailable(),
                    "remote menu must start with routing unavailable before synchronization");
            helper.assertTrue(remoteRouting.aeallpattern$getRequestedStack() == null,
                    "remote menu must not know the order before synchronization");
            var serverSync = new appeng.menu.guisync.DataSynchronization(serverMenu);
            var remoteSync = new appeng.menu.guisync.DataSynchronization(remoteMenu);
            var data = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                serverSync.writeFull(data);
                remoteSync.readUpdate(data);
                helper.assertTrue(remoteRouting.aeallpattern$isRoutingAvailable(),
                        "initial AE GUI synchronization left the routing button unavailable");
                assertValueEqual(helper, remoteRouting.aeallpattern$getRequestedStack(), stack(Items.EMERALD, 1),
                        "AE GUI synchronization lost the ordered item");
                CraftingRoutePolicy updated = CraftingRoutePolicy.DEFAULT
                        .withAggregatePriority(7).withPathPreference(-1).withAmplifyingCycles(false);
                serverRouting.aeallpattern$updateRoutePolicy(updated);
                data.clear();
                serverSync.writeUpdate(data);
                remoteSync.readUpdate(data);
                helper.assertTrue(remoteRouting.aeallpattern$getRoutePolicy().equals(updated),
                        "AE GUI synchronization lost the updated routing policy");
                assertValueEqual(helper, remoteRouting.aeallpattern$getRequestedStack(), stack(Items.EMERALD, 1),
                        "replanning with another policy lost the ordered item");
            } finally {
                data.release();
                serverMenu.removed(player);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 320)
    public static void craftingConfirmationAppliesRoutePriorityAndPathPolicyEndToEnd(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            IPatternDetails aggregate = AggregatePatternExpander.expandRecipe(
                    new AggregateRecipe(
                            "menu-route-priority",
                            new ResourceLocation(AeAllPattern.MOD_ID, "menu_route_priority"),
                            AggregatePatternKind.PROCESSING,
                            List.of(stack(Items.COBBLESTONE, 1)),
                            List.of(stack(Items.EMERALD, 1)),
                            1),
                    AggregatePatternOptions.DEFAULT, helper.getLevel(), "menu-route-priority");
            IPatternDetails ordinary = processingPattern(
                    helper, List.of(stack(Items.DIAMOND, 1)), List.of(stack(Items.EMERALD, 1)));
            IPatternDetails shortPath = processingPattern(
                    helper, List.of(stack(Items.IRON_INGOT, 1)), List.of(stack(Items.GOLD_INGOT, 1)));
            IPatternDetails longPath = processingPattern(
                    helper, List.of(stack(Items.QUARTZ, 1)), List.of(stack(Items.GOLD_INGOT, 1)));
            IPatternDetails makeIntermediate = processingPattern(
                    helper, List.of(stack(Items.LAPIS_LAZULI, 1)), List.of(stack(Items.QUARTZ, 1)));

            getService(List.of(aggregate, ordinary, shortPath, longPath, makeIntermediate), router,
                    Map.of(
                            AEItemKey.of(Items.COBBLESTONE), 1L,
                            AEItemKey.of(Items.DIAMOND), 1L,
                            AEItemKey.of(Items.IRON_INGOT), 1L,
                            AEItemKey.of(Items.LAPIS_LAZULI), 1L));
            Player player = helper.makeMockPlayer();
            TestCraftingMenuHost host = new TestCraftingMenuHost(
                    router.getType(), router.getBlockPos(), router.getBlockState(),
                    router.getMainNode().getNode());
            CraftConfirmMenu menu = new CraftConfirmMenu(1, player.getInventory(), host);
            CraftConfirmRoutingMenu routingMenu = (CraftConfirmRoutingMenu) menu;

            helper.assertTrue(planMenuJob(menu, AEItemKey.of(Items.EMERALD), 1,
                            CalculationStrategy.REPORT_MISSING_ITEMS),
                    "AE crafting confirmation refused the priority test order");
            awaitPlan(helper, currentMenuJob(menu), first -> {
                assertValueEqual(helper, first.patternTimes().getOrDefault(ordinary, 0L), 1L,
                        "default aggregate priority did not prefer the ordinary pattern");
                assertValueEqual(helper, first.patternTimes().getOrDefault(aggregate, 0L), 0L,
                        "default aggregate priority unexpectedly selected the aggregate pattern");

                routingMenu.aeallpattern$updateRoutePolicy(
                        CraftingRoutePolicy.DEFAULT.withAggregatePriority(1));
                awaitPlan(helper, currentMenuJob(menu), priorityRaised -> {
                    assertValueEqual(helper, priorityRaised.patternTimes().getOrDefault(aggregate, 0L), 1L,
                            "confirmation-screen priority change did not replan to the aggregate pattern");
                    assertValueEqual(helper, priorityRaised.patternTimes().getOrDefault(ordinary, 0L), 0L,
                            "raised aggregate priority still selected the ordinary pattern");

                    CraftingRoutePolicy pathFirst = CraftingRoutePolicy.DEFAULT
                            .withAggregatePriority(0)
                            .withStockSurplusPreference(0)
                            .withYieldPreference(0)
                            .withFast(false)
                            .withPathPreference(-1)
                            .moveCriterion(2, 0);
                    routingMenu.aeallpattern$updateRoutePolicy(pathFirst);
                    awaitPlan(helper, currentMenuJob(menu), ignored -> {
                        helper.assertTrue(planMenuJob(menu, AEItemKey.of(Items.GOLD_INGOT), 1,
                                        CalculationStrategy.REPORT_MISSING_ITEMS),
                                "AE crafting confirmation refused the path test order");
                        awaitPlan(helper, currentMenuJob(menu), shortPlan -> {
                            assertValueEqual(helper, shortPlan.patternTimes().getOrDefault(shortPath, 0L), 1L,
                                    "path-first short preference did not select the direct route");
                            assertValueEqual(helper, shortPlan.patternTimes().getOrDefault(longPath, 0L), 0L,
                                    "path-first short preference selected the longer route");

                            routingMenu.aeallpattern$updateRoutePolicy(pathFirst.withPathPreference(1));
                            awaitPlan(helper, currentMenuJob(menu), longPlan -> {
                                assertValueEqual(helper, longPlan.patternTimes().getOrDefault(longPath, 0L), 1L,
                                        "path-first long preference did not select the two-step route");
                                assertValueEqual(helper, longPlan.patternTimes().getOrDefault(makeIntermediate, 0L), 1L,
                                        "long route did not include its required intermediate recipe");
                                assertValueEqual(helper, longPlan.patternTimes().getOrDefault(shortPath, 0L), 0L,
                                        "path-first long preference still selected the direct route");
                                helper.succeed();
                            }, 0);
                        }, 0);
                    }, 0);
                }, 0);
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 320)
    public static void craftingConfirmationPolicyReplanKeepsFullRequestedAmount(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            long requestedAmount = supportsLongMenuAmounts() ? 3_000_000_000L : 17L;
            IPatternDetails pattern = processingPattern(helper,
                    List.of(stack(Items.COBBLESTONE, 1)), List.of(stack(Items.EMERALD, 1)));
            getService(List.of(pattern), router, Map.of(AEItemKey.of(Items.COBBLESTONE), 1L));
            Player player = helper.makeMockPlayer();
            TestCraftingMenuHost host = new TestCraftingMenuHost(
                    router.getType(), router.getBlockPos(), router.getBlockState(),
                    router.getMainNode().getNode());
            CraftConfirmMenu menu = new CraftConfirmMenu(1, player.getInventory(), host);
            helper.assertTrue(planMenuJob(menu, AEItemKey.of(Items.EMERALD), requestedAmount,
                            CalculationStrategy.REPORT_MISSING_ITEMS),
                    "AE confirmation refused the amount-preservation test order");
            awaitPlan(helper, currentMenuJob(menu), first -> {
                assertValueEqual(helper, first.finalOutput().amount(), requestedAmount,
                        "initial confirmation calculation truncated the order amount");
                ((CraftConfirmRoutingMenu) menu).aeallpattern$updateRoutePolicy(
                        CraftingRoutePolicy.DEFAULT.withAggregatePriority(1));
                awaitPlan(helper, currentMenuJob(menu), replanned -> {
                    assertValueEqual(helper, replanned.finalOutput().amount(), requestedAmount,
                            "policy replan truncated or partially crafted the order");
                    assertValueEqual(helper, replanned.missingItems().get(AEItemKey.of(Items.COBBLESTONE)),
                            requestedAmount - 1, "policy replan lost the full missing-material report");
                    helper.assertTrue(replanned.simulation(),
                            "policy replan submitted a partial order instead of reporting missing materials");
                    helper.succeed();
                }, 0);
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1_300)
    public static void twelveThousandReachablePatternsPlanThroughRealAeService(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            final int leafCount = 6_000;
            List<IPatternDetails> patterns = new ArrayList<>(12_000);
            List<AEItemKey> layer = new ArrayList<>(leafCount);
            int nextNode = 0;
            for (int i = 0; i < leafCount; i++) {
                AEItemKey leaf = syntheticGraphKey("item", nextNode++);
                layer.add(leaf);
                patterns.add(new SyntheticProcessingPattern(
                        "pattern-leaf-" + i, List.of(stack(Items.COBBLESTONE, 1)), stack(leaf, 1)));
            }

            while (layer.size() > 1) {
                List<AEItemKey> nextLayer = new ArrayList<>((layer.size() + 1) / 2);
                for (int i = 0; i < layer.size(); i += 2) {
                    if (i + 1 == layer.size()) {
                        nextLayer.add(layer.get(i));
                    } else {
                        AEItemKey parent = syntheticGraphKey("item", nextNode++);
                        nextLayer.add(parent);
                        patterns.add(new SyntheticProcessingPattern(
                                "pattern-join-" + nextNode,
                                List.of(stack(layer.get(i), 1), stack(layer.get(i + 1), 1)),
                                stack(parent, 1)));
                    }
                }
                layer = nextLayer;
            }
            patterns.add(new SyntheticProcessingPattern(
                    "pattern-final", List.of(stack(layer.get(0), 1)), stack(Items.EMERALD, 1)));
            assertValueEqual(helper, patterns.size(), 12_000,
                    "stress fixture did not create exactly 12,000 reachable recipes");

            ICraftingService service = getService(
                    patterns, router, Map.of(AEItemKey.of(Items.COBBLESTONE), (long) leafCount));
            long startedAt = System.nanoTime();
            Future<ICraftingPlan> future = beginCalculation(
                    service, helper, requester(router), AEItemKey.of(Items.EMERALD), 1,
                    CraftingRoutePolicy.DEFAULT);
            awaitPlan(helper, future, plan -> {
                long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000L;
                helper.assertTrue(plan.missingItems().isEmpty(),
                        "12,000-pattern AE service plan unexpectedly missed materials: " + plan.missingItems());
                assertValueEqual(helper, plan.patternTimes().size(), 12_000,
                        "large real AE service plan omitted recipes from the reachable dependency tree");
                assertValueEqual(helper, plan.patternTimes().values().stream().mapToLong(Long::longValue).sum(),
                        12_000L, "large plan used the wrong total recipe firing count");
                assertValueEqual(helper, plan.usedItems().get(AEItemKey.of(Items.COBBLESTONE)),
                        (long) leafCount, "large plan did not conserve the shared leaf material");
                AeAllPattern.LOGGER.info("12,000-pattern no-GUI AE planning GameTest completed in {} ms", elapsedMillis);
                helper.succeed();
            }, 0, 600);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void byproductOrdersRequireQualificationAndPublishWarning(GameTestHelper helper) {
        BlockPos routerPos = new BlockPos(1, 1, 1);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        helper.setBlock(routerPos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());

        helper.runAfterDelay(10, () -> {
            TianshuPatternSelectorBlockEntity router = Objects.requireNonNull(blockEntity(helper, routerPos));
            helper.assertTrue(router.isRouterOnline(),
                    "powered Tianshu router did not come online");
            ItemStack encoded = PatternDetailsHelper.encodeProcessingPattern(
                    new GenericStack[]{Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))},
                    new GenericStack[]{
                            Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND))),
                            Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.EMERALD)))});
            IPatternDetails details = Objects.requireNonNull(
                    PatternDetailsHelper.decodePattern(encoded, helper.getLevel()),
                    "test processing pattern could not be decoded");

            var service = getService(details, router);
            helper.assertFalse(service.isCraftable(AEItemKey.of(Items.EMERALD)),
                    "secondary output was exposed while the qualification switch was disabled");

            ICraftingSimulationRequester requester = new ICraftingSimulationRequester() {
                @Override
                public IActionSource getActionSource() {
                    return IActionSource.ofMachine(router);
                }

                @Override
                public IGridNode getGridNode() {
                    return router.getMainNode().getNode();
                }
            };
            Future<ICraftingPlan> blockedFuture = beginCalculation(
                    service, helper, requester, CraftingRoutePolicy.DEFAULT);
            awaitPlan(helper, blockedFuture, blocked -> {
                helper.assertTrue(blocked.patternTimes().isEmpty(),
                        "disabled byproduct qualification still scheduled the whole recipe");
                helper.assertTrue(ByproductPlanWarnings.get(blocked).isEmpty(),
                        "disabled byproduct qualification unexpectedly published a warning");

                Future<ICraftingPlan> allowedFuture = beginCalculation(
                        service, helper, requester,
                        CraftingRoutePolicy.DEFAULT.withByproductOrders(true));
                awaitPlan(helper, allowedFuture, allowed -> {
                    assertValueEqual(helper, allowed.patternTimes().getOrDefault(details, 0L), 1L,
                            "enabled byproduct qualification did not schedule the source recipe once");
                    List<GenericStack> warning = ByproductPlanWarnings.get(allowed);
                    assertValueEqual(helper, warning.size(), 1,
                            "secondary-output route did not publish one extra-output warning");
                    helper.assertTrue(warning.get(0).what() instanceof AEItemKey key
                                    && key.getItem() == Items.DIAMOND && warning.get(0).amount() == 1,
                            "secondary-output warning did not report the recipe's primary output");

                    router.setRoutingPolicy(CraftingRoutePolicy.DEFAULT.withByproductOrders(true));
                    helper.assertTrue(service.isCraftable(AEItemKey.of(Items.EMERALD)),
                            "router default did not expose the secondary output in the crafting terminal");
                    helper.succeed();
                }, 0);
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void amplifyingCyclePlansAThousandItemIntermediateOnRealAeService(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            IPatternDetails gain = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 1), stack(Items.COBBLESTONE, 1)),
                    List.of(stack(Items.REDSTONE, 2)));
            IPatternDetails finish = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 1_000)),
                    List.of(stack(Items.EMERALD, 1)));
            ICraftingService service = getService(
                    List.of(gain, finish), router,
                    Map.of(AEItemKey.of(Items.REDSTONE), 1L, AEItemKey.of(Items.COBBLESTONE), 999L));
            Future<ICraftingPlan> future = beginCalculation(
                    service, helper, requester(router), AEItemKey.of(Items.EMERALD), 1,
                    CraftingRoutePolicy.DEFAULT.withAmplifyingCycles(true));

            awaitPlan(helper, future, plan -> {
                helper.assertTrue(plan.missingItems().isEmpty(),
                        "enabled amplifying cycle reported missing inputs: " + plan.missingItems());
                assertValueEqual(helper, plan.patternTimes().getOrDefault(gain, 0L), 999L,
                        "AE service did not schedule the net-growth recipe 999 times");
                assertValueEqual(helper, plan.patternTimes().getOrDefault(finish, 0L), 1L,
                        "AE service did not schedule the final recipe once");
                helper.succeed();
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void amplifyingCycleCannotBootstrapWithoutARealSeedOnRealAeService(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            IPatternDetails gain = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 1), stack(Items.COBBLESTONE, 1)),
                    List.of(stack(Items.REDSTONE, 2)));
            IPatternDetails finish = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 1_000)),
                    List.of(stack(Items.EMERALD, 1)));
            ICraftingService service = getService(
                    List.of(gain, finish), router,
                    Map.of(AEItemKey.of(Items.COBBLESTONE), 1_000L));
            Future<ICraftingPlan> future = beginCalculation(
                    service, helper, requester(router), AEItemKey.of(Items.EMERALD), 1,
                    CraftingRoutePolicy.DEFAULT.withAmplifyingCycles(true));

            awaitPlan(helper, future, plan -> {
                helper.assertTrue(plan.simulation(),
                        "seedless amplifying cycle was returned as an executable plan");
                helper.assertTrue(plan.missingItems().get(AEItemKey.of(Items.REDSTONE)) >= 1,
                        "seedless amplifying cycle did not report its missing startup seed");
                helper.succeed();
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void disabledAmplifyingCycleDoesNotRewriteTheAeRecipeGraph(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            IPatternDetails gain = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 1), stack(Items.COBBLESTONE, 1)),
                    List.of(stack(Items.REDSTONE, 2)));
            IPatternDetails finish = processingPattern(
                    helper,
                    List.of(stack(Items.REDSTONE, 10)),
                    List.of(stack(Items.EMERALD, 1)));
            ICraftingService service = getService(
                    List.of(gain, finish), router,
                    Map.of(AEItemKey.of(Items.REDSTONE), 1L, AEItemKey.of(Items.COBBLESTONE), 9L));
            Future<ICraftingPlan> future = beginCalculation(
                    service, helper, requester(router), AEItemKey.of(Items.EMERALD), 1,
                    CraftingRoutePolicy.DEFAULT.withAmplifyingCycles(false));

            awaitPlan(helper, future, plan -> {
                assertValueEqual(helper, plan.patternTimes().getOrDefault(gain, 0L), 0L,
                        "disabled amplifying-cycle option still scheduled the gain recipe");
                helper.assertTrue(plan.missingItems().get(AEItemKey.of(Items.REDSTONE)) > 0,
                        "disabled amplifying-cycle option unexpectedly produced a feasible plan");
                helper.succeed();
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void cachedRouterMatchesUncachedAfterJoinAndLeave(GameTestHelper helper) {
        BlockPos r1Pos = new BlockPos(3, 1, 2);
        BlockPos r2Pos = new BlockPos(2, 1, 2);
        helper.setBlock(r1Pos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
        helper.setBlock(r1Pos.east(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            TianshuPatternSelectorBlockEntity r1 = Objects.requireNonNull(blockEntity(helper, r1Pos));
            helper.assertTrue(r1.isRouterOnline(), "powered Tianshu router did not come online");
            IGrid grid = Objects.requireNonNull(r1.getGrid());
            assertRouterMatchesUncached(helper, grid, r1, "single router");

            long before = TianshuRoutingPolicies.routerRecomputations(grid);
            for (int i = 0; i < 50; i++) {
                TianshuRoutingPolicies.findRouter(grid);
            }
            assertValueEqual(helper, TianshuRoutingPolicies.routerRecomputations(grid), before,
                    "repeated router queries recomputed instead of using the cache");

            helper.setBlock(r2Pos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
            helper.runAfterDelay(10, () -> {
                TianshuPatternSelectorBlockEntity r2 = Objects.requireNonNull(blockEntity(helper, r2Pos));
                helper.assertTrue(r2.isRouterOnline(), "second Tianshu router did not come online");
                assertRouterMatchesUncached(helper, grid, r2, "joined router with smaller position");
                helper.setBlock(r2Pos, Blocks.AIR);
                assertRouterMatchesUncached(helper, grid, r1, "after the smaller router left");
                helper.setBlock(r1Pos, Blocks.AIR);
                assertRouterMatchesUncached(helper, grid, null, "after every router left");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void cachedRouterSurvivesGridMergeWithoutRouterStateEvent(GameTestHelper helper) {
        BlockPos cellA = new BlockPos(1, 1, 2);
        BlockPos bridge = new BlockPos(2, 1, 2);
        BlockPos routerPos = new BlockPos(3, 1, 2);
        BlockPos cellB = new BlockPos(4, 1, 2);
        helper.setBlock(cellA, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(routerPos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
        helper.setBlock(cellB, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            TianshuPatternSelectorBlockEntity router = Objects.requireNonNull(blockEntity(helper, routerPos));
            helper.assertTrue(router.isRouterOnline(), "powered Tianshu router did not come online");
            appeng.blockentity.grid.AENetworkBlockEntity a = Objects.requireNonNull(blockEntity(helper, cellA));
            IGrid gridA = Objects.requireNonNull(a.getMainNode().getGrid());
            IGrid gridR = Objects.requireNonNull(router.getGrid());
            helper.assertTrue(gridA != gridR, "test setup: grids were already merged");
            helper.assertTrue(TianshuRoutingPolicies.findRouter(gridA) == null, "grid without router found one");
            helper.assertTrue(TianshuRoutingPolicies.findRouter(gridR) == router, "router grid lost its router");

            helper.setBlock(bridge, AEBlocks.CREATIVE_ENERGY_CELL.block());
            // AE2 joins the new node into the grid on a later tick, so the stale window cannot be hit
            // deterministically here; query on every tick until the merge and require the right answer after it.
            for (int tick = 1; tick <= 20; tick++) {
                helper.runAfterDelay(tick, () -> {
                    IGrid current = a.getMainNode().getGrid();
                    if (current != null && current == router.getGrid()) {
                        helper.assertTrue(TianshuRoutingPolicies.findRouter(current) == router,
                                "cached grid result was stale after a grid merge");
                    }
                });
            }
            helper.runAfterDelay(25, () -> {
                helper.assertTrue(a.getMainNode().getGrid() == router.getGrid(), "grids did not merge");
                helper.assertTrue(TianshuRoutingPolicies.findRouter(a.getMainNode().getGrid()) == router,
                        "merged grid did not resolve the router");
                helper.succeed();
            });
        });
    }

    private static void assertRouterMatchesUncached(
            GameTestHelper helper, IGrid grid, TianshuPatternSelectorBlockEntity expected, String label) {
        TianshuPatternSelectorBlockEntity uncached = grid.getActiveMachines(TianshuPatternSelectorBlockEntity.class)
                .stream()
                .min(java.util.Comparator
                        .comparing((TianshuPatternSelectorBlockEntity router) ->
                                router.getLevel() == null ? "" : router.getLevel().dimension().location().toString())
                        .thenComparingLong(router -> router.getBlockPos().asLong()))
                .orElse(null);
        helper.assertTrue(uncached == expected, label + ": uncached reference differs from expectation");
        helper.assertTrue(TianshuRoutingPolicies.findRouter(grid) == uncached,
                label + ": cached router differs from the uncached computation");
    }

    private static void withPoweredRouter(
            GameTestHelper helper, Consumer<TianshuPatternSelectorBlockEntity> test) {
        BlockPos routerPos = new BlockPos(1, 1, 1);
        helper.setBlock(routerPos, ModBlocks.TIANSHU_PATTERN_SELECTOR.get());
        helper.setBlock(routerPos.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            TianshuPatternSelectorBlockEntity router = Objects.requireNonNull(
                    blockEntity(helper, routerPos), "Tianshu router block entity was not created");
            helper.assertTrue(router.isRouterOnline(), "powered Tianshu router did not come online");
            test.accept(router);
        });
    }

    private static GenericStack stack(net.minecraft.world.item.Item item, long amount) {
        return new GenericStack(AEItemKey.of(item), amount);
    }

    private static GenericStack stack(AEKey key, long amount) {
        return new GenericStack(key, amount);
    }

    private static IPatternDetails processingPattern(
            GameTestHelper helper, List<GenericStack> inputs, List<GenericStack> outputs) {
        ItemStack encoded = PatternDetailsHelper.encodeProcessingPattern(
                inputs.toArray(GenericStack[]::new), outputs.toArray(GenericStack[]::new));
        return Objects.requireNonNull(
                PatternDetailsHelper.decodePattern(encoded, helper.getLevel()),
                "test processing pattern could not be decoded");
    }

    private static AEItemKey syntheticGraphKey(String kind, int index) {
        return syntheticGraphKey(kind, Integer.toString(index));
    }

    private static AEItemKey syntheticGraphKey(String kind, String index) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.setHoverName(Component.literal("AE planner " + kind + " " + index));
        return AEItemKey.of(stack);
    }

    private static boolean supportsLongMenuAmounts() {
        try {
            CraftConfirmMenu.class.getMethod("planJob", AEKey.class, long.class, CalculationStrategy.class);
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    // Exercise one compiled test suite on upstream AE2 and UELM's widened API.
    private static boolean planMenuJob(
            CraftConfirmMenu menu, AEKey what, long amount, CalculationStrategy strategy) {
        try {
            if (supportsLongMenuAmounts()) {
                return (boolean) CraftConfirmMenu.class
                        .getMethod("planJob", AEKey.class, long.class, CalculationStrategy.class)
                        .invoke(menu, what, amount, strategy);
            }
            return (boolean) CraftConfirmMenu.class
                    .getMethod("planJob", AEKey.class, int.class, CalculationStrategy.class)
                    .invoke(menu, what, Math.toIntExact(amount), strategy);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("could not start the AE crafting confirmation calculation", error);
        }
    }

    private static Future<ICraftingPlan> currentMenuJob(CraftConfirmMenu menu) {
        try {
            var jobField = CraftConfirmMenu.class.getDeclaredField("job");
            jobField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Future<ICraftingPlan> job = (Future<ICraftingPlan>) jobField.get(menu);
            return Objects.requireNonNull(job, "craft confirmation did not start a calculation");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("could not inspect the active AE crafting calculation", error);
        }
    }

    private static final class TestCraftingMenuHost extends BlockEntity implements IActionHost, appeng.api.storage.ISubMenuHost {
        private final IGridNode node;

        private TestCraftingMenuHost(
                BlockEntityType<?> type, BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
                IGridNode node) {
            super(type, pos, state);
            this.node = node;
        }

        @Override
        public IGridNode getActionableNode() {
            return node;
        }

        @Override
        public void returnToMainMenu(Player player, ISubMenu menu) {
        }

        @Override
        public ItemStack getMainMenuIcon() {
            return ItemStack.EMPTY;
        }
    }

    private static final class SyntheticProcessingPattern implements IPatternDetails {
        private final AEItemKey definition;
        private final IInput[] inputs;
        private final GenericStack[] outputs;

        private SyntheticProcessingPattern(String id, List<GenericStack> inputStacks, GenericStack output) {
            this.definition = syntheticGraphKey("pattern", id);
            this.outputs = new GenericStack[]{output};
            this.inputs = inputStacks.stream().map(input -> new IInput() {
                @Override
                public GenericStack[] getPossibleInputs() {
                    return new GenericStack[]{input};
                }

                @Override
                public long getMultiplier() {
                    return 1;
                }

                @Override
                public boolean isValid(AEKey key, net.minecraft.world.level.Level level) {
                    return input.what().equals(key);
                }

                @Override
                public AEKey getRemainingKey(AEKey key) {
                    return null;
                }
            }).toArray(IInput[]::new);
        }

        @Override
        public AEItemKey getDefinition() {
            return definition;
        }

        @Override
        public IInput[] getInputs() {
            return inputs;
        }

        @Override
        public GenericStack[] getOutputs() {
            return outputs;
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ignoreInputNbtMatchesAndPushesOriginalStock(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            ItemStack named = new ItemStack(Items.DIAMOND);
            named.setHoverName(Component.literal("NBT variant"));
            AEItemKey variant = AEItemKey.of(named);
            AggregateRecipe recipe = new AggregateRecipe(
                    "ignore-input-nbt-stock", new ResourceLocation("aeallpattern", "ignore_input_nbt"),
                    AggregatePatternKind.PROCESSING, List.of(stack(Items.DIAMOND, 3)),
                    List.of(stack(Items.EMERALD, 1)), 1);
            var strict = AggregatePatternExpander.expandRecipe(recipe, AggregatePatternOptions.DEFAULT,
                    helper.getLevel(), "ignore-input-test");
            var relaxed = AggregatePatternExpander.expandRecipe(recipe,
                    AggregatePatternOptions.fromFlags(AggregatePatternOptions.DEFAULT.flags() | 8192),
                    helper.getLevel(), "ignore-input-test");
            helper.assertFalse(strict.getInputs()[0].isValid(variant, helper.getLevel()),
                    "disabled input option must reject different NBT");
            helper.assertTrue(relaxed.getInputs()[0].isValid(variant, helper.getLevel()),
                    "enabled input option must accept same-item NBT variants");
            helper.assertFalse(relaxed.getInputs()[0].isValid(AEItemKey.of(Items.COAL), helper.getLevel()),
                    "input option accepted an unrelated item");
            helper.assertFalse(strict.getDefinition().equals(relaxed.getDefinition()),
                    "option toggle reused the strict cached pattern definition");
            KeyCounter holder = new KeyCounter();
            holder.add(variant, 3);
            KeyCounter delivered = new KeyCounter();
            relaxed.pushInputsToExternalInventory(new KeyCounter[]{holder}, delivered::add);
            assertValueEqual(helper, delivered.get(variant), 3L, "push changed NBT or input quantity");
            assertValueEqual(helper, delivered.get(AEItemKey.of(Items.DIAMOND)), 0L, "push stripped original NBT");
            var service = getService(List.of(relaxed), router, Map.of(variant, 3L));
            awaitPlan(helper, beginCalculation(service, helper, requester(router),
                    AEItemKey.of(Items.EMERALD), 1, CraftingRoutePolicy.DEFAULT), plan -> {
                helper.assertTrue(plan.missingItems().isEmpty(), "planner missed differently-tagged stock");
                assertValueEqual(helper, plan.usedItems().get(variant), 3L, "planner charged wrong NBT or quantity");
                assertValueEqual(helper, plan.patternTimes().getOrDefault(relaxed, 0L), 1L,
                        "planner did not schedule the relaxed recipe");
                awaitPlan(helper, service.beginCraftingCalculation(helper.getLevel(), requester(router),
                        AEItemKey.of(Items.EMERALD), 1, CalculationStrategy.REPORT_MISSING_ITEMS), vanilla -> {
                    helper.assertTrue(vanilla.missingItems().isEmpty(), "native AE planner missed NBT stock");
                    helper.assertTrue(vanilla.usedItems().get(variant) == 3L, "native AE charged wrong stock");
                    helper.succeed();
                }, 0);
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ignoreInputNbtFindsCraftableVariants(GameTestHelper helper) {
        withPoweredRouter(helper, router -> {
            ItemStack named = new ItemStack(Items.DIAMOND);
            named.setHoverName(Component.literal("NBT variant"));
            AEItemKey variant = AEItemKey.of(named);
            AggregateRecipe recipe = new AggregateRecipe(
                    "ignore-input-nbt-craftable", new ResourceLocation("aeallpattern", "ignore_input_nbt"),
                    AggregatePatternKind.PROCESSING, List.of(stack(Items.DIAMOND, 1)),
                    List.of(stack(Items.EMERALD, 1)), 1);
            var relaxed = AggregatePatternExpander.expandRecipe(recipe,
                    AggregatePatternOptions.fromFlags(AggregatePatternOptions.DEFAULT.flags() | 8192),
                    helper.getLevel(), "ignore-input-producer-test");
            var producer = processingPattern(helper, List.of(stack(Items.COAL, 1)),
                    List.of(new GenericStack(variant, 1)));
            var service = getService(List.of(relaxed, producer), router, Map.of(AEItemKey.of(Items.COAL), 1L));
            awaitPlan(helper, beginCalculation(service, helper, requester(router),
                    AEItemKey.of(Items.EMERALD), 1, CraftingRoutePolicy.DEFAULT), plan -> {
                helper.assertTrue(plan.missingItems().isEmpty(), "planner missed craftable NBT variant");
                assertValueEqual(helper, plan.patternTimes().getOrDefault(producer, 0L), 1L,
                        "planner did not schedule the NBT variant producer");
                awaitPlan(helper, service.beginCraftingCalculation(helper.getLevel(), requester(router),
                        AEItemKey.of(Items.EMERALD), 1, CalculationStrategy.REPORT_MISSING_ITEMS), vanilla -> {
                    helper.assertTrue(vanilla.missingItems().isEmpty(), "native AE missed craftable NBT variant");
                    helper.succeed();
                }, 0);
            }, 0);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void hiddenFlagSurvivesLibraryPageRoundTrip(GameTestHelper helper) {
        AggregateRecipe plain = new AggregateRecipe(
                "hidden-flag-page-plain",
                new ResourceLocation("aeallpattern", "hidden_flag_page_plain"),
                List.of(stack(Items.COBBLESTONE, 1)),
                List.of(stack(Items.DIAMOND, 1)),
                1);
        AggregateRecipe hidden = new AggregateRecipe(
                "hidden-flag-page-hidden",
                new ResourceLocation("aeallpattern", "hidden_flag_page_hidden"),
                List.of(stack(Items.COBBLESTONE, 1)),
                List.of(stack(Items.DIAMOND, 1)),
                1).withHiddenIngredients(true);
        try {
            Class<?> pageType = Class.forName(AggregatePatternLibrary.class.getName() + "$Page");
            var constructor = pageType.getDeclaredConstructor(List.class);
            constructor.setAccessible(true);
            Object page = constructor.newInstance(List.of(plain, hidden));
            var save = pageType.getDeclaredMethod("save", net.minecraft.nbt.CompoundTag.class);
            save.setAccessible(true);
            var data = (net.minecraft.nbt.CompoundTag) save.invoke(page, new net.minecraft.nbt.CompoundTag());
            var load = pageType.getDeclaredMethod("load", net.minecraft.nbt.CompoundTag.class);
            load.setAccessible(true);
            Object loaded = load.invoke(null, data);
            var recipes = pageType.getDeclaredMethod("recipes");
            recipes.setAccessible(true);
            List<?> restored = (List<?>) recipes.invoke(loaded);
            helper.assertTrue(restored.equals(List.of(plain, hidden)), "library page lost the hidden flag");
            helper.assertTrue(((AggregateRecipe) restored.get(1)).hiddenIngredients(), "hidden flag not restored");
            helper.assertFalse(((AggregateRecipe) restored.get(0)).hiddenIngredients(), "plain recipe became hidden");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("hidden flag page roundtrip failed", error);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void hiddenFlagSurvivesCodec(GameTestHelper helper) {
        AggregateRecipe base = new AggregateRecipe(
                "hidden-flag-codec",
                new ResourceLocation("aeallpattern", "hidden_flag_codec"),
                List.of(stack(Items.COBBLESTONE, 1)),
                List.of(stack(Items.DIAMOND, 1)),
                1);
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        com.google.gson.JsonElement plain = AggregateRecipe.CODEC.encodeStart(ops, base).result().orElseThrow();
        helper.assertTrue(!plain.getAsJsonObject().has("hidden_ingredients"), "default flag was written");
        helper.assertFalse(AggregateRecipe.CODEC.parse(ops, plain).result().orElseThrow().hiddenIngredients(),
                "old data without the field is not false");
        AggregateRecipe hidden = base.withHiddenIngredients(true);
        com.google.gson.JsonElement json = AggregateRecipe.CODEC.encodeStart(ops, hidden).result().orElseThrow();
        helper.assertTrue(AggregateRecipe.CODEC.parse(ops, json).result().orElseThrow().hiddenIngredients(),
                "hidden flag lost in codec round trip");
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        AggregateRecipe.STREAM_CODEC.encode(buffer, hidden);
        helper.assertTrue(AggregateRecipe.STREAM_CODEC.decode(buffer).hiddenIngredients(),
                "hidden flag lost in stream codec round trip");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ignoreInputNbtPreservesAlternativesSplittingAndFluids(GameTestHelper helper) {
        ItemStack named = new ItemStack(Items.DIAMOND);
        named.setHoverName(Component.literal("NBT variant"));
        AEItemKey variant = AEItemKey.of(named);
        GenericStack water = new GenericStack(appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER), 1000);
        AggregateRecipe recipe = new AggregateRecipe(
                "ignore-input-nbt-boundaries",
                new ResourceLocation("aeallpattern", "ignore_input_boundaries"),
                AggregatePatternKind.PROCESSING,
                List.of(stack(Items.DIAMOND, 2), water),
                List.of(new AggregateInputSlot(List.of(stack(Items.DIAMOND, 2), stack(Items.COAL, 2)), Optional.empty()),
                        new AggregateInputSlot(List.of(water), Optional.empty())),
                List.of(new GenericStack(variant, 1)), 0, 1);
        // Only splitting and input-NBT matching enabled: output data must remain untouched.
        var pattern = AggregatePatternExpander.expandRecipe(recipe, AggregatePatternOptions.fromFlags(8193),
                helper.getLevel(), "ignore-input-boundaries");
        helper.assertTrue(pattern.getInputs().length == 3, "split item inputs or fluid slot changed");
        for (int i = 0; i < 2; i++) {
            var input = pattern.getInputs()[i];
            helper.assertTrue(input.isValid(variant, helper.getLevel()), "split slot lost NBT matching");
            helper.assertTrue(input.isValid(AEItemKey.of(Items.COAL), helper.getLevel()), "declared alternative lost");
            helper.assertFalse(input.isValid(AEItemKey.of(Items.IRON_INGOT), helper.getLevel()), "unlisted alternative accepted");
            helper.assertTrue(input.getMultiplier() == 1, "split quantity changed");
        }
        var fluid = pattern.getInputs()[2];
        helper.assertFalse(fluid instanceof io.github.langqi99.aeallpattern.aggregate.IgnoreInputNbtInput,
                "fluid input was wrapped in item-NBT matching");
        helper.assertFalse(fluid.isValid(appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.LAVA),
                helper.getLevel()), "unrelated fluid accepted");
        helper.assertTrue(pattern.getOutputs()[0].what().equals(variant), "input option stripped output NBT");
        helper.succeed();
    }

    private static ICraftingSimulationRequester requester(TianshuPatternSelectorBlockEntity router) {
        return new ICraftingSimulationRequester() {
            @Override
            public IActionSource getActionSource() {
                return IActionSource.ofMachine(router);
            }

            @Override
            public IGridNode getGridNode() {
                return router.getMainNode().getNode();
            }
        };
    }

    private static ICraftingService getService(
            List<IPatternDetails> details,
            TianshuPatternSelectorBlockEntity router,
            Map<appeng.api.stacks.AEKey, Long> initialStock) {
        ICraftingProvider provider = new ICraftingProvider() {
            @Override
            public List<IPatternDetails> getAvailablePatterns() {
                return details;
            }

            @Override
            public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputHolders) {
                return false;
            }

            @Override
            public boolean isBusy() {
                return false;
            }
        };
        var grid = Objects.requireNonNull(router.getGrid());
        ICraftingService service = grid.getCraftingService();
        addGlobalCraftingProvider(service, provider);

        KeyCounter contents = new KeyCounter();
        initialStock.forEach(contents::set);
        MEStorage storage = new MEStorage() {
            @Override
            public long extract(
                    appeng.api.stacks.AEKey key,
                    long amount,
                    Actionable mode,
                    IActionSource source) {
                long extracted = Math.min(amount, contents.get(key));
                if (mode == Actionable.MODULATE) {
                    contents.remove(key, extracted);
                }
                return extracted;
            }

            @Override
            public void getAvailableStacks(KeyCounter out) {
                out.addAll(contents);
            }

            @Override
            public Component getDescription() {
                return Component.literal("amplifying-cycle GameTest storage");
            }
        };
        IStorageProvider storageProvider = mounts -> mounts.mount(storage);
        grid.getStorageService().addGlobalStorageProvider(storageProvider);
        grid.getStorageService().invalidateCache();
        return service;
    }

    private static @NotNull ICraftingService getService(IPatternDetails details, TianshuPatternSelectorBlockEntity router) {
        ICraftingProvider provider = new ICraftingProvider() {
            @Override
            public List<IPatternDetails> getAvailablePatterns() {
                return List.of(details);
            }

            @Override
            public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputHolders) {
                return false;
            }

            @Override
            public boolean isBusy() {
                return false;
            }

            @Override
            public Set<appeng.api.stacks.AEKey> getEmitableItems() {
                return Set.of(AEItemKey.of(Items.COBBLESTONE));
            }
        };
        var service = Objects.requireNonNull(router.getGrid()).getCraftingService();
        addGlobalCraftingProvider(service, provider);
        return service;
    }

    private static Future<ICraftingPlan> beginCalculation(
            ICraftingService service,
            GameTestHelper helper,
            ICraftingSimulationRequester requester,
            CraftingRoutePolicy policy) {
        return beginCalculation(
                service, helper, requester, AEItemKey.of(Items.EMERALD), 1, policy);
    }

    private static Future<ICraftingPlan> beginCalculation(
            ICraftingService service,
            GameTestHelper helper,
            ICraftingSimulationRequester requester,
            appeng.api.stacks.AEKey output,
            long amount,
            CraftingRoutePolicy policy) {
        return CraftingRoutePolicyContext.withPolicy(policy, () -> service.beginCraftingCalculation(
                        helper.getLevel(), requester, output, amount,
                        CalculationStrategy.REPORT_MISSING_ITEMS));
    }

    private static void awaitPlan(
            GameTestHelper helper,
            Future<ICraftingPlan> future,
            Consumer<ICraftingPlan> success,
            int attempts) {
        awaitPlan(helper, future, success, attempts, 30);
    }

    private static void awaitPlan(
            GameTestHelper helper,
            Future<ICraftingPlan> future,
            Consumer<ICraftingPlan> success,
            int attempts,
            int maxAttempts) {
        if (future.isDone()) {
            try {
                success.accept(future.get());
            } catch (Exception error) {
                helper.fail("crafting route calculation failed: " + error);
            }
            return;
        }
        if (attempts >= maxAttempts) {
            helper.fail("crafting route calculation timed out after " + maxAttempts + " polls");
            return;
        }
        helper.runAfterDelay(2, () -> awaitPlan(helper, future, success, attempts + 1, maxAttempts));
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void binderKeepsAnchorForContinuousBindings(GameTestHelper helper) {
        BlockPos linkerPos = new BlockPos(1, 1, 1);
        BlockPos replacementLinkerPos = new BlockPos(2, 1, 2);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        BlockPos firstTarget = new BlockPos(3, 1, 1);
        BlockPos secondTarget = new BlockPos(4, 1, 1);
        helper.setBlock(linkerPos, ModBlocks.PATTERN_LINKER.get());
        helper.setBlock(replacementLinkerPos, ModBlocks.PATTERN_LINKER.get());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(firstTarget, Blocks.FURNACE);
        helper.setBlock(secondTarget, Blocks.FURNACE);

        helper.runAfterDelay(10, () -> {
            PatternLinkerBlockEntity linker = Objects.requireNonNull(blockEntity(helper, linkerPos));
            helper.assertTrue(linker.getMainNode().isOnline(),
                    "powered linker did not come online");

            var player = helper.makeMockPlayer();
            player.setPos(helper.absolutePos(linkerPos).getCenter());
            ItemStack binder = new ItemStack(ModItems.PATTERN_BINDER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, binder);

            player.setShiftKeyDown(true);
            ModItems.PATTERN_BINDER.get().useOn(context(helper, player, linkerPos));
            helper.assertTrue(ModDataComponents.hasAnchorSelection(binder),
                    "sneak-right-clicking a linker with the binder did not store an anchor");

            ModItems.PATTERN_BINDER.get().useOn(context(helper, player, replacementLinkerPos));
            assertValueEqual(helper,
                    Objects.requireNonNull(ModDataComponents.getAnchorSelection(binder)).anchor().pos(),
                    helper.absolutePos(replacementLinkerPos),
                    "sneak-right-clicking another linker did not replace the selected anchor");

            ModItems.PATTERN_BINDER.get().useOn(context(helper, player, firstTarget));
            helper.assertTrue(ModDataComponents.hasAnchorSelection(binder),
                    "first binding cleared the selected linker");
            ModItems.PATTERN_BINDER.get().useOn(context(helper, player, secondTarget));
            helper.assertTrue(ModDataComponents.hasAnchorSelection(binder),
                    "second binding cleared the selected linker");

            BindingSavedData data = BindingSavedData.get(helper.getLevel().getServer());
            var first = data.findByTarget(GlobalPos.of(
                    helper.getLevel().dimension(), helper.absolutePos(firstTarget)));
            var second = data.findByTarget(GlobalPos.of(
                    helper.getLevel().dimension(), helper.absolutePos(secondTarget)));
            helper.assertTrue(first.isPresent() && second.isPresent(),
                    "continuous binding did not create both records");
            data.remove(first.orElseThrow().bindingId());
            data.remove(second.orElseThrow().bindingId());
            helper.succeed();
        });
    }

    private static UseOnContext context(
            GameTestHelper helper, Player player, BlockPos relativePos) {
        return new UseOnContext(
                helper.getLevel(),
                player,
                InteractionHand.MAIN_HAND,
                player.getMainHandItem(),
                hitResult(helper, relativePos));
    }

    private static BlockHitResult hitResult(GameTestHelper helper, BlockPos relativePos) {
        BlockPos absolutePos = helper.absolutePos(relativePos);
        return new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void furnaceCatalogIsDiscoverable(GameTestHelper helper) {
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, Blocks.FURNACE);
        BlockEntity furnace = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), furnace);
        helper.assertTrue(adapter.isPresent(), "vanilla furnace adapter was not found");
        var catalog = RecipeIndexService.catalog(helper.getLevel(), furnace, adapter.orElseThrow());
        helper.assertFalse(catalog.recipes().isEmpty(), "smelting catalog is empty");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void generatorCreatesPersistentAggregatePattern(GameTestHelper helper) {
        BlockPos furnacePos = new BlockPos(1, 1, 1);
        helper.setBlock(furnacePos, Blocks.FURNACE);
        FurnaceBlockEntity furnace = Objects.requireNonNull(blockEntity(helper, furnacePos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), furnace).orElseThrow();
        int expectedCount = RecipeIndexService.catalog(helper.getLevel(), furnace, adapter).recipes().size();

        AggregatePatternData captured = AggregatePatternData.capture(
                furnace, adapter, RecipeIndexService.catalog(helper.getLevel(), furnace, adapter));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(), BuiltInRegistries.BLOCK.getKey(Blocks.FURNACE),
                captured.machineTranslationKey(), captured.recipes());
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        AggregatePatternRef stored = ModDataComponents.getAggregatePattern(aggregate);
        helper.assertTrue(stored != null, "aggregate item did not retain its lightweight reference");
        if (stored != null) {
            assertValueEqual(helper,
                    AggregatePatternLibrary.get(helper.getLevel().getServer())
                            .recipes(helper.getLevel().getServer(), stored.libraryId()).orElseThrow().size(),
                    expectedCount, "server library did not retain the complete machine catalog");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void patternProviderExpandsOneAggregateIntoAllRecipes(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        BlockPos furnacePos = new BlockPos(3, 1, 1);
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(furnacePos, Blocks.FURNACE);

        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            FurnaceBlockEntity furnace = Objects.requireNonNull(blockEntity(helper, furnacePos));
            var adapter = MachineAdapterRegistry.find(helper.getLevel(), furnace).orElseThrow();
            var catalog = RecipeIndexService.catalog(helper.getLevel(), furnace, adapter);
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            AggregatePatternData captured = AggregatePatternData.capture(furnace, adapter, catalog);
            var ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                    helper.getLevel().getServer(), BuiltInRegistries.BLOCK.getKey(Blocks.FURNACE),
                    captured.machineTranslationKey(), captured.recipes());
            ModDataComponents.setAggregatePattern(aggregate, ref);

            helper.assertTrue(provider.getLogic().getPatternInv().isItemValid(0, aggregate),
                    "AE2 rejected the aggregate item as an encoded pattern");
            provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
            provider.getLogic().updatePatterns();
            assertValueEqual(helper, provider.getLogic().getAvailablePatterns().size(), catalog.recipes().size(),
                    "one aggregate item did not publish every child pattern");
            var firstOutput = catalog.recipes().get(0).output();
            helper.assertTrue(Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService()
                            .isCraftable(AEItemKey.of(firstOutput)),
                    "AE network crafting service did not receive the expanded aggregate pattern");
            helper.succeed();
        });
    }

    /**
     * Other mods (mae2's pattern P2P refresh, ExtendedAE Plus' smart doubling) hook the TAIL of
     * AE2's {@code updatePatterns}. The aggregate expansion must let AE2's body finish so those
     * hooks run, and they must already see the published children instead of the marker. The
     * GameTest-only probe mixin from {@code aeallpattern.gametest.mixins.json} stands in for them.
     */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void updatePatternsLetsOtherTailInjectorsRun(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        BlockPos furnacePos = new BlockPos(3, 1, 1);
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(furnacePos, Blocks.FURNACE);

        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            FurnaceBlockEntity furnace = Objects.requireNonNull(blockEntity(helper, furnacePos));
            var adapter = MachineAdapterRegistry.find(helper.getLevel(), furnace).orElseThrow();
            var catalog = RecipeIndexService.catalog(helper.getLevel(), furnace, adapter);
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            AggregatePatternData captured = AggregatePatternData.capture(furnace, adapter, catalog);
            var ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                    helper.getLevel().getServer(), BuiltInRegistries.BLOCK.getKey(Blocks.FURNACE),
                    captured.machineTranslationKey(), captured.recipes());
            ModDataComponents.setAggregatePattern(aggregate, ref);

            var logic = provider.getLogic();
            logic.getPatternInv().setItemDirect(0, aggregate);
            logic.updatePatterns();

            List<?> seenAtTail;
            try {
                // Reflective: the probe is GameTest-only and absent from the release jar.
                seenAtTail = (List<?>) Class.forName(
                                "io.github.langqi99.aeallpattern.gametest.probe.UpdatePatternsTailProbe")
                        .getMethod("lastSeen", Object.class).invoke(null, logic);
            } catch (ReflectiveOperationException error) {
                throw new GameTestAssertException("TAIL probe is not loaded: " + error);
            }
            helper.assertTrue(seenAtTail != null,
                    "a TAIL injector on PatternProviderLogic.updatePatterns never ran");
            assertValueEqual(helper, seenAtTail.size(), catalog.recipes().size(),
                    "TAIL injectors did not see every published child pattern");
            helper.assertTrue(seenAtTail.stream().noneMatch(AggregatePatternMarkerDetails.class::isInstance),
                    "TAIL injectors saw the aggregate marker instead of its children");
            assertValueEqual(helper, logic.getAvailablePatterns().size(), catalog.recipes().size(),
                    "one aggregate item did not publish every child pattern");
            helper.succeed();
        });
    }

    /**
     * A two-process persistence probe used by CI. The seed phase writes a real aggregate item,
     * its paged server library entry, and an online AE provider into a dedicated world. The
     * verify phase runs in a fresh JVM against the same world directory and proves that the
     * restored provider still publishes the child pattern to AE's crafting service.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aggregatePatternSurvivesServerRestart(GameTestHelper helper) {
        String phase = System.getProperty(PERSISTENCE_PHASE_PROPERTY, "");
        if (phase.isBlank()) {
            helper.succeed();
            return;
        }
        if ("seed".equals(phase)) {
            seedRestartPersistenceWorld(helper);
            return;
        }
        if ("verify".equals(phase)) {
            verifyRestartPersistenceWorld(helper);
            return;
        }
        helper.fail("unknown aggregate persistence phase: " + phase);
    }

    private static void seedRestartPersistenceWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getChunkAt(RESTART_PROVIDER_POS);
        level.setBlockAndUpdate(RESTART_PROVIDER_POS, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
        level.setBlockAndUpdate(RESTART_ENERGY_POS, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());

        helper.runAfterDelay(20, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(
                    (PatternProviderBlockEntity) level.getBlockEntity(RESTART_PROVIDER_POS),
                    "restart seed provider was not created");
            AggregateRecipe recipe = restartPersistenceRecipe();
            AggregatePatternRef ref = AggregatePatternLibrary.get(level.getServer()).put(
                    level.getServer(), RESTART_MACHINE_ID,
                    "block.aeallpattern.restart_persistence_machine", List.of(recipe));
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            ModDataComponents.setAggregatePattern(aggregate, ref);
            provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
            provider.getLogic().updatePatterns();
            provider.setChanged();

            helper.assertTrue(Objects.requireNonNull(provider.getMainNode().getGrid())
                            .getCraftingService().isCraftable(AEItemKey.of(Items.DIAMOND)),
                    "restart seed did not publish the aggregate child pattern");
            AeAllPattern.LOGGER.info("PERSISTENCE_RESTART_SEED_PASSED");
            helper.succeed();
        });
    }

    private static void verifyRestartPersistenceWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getChunkAt(RESTART_PROVIDER_POS);
        helper.runAfterDelay(30, () -> {
            BlockEntity blockEntity = level.getBlockEntity(RESTART_PROVIDER_POS);
            helper.assertTrue(blockEntity instanceof PatternProviderBlockEntity,
                    "pattern provider was not restored after reopening the save");
            PatternProviderBlockEntity provider = (PatternProviderBlockEntity) blockEntity;
            ItemStack aggregate = provider.getLogic().getPatternInv().getStackInSlot(0);
            helper.assertTrue(aggregate.is(ModItems.AGGREGATE_PATTERN.get()),
                    "aggregate pattern item was not restored after reopening the save");
            AggregatePatternRef ref = ModDataComponents.getAggregatePattern(aggregate);
            helper.assertTrue(ref != null,
                    "restored aggregate pattern lost its server-library reference");
            assertValueEqual(helper,
                    AggregatePatternLibrary.get(level.getServer())
                            .recipes(level.getServer(), Objects.requireNonNull(ref).libraryId())
                            .orElseThrow(() -> new AssertionError(
                                    "aggregate recipe library was not restored after reopening the save"))
                            .size(),
                    1, "restored aggregate recipe count changed");

            assertValueEqual(helper, provider.getLogic().getAvailablePatterns().size(), 1,
                    "restored provider did not republish the aggregate child pattern");
            helper.assertTrue(Objects.requireNonNull(provider.getMainNode().getGrid())
                            .getCraftingService().isCraftable(AEItemKey.of(Items.DIAMOND)),
                    "AE no longer considered the restored aggregate pattern craftable");
            AeAllPattern.LOGGER.info("PERSISTENCE_RESTART_VERIFY_PASSED");
            helper.succeed();
        });
    }

    private static AggregateRecipe restartPersistenceRecipe() {
        return new AggregateRecipe(
                "restart-persistence",
                RESTART_RECIPE_ID,
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                1);
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aggregatePatternPublishesFluidOutput(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        BlockPos energyPos = new BlockPos(1, 1, 2);
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());

        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            AggregateRecipe fluidRecipe = new AggregateRecipe(
                    "fluid-output-test",
                    new ResourceLocation("aeallpattern", "fluid_output_test"),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.ICE)))),
                    List.of(new GenericStack(AEFluidKey.of(Fluids.WATER), 1_000)),
                    1);
            AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                    helper.getLevel().getServer(),
                    new ResourceLocation("aeallpattern", "fluid_test_machine"),
                    "block.aeallpattern.fluid_test_machine", List.of(fluidRecipe));
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            ModDataComponents.setAggregatePattern(aggregate, ref);

            provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
            provider.getLogic().updatePatterns();
            helper.assertTrue(Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService()
                            .isCraftable(AEFluidKey.of(Fluids.WATER)),
                    "AE network did not publish aggregate fluid output");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aggregatePreservesNativeAePatternKinds(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe(
                        "native-crafting-test",
                        new ResourceLocation("minecraft", "oak_planks"),
                        AggregatePatternKind.CRAFTING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_LOG)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_PLANKS, 4)))),
                        1),
                new AggregateRecipe(
                        "native-stonecutting-test",
                        new ResourceLocation("minecraft", "andesite_slab_from_andesite_stonecutting"),
                        AggregatePatternKind.STONECUTTING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.ANDESITE)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.ANDESITE_SLAB, 2)))),
                        1),
                new AggregateRecipe(
                        "native-smithing-test",
                        new ResourceLocation("minecraft", "netherite_sword_smithing"),
                        AggregatePatternKind.SMITHING,
                        List.of(
                                Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE))),
                                Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND_SWORD))),
                                Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.NETHERITE_INGOT)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.NETHERITE_SWORD)))),
                        1),
                new AggregateRecipe(
                        "native-processing-test",
                        new ResourceLocation("aeallpattern", "native_processing_test"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                        1),
                new AggregateRecipe(
                        "dynamic-crafting-test",
                        new ResourceLocation(
                                "minecraft", "jei.shulker.color.block.minecraft.white_shulker_box"),
                        AggregatePatternKind.CRAFTING,
                        List.of(
                                Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.SHULKER_BOX))),
                                Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.WHITE_DYE)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.WHITE_SHULKER_BOX)))),
                        1));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "native_pattern_test_machine"),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 5,
                "aggregate did not expand all native and dynamic AE pattern kinds");
        helper.assertTrue(expanded.get(0) instanceof IMolecularAssemblerSupportedPattern,
                "crafting aggregate child lost molecular assembler support");
        helper.assertTrue(expanded.get(1) instanceof IMolecularAssemblerSupportedPattern,
                "stonecutting aggregate child lost native crafting support");
        helper.assertTrue(expanded.get(2) instanceof IMolecularAssemblerSupportedPattern,
                "smithing aggregate child lost native crafting support");
        helper.assertFalse(expanded.get(3) instanceof IMolecularAssemblerSupportedPattern,
                "processing aggregate child was incorrectly exposed to molecular assemblers");
        helper.assertTrue(expanded.get(4) instanceof IMolecularAssemblerSupportedPattern,
                "dynamic JEI crafting child lost molecular assembler support");

        List<String> delegateTypes = expanded.stream()
                .map(IPatternDetails::getDefinition)
                .map(definition -> PatternDetailsHelper.decodePattern(definition, helper.getLevel()))
                .map(details -> details == null ? "null" : details.getClass().getSimpleName())
                .toList();
        assertValueEqual(helper, delegateTypes.get(0), "AECraftingPattern",
                "workbench recipe was not encoded as an AE crafting pattern");
        assertValueEqual(helper, delegateTypes.get(1), "AEStonecuttingPattern",
                "stonecutter recipe was not encoded as an AE stonecutting pattern");
        assertValueEqual(helper, delegateTypes.get(2), "AESmithingTablePattern",
                "smithing recipe was not encoded as an AE smithing pattern");
        assertValueEqual(helper, delegateTypes.get(3), "AEProcessingPattern",
                "machine recipe was not kept as an AE processing pattern");
        assertValueEqual(helper, delegateTypes.get(4), "AECraftingPattern",
                "dynamic JEI recipe was not resolved to an AE crafting pattern");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateOptionsSplitEveryItemAndIgnoreOutputComponents(GameTestHelper helper) {
        ItemStack namedOutput = new ItemStack(Items.EMERALD);
        namedOutput.setHoverName(net.minecraft.network.chat.Component.literal("Configured output"));
        AggregateRecipe recipe = new AggregateRecipe(
                "configured-processing-test",
                new ResourceLocation("aeallpattern", "configured_processing_test"),
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND, 3)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(namedOutput))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "configured_test_machine"),
                "block.aeallpattern.configured_test_machine", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternOptions(
                aggregate, new AggregatePatternOptions(true, true));

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1, "configured aggregate recipe was not published");
        IPatternDetails configured = expanded.get(0);
        assertValueEqual(helper, configured.getInputs().length, 3,
                "three input items were not split into three independent inputs");
        for (IPatternDetails.IInput input : configured.getInputs()) {
            assertValueEqual(helper, input.getMultiplier(), 1L, "split input multiplier was not one");
            assertValueEqual(helper, input.getPossibleInputs()[0].amount(), 1L, "split input amount was not one");
        }
        helper.assertTrue(configured.getOutputs()[0].what() instanceof AEItemKey outputKey
                        && outputKey.equals(AEItemKey.of(Items.EMERALD)),
                "ignore-output-NBT did not strip the custom output components");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateDefaultSkipsProbabilisticMainOutput(GameTestHelper helper) {
        AggregateRecipe recipe = new AggregateRecipe(
                "probabilistic-main-output-test",
                new ResourceLocation("aeallpattern", "probabilistic_main_output_test"),
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                List.of(),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                1,
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "probabilistic_main_machine"),
                "block.aeallpattern.probabilistic_main_machine", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        assertValueEqual(helper,
                AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(),
                0,
                "a chance-based main output was encoded despite the default safeguard");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateDefaultRemovesProbabilisticByproduct(GameTestHelper helper) {
        AggregateRecipe recipe = new AggregateRecipe(
                "probabilistic-byproduct-test",
                new ResourceLocation("aeallpattern", "probabilistic_byproduct_test"),
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                List.of(),
                List.of(
                        Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT))),
                        Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                2,
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "probabilistic_byproduct_machine"),
                "block.aeallpattern.probabilistic_byproduct_machine", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1, "deterministic main output recipe was removed");
        assertValueEqual(helper, expanded.get(0).getOutputs().length, 1,
                "chance-based byproduct remained exposed as a pattern output");
        helper.assertTrue(expanded.get(0).getOutputs()[0].what() instanceof AEItemKey key
                        && key.getItem() == Items.GOLD_INGOT,
                "deterministic main output changed while filtering the byproduct");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateCraftingUsesItemSubstitution(GameTestHelper helper) {
        AggregateRecipe recipe = new AggregateRecipe(
                "native-chest-tag-test",
                new ResourceLocation("minecraft", "chest"),
                AggregatePatternKind.CRAFTING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_PLANKS, 8)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.CHEST)))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "native_chest_tag_test"),
                "block.aeallpattern.native_chest_tag_test", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1, "native chest aggregate recipe was not published");
        var defaults = expanded.get(0).getDefinition().toStack().getTag();
        helper.assertTrue(defaults != null && defaults.getBoolean("substitute") && defaults.getBoolean("substituteFluids"),
                "default AE2 substitution flags were not item-on/fluid-on");

        ModDataComponents.setAggregatePatternOptions(aggregate, new AggregatePatternOptions(false, false, true, true, false, true, false));
        expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        helper.assertTrue(expanded.get(0) instanceof IMolecularAssemblerSupportedPattern,
                "native chest recipe was not kept as a molecular assembler pattern");
        var toggled = expanded.get(0).getDefinition().toStack().getTag();
        helper.assertTrue(toggled != null && toggled.getBoolean("substitute") && !toggled.getBoolean("substituteFluids"),
                "configured AE2 substitution flags were not item-on/fluid-off");
        helper.assertTrue(Arrays.stream(expanded.get(0).getInputs()).anyMatch(input ->
                        input.isValid(AEItemKey.of(Items.BIRCH_PLANKS), helper.getLevel())),
                "AE item substitution did not accept another plank type");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void assemblerMatrixAcceptsAndExpandsAggregatePatterns(GameTestHelper helper) {
        if (!ModList.get().isLoaded("expatternprovider")) {
            helper.succeed();
            return;
        }
        try {
            AggregateRecipe recipe = new AggregateRecipe(
                    "assembler-matrix-chest",
                    new ResourceLocation("minecraft", "chest"),
                    AggregatePatternKind.CRAFTING,
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_PLANKS, 8)))),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.CHEST)))),
                    1);
            AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                    helper.getLevel().getServer(),
                    new ResourceLocation("aeallpattern", "assembler_matrix_test"),
                    "block.aeallpattern.assembler_matrix_test", List.of(recipe));
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            ModDataComponents.setAggregatePattern(aggregate, ref);

            Class<?> filterClass = Class.forName(
                    "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern$Filter");
            Object filter = filterClass.getConstructor(java.util.function.Supplier.class)
                    .newInstance((java.util.function.Supplier<net.minecraft.world.level.Level>) helper::getLevel);
            boolean accepted = (boolean) filterClass.getMethod(
                            "allowInsert", appeng.api.inventories.InternalInventory.class,
                            int.class, ItemStack.class)
                    .invoke(filter, appeng.api.inventories.InternalInventory.empty(), 0, aggregate);
            helper.assertTrue(accepted, "assembler-matrix GUI rejected an aggregate pattern");

            Class<?> singletons = Class.forName("com.glodblock.github.extendedae.common.EPPItemAndBlock");
            net.minecraft.world.level.block.Block patternBlock =
                    (net.minecraft.world.level.block.Block) singletons.getField("ASSEMBLER_MATRIX_PATTERN").get(null);
            Class<?> tileClass = Class.forName(
                    "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern");
            Object tile = tileClass.getConstructor(BlockPos.class, net.minecraft.world.level.block.state.BlockState.class)
                    .newInstance(helper.absolutePos(new BlockPos(0, 1, 0)), patternBlock.defaultBlockState());
            ((net.minecraft.world.level.block.entity.BlockEntity) tile).setLevel(helper.getLevel());
            appeng.api.inventories.InternalInventory inventory =
                    (appeng.api.inventories.InternalInventory) tileClass.getMethod("getPatternInventory").invoke(tile);
            inventory.setItemDirect(0, aggregate);
            tileClass.getMethod("updatePatterns").invoke(tile);
            List<?> patterns = (List<?>) tileClass.getMethod("getAvailablePatterns").invoke(tile);
            assertValueEqual(helper, patterns.size(), 1,
                    "assembler matrix did not expand the aggregate child");
            helper.assertFalse(patterns.get(0) instanceof AggregatePatternMarkerDetails,
                    "assembler matrix published only the aggregate marker");

            if (ModList.get().isLoaded("extendedae_plus")) {
                Class<?> plusFilterClass = Class.forName(
                        "com.extendedae_plus.content.matrix.PatternCorePlusBlockEntity$Filter");
                Object plusFilter = plusFilterClass.getConstructor(java.util.function.Supplier.class)
                        .newInstance((java.util.function.Supplier<net.minecraft.world.level.Level>) helper::getLevel);
                boolean plusAccepted = (boolean) plusFilterClass.getMethod(
                                "allowInsert", appeng.api.inventories.InternalInventory.class,
                                int.class, ItemStack.class)
                        .invoke(plusFilter, appeng.api.inventories.InternalInventory.empty(), 0, aggregate);
                helper.assertTrue(plusAccepted, "super assembler-matrix GUI rejected an aggregate pattern");
            }
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Assembler-matrix aggregate compatibility failed", error);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateProcessingSplitKeepsTagCandidates(GameTestHelper helper) {
        GenericStack oakPlanks = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_PLANKS, 3)));
        AggregateInputSlot plankSlot = new AggregateInputSlot(
                List.of(oakPlanks), Optional.of(ItemTags.PLANKS.location()));
        AggregateRecipe recipe = new AggregateRecipe(
                "processing-plank-tag-test",
                new ResourceLocation("aeallpattern", "processing_plank_tag_test"),
                AggregatePatternKind.PROCESSING,
                List.of(oakPlanks),
                List.of(plankSlot),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.CHEST)))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "processing_plank_tag_test"),
                "block.aeallpattern.processing_plank_tag_test", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternOptions(
                aggregate, new AggregatePatternOptions(true, false));

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1, "tagged processing recipe was not published");
        assertValueEqual(helper, expanded.get(0).getInputs().length, 3,
                "three tagged planks were not split into three independent candidate slots");
        for (IPatternDetails.IInput input : expanded.get(0).getInputs()) {
            assertValueEqual(helper, input.getMultiplier(), 1L, "split candidate multiplier was not one");
            helper.assertTrue(input.getPossibleInputs().length > 1,
                    "split input lost its full plank candidate set");
            helper.assertTrue(input.isValid(AEItemKey.of(Items.OAK_PLANKS), helper.getLevel())
                            && input.isValid(AEItemKey.of(Items.BIRCH_PLANKS), helper.getLevel()),
                    "split input cannot independently mix different plank types");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateProcessingTagPushUsesPatternAmount(GameTestHelper helper) {
        GenericStack oakPlanks = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.OAK_PLANKS, 3)));
        AggregateInputSlot plankSlot = new AggregateInputSlot(
                List.of(oakPlanks), Optional.of(ItemTags.PLANKS.location()));
        AggregateRecipe recipe = new AggregateRecipe(
                "processing-plank-push-test",
                new ResourceLocation("aeallpattern", "processing_plank_push_test"),
                AggregatePatternKind.PROCESSING,
                List.of(oakPlanks),
                List.of(plankSlot),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.CHEST)))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "processing_plank_push_test"),
                "block.aeallpattern.processing_plank_push_test", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        IPatternDetails details = AggregatePatternExpander.expand(aggregate, helper.getLevel()).get(0);
        IPatternDetails.IInput input = details.getInputs()[0];
        assertValueEqual(helper, input.getMultiplier(), 3L, "tagged input amount was not retained as multiplier");
        assertValueEqual(helper, input.getPossibleInputs()[0].amount(), 1L,
                "tagged input candidate was not normalized to one unit");

        KeyCounter holders = new KeyCounter();
        holders.add(AEItemKey.of(Items.OAK_PLANKS), 3);
        List<GenericStack> pushed = new ArrayList<>();
        details.pushInputsToExternalInventory(new KeyCounter[] { holders },
                (key, amount) -> pushed.add(new GenericStack(key, amount)));
        assertValueEqual(helper, pushed.size(), 1, "tagged input was not pushed to the external inventory");
        assertValueEqual(helper, pushed.get(0).amount(), 3L, "tagged input push amount was incorrect");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateProcessingCanSwapFirstAndLastInputs(GameTestHelper helper) {
        GenericStack iron = GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT));
        GenericStack gold = GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT));
        GenericStack diamond = GenericStack.fromItemStack(new ItemStack(Items.DIAMOND));
        AggregateRecipe recipe = new AggregateRecipe(
                "processing-input-order-test",
                new ResourceLocation("aeallpattern", "processing_input_order_test"),
                AggregatePatternKind.PROCESSING,
                List.of(iron, gold, diamond),
                List.of(
                        AggregateInputSlot.exact(iron),
                        AggregateInputSlot.exact(gold),
                        AggregateInputSlot.exact(diamond)),
                List.of(GenericStack.fromItemStack(new ItemStack(Items.EMERALD))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "processing_input_order_test"),
                "block.aeallpattern.processing_input_order_test", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternOptions(aggregate, new AggregatePatternOptions(
                        false, false, true, true, false, false, true,
                        false, false, false, false, true));

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1, "input-order recipe was not published");
        IPatternDetails.IInput[] inputs = expanded.get(0).getInputs();
        assertValueEqual(helper, inputs.length, 3, "input-order recipe lost an input");
        helper.assertTrue(inputs[0].isValid(AEItemKey.of(Items.DIAMOND), helper.getLevel()),
                "last input was not moved to the first slot");
        helper.assertTrue(inputs[1].isValid(AEItemKey.of(Items.GOLD_INGOT), helper.getLevel()),
                "middle input changed while swapping the ends");
        helper.assertTrue(inputs[2].isValid(AEItemKey.of(Items.IRON_INGOT), helper.getLevel()),
                "first input was not moved to the last slot");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateDurabilityRecipesAreSkippedByDefault(GameTestHelper helper) {
        ItemStack intactPickaxe = new ItemStack(Items.IRON_PICKAXE);
        ItemStack damagedPickaxe = intactPickaxe.copy();
        damagedPickaxe.setDamageValue(1);
        GenericStack pickaxe = Objects.requireNonNull(GenericStack.fromItemStack(intactPickaxe));
        GenericStack damaged = Objects.requireNonNull(GenericStack.fromItemStack(damagedPickaxe));
        GenericStack diamond = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)));
        GenericStack waterBucket = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.WATER_BUCKET)));
        GenericStack emptyBucket = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.BUCKET)));

        AggregateRecipe durabilityRecipe = new AggregateRecipe(
                "durability-filter-test",
                new ResourceLocation("aeallpattern", "durability_filter_test"),
                AggregatePatternKind.PROCESSING,
                List.of(pickaxe),
                List.of(AggregateInputSlot.exact(pickaxe)),
                List.of(diamond, damaged),
                1);
        AggregateRecipe containerRecipe = new AggregateRecipe(
                "container-filter-test",
                new ResourceLocation("aeallpattern", "container_filter_test"),
                AggregatePatternKind.PROCESSING,
                List.of(waterBucket),
                List.of(AggregateInputSlot.exact(waterBucket)),
                List.of(diamond, emptyBucket),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "durability_filter_test"),
                "block.aeallpattern.durability_filter_test",
                List.of(durabilityRecipe, containerRecipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        List<IPatternDetails> filtered = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, filtered.size(), 1,
                "default durability filter did not keep only the non-durability container recipe");

        ModDataComponents.setAggregatePatternOptions(aggregate, new AggregatePatternOptions(
                        false, false, true, true, false, false, true,
                        false, false, false, false, false, false));
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 2,
                "disabling the durability filter did not restore the recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateProcessingCatalystsCanBeRemoved(GameTestHelper helper) {
        GenericStack press = Objects.requireNonNull(GenericStack.fromItemStack(AEItems.CALCULATION_PROCESSOR_PRESS.stack()));
        GenericStack iron = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)));
        AggregateRecipe mixedInputs = new AggregateRecipe(
                "processing-catalyst-test",
                new ResourceLocation("aeallpattern", "processing_catalyst_test"),
                AggregatePatternKind.PROCESSING,
                List.of(press, iron),
                List.of(AggregateInputSlot.exact(press), AggregateInputSlot.exact(iron)),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)))),
                1);
        AggregateRecipe catalystOnly = new AggregateRecipe(
                "processing-catalyst-only-test",
                new ResourceLocation("aeallpattern", "processing_catalyst_only_test"),
                AggregatePatternKind.PROCESSING,
                List.of(press),
                List.of(AggregateInputSlot.exact(press)),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "processing_catalyst_test"),
                "block.aeallpattern.processing_catalyst_test", List.of(mixedInputs, catalystOnly));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternOptions(aggregate, new AggregatePatternOptions(false, false, true, true, true));

        List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, expanded.size(), 1,
                "a catalyst-only recipe was published or the mixed recipe was removed");
        assertValueEqual(helper, expanded.get(0).getInputs().length, 1,
                "the reusable processing catalyst was not removed");
        helper.assertTrue(expanded.get(0).getInputs()[0].isValid(AEItemKey.of(Items.IRON_INGOT), helper.getLevel()),
                "catalyst filtering changed the remaining material input");
        helper.succeed();
    }


    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateViewerCatalystEvidenceSurvivesAndHonorsToggle(GameTestHelper helper) {
        GenericStack tool = new GenericStack(AEItemKey.of(Items.FLINT), 1);
        GenericStack iron = new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1);
        GenericStack gold = new GenericStack(AEItemKey.of(Items.GOLD_INGOT), 1);
        var ordinary = AggregateInputSlot.exact(tool);
        var marked = io.github.langqi99.aeallpattern.aggregate.ViewerCatalystSlots.mark(
                ordinary, List.of(ordinary), List.of(gold), false);
        helper.assertTrue(marked.viewerCatalyst(), "explicit viewer catalyst was not captured");
        helper.assertTrue(!io.github.langqi99.aeallpattern.aggregate.ViewerCatalystSlots.mark(
                ordinary, List.of(), List.of(gold), false).viewerCatalyst(), "ordinary input was guessed");
        helper.assertTrue(!io.github.langqi99.aeallpattern.aggregate.ViewerCatalystSlots.mark(
                ordinary, List.of(ordinary), List.of(gold, tool), true).viewerCatalyst(),
                "viewer tool also published as output would become a phantom product");
        var recipe = new AggregateRecipe("viewer-catalyst-test",
                new ResourceLocation("aeallpattern", "viewer_catalyst_test"),
                AggregatePatternKind.PROCESSING, List.of(tool, iron),
                List.of(marked, AggregateInputSlot.exact(iron)), List.of(gold), 1);
        var disabled = AggregatePatternExpander.expandRecipe(recipe, AggregatePatternOptions.fromFlags(0),
                helper.getLevel(), "viewer-off");
        var unmarked = new AggregateRecipe(recipe.patternId(), recipe.recipeId(), recipe.kind(),
                recipe.inputs(), List.of(ordinary, AggregateInputSlot.exact(iron)), recipe.outputs(), 1);
        helper.assertTrue(!AggregatePatternLibrary.contentHash(List.of(recipe))
                .equals(AggregatePatternLibrary.contentHash(List.of(unmarked))),
                "changed viewer evidence did not invalidate the library hash");
        helper.assertTrue(disabled.getInputs().length == 2, "disabled toggle removed a viewer catalyst");
        var enabled = AggregatePatternExpander.expandRecipe(recipe, AggregatePatternOptions.fromFlags(16),
                helper.getLevel(), "viewer-on");
        helper.assertTrue(enabled.getInputs().length == 1
                && enabled.getInputs()[0].isValid(iron.what(), helper.getLevel()), "viewer catalyst was not removed");
        helper.assertTrue(java.util.Arrays.asList(enabled.getOutputs()).equals(List.of(gold)), "catalyst removal changed products");
        var onlyTool = new AggregateRecipe("viewer-only-tool", recipe.recipeId(), AggregatePatternKind.PROCESSING,
                List.of(tool), List.of(marked), List.of(gold), 1);
        helper.assertTrue(AggregatePatternExpander.expandRecipe(onlyTool, AggregatePatternOptions.fromFlags(16),
                helper.getLevel(), "viewer-only") == null, "catalyst-only pattern became free production");
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, helper.getLevel().registryAccess());
        var json = AggregateInputSlot.CODEC.encodeStart(ops, marked).result().orElseThrow();
        helper.assertTrue(AggregateInputSlot.CODEC.parse(ops, json).result().orElseThrow().viewerCatalyst(),
                "codec lost viewer evidence");
        json.getAsJsonObject().remove("viewer_catalyst");
        helper.assertTrue(!AggregateInputSlot.CODEC.parse(ops, json).result().orElseThrow().viewerCatalyst(),
                "old catalog inferred viewer evidence");
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            AggregateInputSlot.STREAM_CODEC.encode(buffer, marked);
            helper.assertTrue(AggregateInputSlot.STREAM_CODEC.decode(buffer).equals(marked) && buffer.readableBytes() == 0,
                    "network codec lost viewer evidence");
        } finally { buffer.release(); }
        try {
            Class<?> pageType = Class.forName(AggregatePatternLibrary.class.getName() + "$Page");
            var constructor = pageType.getDeclaredConstructor(List.class);
            constructor.setAccessible(true);
            Object page = constructor.newInstance(List.of(recipe));
            var save = pageType.getDeclaredMethod("save", net.minecraft.nbt.CompoundTag.class);
            save.setAccessible(true);
            var data = (net.minecraft.nbt.CompoundTag) save.invoke(page, new net.minecraft.nbt.CompoundTag());
            var load = pageType.getDeclaredMethod("load", net.minecraft.nbt.CompoundTag.class);
            load.setAccessible(true);
            Object loaded = load.invoke(null, data);
            var recipes = pageType.getDeclaredMethod("recipes");
            recipes.setAccessible(true);
            helper.assertTrue(((List<?>) recipes.invoke(loaded)).equals(List.of(recipe)),
                    "saved library page lost viewer evidence");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("viewer catalyst page roundtrip failed", error);
        }
        helper.succeed();
    }

    /** A tag names items only, so a slot that was saved with one must not lose what its item carries. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aTagKeepsTheDataOfAnInput(GameTestHelper helper) {
        AEItemKey poisoned = Objects.requireNonNull(AEItemKey.of(
                PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW), Potions.POISON)));
        AggregateInputSlot arrows = new AggregateInputSlot(List.of(new GenericStack(poisoned, 3)),
                Optional.of(new ResourceLocation("minecraft", "arrows")));
        AggregateRecipe recipe = new AggregateRecipe("tag-and-data",
                new ResourceLocation("aeallpattern", "tag_and_data"), AggregatePatternKind.PROCESSING,
                List.of(arrows.primary()), List.of(arrows), List.of(stack(Items.IRON_INGOT, 1)), 1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(), new ResourceLocation("aeallpattern", "tag_and_data"),
                "block.aeallpattern.tag_and_data", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        GenericStack input = AggregatePatternExpander.expand(aggregate, helper.getLevel()).get(0)
                .getInputs()[0].getPossibleInputs()[0];
        assertValueEqual(helper, input.what(), poisoned, "the published pattern asks for another item than the recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateDecoderIgnoresEmptyMolecularAssemblerSlot(GameTestHelper helper) {
        new AggregatePatternDecoder().decodePattern((AEItemKey) null, helper.getLevel());
        helper.assertTrue(
                true,
                "aggregate decoder did not ignore an empty AE pattern key");
        helper.assertTrue(
                PatternDetailsHelper.decodePattern(ItemStack.EMPTY, helper.getLevel()) == null,
                "AE pattern decoding did not safely ignore an empty molecular assembler slot");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void appliedMekanisticsConvertsJeiChemicalToAeKey(GameTestHelper helper) {
        if (!ModList.get().isLoaded("appmek") || !ModList.get().isLoaded("jei")) {
            helper.succeed();
            return;
        }
        try {
            // AE2 15 owns the JEI converter registry. GameTest has no client JEI
            // lifecycle, so invoke AppMek's registration callback explicitly.
            Class<?> pluginClass = Class.forName("me.ramidzkh.mekae2.integration.jei.AMJEIPlugin");
            Object plugin = pluginClass.getConstructor().newInstance();
            pluginClass.getMethod("onRuntimeAvailable", mezz.jei.api.runtime.IJeiRuntime.class)
                    .invoke(plugin, new Object[]{null});
            Class<?> convertersClass = Class.forName(
                    "appeng.api.integrations.jei.IngredientConverters");
            List<?> converters = (List<?>) convertersClass.getMethod("getConverters").invoke(null);
            Object converter = converters.stream()
                    .filter(candidate -> candidate.getClass().getName().equals(
                            "me.ramidzkh.mekae2.integration.jei.ChemicalIngredientConverter"))
                    .findFirst().orElseThrow();

            Class<?> mekanismApi = Class.forName("mekanism.api.MekanismAPI");
            Object gases = mekanismApi.getMethod("gasRegistry").invoke(null);
            Object oxygen = gases.getClass().getMethod("getValue", ResourceLocation.class)
                    .invoke(gases, new ResourceLocation("mekanism", "oxygen"));
            Class<?> gasProviderClass = Class.forName("mekanism.api.providers.IGasProvider");
            Class<?> chemicalStackClass = Class.forName("mekanism.api.chemical.ChemicalStack");
            Object oxygenStack = Class.forName("mekanism.api.chemical.gas.GasStack")
                    .getConstructor(gasProviderClass, long.class).newInstance(oxygen, 1_000L);
            Class<?> converterApi = Class.forName(
                    "appeng.api.integrations.jei.IngredientConverter");
            GenericStack converted = (GenericStack) converterApi
                    .getMethod("getStackFromIngredient", Object.class).invoke(converter, oxygenStack);

            helper.assertTrue(converted != null, "AppMek chemical converter returned no AE stack");
            if (converted != null) {
                assertValueEqual(helper, converted.what().getType().getId().toString(), "appmek:chemical",
                        "Mekanism chemical was not converted to AppMek's AE key type");
                helper.assertFalse(io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.TianshuFastPlanningPolicy
                                .supportsOutput(converted.what()),
                        "Tianshu fast planner claimed a chemical output instead of leaving it to AE2");
            }
            helper.assertTrue(io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.TianshuFastPlanningPolicy
                            .supportsOutput(AEItemKey.of(Items.IRON_INGOT)),
                    "Tianshu fast planner rejected an ordinary item output");
            if (converted != null) {
                assertValueEqual(helper, converted.amount(), 1_000L,
                        "Mekanism chemical amount changed during JEI conversion");
            }
            ItemStack encoded = appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(
                    new GenericStack[]{converted},
                    new GenericStack[]{new GenericStack(AEFluidKey.of(Fluids.WATER), 1_000L)});
            var decoded = appeng.api.crafting.PatternDetailsHelper.decodePattern(encoded, helper.getLevel());
            helper.assertTrue(decoded != null,
                    "AE2 rejected a processing pattern containing Chemical and fluid keys");
            helper.assertTrue(java.util.Arrays.stream(decoded.getInputs()).anyMatch(input ->
                            java.util.Arrays.stream(input.getPossibleInputs())
                            .anyMatch(candidate -> candidate.what().equals(converted.what())
                                    && candidate.amount() * input.getMultiplier() == converted.amount())),
                    "AE2 processing pattern lost its Chemical input");

            GenericStack water = new GenericStack(AEFluidKey.of(Fluids.WATER), 1_000L);
            GenericStack iron = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)));
            GenericStack gold = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)));
            AggregateRecipe filteredRecipe = new AggregateRecipe(
                    "fluid-chemical-filter-test",
                    new ResourceLocation("aeallpattern", "fluid_chemical_filter_test"),
                    AggregatePatternKind.PROCESSING,
                    List.of(converted, water, iron),
                    List.of(
                            AggregateInputSlot.exact(converted),
                            AggregateInputSlot.exact(water),
                            AggregateInputSlot.exact(iron)),
                    List.of(converted, water, gold),
                    1);
            AggregateRecipe noInputs = new AggregateRecipe(
                    "fluid-filter-empty-input-test",
                    new ResourceLocation("aeallpattern", "fluid_filter_empty_input_test"),
                    AggregatePatternKind.PROCESSING,
                    List.of(water),
                    List.of(AggregateInputSlot.exact(water)),
                    List.of(gold),
                    1);
            AggregateRecipe noOutputs = new AggregateRecipe(
                    "chemical-filter-empty-output-test",
                    new ResourceLocation("aeallpattern", "chemical_filter_empty_output_test"),
                    AggregatePatternKind.PROCESSING,
                    List.of(iron),
                    List.of(AggregateInputSlot.exact(iron)),
                    List.of(converted),
                    1);
            AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                    helper.getLevel().getServer(),
                    new ResourceLocation("aeallpattern", "fluid_chemical_filter_test"),
                    "block.aeallpattern.fluid_chemical_filter_test",
                    List.of(filteredRecipe, noInputs, noOutputs));
            ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
            ModDataComponents.setAggregatePattern(aggregate, ref);
            ModDataComponents.setAggregatePatternOptions(aggregate, new AggregatePatternOptions(
                            false, false, true, true, false, false, true,
                            true, true, true, true, false));

            List<IPatternDetails> expanded = AggregatePatternExpander.expand(aggregate, helper.getLevel());
            assertValueEqual(helper, expanded.size(), 1,
                    "a recipe left without inputs or outputs was published");
            assertValueEqual(helper, expanded.get(0).getInputs().length, 1,
                    "fluid or chemical processing input was not removed");
            helper.assertTrue(expanded.get(0).getInputs()[0]
                            .isValid(AEItemKey.of(Items.IRON_INGOT), helper.getLevel()),
                    "fluid and chemical input filtering changed the remaining item");
            assertValueEqual(helper, expanded.get(0).getOutputs().length, 1,
                    "fluid or chemical processing output was not removed");
            helper.assertTrue(expanded.get(0).getOutputs()[0].what() instanceof AEItemKey key
                            && key.getItem() == Items.GOLD_INGOT,
                    "fluid and chemical output filtering changed the remaining item");
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Applied Mekanistics JEI chemical conversion failed", error);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateLibraryPagesLargeCatalog(GameTestHelper helper) {
        List<AggregateRecipe> recipes = new ArrayList<>();
        for (int index = 0; index < AggregatePatternLibrary.PAGE_SIZE * 2 + 1; index++) {
            String id = String.format("%064x", index + 1);
            recipes.add(new AggregateRecipe(
                    id,
                    new ResourceLocation("aeallpattern", "paging_test/" + index),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.STONE)))),
                    1));
        }
        var library = AggregatePatternLibrary.get(helper.getLevel().getServer());
        AggregatePatternRef ref = library.put(
                helper.getLevel().getServer(), BuiltInRegistries.BLOCK.getKey(Blocks.BLAST_FURNACE),
                Blocks.BLAST_FURNACE.getDescriptionId(), recipes);
        var entry = library.find(ref.libraryId()).orElseThrow();
        assertValueEqual(helper, entry.pageCount(), 3, "large catalog was not split into three pages");
        assertValueEqual(helper,
                library.recipes(helper.getLevel().getServer(), ref.libraryId()).orElseThrow().size(),
                recipes.size(), "paged catalog did not reconstruct all recipes");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateLibraryStoresOneLogicalCatalog(GameTestHelper helper) {
        List<AggregateRecipe> recipes = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            String id = String.format("%064x", index + 1);
            recipes.add(new AggregateRecipe(
                    id,
                    new ResourceLocation("aeallpattern", "batch_test/" + index),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.STONE)))),
                    1));
        }
        var library = AggregatePatternLibrary.get(helper.getLevel().getServer());
        AggregatePatternRef ref = library.put(
                helper.getLevel().getServer(), BuiltInRegistries.BLOCK.getKey(Blocks.SMOKER),
                Blocks.SMOKER.getDescriptionId(), recipes);
        var entry = library.find(ref.libraryId()).orElseThrow();
        assertValueEqual(helper, entry.recipeCount(), recipes.size(),
                "single aggregate did not retain the complete catalog");
        assertValueEqual(helper, entry.batchIndex(), 0, "single aggregate has a numbered-part index");
        assertValueEqual(helper, entry.batchCount(), 1, "single aggregate was split into multiple items");
        assertValueEqual(helper, entry.totalRecipeCount(), recipes.size(),
                "single aggregate has the wrong total recipe count");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateLibraryRefreshPreservesReferenceAcrossAddAndDelete(GameTestHelper helper) {
        List<AggregateRecipe> original = List.of(
                libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                libraryRefreshRecipe("delete-b", Items.GOLD_INGOT),
                libraryRefreshRecipe("keep-c", Items.COPPER_INGOT));
        List<AggregateRecipe> refreshed = List.of(
                libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                libraryRefreshRecipe("keep-c", Items.COPPER_INGOT),
                libraryRefreshRecipe("add-d", Items.DIAMOND));
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        var catalyst = BuiltInRegistries.BLOCK.getKey(Blocks.CARTOGRAPHY_TABLE);
        AggregatePatternRef ref = library.put(
                server, catalyst, Blocks.CARTOGRAPHY_TABLE.getDescriptionId(), original);

        AggregatePatternRef refreshedRef = library.replace(
                server, ref.libraryId(), catalyst,
                Blocks.CARTOGRAPHY_TABLE.getDescriptionId(), refreshed);

        assertValueEqual(helper, refreshedRef.libraryId(), ref.libraryId(),
                "catalog refresh changed the UUID stored by physical pattern items");
        assertValueEqual(helper,
                library.recipes(server, ref.libraryId()).orElseThrow().stream()
                        .map(AggregateRecipe::patternId).toList(),
                List.of("keep-a", "keep-c", "add-d"),
                "catalog refresh did not atomically apply additions and deletions");
        assertValueEqual(helper, library.find(ref.libraryId()).orElseThrow().batchCount(), 1,
                "refreshed catalog was split into physical parts");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateLibraryRefreshSupportsAllRecipesDeleted(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        var catalyst = BuiltInRegistries.BLOCK.getKey(Blocks.FLETCHING_TABLE);
        AggregatePatternRef ref = library.put(
                server, catalyst, Blocks.FLETCHING_TABLE.getDescriptionId(),
                List.of(libraryRefreshRecipe("delete-only", Items.FLINT)));

        library.replace(server, ref.libraryId(), catalyst,
                Blocks.FLETCHING_TABLE.getDescriptionId(), List.of());

        helper.assertTrue(library.recipes(server, ref.libraryId()).orElseThrow().isEmpty(),
                "deleting every recipe did not leave an empty, valid aggregate catalog");
        var entry = library.find(ref.libraryId()).orElseThrow();
        assertValueEqual(helper, entry.recipeCount(), 0, "empty refreshed catalog retained an old count");
        assertValueEqual(helper, entry.pageCount(), 0, "empty refreshed catalog retained data pages");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void catalogRefreshReconcilesDisabledIdsOnPhysicalPattern(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        var catalyst = BuiltInRegistries.BLOCK.getKey(Blocks.LOOM);
        AggregatePatternRef ref = library.put(
                server, catalyst, Blocks.LOOM.getDescriptionId(), List.of(
                        libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                        libraryRefreshRecipe("delete-b", Items.GOLD_INGOT),
                        libraryRefreshRecipe("keep-c", Items.COPPER_INGOT)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(false, List.of("delete-b", "already-deleted")));

        library.replace(server, ref.libraryId(), catalyst, Blocks.LOOM.getDescriptionId(), List.of(
                libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                libraryRefreshRecipe("keep-c", Items.COPPER_INGOT),
                libraryRefreshRecipe("add-d", Items.DIAMOND)));
        AggregatePatternExpander.clearCaches();

        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 3,
                "new recipes did not inherit the selected-majority policy");
        helper.assertFalse(ModDataComponents.hasAggregatePatternSelection(aggregate),
                "deleted recipe ids were not removed from the physical aggregate item");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void catalogRefreshPreservesEnabledOnlySelectionOnPhysicalPattern(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        var catalyst = BuiltInRegistries.BLOCK.getKey(Blocks.STONECUTTER);
        AggregatePatternRef ref = library.put(
                server, catalyst, Blocks.STONECUTTER.getDescriptionId(), List.of(
                        libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                        libraryRefreshRecipe("delete-b", Items.GOLD_INGOT),
                        libraryRefreshRecipe("keep-c", Items.COPPER_INGOT)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(true, List.of("keep-a", "already-deleted")));

        library.replace(server, ref.libraryId(), catalyst, Blocks.STONECUTTER.getDescriptionId(), List.of(
                libraryRefreshRecipe("keep-a", Items.IRON_INGOT),
                libraryRefreshRecipe("keep-c", Items.COPPER_INGOT),
                libraryRefreshRecipe("add-d", Items.DIAMOND)));
        AggregatePatternExpander.clearCaches();

        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 1,
                "new recipes unexpectedly became selected for an enabled-only aggregate");
        // Expansion migrates the legacy selection against the refreshed catalog; older versions still read it.
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                new AggregatePatternSelection(true, List.of("keep-a")),
                "the old selection key does not match the refreshed catalog");
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of("keep-a", true))
                        && stored.manualState("keep-c") == ManualState.FORCED_OFF
                        && stored.manualState("add-d") == ManualState.FORCED_OFF
                        && stored.baselineOff().size() == 2,
                "physical aggregate did not persist the enabled-only selection as manual states: " + stored);
        helper.succeed();
    }

    /** KubeJS numbers recipes of one product anew on every load; a pin has to follow its recipe. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void catalogRefreshKeepsManualStatesOfRenumberedRecipes(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        ResourceLocation catalyst = new ResourceLocation("aeallpattern", "renumbered_machine");
        String machine = "block.aeallpattern.renumbered_machine";
        AggregatePatternRef ref = library.put(server, catalyst, machine, List.of(
                scannedRecipe("scan-1-raw", "kjs/ingot", Items.RAW_IRON, 1),
                scannedRecipe("scan-1-nugget", "kjs/ingot_2", Items.IRON_NUGGET, 1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternRules(aggregate,
                AggregatePatternRules.EMPTY.withManual("scan-1-raw", ManualState.FORCED_OFF));
        String hash = library.find(ref.libraryId()).orElseThrow().contentHash();

        library.replace(server, ref.libraryId(), catalyst, machine, List.of(
                scannedRecipe("scan-2-nugget", "kjs/ingot", Items.IRON_NUGGET, 1),
                scannedRecipe("scan-2-raw", "kjs/ingot_2", Items.RAW_IRON, 1)));
        AggregatePatternExpander.clearCaches();

        assertValueEqual(helper, firstInputs(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of(Items.IRON_NUGGET),
                "a refresh with new recipe numbers changed what the player had switched off");
        assertValueEqual(helper,
                library.recipes(server, ref.libraryId()).orElseThrow().stream()
                        .map(recipe -> recipe.recipeId().getPath()).toList(),
                List.of("kjs/ingot", "kjs/ingot_2"),
                "the catalog kept outdated recipe numbers, which AE2 uses to look recipes up");
        helper.assertFalse(hash.equals(library.find(ref.libraryId()).orElseThrow().contentHash()),
                "renumbered recipes did not change the content hash that expansion caches rely on");

        // Creating a second pattern for the machine replaces the shared catalog as well.
        library.put(server, catalyst, machine, List.of(
                scannedRecipe("scan-3-raw", "kjs/ingot", Items.RAW_IRON, 1),
                scannedRecipe("scan-3-nugget", "kjs/ingot_2", Items.IRON_NUGGET, 1)));
        AggregatePatternExpander.clearCaches();
        assertValueEqual(helper, firstInputs(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of(Items.IRON_NUGGET),
                "creating another pattern for the machine changed what the player had switched off");
        helper.succeed();
    }

    /**
     * A refresh keeps pattern ids while recipe contents may change, so an expansion that is still
     * running for the old catalog must not feed the per-recipe cache the new catalog reads.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void catalogRefreshDropsRunningExpansionOfOldCatalog(GameTestHelper helper) {
        assertRefreshDropsRunningExpansion(helper, "outdated_job_machine", "old-", "new-", false);
    }

    /** A rescan that keeps every id leaves the content hash, and so the cache key, as it was. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void catalogRefreshDropsRunningExpansionWithTheSameIds(GameTestHelper helper) {
        assertRefreshDropsRunningExpansion(helper, "same_id_job_machine", "same-", "same-", true);
    }

    private static void assertRefreshDropsRunningExpansion(
            GameTestHelper helper, String machineName, String oldIdPrefix, String newIdPrefix, boolean sameHash) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        ResourceLocation catalyst = new ResourceLocation("aeallpattern", machineName);
        String machine = "block.aeallpattern." + machineName;
        List<AggregateRecipe> old = new ArrayList<>();
        List<AggregateRecipe> changed = new ArrayList<>();
        for (int index = 0; index < 40; index++) {
            old.add(scannedRecipe(oldIdPrefix + index, machineName + "/" + index, Items.RAW_IRON, 1 + index));
            changed.add(scannedRecipe(newIdPrefix + index, machineName + "/" + index, Items.RAW_GOLD, 1 + index));
        }
        AggregatePatternRef ref = library.put(server, catalyst, machine, old);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        String oldHash = library.find(ref.libraryId()).orElseThrow().contentHash();

        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] retryRequested = {false};
            AggregatePatternExpander.expandScheduled(aggregate, helper.getLevel(), () -> retryRequested[0] = true);
            library.replace(server, ref.libraryId(), catalyst, machine, changed);
            String newHash = library.find(ref.libraryId()).orElseThrow().contentHash();
            assertValueEqual(helper, newHash.equals(oldHash), sameHash,
                    "the catalogs do not have the content hashes this test is about");
            AggregatePatternExpander.clearCaches();
            AggregatePatternExpander.expandScheduled(aggregate, helper.getLevel(), () -> { });
            for (int tick = 0; tick < 200; tick++) {
                AggregatePatternExpander.tickServer(server);
            }
            AggregatePatternExpander.ScheduledExpansion done =
                    AggregatePatternExpander.expandScheduledWithStatus(aggregate, helper.getLevel(), null);
            helper.assertTrue(done.complete(), "the refreshed catalog did not finish expanding");
            assertValueEqual(helper, new HashSet<>(firstInputs(done.children())), Set.of(Items.RAW_GOLD),
                    "the refreshed catalog published recipes of the old one");
            helper.assertTrue(retryRequested[0], "the provider waiting for the old expansion was not called back");
        } finally {
            AggregatePatternExpander.clearServerState(server);
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    /** One scan result: {@code patternId} is what this scan computed, the content tells recipes apart. */
    private static AggregateRecipe scannedRecipe(
            String patternId, String recipePath, net.minecraft.world.item.Item input, int inputCount) {
        return new AggregateRecipe(patternId, new ResourceLocation("aeallpattern", recipePath),
                List.of(stack(input, inputCount)), List.of(stack(Items.IRON_INGOT, 1)), 1);
    }

    private static List<net.minecraft.world.item.Item> firstInputs(List<IPatternDetails> children) {
        return children.stream()
                .map(child -> ((AEItemKey) child.getInputs()[0].getPossibleInputs()[0].what()).getItem())
                .toList();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void rulesStoreMigratesOldSelectionOnce(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var catalyst = BuiltInRegistries.BLOCK.getKey(Blocks.SMOKER);
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, catalyst, Blocks.SMOKER.getDescriptionId(), List.of(
                        libraryRefreshRecipe("a", Items.IRON_INGOT),
                        libraryRefreshRecipe("b", Items.GOLD_INGOT),
                        libraryRefreshRecipe("c", Items.COPPER_INGOT)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(true, List.of("a")));
        List<String> ids = List.of("a", "b", "c");

        AggregatePatternRules first = AggregatePatternRulesStore.load(aggregate, ids);
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                new AggregatePatternSelection(true, List.of("a")), "the migration changed the old selection key");
        helper.assertTrue(ModDataComponents.getAggregatePatternRules(aggregate) != null, "new rules key missing");
        helper.assertTrue(first.manualState("b") == ManualState.FORCED_OFF, "b was not migrated to forced off");
        helper.assertTrue(first.manualState("a") == ManualState.FORCED_ON, "a was not migrated to forced on");
        net.minecraft.nbt.CompoundTag before = aggregate.getTag().copy();

        AggregatePatternRules second = AggregatePatternRulesStore.load(aggregate, ids);
        helper.assertTrue(second.equals(first), "second load returned a different value");
        helper.assertTrue(aggregate.getTag().equals(before), "second load rewrote the stack tag");

        // The menu of an older version, put back in the meantime, switched b on.
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(false, List.of("c")));
        AggregatePatternRules third = AggregatePatternRulesStore.load(aggregate, ids);
        assertValueEqual(helper, ids.stream().map(third::manualState).toList(),
                List.of(ManualState.FORCED_ON, ManualState.FOLLOW, ManualState.FORCED_OFF),
                "the change of an older version was not taken over");
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                new AggregatePatternSelection(false, List.of("c")), "the old selection key does not match the rules");

        // Without the hash nothing tells a change from a leftover, so the stored rules win.
        ModDataComponents.clearAggregatePatternSelectionHash(aggregate);
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(false, List.of("b")));
        assertValueEqual(helper, AggregatePatternRulesStore.load(aggregate, ids), third,
                "an old selection key without a hash overrode the stored rules");
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                new AggregatePatternSelection(false, List.of("c")), "the leftover old selection key was kept");

        ItemStack untouched = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(untouched, ref);
        helper.assertTrue(AggregatePatternRulesStore.load(untouched, ids).isEmpty(), "plain stack did not load as empty");
        helper.assertFalse(ModDataComponents.hasAggregatePatternRules(untouched), "empty rules were stored");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void undecodableRulesAreLeftUntouched(GameTestHelper helper) {
        ItemStack aggregate = rulesAggregate(helper, "rules_undecodable_machine", List.of(
                libraryRefreshRecipe("a", Items.IRON_INGOT),
                libraryRefreshRecipe("b", Items.GOLD_INGOT)));
        ModDataComponents.setAggregatePatternRules(aggregate,
                AggregatePatternRules.EMPTY.withManual("a", ManualState.FORCED_OFF));
        // A blank id is rejected by the decoder.
        var blankIds = new net.minecraft.nbt.ListTag();
        blankIds.add(net.minecraft.nbt.StringTag.valueOf(" "));
        aggregate.getTag().getCompound("aeallpattern").getCompound("aggregate_pattern_rules")
                .put("forced_off", blankIds);
        net.minecraft.nbt.CompoundTag before = aggregate.getTag().copy();

        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 2,
                "undecodable rules were not treated as empty");
        assertValueEqual(helper, aggregate.getTag(), before, "undecodable rules were rewritten or cleared");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void rulesSyncUnlocksRuleRowButtons(GameTestHelper helper) {
        ItemStack aggregate = rulesAggregate(helper, "rules_pending_machine",
                List.of(libraryRefreshRecipe("a", Items.IRON_INGOT)));
        var menu = filterSelectionMenu(filterMenuPlayer(helper, aggregate), aggregate, helper);
        helper.assertFalse(menu.isRuleEditPending(), "a new menu blocks rule edits");
        menu.markRuleEditPending();
        helper.assertTrue(menu.isRuleEditPending(), "a sent rule edit did not block further edits");
        menu.setRules(List.of(), List.of());
        helper.assertFalse(menu.isRuleEditPending(), "the rules sync did not unblock rule edits");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void migratedInvertedSelectionKeepsVirtualIds(GameTestHelper helper) {
        var level = helper.getLevel();
        List<AggregateRecipe> recipes = List.of(
                libraryRefreshRecipe("a", Items.IRON_INGOT),
                libraryRefreshRecipe("b", Items.GOLD_INGOT),
                libraryRefreshRecipe("c", Items.COPPER_INGOT));
        ItemStack aggregate = rulesAggregate(helper, "rules_migrate_machine", recipes);
        AggregatePatternSelection selection = new AggregatePatternSelection(true, List.of("a"));
        ModDataComponents.setAggregatePatternSelection(aggregate, selection);

        // Virtual ids exactly as the pre-rules expander published them for this selection.
        Set<String> legacyIds = new HashSet<>();
        for (AggregateRecipe recipe : recipes) {
            if (selection.isEnabled(recipe.patternId())) {
                String prefix = "aggregate:" + recipe.patternId()
                        + ":sel=" + Integer.toUnsignedString(selection.hashCode(), 16);
                legacyIds.add(virtualId(AggregatePatternExpander.expandRecipe(
                        recipe, AggregatePatternOptions.DEFAULT, level, prefix)));
            }
        }
        AggregatePatternExpander.clearCaches();

        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, level);
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate), selection,
                "the migration changed the old selection key");
        helper.assertTrue(ModDataComponents.hasAggregatePatternRules(aggregate), "expand did not store rules");
        assertValueEqual(helper, new HashSet<>(virtualIds(children)), legacyIds,
                "migrated inverted selection changed the published virtual ids");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void migratedLargeInvertedSelectionStaysSmall(GameTestHelper helper) {
        var level = helper.getLevel();
        List<AggregateRecipe> recipes = new ArrayList<>(10_000);
        for (int index = 0; index < 10_000; index++) {
            recipes.add(libraryRefreshRecipe(String.format(
                    "synthetic_large_catalog/recipe_number_%06d/with_extra_padding", index), Items.IRON_INGOT));
        }
        ItemStack aggregate = rulesAggregate(helper, "rules_large_migrate_machine", recipes);
        List<String> enabledIds = new ArrayList<>();
        for (int index = 0; index < 10_000; index += 100) {
            enabledIds.add(recipes.get(index).patternId());
        }
        AggregatePatternSelection selection = new AggregatePatternSelection(true, enabledIds);
        ModDataComponents.setAggregatePatternSelection(aggregate, selection);

        Set<String> legacyIds = new HashSet<>();
        String suffix = ":sel=" + Integer.toUnsignedString(selection.hashCode(), 16);
        for (String id : enabledIds) {
            AggregateRecipe recipe = recipes.get(Integer.parseInt(id.substring(38, 44)));
            legacyIds.add(virtualId(AggregatePatternExpander.expandRecipe(
                    recipe, AggregatePatternOptions.DEFAULT, level, "aggregate:" + id + suffix)));
        }
        AggregatePatternExpander.clearCaches();

        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, level);
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate), selection,
                "the migration changed the old selection key");
        helper.assertTrue(ModDataComponents.hasAggregatePatternRules(aggregate), "expand did not store rules");
        assertValueEqual(helper, new HashSet<>(virtualIds(children)), legacyIds,
                "migrated large inverted selection changed the published virtual ids");

        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            buffer.writeNbt(aggregate.getTag());
            int written = buffer.writerIndex();
            helper.assertTrue(written < 512 * 1024, "migrated stack tag is " + written + " bytes");
            helper.assertTrue(aggregate.getTag().equals(buffer.readNbt()), "migrated stack tag did not round-trip");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void excludeRuleRemovesMatchingChildren(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack aggregate = rulesAggregate(helper, "rules_exclude_machine", List.of(
                libraryRefreshRecipe("iron", Items.IRON_INGOT),
                libraryRefreshRecipe("certus", AEItems.CERTUS_QUARTZ_CRYSTAL.asItem()),
                libraryRefreshRecipe("gold", Items.GOLD_INGOT)));
        int original = AggregatePatternExpander.expand(aggregate, level).size();
        assertValueEqual(helper, original, 3, "aggregate without rules must publish every child");

        ModDataComponents.setAggregatePatternRules(aggregate, AggregatePatternRules.EMPTY.withRuleAdded(
                new RecipeRule("@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE)));
        List<IPatternDetails> excluded = AggregatePatternExpander.expand(aggregate, level);
        long minecraftChildren = excluded.stream()
                .filter(child -> child.getPrimaryOutput().what().getId().getNamespace().equals("minecraft"))
                .count();
        assertValueEqual(helper, minecraftChildren, 0L, "exclude rule kept a minecraft child");
        assertValueEqual(helper, excluded.size(), 1, "exclude rule removed a non-matching child");

        ModDataComponents.clearAggregatePatternRules(aggregate);
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, level).size(), original,
                "removing the rule did not restore every child");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void optionRuleChangesOnlyMatchingChild(GameTestHelper helper) {
        var level = helper.getLevel();
        List<AggregateRecipe> recipes = List.of(
                libraryRefreshRecipe("iron", Items.IRON_INGOT),
                libraryRefreshRecipe("gold", Items.GOLD_INGOT),
                libraryRefreshRecipe("copper", Items.COPPER_INGOT));
        ItemStack aggregate = rulesAggregate(helper, "rules_option_machine", recipes);
        OptionOverrides ignoreInputNbt = OptionOverrides.NONE.with(13, true);
        ModDataComponents.setAggregatePatternRules(aggregate, AggregatePatternRules.EMPTY.withRuleAdded(
                new RecipeRule("=gold_ingot", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS, ignoreInputNbt)));

        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, level);
        assertValueEqual(helper, children.size(), 3, "option rule changed the published child count");
        AggregatePatternOptions base = AggregatePatternOptions.DEFAULT;
        for (int index = 0; index < recipes.size(); index++) {
            AggregateRecipe recipe = recipes.get(index);
            String published = virtualId(children.get(index));
            // Same pattern-wide prefix, pattern-wide options: what the child would be without the rule.
            String prefix = published.substring(0, published.indexOf(":options="));
            helper.assertTrue(prefix.contains(":rules="), "rules did not mark the virtual id prefix: " + published);
            String withBaseOptions = virtualId(AggregatePatternExpander.expandRecipe(recipe, base, level, prefix));
            if (recipe.patternId().equals("gold")) {
                helper.assertFalse(published.equals(withBaseOptions), "matching child kept the pattern-wide options");
                helper.assertTrue(published.contains(":options=" + ignoreInputNbt.applyTo(base).flags()),
                        "matching child did not use the rule's options: " + published);
            } else {
                assertValueEqual(helper, published, withBaseOptions, "non-matching child changed its options");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void ruleChangeRepublishes(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack aggregate = rulesAggregate(helper, "rules_republish_machine", List.of(
                libraryRefreshRecipe("iron", Items.IRON_INGOT),
                libraryRefreshRecipe("gold", Items.GOLD_INGOT)));
        List<IPatternDetails> before = AggregatePatternExpander.expand(aggregate, level);

        ModDataComponents.setAggregatePatternRules(aggregate, AggregatePatternRules.EMPTY.withRuleAdded(new RecipeRule(
                "@nosuchmod", AggregateSearchMode.OUTPUTS, RuleAction.SET_OPTIONS, OptionOverrides.NONE.with(13, true))));
        List<IPatternDetails> after = AggregatePatternExpander.expand(aggregate, level);
        helper.assertFalse(after == before, "adding a rule returned the cached expansion");
        List<String> beforeIds = virtualIds(before);
        for (String id : virtualIds(after)) {
            helper.assertFalse(beforeIds.contains(id), "virtual id did not change after adding a rule: " + id);
        }
        helper.assertTrue(AggregatePatternExpander.expand(aggregate, level) == after,
                "unchanged rules did not reuse the cached expansion");

        ModDataComponents.clearAggregatePatternRules(aggregate);
        assertValueEqual(helper, virtualIds(AggregatePatternExpander.expand(aggregate, level)), beforeIds,
                "removing the rule did not restore the original virtual ids");
        helper.succeed();
    }

    private static ItemStack rulesAggregate(GameTestHelper helper, String machine, List<AggregateRecipe> recipes) {
        var server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", machine), "block.aeallpattern." + machine, recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        return aggregate;
    }

    private static String virtualId(IPatternDetails details) {
        return ModDataComponents.getVirtualPatternId(details.getDefinition().toStack());
    }

    private static List<String> virtualIds(List<IPatternDetails> children) {
        return children.stream().map(CoreGameTests::virtualId).toList();
    }

    private static AggregateRecipe libraryRefreshRecipe(String patternId, net.minecraft.world.item.Item output) {
        return new AggregateRecipe(
                patternId,
                new ResourceLocation("aeallpattern", "refresh_test/" + patternId),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(output)))),
                1);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateUnifiedSearchMatchesInputsAndOutputsWithoutDuplicates(GameTestHelper helper) {
        AggregateRecipe iron = new AggregateRecipe(
                "search-iron",
                new ResourceLocation("aeallpattern", "search/iron"),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                1);
        AggregateRecipe same = new AggregateRecipe(
                "search-same",
                new ResourceLocation("aeallpattern", "search/same"),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                1);

        assertValueEqual(helper,
                AggregatePatternSearch.filterAny(List.of(iron, same), "=minecraft:raw_iron", 10)
                        .get(0).patternId(),
                "search-iron", "unified search did not match a pattern input");
        assertValueEqual(helper,
                AggregatePatternSearch.filterAny(List.of(iron, same), "=minecraft:iron_ingot", 10)
                        .get(0).patternId(),
                "search-iron", "unified search did not match a pattern output");
        assertValueEqual(helper,
                AggregatePatternSearch.filterAny(List.of(iron, same), "=minecraft:cobblestone", 10).size(),
                1, "unified search duplicated a recipe that matched both sides");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateSearchTagWildcardMatchesFamily(GameTestHelper helper) {
        AEItemKey iron = AEItemKey.of(Items.IRON_INGOT); // in forge:ingots/iron
        assertValueEqual(helper, AggregatePatternSearch.matchesStack(iron, "$*/iron"), true,
                "$*/iron did not match the forge:ingots/iron family");
        assertValueEqual(helper, AggregatePatternSearch.matchesStack(iron, "$*/iro"), false,
                "$*/iro must be anchored at the end");
        assertValueEqual(helper, AggregatePatternSearch.matchesStack(iron, "$ingots/ir"), true,
                "tag token without * must keep substring semantics");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateSearchScopeSurvivesNetworkRoundTrip(GameTestHelper helper) {
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            for (AggregateSearchMode mode : AggregateSearchMode.values()) {
                var request = new AggregateSearchPayload(UUID.randomUUID(), "=minecraft:iron_ingot", mode, 1);
                AggregateSearchPayload.STREAM_CODEC.encode(buffer, request);
                helper.assertTrue(AggregateSearchPayload.STREAM_CODEC.decode(buffer).equals(request)
                                && buffer.readableBytes() == 0,
                        "search scope or page changed during network transport: " + mode);
                buffer.clear();
            }
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aggregateSearchScopeControlsPagingAndBulkSelection(GameTestHelper helper) {
        int pageSize = AggregatePatternSelectionMenu.uiPageSize();
        var rawIron = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)));
        var iron = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)));
        var ironBlock = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_BLOCK)));
        List<AggregateRecipe> recipes = new ArrayList<>(pageSize + 4);
        for (int index = 0; index <= pageSize; index++) {
            recipes.add(new AggregateRecipe("scope-output-" + index,
                    new ResourceLocation("aeallpattern", "search_scope/output_" + index),
                    List.of(rawIron), List.of(iron), 1));
        }
        recipes.add(new AggregateRecipe("scope-input-only",
                new ResourceLocation("aeallpattern", "search_scope/input"),
                List.of(iron), List.of(ironBlock), 1));
        recipes.add(new AggregateRecipe("scope-both",
                new ResourceLocation("aeallpattern", "search_scope/both"),
                List.of(iron), List.of(iron), 1));
        recipes.add(libraryRefreshRecipe("scope-unrelated", Items.GOLD_INGOT));
        var server = helper.getLevel().getServer();
        var ref = AggregatePatternLibrary.get(server).put(server,
                new ResourceLocation("aeallpattern", "search_scope_machine"),
                "block.aeallpattern.search_scope_machine", recipes);
        var aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "aap-search-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, aggregate);
        // Every recipe touched below starts forced off, so the reset scope is visible per recipe.
        Map<String, Boolean> forcedOff = new LinkedHashMap<>();
        for (String id : List.of("scope-output-0", "scope-output-" + pageSize, "scope-input-only",
                "scope-both", "scope-unrelated")) {
            forcedOff.put(id, false);
        }
        AggregatePatternRules stored = new AggregatePatternRules(List.of(), forcedOff, Map.of());
        ModDataComponents.setAggregatePatternRules(aggregate, stored);
        var menu = new AggregatePatternSelectionMenu(1, player.getInventory(), InteractionHand.MAIN_HAND,
                AggregatePatternSelectionMenu.entriesFromRecipes(recipes), stored);
        String query = "=minecraft:iron_ingot";

        menu.applySearch(player, query, AggregateSearchMode.OUTPUTS, 1, UUID.randomUUID());
        assertValueEqual(helper, menu.totalRecipeCount(), pageSize + 2,
                "output search included an input-only or unrelated recipe");
        assertValueEqual(helper, menu.entries().size(), 2, "output search did not filter before paging");
        helper.assertTrue(menu.entries().stream().map(AggregatePatternSelectionMenu.Entry::patternId).toList()
                        .equals(List.of("scope-output-" + pageSize, "scope-both")),
                "second output page contained the wrong recipes");
        helper.assertTrue(menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL),
                "output search rejected the manual reset");
        var rules = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(rules != null && rules.manual().keySet().equals(Set.of("scope-input-only", "scope-unrelated")),
                "output reset missed another page or changed recipes outside its scope: " + rules);

        menu.applySearch(player, query, AggregateSearchMode.INPUTS, 0, UUID.randomUUID());
        assertValueEqual(helper, menu.totalRecipeCount(), 2, "input search included output-only recipes");
        helper.assertTrue(menu.selectedCount() == 1, "input search counted published recipes from the old scope");
        helper.assertTrue(menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL),
                "input search rejected the manual reset");
        rules = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(rules != null && rules.manual().keySet().equals(Set.of("scope-unrelated")),
                "input reset changed recipes outside its scope: " + rules);

        menu.applySearch(player, query, AggregateSearchMode.ALL, 1, UUID.randomUUID());
        assertValueEqual(helper, menu.totalRecipeCount(), pageSize + 3,
                "all-scope search lost a side or duplicated a recipe matching both sides");

        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        assertValueEqual(helper, menu.totalRecipeCount(), recipes.size(), "clearing search did not restore the catalog");
        helper.assertTrue(menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL)
                        && !ModDataComponents.hasAggregatePatternRules(aggregate),
                "clearing search did not reset the manual states of the whole catalog");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aggregateSelectionUsesBoundedUiPages(GameTestHelper helper) {
        int pageSize = AggregatePatternSelectionMenu.uiPageSize();
        List<AggregateRecipe> recipes = new ArrayList<>(pageSize + 1);
        GenericStack input = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)));
        GenericStack output = Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.STONE)));
        for (int index = 0; index <= pageSize; index++) {
            recipes.add(new AggregateRecipe(
                    "page-" + index,
                    new ResourceLocation("aeallpattern", "page/" + index),
                    List.of(input),
                    List.of(output),
                    1));
        }

        assertValueEqual(helper, AggregatePatternSelectionMenu.pageCount(recipes.size()), 2,
                "one entry beyond the UI page size did not create a second page");
        assertValueEqual(helper, AggregatePatternSelectionMenu.entriesFromRecipes(recipes, 0).size(), pageSize,
                "the first UI page did not contain the configured 1024-entry default");
        assertValueEqual(helper, AggregatePatternSelectionMenu.entriesFromRecipes(recipes, 1).size(), 1,
                "the final UI page did not contain the remaining entry");
        assertValueEqual(helper,
                AggregatePatternSelectionMenu.entriesFromRecipes(recipes, 1).get(0).patternId(),
                "page-" + pageSize,
                "the second UI page started at the wrong recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void furnaceTransferIgnoresWrongClickedFace(GameTestHelper helper) {
        BlockPos relativePos = new BlockPos(0, 1, 0);
        helper.setBlock(relativePos, Blocks.FURNACE);
        FurnaceBlockEntity furnace = Objects.requireNonNull(blockEntity(helper, relativePos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), furnace).orElseThrow();
        BindingRecord binding = new BindingRecord(
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 0))),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(relativePos)),
                Direction.NORTH,
                "anchor",
                "target",
                adapter.id().toString(),
                adapter.schemaVersion(),
                helper.getLevel().getGameTime(),
                helper.getLevel().getGameTime());

        helper.assertTrue(adapter.insert(helper.getLevel(), binding, new ItemStack(Items.RAW_IRON)),
                "front-face binding did not fall back to the furnace input");
        helper.assertTrue(furnace.getItem(0).is(Items.RAW_IRON), "input was not placed in slot 0");
        helper.assertTrue(furnace.getItem(1).isEmpty(), "input was incorrectly placed in the fuel slot");

        furnace.setItem(2, new ItemStack(Items.IRON_INGOT));
        ItemStack simulated = adapter.extractAnyOutput(helper.getLevel(), binding, true);
        helper.assertTrue(simulated.is(Items.IRON_INGOT), "output extraction simulation failed");
        helper.assertTrue(furnace.getItem(2).is(Items.IRON_INGOT), "simulation removed the output");
        ItemStack extracted = adapter.extractAnyOutput(helper.getLevel(), binding, false);
        helper.assertTrue(extracted.is(Items.IRON_INGOT), "output was not extracted");
        helper.assertTrue(furnace.getItem(2).isEmpty(), "committed extraction left the output behind");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void incomingBufferPersistsOwnedInput(GameTestHelper helper) {
        UUID bindingId = UUID.randomUUID();
        BindingRecord binding = new BindingRecord(
                1,
                bindingId,
                UUID.randomUUID(),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(0, 1, 0))),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 0))),
                Direction.UP,
                "anchor",
                "target",
                "minecraft:furnace",
                1,
                helper.getLevel().getGameTime(),
                helper.getLevel().getGameTime());
        IncomingBuffer original = new IncomingBuffer();
        original.enqueue(binding, "pattern", new ItemStack(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT), 200);
        var tag = new net.minecraft.nbt.CompoundTag();
        original.save(tag);

        IncomingBuffer restored = new IncomingBuffer();
        restored.load(tag);
        assertValueEqual(helper, restored.recoverableDrops().size(), 1, "buffered input count changed");
        helper.assertTrue(restored.recoverableDrops().get(0).is(Items.RAW_IRON),
                "buffered input item changed");
        assertValueEqual(helper, restored.removeBinding(bindingId).size(), 1,
                "unbind did not recover buffered input");
        helper.assertTrue(restored.recoverableDrops().isEmpty(),
                "unbind left an owned input in the queue");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void incomingBufferPersistsAllRecipeInputs(GameTestHelper helper) {
        UUID bindingId = UUID.randomUUID();
        BindingRecord binding = new BindingRecord(
                1,
                bindingId,
                UUID.randomUUID(),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(0, 1, 0))),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 0))),
                Direction.UP,
                "anchor",
                "target",
                "aeallpattern:test_multi",
                1,
                helper.getLevel().getGameTime(),
                helper.getLevel().getGameTime());
        List<ItemStack> inputs = List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.REDSTONE, 2));
        ResourceLocation recipeId = new ResourceLocation("aeallpattern:test_multi");
        RecipeSnapshot recipe = new RecipeSnapshot(
                recipeId,
                inputs,
                new ItemStack(Items.COMPASS),
                new RecipeFingerprint("aeallpattern:test_multi", recipeId.toString(), "inputs", "output", 1),
                20);
        IncomingBuffer original = new IncomingBuffer();
        original.enqueue(binding, "pattern", recipe, inputs, recipe.output(), recipe.processingTicks());
        var tag = new net.minecraft.nbt.CompoundTag();
        original.save(tag);

        IncomingBuffer restored = new IncomingBuffer();
        restored.load(tag);
        assertValueEqual(helper, restored.recoverableDrops().size(), 2, "multi-input queue lost a stack");
        List<ItemStack> recovered = restored.removeBinding(bindingId);
        assertValueEqual(helper, recovered.size(), 2, "unbind did not recover every recipe input");
        helper.assertTrue(recovered.stream().anyMatch(stack -> stack.is(Items.REDSTONE) && stack.getCount() == 2),
                "multi-input count changed during persistence");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void packagedCrafterAdapterLoadsConditionally(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "ender_crafter"));
        if (crafter.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, crafter.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine);
        helper.assertTrue(adapter.isPresent(), "PackagedExCrafting adapter was not found");
        assertValueEqual(helper, adapter.orElseThrow().id().toString(), "aeallpattern:packaged_crafting",
                "wrong packaged crafting adapter selected");
        var catalog = RecipeIndexService.catalog(helper.getLevel(), machine, adapter.orElseThrow());
        helper.assertFalse(catalog.recipes().isEmpty(), "PackagedExCrafting catalog is empty");
        RecipeSnapshot recipe = catalog.recipes().get(0);
        BindingRecord binding = bindingFor(helper, pos, adapter.orElseThrow());
        helper.assertTrue(adapter.orElseThrow().insertRecipe(
                        helper.getLevel(), binding, recipe, recipe.inputs()),
                "PackagedExCrafting machine rejected its discovered recipe");
        helper.succeed();
    }

    /** The Pattern Linker saves its queue with recipe ids, and these can change when the server restarts. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void packagedCrafterTakesQueuedRecipeUnderAnotherIdConditionally(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "ender_crafter"));
        if (crafter.isEmpty()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        for (int index = 0; index < 3; index++) {
            BlockPos pos = new BlockPos(index, 1, 0);
            helper.setBlock(pos, crafter.get());
            BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
            var adapter = MachineAdapterRegistry.find(level, machine).orElseThrow();
            BindingRecord binding = bindingFor(helper, pos, adapter);
            var recipes = RecipeIndexService.catalog(level, machine, adapter).recipes();
            RecipeSnapshot recipe = recipes.get(0);
            ResourceLocation savedId = List.of(recipes.get(1).recipeId(), new ResourceLocation("minecraft", "oak_planks"),
                    new ResourceLocation("aeallpattern", "no_such_recipe")).get(index);

            var removed = new RecipeSnapshot(savedId, recipe.inputs(), new ItemStack(Items.BEDROCK),
                    recipe.fingerprint(), recipe.processingTicks());
            helper.assertFalse(adapter.insertRecipe(level, binding, removed, removed.inputs()),
                    "a queued recipe that does not exist any more was replaced by another one");

            var queued = new RecipeSnapshot(savedId, recipe.inputs(), recipe.output(),
                    recipe.fingerprint(), recipe.processingTicks());
            helper.assertTrue(adapter.insertRecipe(level, binding, queued, queued.inputs()),
                    "the machine rejected " + recipe.recipeId() + " because it was queued as " + savedId);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void mePackagingProviderAcceptsAggregatePatternsConditionally(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "ender_crafter"));
        var providerBlock = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedauto", "packaging_provider"));
        if (crafter.isEmpty() || providerBlock.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos crafterPos = new BlockPos(0, 1, 0);
        helper.setBlock(crafterPos, crafter.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, crafterPos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine).orElseThrow();
        RecipeSnapshot recipe = RecipeIndexService.catalog(helper.getLevel(), machine, adapter).recipes().get(0);
        ResourceLocation viewerRecipeId = new ResourceLocation(
                "toomanyrecipeviewers", "/" + recipe.recipeId().getNamespace() + "/" + recipe.recipeId().getPath());
        RecipeSnapshot viewerRecipe = RecipeSnapshot.withAlternatives(
                viewerRecipeId,
                recipe.inputAlternatives(),
                recipe.output(),
                recipe.fingerprint(),
                recipe.processingTicks());
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("extendedcrafting", "ender_crafter"),
                "block.extendedcrafting.ender_crafter",
                List.of(AggregateRecipe.from(viewerRecipe)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        BlockPos providerPos = new BlockPos(1, 1, 0);
        BlockPos energyPos = new BlockPos(1, 1, 1);
        helper.setBlock(providerPos, providerBlock.get());
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.runAfterDelay(10, () -> {
            BlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            try {
                Object handler = provider.getClass().getMethod("getItemHandler").invoke(provider);
                boolean valid = (boolean) handler.getClass()
                        .getMethod("isItemValid", int.class, ItemStack.class).invoke(handler, 0, aggregate);
                helper.assertTrue(valid, "ME packaging provider rejected an aggregate pattern");
                handler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class)
                        .invoke(handler, 0, aggregate);
                List<?> recipeList = (List<?>) provider.getClass().getField("recipeList").get(provider);
                assertValueEqual(helper, recipeList.size(), 1,
                        "ME packaging provider did not expand the aggregate package recipe");
                IManagedGridNode node = (IManagedGridNode) provider.getClass().getMethod("getMainNode").invoke(provider);
                IPatternDetails unpackaging = assertAggregatePackageWorkflow(
                        helper, provider, node, recipe.output());
                boolean accepted = (boolean) provider.getClass()
                        .getMethod("pushPattern", IPatternDetails.class, KeyCounter[].class)
                        .invoke(provider, unpackaging, new KeyCounter[0]);
                helper.assertTrue(accepted, "ME packaging provider did not send the unpackaged recipe to its target");
                helper.assertTrue((boolean) machine.getClass().getMethod("isBusy").invoke(machine),
                        "target packaged crafter did not accept the unpackaged recipe");

                AggregatePatternRef genericRef = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                        helper.getLevel().getServer(),
                        new ResourceLocation("minecraft", "furnace"),
                        "block.minecraft.furnace",
                        List.of(AggregateRecipe.from(recipe)));
                ItemStack genericAggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
                ModDataComponents.setAggregatePattern(genericAggregate, genericRef);
                handler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class)
                        .invoke(handler, 0, genericAggregate);
                assertValueEqual(helper, recipeList.size(), 1,
                        "ME packaging provider did not create a generic processing package recipe");
                assertValueEqual(helper, recipeList.get(0).getClass().getName(),
                        "thelm.packagedauto.recipe.ProcessingPackageRecipeInfo",
                        "ME packaging provider used the wrong generic package recipe type");
                assertAggregatePackageWorkflow(helper, provider, node, recipe.output());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Unable to inspect the optional ME packaging provider", error);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mePackagingProviderRestoresAggregateRecipesAfterReload(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "ender_crafter"));
        var providerBlock = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedauto", "packaging_provider"));
        if (crafter.isEmpty() || providerBlock.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos crafterPos = new BlockPos(0, 1, 0);
        helper.setBlock(crafterPos, crafter.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, crafterPos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine).orElseThrow();
        RecipeSnapshot recipe = RecipeIndexService.catalog(helper.getLevel(), machine, adapter).recipes().get(0);
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        ResourceLocation catalyst = new ResourceLocation("packagedexcrafting", "ender_crafter");
        AggregatePatternRef ref = library.put(server, catalyst, "block.packagedexcrafting.ender_crafter",
                List.of(AggregateRecipe.from(recipe)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        BlockPos providerPos = new BlockPos(1, 1, 0);
        helper.setBlock(providerPos, providerBlock.get());
        helper.runAfterDelay(5, () -> {
            BlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            try {
                Object handler = provider.getClass().getMethod("getItemHandler").invoke(provider);
                handler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class)
                        .invoke(handler, 0, aggregate);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Unable to fill the ME packaging provider", error);
            }
            // Rebuild the block entity from NBT, which reads the inventory before a level is set.
            BlockPos absolute = provider.getBlockPos();
            var saved = provider.saveWithFullMetadata();
            helper.getLevel().removeBlockEntity(absolute);
            BlockEntity restored = Objects.requireNonNull(BlockEntity.loadStatic(
                    absolute, helper.getLevel().getBlockState(absolute), saved));
            helper.getLevel().setBlockEntity(restored);
        });
        helper.runAfterDelay(15, () -> {
            assertValueEqual(helper, packagingRecipeCount(helper, providerPos), 1,
                    "reloaded ME packaging provider did not restore its aggregate recipes");
            library.replace(server, ref.libraryId(), catalyst,
                    "block.packagedexcrafting.ender_crafter", List.of());
            AggregateProviderRefreshService.requestRefresh(server);
        });
        helper.runAfterDelay(25, () -> {
            assertValueEqual(helper, packagingRecipeCount(helper, providerPos), 0,
                    "ME packaging provider kept recipes from a replaced aggregate catalog");
            helper.succeed();
        });
    }

    /** Packages for the table crafters use the same ingredient as the screen, not the first id. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mePackagingProviderUsesThePreferredIngredient(GameTestHelper helper) {
        var providerBlock = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedauto", "packaging_provider"));
        var tableSerializer = BuiltInRegistries.RECIPE_SERIALIZER.getOptional(
                new ResourceLocation("extendedcrafting", "shaped_table"));
        ResourceLocation crafter = new ResourceLocation("packagedexcrafting", "basic_crafter");
        if (providerBlock.isEmpty() || tableSerializer.isEmpty() || !BuiltInRegistries.BLOCK.containsKey(crafter)) {
            helper.succeed();
            return;
        }
        // Extended Crafting has no table recipe with a choice of items, so the test brings one.
        ResourceLocation recipeId = new ResourceLocation("aeallpattern", "preference_table");
        var tableRecipe = plankTableRecipe(tableSerializer.get(), recipeId);
        AggregateInputSlot planks = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 5)), Optional.of(new ResourceLocation("minecraft", "planks")));
        var server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, crafter, "block.packagedexcrafting.basic_crafter", List.of(new AggregateRecipe(
                        "pref-table", recipeId, AggregatePatternKind.PROCESSING, List.of(planks.primary()),
                        List.of(planks), List.of(stack(Items.BARREL, 1)), 1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        // Old catalogs store no alternatives, so the preference has to pick from the recipe.
        AggregateInputSlot acacia = AggregateInputSlot.exact(stack(Items.ACACIA_PLANKS, 5));
        // A library keeps one catalog per catalyst, so these two use other names of the same crafter.
        AggregatePatternRef oldRef = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("extendedcrafting", "basic_table"),
                "block.packagedexcrafting.basic_crafter", List.of(new AggregateRecipe(
                        "pref-table-old", recipeId, AggregatePatternKind.PROCESSING, List.of(acacia.primary()),
                        List.of(acacia), List.of(stack(Items.BARREL, 1)), 1)));
        ItemStack oldAggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(oldAggregate, oldRef);
        // Here the screen and the preference alone disagree: the screen takes the first listed item of
        // the stored list, and acacia, which the preference ranks higher, is not on it.
        AggregateInputSlot oakOrBirch = new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 5), stack(Items.BIRCH_PLANKS, 5)), Optional.empty());
        AggregatePatternRef listRef = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("applied_extended_crafting", "table_basic_pattern_provider"),
                "block.packagedexcrafting.basic_crafter", List.of(new AggregateRecipe(
                        "pref-table-list", recipeId, AggregatePatternKind.PROCESSING, List.of(oakOrBirch.primary()),
                        List.of(oakOrBirch), List.of(stack(Items.BARREL, 1)), 1)));
        ItemStack listAggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(listAggregate, listRef);
        assertValueEqual(helper,
                Set.of(ref.libraryId(), oldRef.libraryId(), listRef.libraryId()).size(), 3,
                "the catalogs of this test overwrite each other");
        BlockPos providerPos = new BlockPos(1, 1, 0);
        helper.setBlock(providerPos, providerBlock.get());
        helper.runAfterDelay(5, () -> {
            BlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            withRecipe(server, tableRecipe, () -> {
                withPreference(List.of("minecraft:birch_planks"), () -> assertValueEqual(helper,
                        packageInputs(helper, provider, aggregate), Set.of(AEItemKey.of(Items.BIRCH_PLANKS)),
                        "the package uses another ingredient than the screen shows"));
                withPreference(List.of("minecraft"), () -> assertValueEqual(helper,
                        packageInputs(helper, provider, oldAggregate), Set.of(AEItemKey.of(Items.OAK_PLANKS)),
                        "an old catalog does not use the first planks of the tag"));
                withPreference(List.of("minecraft:acacia_planks", "minecraft:birch_planks"),
                        () -> assertValueEqual(helper,
                                packageInputs(helper, provider, listAggregate),
                                Set.of(AEItemKey.of(Items.BIRCH_PLANKS)),
                                "the package does not follow the screen"));
            });
            helper.succeed();
        });
    }

    /** Own batch: the catalog is stored under the crafter itself, like the one of the test above. */
    @GameTest(batch = "packaging_choice", template = "empty", timeoutTicks = 100)
    public static void mePackagingProviderUsesTheChosenIngredient(GameTestHelper helper) {
        var providerBlock = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedauto", "packaging_provider"));
        var tableSerializer = BuiltInRegistries.RECIPE_SERIALIZER.getOptional(
                new ResourceLocation("extendedcrafting", "shaped_table"));
        ResourceLocation crafter = new ResourceLocation("packagedexcrafting", "basic_crafter");
        if (providerBlock.isEmpty() || tableSerializer.isEmpty() || !BuiltInRegistries.BLOCK.containsKey(crafter)) {
            helper.succeed();
            return;
        }
        ResourceLocation recipeId = new ResourceLocation("aeallpattern", "choice_table");
        var tableRecipe = plankTableRecipe(tableSerializer.get(), recipeId);
        AggregateInputSlot oakOrBirch = new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 5), stack(Items.BIRCH_PLANKS, 5)), Optional.empty());
        var server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, crafter, "block.packagedexcrafting.basic_crafter", List.of(new AggregateRecipe(
                        "choice-table", recipeId, AggregatePatternKind.PROCESSING, List.of(oakOrBirch.primary()),
                        List.of(oakOrBirch), List.of(stack(Items.BARREL, 1)), 1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ItemStack picked = aggregate.copy();
        chooseIngredients(picked, forRecipe("choice-table", Items.BIRCH_PLANKS));
        BlockPos providerPos = new BlockPos(1, 1, 0);
        helper.setBlock(providerPos, providerBlock.get());
        helper.runAfterDelay(5, () -> {
            BlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            withRecipe(server, tableRecipe, () -> withPreference(List.of("minecraft"), () -> {
                assertValueEqual(helper, packageInputs(helper, provider, picked),
                        Set.of(AEItemKey.of(Items.BIRCH_PLANKS)), "the package ignores the chosen ingredient");
                assertValueEqual(helper, packageInputs(helper, provider, aggregate),
                        Set.of(AEItemKey.of(Items.OAK_PLANKS)), "the choice reached the other pattern");
            }));
            helper.succeed();
        });
    }

    /** The centre comes first, then one item per pedestal, each led by the ingredient of its own slot. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mePackagingProviderBuildsCombinationPackages(GameTestHelper helper) {
        var providerBlock = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedauto", "packaging_provider"));
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getOptional(
                new ResourceLocation("extendedcrafting", "combination"));
        ResourceLocation crafter = new ResourceLocation("packagedexcrafting", "combination_crafter");
        if (providerBlock.isEmpty() || serializer.isEmpty() || !BuiltInRegistries.BLOCK.containsKey(crafter)) {
            helper.succeed();
            return;
        }
        ResourceLocation recipeId = new ResourceLocation("aeallpattern", "combination_package");
        var recipe = plankCombinationRecipe(serializer.get(), recipeId);
        // The slots as a scan stores them: one per ingredient, in the order of the recipe viewer.
        List<AggregateInputSlot> slots = List.of(
                new AggregateInputSlot(List.of(stack(Items.ACACIA_PLANKS, 1)),
                        Optional.of(new ResourceLocation("minecraft", "planks"))),
                new AggregateInputSlot(
                        List.of(stack(Items.BIRCH_PLANKS, 1), stack(Items.OAK_PLANKS, 1)), Optional.empty()),
                AggregateInputSlot.exact(stack(Items.REDSTONE, 1)),
                AggregateInputSlot.exact(stack(Items.DIAMOND, 1)));
        var server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, crafter, "block.packagedexcrafting.combination_crafter", List.of(new AggregateRecipe(
                        "combination-package", recipeId, AggregatePatternKind.PROCESSING,
                        slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                        List.of(stack(Items.BARREL, 1)), 1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ItemStack picked = aggregate.copy();
        chooseIngredients(picked, forRecipe("combination-package", Items.BIRCH_PLANKS));
        BlockPos providerPos = new BlockPos(1, 1, 0);
        helper.setBlock(providerPos, providerBlock.get());
        helper.runAfterDelay(5, () -> {
            BlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            withRecipe(server, recipe, () -> {
                withPreference(List.of("minecraft"), () -> assertValueEqual(helper,
                        combinationPackageItems(helper, provider, aggregate),
                        itemKeys(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.REDSTONE, Items.DIAMOND),
                        "wrong centre or pedestal items"));
                withPreference(List.of("minecraft:spruce_planks", "minecraft:oak_planks"), () -> {
                    assertValueEqual(helper, combinationPackageItems(helper, provider, aggregate),
                            itemKeys(Items.SPRUCE_PLANKS, Items.OAK_PLANKS, Items.REDSTONE, Items.DIAMOND),
                            "the package ignores the preferred ingredients");
                    assertValueEqual(helper, combinationPackageItems(helper, provider, picked),
                            itemKeys(Items.BIRCH_PLANKS, Items.BIRCH_PLANKS, Items.REDSTONE, Items.DIAMOND),
                            "the package ignores the chosen ingredient");
                });
            });
            helper.succeed();
        });
    }

    /** The Linker reads the recipe the same way; the crafter then puts it on its pedestals. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void combinationCrafterRunsItsDiscoveredRecipe(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "combination_crafter"));
        var pedestal = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedexcrafting", "marked_pedestal"));
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getOptional(
                new ResourceLocation("extendedcrafting", "combination"));
        if (crafter.isEmpty() || pedestal.isEmpty() || serializer.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos crafterPos = new BlockPos(1, 1, 1);
        helper.setBlock(crafterPos, crafter.get());
        for (int x = 0; x < 3; x++) {
            helper.setBlock(new BlockPos(x, 1, 0), pedestal.get());
        }
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, crafterPos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine).orElseThrow();
        var recipe = plankCombinationRecipe(
                serializer.get(), new ResourceLocation("aeallpattern", "combination_linker"));
        withRecipe(helper.getLevel().getServer(), recipe, () -> {
            // Not through the index: it would keep a recipe that is gone after this tick.
            List<RecipeSnapshot> discovered =
                    adapter.discoverRecipes(helper.getLevel(), machine, 1).recipes();
            assertValueEqual(helper, discovered.size(), 1, "the combination recipe was not discovered");
            RecipeSnapshot snapshot = discovered.get(0);
            helper.assertTrue(adapter.insertRecipe(helper.getLevel(), bindingFor(helper, crafterPos, adapter),
                            snapshot, snapshot.inputs()),
                    "the combination crafter rejected its discovered recipe");
        });
        helper.succeed();
    }

    /** Extended Crafting brings no combination recipes of its own; packs add them. */
    private static net.minecraft.world.item.crafting.Recipe<?> plankCombinationRecipe(
            net.minecraft.world.item.crafting.RecipeSerializer<?> serializer, ResourceLocation recipeId) {
        return serializer.fromJson(recipeId, com.google.gson.JsonParser.parseString("""
                {"type": "extendedcrafting:combination", "powerCost": 1000, "input": {"tag": "minecraft:planks"},
                 "ingredients": [[{"item": "minecraft:birch_planks"}, {"item": "minecraft:oak_planks"}],
                                 {"item": "minecraft:redstone"}, {"item": "minecraft:diamond"}],
                 "result": {"item": "minecraft:barrel"}}
                """).getAsJsonObject());
    }

    private static net.minecraft.world.item.crafting.Recipe<?> plankTableRecipe(
            net.minecraft.world.item.crafting.RecipeSerializer<?> serializer, ResourceLocation recipeId) {
        return serializer.fromJson(recipeId, com.google.gson.JsonParser.parseString("""
                {"type": "extendedcrafting:shaped_table", "tier": 1, "pattern": ["PPP", "P P"],
                 "key": {"P": {"tag": "minecraft:planks"}}, "result": {"item": "minecraft:barrel"}}
                """).getAsJsonObject());
    }

    /** Runs {@code body} with one more recipe; it is removed within the tick, so no other test sees it. */
    static void withRecipe(
            net.minecraft.server.MinecraftServer server,
            net.minecraft.world.item.crafting.Recipe<?> added,
            Runnable body) {
        var recipeManager = server.getRecipeManager();
        var recipes = List.copyOf(recipeManager.getRecipes());
        List<net.minecraft.world.item.crafting.Recipe<?>> extended = new ArrayList<>(recipes);
        extended.add(added);
        recipeManager.replaceRecipes(extended);
        try {
            body.run();
        } finally {
            recipeManager.replaceRecipes(recipes);
        }
    }

    private static Set<AEKey> packageInputs(GameTestHelper helper, BlockEntity provider, ItemStack aggregate) {
        try {
            Object info = onlyPackage(helper, provider, aggregate);
            List<?> inputs = (List<?>) info.getClass().getMethod("getInputs").invoke(info);
            return inputs.stream().map(input -> AEItemKey.of((ItemStack) input))
                    .collect(java.util.stream.Collectors.toSet());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to inspect the ME packaging provider", error);
        }
    }

    /** The centre item of the only package, then its pedestal items in order. */
    private static List<AEItemKey> combinationPackageItems(
            GameTestHelper helper, BlockEntity provider, ItemStack aggregate) {
        try {
            Object info = onlyPackage(helper, provider, aggregate);
            List<AEItemKey> items = new ArrayList<>();
            items.add(AEItemKey.of((ItemStack) info.getClass().getMethod("getCoreInput").invoke(info)));
            for (Object pedestal : (List<?>) info.getClass().getMethod("getPedestalInputs").invoke(info)) {
                items.add(AEItemKey.of((ItemStack) pedestal));
            }
            return items;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to inspect the ME packaging provider", error);
        }
    }

    private static List<AEItemKey> itemKeys(net.minecraft.world.item.Item... items) {
        return Arrays.stream(items).map(AEItemKey::of).toList();
    }

    private static Object onlyPackage(GameTestHelper helper, BlockEntity provider, ItemStack aggregate)
            throws ReflectiveOperationException {
        Object handler = provider.getClass().getMethod("getItemHandler").invoke(provider);
        handler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class).invoke(handler, 0, aggregate);
        List<?> packages = (List<?>) provider.getClass().getField("recipeList").get(provider);
        assertValueEqual(helper, packages.size(), 1, "the provider did not publish exactly one package recipe");
        return packages.get(0);
    }

    private static int packagingRecipeCount(GameTestHelper helper, BlockPos pos) {
        BlockEntity provider = Objects.requireNonNull(blockEntity(helper, pos));
        try {
            return ((List<?>) provider.getClass().getField("recipeList").get(provider)).size();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to inspect the ME packaging provider", error);
        }
    }

    private static IPatternDetails assertAggregatePackageWorkflow(
            GameTestHelper helper, BlockEntity provider, IManagedGridNode node, ItemStack output)
            throws ReflectiveOperationException {
        List<?> available = (List<?>) provider.getClass().getMethod("getAvailablePatterns").invoke(provider);
        List<IPatternDetails> packaging = available.stream()
                .filter(pattern -> pattern.getClass().getName().endsWith("PackageCraftingPatternDetails"))
                .map(IPatternDetails.class::cast)
                .toList();
        List<IPatternDetails> unpackaging = available.stream()
                .filter(pattern -> pattern.getClass().getName().endsWith("RecipeCraftingPatternDetails"))
                .map(IPatternDetails.class::cast)
                .toList();
        helper.assertTrue(available.stream().noneMatch(
                        pattern -> pattern.getClass().getName().endsWith("DirectCraftingPatternDetails")),
                "aggregate recipe still exposed PackagedAuto's direct shortcut");
        helper.assertFalse(packaging.isEmpty(), "aggregate recipe did not expose package crafting patterns");
        assertValueEqual(helper, unpackaging.size(), 1,
                "aggregate recipe did not expose exactly one unpackaging pattern");

        Set<Object> packageOutputs = packaging.stream()
                .flatMap(pattern -> Arrays.stream(pattern.getOutputs()))
                .map(GenericStack::what)
                .collect(java.util.stream.Collectors.toSet());
        for (IPatternDetails.IInput input : unpackaging.get(0).getInputs()) {
            helper.assertTrue(Arrays.stream(input.getPossibleInputs())
                            .map(GenericStack::what)
                            .anyMatch(packageOutputs::contains),
                    "unpackaging recipe input is not produced by a package crafting pattern");
        }
        helper.assertTrue(Objects.requireNonNull(node.getGrid()).getCraftingService()
                        .isCraftable(AEItemKey.of(output)),
                "AE network did not receive the aggregate package workflow's final output");
        return unpackaging.get(0);
    }

    @GameTest(template = "empty")
    public static void legacyAggregateInputAlternativesAreMigrated(GameTestHelper helper) {
        List<GenericStack> alternatives = new ArrayList<>();
        int limit = AggregateInputSlot.configuredAlternativeLimit();
        for (int index = 0; index <= limit; index++) {
            alternatives.add(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.STONE))));
        }
        AggregateInputSlot migrated = AggregateInputSlot.fromSavedData(alternatives, Optional.empty());
        assertValueEqual(helper, migrated.alternatives().size(), limit,
                "legacy aggregate alternatives were not truncated to the current limit");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void packagedAvaritiaAdapterExecutesConditionally(GameTestHelper helper) {
        var crafter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("packagedavaritia", "extreme_crafter"));
        if (crafter.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, crafter.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine);
        helper.assertTrue(adapter.isPresent(), "PackagedAvaritia adapter was not found");
        var catalog = RecipeIndexService.catalog(helper.getLevel(), machine, adapter.orElseThrow());
        helper.assertFalse(catalog.recipes().isEmpty(), "PackagedAvaritia catalog is empty");
        RecipeSnapshot recipe = catalog.recipes().get(0);
        helper.assertTrue(adapter.orElseThrow().insertRecipe(
                        helper.getLevel(), bindingFor(helper, pos, adapter.orElseThrow()), recipe, recipe.inputs()),
                "PackagedAvaritia machine rejected its discovered recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void mekmmItemMachineAdapterLoadsConditionally(GameTestHelper helper) {
        var lathe = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("mekmm", "cnc_lathe"));
        if (lathe.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, lathe.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine);
        helper.assertTrue(adapter.isPresent(), "MekMM lathing adapter was not found");
        assertValueEqual(helper, adapter.orElseThrow().id().toString(), "mekanism:lathing",
                "wrong MekMM adapter selected");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismAdapterLoadsConditionally(GameTestHelper helper) {
        var smelter = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("mekanism", "energized_smelter"));
        if (smelter.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, smelter.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine);
        helper.assertTrue(adapter.isPresent(), "Mekanism smelting adapter was not found");
        assertValueEqual(helper, adapter.orElseThrow().id().toString(), "mekanism:smelting",
                "wrong Mekanism adapter selected");
        var catalog = RecipeIndexService.catalog(helper.getLevel(), machine, adapter.orElseThrow());
        helper.assertFalse(catalog.recipes().isEmpty(), "Mekanism smelting catalog is empty");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismSawmillAdapterExecutesConditionally(GameTestHelper helper) {
        for (String machineId : List.of("precision_sawmill", "basic_sawing_factory")) {
            if (!assertMekanismMachineAcceptsFirstRecipe(helper, machineId, "mekanism:sawing")) {
                helper.succeed();
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismCombinerAdapterExecutesConditionally(GameTestHelper helper) {
        var combiner = BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("mekanism", "combiner"));
        if (combiner.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, combiner.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine).orElseThrow();
        assertValueEqual(helper, adapter.id().toString(), "mekanism:combining", "wrong Mekanism adapter selected");
        var catalog = RecipeIndexService.catalog(helper.getLevel(), machine, adapter);
        helper.assertFalse(catalog.recipes().isEmpty(), "Mekanism combining catalog is empty");
        RecipeSnapshot recipe = catalog.recipes().get(0);
        assertValueEqual(helper, recipe.inputs().size(), 2, "combiner recipe must list main and extra input");
        BindingRecord binding = bindingFor(helper, pos, adapter);

        // A recipe whose extra cannot go in must leave the machine untouched.
        List<ItemStack> broken = List.of(recipe.inputs().get(0).copy(), new ItemStack(Items.BEDROCK));
        helper.assertFalse(adapter.insertRecipe(helper.getLevel(), binding, recipe, broken),
                "combiner accepted a recipe whose extra input does not fit");
        helper.assertTrue(adapter.extractAnyOutput(helper.getLevel(), binding, true).isEmpty(),
                "failed combiner insert left items behind");
        helper.assertFalse(adapter.isInputBlocked(helper.getLevel(), binding),
                "failed combiner insert was not rolled back");

        helper.assertTrue(adapter.insertRecipe(helper.getLevel(), binding, recipe, recipe.inputs()),
                "combiner rejected its discovered recipe");
        helper.assertTrue(adapter.isInputBlocked(helper.getLevel(), binding),
                "combiner inputs did not reach the input slots");
        helper.assertFalse(adapter.insert(helper.getLevel(), binding, recipe.inputs().get(0)),
                "combiner accepted a lone main input");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mekanismBaseFactoriesBindConditionally(GameTestHelper helper) {
        for (String factory : List.of("basic_crushing_factory", "basic_enriching_factory",
                "basic_smelting_factory", "basic_combining_factory")) {
            var block = BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("mekanism", factory));
            if (block.isEmpty()) {
                helper.succeed();
                return;
            }
            BlockPos pos = new BlockPos(0, 1, 0);
            helper.setBlock(pos, block.get());
            BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
            helper.assertTrue(MachineAdapterRegistry.find(helper.getLevel(), machine).isPresent(),
                    "no Linker adapter for mekanism:" + factory);
        }
        helper.succeed();
    }

    /** False when the optional machine is absent; otherwise asserts discovery and one insert. */
    private static boolean assertMekanismMachineAcceptsFirstRecipe(
            GameTestHelper helper, String machineId, String adapterId) {
        var block = BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("mekanism", machineId));
        if (block.isEmpty()) {
            return false;
        }
        BlockPos pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, block.get());
        BlockEntity machine = Objects.requireNonNull(blockEntity(helper, pos));
        var adapter = MachineAdapterRegistry.find(helper.getLevel(), machine);
        helper.assertTrue(adapter.isPresent(), "no Linker adapter for mekanism:" + machineId);
        assertValueEqual(helper, adapter.orElseThrow().id().toString(), adapterId,
                "wrong Mekanism adapter for " + machineId);
        var catalog = RecipeIndexService.catalog(helper.getLevel(), machine, adapter.orElseThrow());
        helper.assertFalse(catalog.recipes().isEmpty(), "Mekanism catalog is empty for " + machineId);
        RecipeSnapshot recipe = catalog.recipes().get(0);
        helper.assertTrue(adapter.orElseThrow().insertRecipe(helper.getLevel(),
                        bindingFor(helper, pos, adapter.orElseThrow()), recipe, recipe.inputs()),
                machineId + " rejected its discovered recipe");
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aggregateSelectionFiltersExpandedPatterns(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe(
                        "selection-iron",
                        new ResourceLocation("aeallpattern", "selection_iron"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                        1),
                new AggregateRecipe(
                        "selection-gold",
                        new ResourceLocation("aeallpattern", "selection_gold"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_GOLD)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)))),
                        1));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "selection_test_machine"),
                "block.aeallpattern.selection_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 2,
                "aggregate without a selection must publish every child pattern");

        ModDataComponents.setAggregatePatternSelection(aggregate, AggregatePatternSelection.ALL_ENABLED.toggled("selection-iron"));
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 1,
                "deselected child pattern was still published");
        assertValueEqual(helper,
                AggregatePatternExpander.expand(aggregate, helper.getLevel()).get(0).getOutputs().length, 1,
                "unexpected pattern survived selection filtering");

        var player = helper.makeMockPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, aggregate);
        var menu = new AggregatePatternSelectionMenu(
                1,
                player.getInventory(),
                InteractionHand.MAIN_HAND,
                AggregatePatternSelectionMenu.entriesFromRecipes(recipes),
                // Same as AggregatePatternItem.openSelectionMenu: the expansion above migrated the selection.
                AggregatePatternRulesStore.load(aggregate, recipes.stream().map(AggregateRecipe::patternId).toList()));
        helper.assertTrue(menu.stillValid(player), "owner could not open the selection menu");
        helper.assertTrue(menu.selectedCount() == 1, "selection menu counted the wrong enabled patterns");

        // The unified menu must also edit encoding options on the same held item.
        helper.assertTrue(menu.clickMenuButton(
                        player,
                        AggregatePatternSelectionMenu.optionButtonId(
                                AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_FLUIDS)),
                "unified menu rejected an aggregate option toggle");
        helper.assertTrue(ModDataComponents.getAggregatePatternOptionsOrDefault(aggregate)
                        .removeInputFluids(),
                "unified menu did not store the configured aggregate option");
        helper.assertTrue(menu.clickMenuButton(player, AggregatePatternSelectionMenu.optionButtonId(
                        AggregatePatternConfigMenu.TOGGLE_IGNORE_INPUT_COMPONENTS)),
                "unified menu rejected ignore-input-NBT");
        helper.assertTrue(menu.getOptions().ignoreInputComponents(), "menu lost the 14th option bit");
        var reopened = new AggregatePatternConfigMenu(2, player.getInventory(), InteractionHand.MAIN_HAND);
        helper.assertTrue(reopened.getOptions().ignoreInputComponents(), "reopened menu lost saved input option");
        helper.assertTrue(reopened.clickMenuButton(player, AggregatePatternConfigMenu.TOGGLE_IGNORE_INPUT_COMPONENTS),
                "configuration menu could not disable input option");
        helper.assertFalse(reopened.getOptions().ignoreInputComponents(), "input option did not toggle off");

        // Clicking the remaining published pattern must force it off on the held stack.
        helper.assertTrue(menu.clickTile(player, 1), "menu rejected a pattern toggle");
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manualState("selection-gold") == ManualState.FORCED_OFF
                        && stored.manualState("selection-iron") == ManualState.FORCED_OFF,
                "clicked pattern was not forced off on the held item: " + stored);
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                AggregatePatternSelection.NONE_ENABLED, "an older version does not see that everything is off");
        helper.assertTrue(AggregatePatternExpander.expand(aggregate, helper.getLevel()).isEmpty(),
                "fully deselected aggregate still published patterns");

        // The provider fallback decodes the stack through the aggregate decoder; a fully
        // deselected aggregate must decode to a placeholder marker (slot-valid, never published).
        var decoded = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
        helper.assertTrue(decoded instanceof AggregatePatternMarkerDetails marker && marker.isPlaceholder(),
                "fully deselected aggregate did not decode to a placeholder marker");

        helper.assertTrue(menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL),
                "menu rejected reset-manual");
        helper.assertFalse(ModDataComponents.hasAggregatePatternRules(aggregate),
                "reset-manual did not remove the empty rules component");
        helper.assertFalse(ModDataComponents.hasAggregatePatternSelection(aggregate),
                "reset-manual left the old selection key behind");
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 2,
                "reset-manual did not restore every child pattern");

        // The server-wide expansion cache must reuse the immutable expanded list.
        helper.assertTrue(
                AggregatePatternExpander.expand(aggregate, helper.getLevel())
                        == AggregatePatternExpander.expand(aggregate, helper.getLevel()),
                "expansion cache did not reuse the expanded pattern list");

        // With children restored the marker must no longer be a placeholder.
        var restored = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
        helper.assertTrue(
                restored instanceof AggregatePatternMarkerDetails marker && !marker.isPlaceholder(),
                "restored aggregate decoded to a placeholder marker");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void scheduledExpansionCompletesAcrossTicks(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe(
                        "scheduled-alpha",
                        new ResourceLocation("aeallpattern", "scheduled_alpha"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                        1),
                new AggregateRecipe(
                        "scheduled-beta",
                        new ResourceLocation("aeallpattern", "scheduled_beta"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_GOLD)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)))),
                        1));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "scheduled_test_machine"),
                "block.aeallpattern.scheduled_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] completed = {false};
            List<IPatternDetails> first =
                    AggregatePatternExpander.expandScheduled(aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(first.isEmpty(),
                    "cold scheduled expansion must not block the calling tick");

            // Manual pump: the server tick handler advances the job within its budget.
            int guard = 0;
            while (!completed[0] && guard++ < 400) {
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            }
            helper.assertTrue(completed[0], "scheduled expansion never completed");

            List<IPatternDetails> done =
                    AggregatePatternExpander.expandScheduled(aggregate, helper.getLevel(), () -> {});
            assertValueEqual(helper, done.size(), 2,
                    "completed scheduled expansion did not publish every child pattern");
            assertValueEqual(helper,
                    AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 2,
                    "scheduled and synchronous expansions disagree");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void serverStopClearsPendingExpansions(GameTestHelper helper) {
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        ItemStack cached = cacheTestAggregate(helper, "server_stop_cached", 0);
        List<AggregateRecipe> recipes = new ArrayList<>();
        for (int index = 0; index < 600; index++) {
            recipes.add(new AggregateRecipe(
                    "server-stop-" + index,
                    new ResourceLocation("aeallpattern", "server_stop_" + index),
                    AggregatePatternKind.PROCESSING,
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_COPPER, 1 + index % 64)))),
                    List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COPPER_INGOT)))),
                    1));
        }
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", "server_stop_pending"),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack pending = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(pending, ref);

        assertValueEqual(helper, AggregatePatternExpander.expand(cached, helper.getLevel()).size(), 1,
                "server-stop cache aggregate did not expand");
        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] calledBack = {false};
            helper.assertFalse(AggregatePatternExpander.expandScheduledWithStatus(
                            pending, helper.getLevel(), () -> calledBack[0] = true).complete(),
                    "600-recipe aggregate should start as a pending scheduled expansion");

            AggregatePatternExpander.clearServerState(server);
            for (int tick = 0; tick < 50; tick++) {
                AggregatePatternExpander.tickServer(server);
            }
            helper.assertFalse(calledBack[0],
                    "a pending expansion survived server stop and called back into its old provider");
            AggregatePatternExpander.ScheduledExpansion afterStop =
                    AggregatePatternExpander.expandScheduledWithStatus(cached, helper.getLevel(), null);
            helper.assertFalse(afterStop.complete(), "server stop kept the expansion cache");
        } finally {
            // Drop the job the cache check just scheduled.
            AggregatePatternExpander.clearServerState(server);
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void scheduledExpansionRetriesAfterRecipeReload(GameTestHelper helper) {
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "reload_retry_machine"),
                "block.aeallpattern.reload_retry_machine",
                List.of(new AggregateRecipe(
                        "reload-retry",
                        new ResourceLocation("aeallpattern", "reload_retry"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                        1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] retryRequested = {false};
            AggregatePatternExpander.expandScheduled(
                    aggregate, helper.getLevel(), () -> retryRequested[0] = true);
            RecipeIndexService.invalidate();
            AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            helper.assertTrue(retryRequested[0],
                    "recipe reload discarded the provider retry callback");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void worldLoadQueuesEveryColdAggregate(GameTestHelper helper) {
        AggregatePatternExpander.setSynchronous(false);
        try {
            int count = 12;
            boolean[] completed = new boolean[count];
            for (int index = 0; index < count; index++) {
                AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                        helper.getLevel().getServer(),
                        new ResourceLocation("aeallpattern", "queue_machine_" + index),
                        "block.aeallpattern.queue_machine_" + index,
                        List.of(new AggregateRecipe(
                                "queue-" + index,
                                new ResourceLocation("aeallpattern", "queue_" + index),
                                AggregatePatternKind.PROCESSING,
                                List.of(Objects.requireNonNull(GenericStack.fromItemStack(
                                        new ItemStack(Items.RAW_IRON)))),
                                List.of(Objects.requireNonNull(GenericStack.fromItemStack(
                                        new ItemStack(Items.IRON_INGOT)))),
                                1)));
                ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
                ModDataComponents.setAggregatePattern(aggregate, ref);
                int job = index;
                AggregatePatternExpander.expandScheduled(
                        aggregate, helper.getLevel(), () -> completed[job] = true);
            }

            int guard = 0;
            while (java.util.stream.IntStream.range(0, completed.length)
                    .anyMatch(index -> !completed[index]) && guard++ < 120) {
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            }
            helper.assertTrue(java.util.stream.IntStream.range(0, completed.length)
                            .allMatch(index -> completed[index]),
                    "world-load expansion queue discarded cold aggregate providers");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sharedAggregateRefreshesEveryProvider(GameTestHelper helper) {
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("aeallpattern", "shared_queue_machine"),
                "block.aeallpattern.shared_queue_machine",
                List.of(new AggregateRecipe(
                        "shared-queue",
                        new ResourceLocation("aeallpattern", "shared_queue"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(
                                new ItemStack(Items.RAW_IRON)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(
                                new ItemStack(Items.IRON_INGOT)))),
                        1)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        AggregatePatternExpander.setSynchronous(false);
        try {
            int providerCount = 32;
            boolean[] refreshed = new boolean[providerCount];
            for (int provider = 0; provider < providerCount; provider++) {
                int index = provider;
                AggregatePatternExpander.expandScheduled(
                        aggregate, helper.getLevel(), () -> refreshed[index] = true);
            }
            int guard = 0;
            while (java.util.stream.IntStream.range(0, refreshed.length)
                    .anyMatch(index -> !refreshed[index]) && guard++ < 120) {
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            }
            helper.assertTrue(java.util.stream.IntStream.range(0, refreshed.length)
                            .allMatch(index -> refreshed[index]),
                    "shared aggregate expansion discarded provider refresh callbacks");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    /**
     * Guards the addon provider mixins against an unloadable helper class.
     *
     * <p>Every class under the mixin package declared in {@code aeallpattern.mixins.json} is owned
     * by that config and throws {@code IllegalClassLoadError} as soon as a transformed target class
     * references it at runtime. That is exactly how the 0.1.16 pigmee provider crashed on load, and
     * it cannot be caught by ordinary tests because a fresh dev world never contains the block.
     * The test exercises the host refresh directly and only runs when the addon is present.</p>
     */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void addonProviderMixinsStayLoadable(GameTestHelper helper) {
        var block = BuiltInRegistries.BLOCK.getOptional(
                new ResourceLocation("ae2lt", "pigmee_pattern_provider"));
        if (block.isEmpty()) {
            // Addon missing in this environment; there is no target class to exercise.
            helper.succeed();
            return;
        }
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, block.get().defaultBlockState());
        helper.runAfterDelay(5, () -> {
            var entity = Objects.requireNonNull(blockEntity(helper, pos));
            helper.assertTrue(true, "pigmee pattern provider block entity was not created");
            try {
                java.lang.reflect.Method updatePatterns = entity.getClass().getDeclaredMethod("updatePatterns");
                updatePatterns.setAccessible(true);
                updatePatterns.invoke(entity);
            } catch (ReflectiveOperationException error) {
                helper.fail("addon provider refresh was not reachable: " + error);
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void infusingAggregateIsEditableByPatternEditor(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe(
                        "infusion-gold",
                        new ResourceLocation("aeallpattern", "infusion_gold"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.REDSTONE)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)))),
                        1),
                new AggregateRecipe(
                        "infusion-diamond",
                        new ResourceLocation("aeallpattern", "infusion_diamond"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.LAPIS_LAZULI)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                        1));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("mekanism", "advanced_infusing_factory"),
                "block.mekanism.advanced_infusing_factory", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        helper.assertTrue(AggregatePatternEditPolicy.isEditorEditable(aggregate, helper.getLevel()),
                "infusing-factory aggregate was not classified as editor-editable");
        IPatternDetails editable = AggregatePatternEditPolicy.decodeForEditor(aggregate, helper.getLevel());
        helper.assertTrue(editable instanceof appeng.crafting.pattern.AEProcessingPattern,
                "editable aggregate did not unwrap down to an AE2 processing pattern");
        helper.assertTrue(editable.getOutputs()[0].what() instanceof AEItemKey key
                        && key.getItem() == Items.GOLD_INGOT,
                "editor did not see the first selected child of the aggregate");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void nonInfusingAggregateStaysEditorLocked(GameTestHelper helper) {
        AggregateRecipe recipe = new AggregateRecipe(
                "furnace-iron",
                new ResourceLocation("aeallpattern", "furnace_iron"),
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.RAW_IRON)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.IRON_INGOT)))),
                1);
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("minecraft", "furnace"),
                "block.minecraft.furnace", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        helper.assertFalse(AggregatePatternEditPolicy.isEditorEditable(aggregate, helper.getLevel()),
                "furnace aggregate was wrongly classified as editor-editable");
        IPatternDetails decoded = AggregatePatternEditPolicy.decodeForEditor(aggregate, helper.getLevel());
        helper.assertTrue(decoded instanceof AggregatePatternMarkerDetails,
                "non-infusing aggregate was unwrapped for the editor and must stay locked");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void editorNeverReadsDeselectedChildren(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe(
                        "infusion-gold-2",
                        new ResourceLocation("aeallpattern", "infusion_gold_2"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.REDSTONE)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GOLD_INGOT)))),
                        1),
                new AggregateRecipe(
                        "infusion-diamond-2",
                        new ResourceLocation("aeallpattern", "infusion_diamond_2"),
                        AggregatePatternKind.PROCESSING,
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.LAPIS_LAZULI)))),
                        List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.DIAMOND)))),
                        1));
        AggregatePatternRef ref = AggregatePatternLibrary.get(helper.getLevel().getServer()).put(
                helper.getLevel().getServer(),
                new ResourceLocation("mekanism", "basic_infusing_factory"),
                "block.mekanism.basic_infusing_factory", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);

        // First child deselected: the editor must see the still-selected second child.
        ModDataComponents.setAggregatePatternSelection(aggregate, new AggregatePatternSelection(false, List.of("infusion-gold-2")));
        IPatternDetails editable = AggregatePatternEditPolicy.decodeForEditor(aggregate, helper.getLevel());
        helper.assertTrue(editable.getOutputs()[0].what() instanceof AEItemKey key
                        && key.getItem() == Items.DIAMOND,
                "editor exposed a deselected child instead of the first selected one");

        // Everything deselected: the editor must get the placeholder marker, not any child.
        ModDataComponents.setAggregatePatternSelection(aggregate, AggregatePatternSelection.NONE_ENABLED);
        IPatternDetails placeholder = AggregatePatternEditPolicy.decodeForEditor(aggregate, helper.getLevel());
        helper.assertTrue(placeholder instanceof AggregatePatternMarkerDetails marker && marker.isPlaceholder(),
                "fully deselected aggregate handed a child to the editor");
        helper.succeed();
    }

    private static BindingRecord bindingFor(
            GameTestHelper helper, BlockPos relativeTarget, io.github.langqi99.aeallpattern.machine.MachineAdapter adapter) {
        return new BindingRecord(
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(new BlockPos(1, 1, 1))),
                GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(relativeTarget)),
                Direction.NORTH,
                "anchor",
                "target",
                adapter.id().toString(),
                adapter.schemaVersion(),
                helper.getLevel().getGameTime(),
                helper.getLevel().getGameTime());
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos pos) {
        return (T) helper.getBlockEntity(pos);
    }

    /** One single-recipe aggregate per index; all share the child so expansion is a cache hit. */
    private static ItemStack cacheTestAggregate(GameTestHelper helper, String family, int index) {
        AggregateRecipe recipe = new AggregateRecipe(
                "expansion-cache-test",
                new ResourceLocation("aeallpattern", "expansion_cache_test"),
                AggregatePatternKind.PROCESSING,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))),
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.GRAVEL)))),
                1);
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", family + "_" + index),
                "block.aeallpattern.native_pattern_test_machine", List.of(recipe));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        return aggregate;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void expansionCacheHoldsConfiguredEntries(GameTestHelper helper) {
        List<ItemStack> aggregates = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            ItemStack aggregate = cacheTestAggregate(helper, "expansion_cache_test", index);
            assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 1,
                    "cache-test aggregate did not expand");
            aggregates.add(aggregate);
        }
        // Outside synchronous mode a cache miss would schedule a new pending job (complete=false).
        AggregatePatternExpander.setSynchronous(false);
        AggregatePatternExpander.ScheduledExpansion first;
        try {
            first = AggregatePatternExpander.expandScheduledWithStatus(aggregates.get(0), helper.getLevel(), null);
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.assertTrue(first.complete() && first.children().size() == 1,
                "the first of 300 aggregates was evicted from the expansion cache");
        helper.succeed();
    }

    private static AggregateRecipe ironCraftingRecipe(
            String patternId, ResourceLocation recipeId, List<GenericStack> inputs, GenericStack output) {
        return new AggregateRecipe(patternId, recipeId, AggregatePatternKind.CRAFTING, inputs, List.of(output), 1);
    }

    /** Library with {@code 9 iron_ingot -> iron_block}, its inverse and a content duplicate of the block recipe. */
    private static ItemStack recipeFilterAggregate(GameTestHelper helper, String machine) {
        List<GenericStack> nineIngots = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            nineIngots.add(stack(Items.IRON_INGOT, 1));
        }
        List<AggregateRecipe> recipes = List.of(
                ironCraftingRecipe("rsf-compress", new ResourceLocation("minecraft", "iron_block"),
                        nineIngots, stack(Items.IRON_BLOCK, 1)),
                ironCraftingRecipe("rsf-decompress", new ResourceLocation("minecraft", "iron_ingot_from_iron_block"),
                        List.of(stack(Items.IRON_BLOCK, 1)), stack(Items.IRON_INGOT, 9)),
                ironCraftingRecipe("rsf-compress-copy", new ResourceLocation("aeallpattern", "rsf_iron_block_copy"),
                        nineIngots, stack(Items.IRON_BLOCK, 1)));
        return craftingAggregate(helper, machine, recipes);
    }

    private static ItemStack craftingAggregate(GameTestHelper helper, String machine, List<AggregateRecipe> recipes) {
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", machine),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        return aggregate;
    }

    private static void setRecipeFilters(ItemStack aggregate, RecipeFilterOptions filters) {
        ModDataComponents.setAggregatePatternOptions(
                aggregate, ModDataComponents.getAggregatePatternOptionsOrDefault(aggregate).withRecipeFilters(filters));
    }

    private static List<String> childIds(List<IPatternDetails> children) {
        return children.stream()
                .map(child -> child instanceof RoutingPatternMetadata metadata ? metadata.stableRouteId() : "?")
                .toList();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void recipeFiltersOffPublishAll(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_off_machine");
        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, childIds(children), List.of("rsf-compress", "rsf-decompress", "rsf-compress-copy"),
                "rules off must publish every child in library order");
        helper.assertTrue(AggregatePatternExpander.filterResult(aggregate, helper.getLevel())
                        == RecipeSetFilterResult.EMPTY,
                "inactive rules must report the empty filter result");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void keepCompressingDropsDecompress(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_keep_compressing_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, childIds(children), List.of("rsf-compress", "rsf-compress-copy"),
                "keep-compressing must publish only the block recipes");
        assertValueEqual(helper,
                AggregatePatternExpander.filterResult(aggregate, helper.getLevel()).reason("rsf-decompress"),
                ExclusionReason.REVERSIBLE, "decompress recipe was not excluded as reversible");
        helper.succeed();
    }

    /** Chisel mods let a recipe such as "iron block to 9 ingots" accept every variant of the block. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void keepCompressingDropsUnpackingOfBlockVariants(GameTestHelper helper) {
        ResourceLocation unpackId = new ResourceLocation("aeallpattern", "rsf_iron_from_any_block");
        var unpack = net.minecraft.world.item.crafting.RecipeSerializer.SHAPELESS_RECIPE.fromJson(
                unpackId, com.google.gson.JsonParser.parseString("""
                {"type": "minecraft:crafting_shapeless",
                 "ingredients": [[{"item": "minecraft:chiseled_stone_bricks"}, {"item": "minecraft:iron_block"}]],
                 "result": {"item": "minecraft:iron_ingot", "count": 9}}
                """).getAsJsonObject());
        List<AggregateRecipe> recipes = List.of(
                ironCraftingRecipe("rsf-pack", new ResourceLocation("minecraft", "iron_block"),
                        java.util.Collections.nCopies(9, stack(Items.IRON_INGOT, 1)), stack(Items.IRON_BLOCK, 1)),
                // The variant leads, so the leading ingredient alone would not reveal the pair.
                ironCraftingRecipe("rsf-unpack-any", unpackId,
                        List.of(stack(Items.CHISELED_STONE_BRICKS, 1)), stack(Items.IRON_INGOT, 9)));
        ItemStack aggregate = craftingAggregate(helper, "rsf_block_variants_machine", recipes);
        withRecipe(helper.getLevel().getServer(), unpack, () -> {
            assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                    List.of("rsf-pack", "rsf-unpack-any"), "rules off must publish both recipes");
            for (ReversibleMode mode : List.of(ReversibleMode.KEEP_COMPRESSING, ReversibleMode.DROP_BOTH)) {
                setRecipeFilters(aggregate, new RecipeFilterOptions(mode, false, false));
                assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                        mode == ReversibleMode.DROP_BOTH ? List.of() : List.of("rsf-pack"),
                        "unpacking recipe that accepts block variants survived " + mode);
            }
            // Without item substitution the recipe takes only the variant, and nobody packs that one.
            disableItemSubstitutions(aggregate);
            setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
            assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                    List.of("rsf-pack", "rsf-unpack-any"), "a recipe that takes only the variant was dropped");
        });
        helper.succeed();
    }

    /** Even without item substitution a machine takes every listed item until the player picks one. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void keepCompressingDropsMachineUnpackingWithoutSubstitution(GameTestHelper helper) {
        AggregateInputSlot blockVariants = new AggregateInputSlot(
                List.of(stack(Items.IRON_BLOCK, 1), stack(Items.CHISELED_STONE_BRICKS, 1)), Optional.empty());
        ItemStack aggregate = rulesMenuAggregate(helper, "rsf_machine_variants_machine",
                ironMachineRecipe("rsf-machine-pack",
                        AggregateInputSlot.exact(stack(Items.IRON_INGOT, 9)), stack(Items.IRON_BLOCK, 1)),
                ironMachineRecipe("rsf-machine-unpack", blockVariants, stack(Items.IRON_INGOT, 9)));
        List<String> both = List.of("rsf-machine-pack", "rsf-machine-unpack");
        disableItemSubstitutions(aggregate);
        assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())), both,
                "rules off must publish both machine recipes");

        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of("rsf-machine-pack"), "a machine recipe that unpacks the block survived");

        chooseIngredients(aggregate, forRecipe("rsf-machine-unpack", Items.CHISELED_STONE_BRICKS));
        assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())), both,
                "a machine recipe that takes only the picked variant was dropped");
        helper.succeed();
    }

    private static AggregateRecipe ironMachineRecipe(String patternId, AggregateInputSlot input, GenericStack output) {
        return new AggregateRecipe(
                patternId, new ResourceLocation("aeallpattern", "machine/" + patternId),
                AggregatePatternKind.PROCESSING, List.of(input.primary()), List.of(input), List.of(output), 1);
    }

    /** 3 quartz blocks make 6 slabs and 2 slabs make 1 chiseled block: related, but nothing is undone. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void reversibleRulesKeepVanillaSlabs(GameTestHelper helper) {
        ItemStack aggregate = craftingAggregate(helper, "rsf_slabs_machine", List.of(
                ironCraftingRecipe("rsf-slabs", new ResourceLocation("minecraft", "quartz_slab"),
                        java.util.Collections.nCopies(3, stack(Items.QUARTZ_BLOCK, 1)), stack(Items.QUARTZ_SLAB, 6)),
                ironCraftingRecipe("rsf-chiseled", new ResourceLocation("minecraft", "chiseled_quartz_block"),
                        java.util.Collections.nCopies(2, stack(Items.QUARTZ_SLAB, 1)),
                        stack(Items.CHISELED_QUARTZ_BLOCK, 1))));
        for (ReversibleMode mode : List.of(ReversibleMode.KEEP_COMPRESSING, ReversibleMode.DROP_BOTH)) {
            setRecipeFilters(aggregate, new RecipeFilterOptions(mode, false, false));
            assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                    List.of("rsf-slabs", "rsf-chiseled"), "quartz slabs were taken for a reversible pair by " + mode);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void mergeDuplicatesPublishesOnce(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_merge_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        // "aeallpattern:rsf_iron_block_copy" sorts before "minecraft:iron_block".
        assertValueEqual(helper, childIds(children), List.of("rsf-decompress", "rsf-compress-copy"),
                "merge-duplicates must publish the block recipe once, keeping the smaller recipe id");
        assertValueEqual(helper,
                AggregatePatternExpander.filterResult(aggregate, helper.getLevel()).reason("rsf-compress"),
                ExclusionReason.DUPLICATE, "larger recipe id was not excluded as duplicate");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void deselectedCompressKeepsDecompress(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_deselected_machine");
        ModDataComponents.setAggregatePatternSelection(aggregate,
                AggregatePatternSelection.ALL_ENABLED.toggled("rsf-compress").toggled("rsf-compress-copy"));
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, childIds(children), List.of("rsf-decompress"),
                "decompress recipe without a published inverse must stay published");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void flippingRuleChangesPublishedChildren(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_flip_machine");
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 3,
                "rules off must publish every child");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of("rsf-compress", "rsf-compress-copy"),
                "flipping a rule returned the cached unfiltered children");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void hiddenRecipesSkipped(GameTestHelper helper) {
        List<AggregateRecipe> recipes = List.of(
                new AggregateRecipe("rsf-visible", new ResourceLocation("aeallpattern", "rsf_visible"),
                        AggregatePatternKind.PROCESSING, List.of(stack(Items.RAW_IRON, 1)), List.of(),
                        List.of(stack(Items.IRON_INGOT, 1)), 0, 1, false),
                new AggregateRecipe("rsf-hidden", new ResourceLocation("aeallpattern", "rsf_hidden"),
                        AggregatePatternKind.PROCESSING, List.of(stack(Items.RAW_GOLD, 1)), List.of(),
                        List.of(stack(Items.GOLD_INGOT, 1)), 0, 1, true));
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", "rsf_hidden_machine"),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, false, true));
        assertValueEqual(helper, childIds(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of("rsf-visible"), "recipe with hidden ingredients was published");
        assertValueEqual(helper,
                AggregatePatternExpander.filterResult(aggregate, helper.getLevel()).reason("rsf-hidden"),
                ExclusionReason.HIDDEN, "hidden recipe was not excluded as hidden");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void selectionEntriesCarryExclusionReason(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_entries_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        RecipeSetFilterResult filter = AggregatePatternExpander.filterResult(aggregate, helper.getLevel());
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = ModDataComponents.getAggregatePattern(aggregate);
        List<AggregateRecipe> recipes = AggregatePatternLibrary.get(server)
                .recipes(server, ref.libraryId()).orElseGet(List::of);
        List<AggregatePatternSelectionMenu.Entry> entries =
                AggregatePatternSelectionMenu.entriesFromRecipes(recipes, 0, filter);
        assertValueEqual(helper, entries.stream().map(AggregatePatternSelectionMenu.Entry::excludedBy).toList(),
                java.util.Arrays.asList(null, ExclusionReason.REVERSIBLE, null),
                "only the decompress entry must carry an exclusion reason");

        List<AggregatePatternSelectionMenu.Entry> legacy = AggregatePatternSelectionMenu.entriesFromRecipes(recipes);
        helper.assertTrue(legacy.stream().allMatch(entry -> entry.excludedBy() == null),
                "the overload without a filter result must not mark entries");

        net.minecraft.network.FriendlyByteBuf buffer =
                new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        AggregateSearchResultPayload.STREAM_CODEC.encode(buffer, new AggregateSearchResultPayload(
                java.util.UUID.randomUUID(), 0, 1, 0, 1, entries.size(), entries.size(),
                entries, entries.stream().map(entry -> AggregatePatternSelectionMenu.TileState.of(
                        true, ManualState.FOLLOW, -1, OptionOverrides.NONE)).toList()));
        AggregateSearchResultPayload decoded = AggregateSearchResultPayload.STREAM_CODEC.decode(buffer);
        buffer.release();
        assertValueEqual(helper, decoded.entries(), entries, "entry codec round trip changed the entries");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void expandFirstColdCacheSkipsExcludedDuplicate(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_first_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        // Cold cache: nothing has expanded this aggregate yet; rsf-compress is the excluded duplicate.
        AggregatePatternExpander.setSynchronous(false);
        try {
            helper.assertTrue(AggregatePatternExpander.expandFirst(aggregate, helper.getLevel()) == null,
                    "expandFirst on a cold cache with an active rule must not expand synchronously");
            boolean[] completed = {false};
            AggregatePatternExpander.expandScheduledWithStatus(aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(tickExpansionsUntil(helper, () -> completed[0]), "scheduled expansion never completed");
            IPatternDetails first = AggregatePatternExpander.expandFirst(aggregate, helper.getLevel());
            helper.assertTrue(first instanceof RoutingPatternMetadata,
                    "expandFirst returned no child after the expansion completed");
            assertValueEqual(helper, ((RoutingPatternMetadata) first).stableRouteId(), "rsf-decompress",
                    "expandFirst returned the excluded duplicate");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        // Synchronous mode keeps the immediate full analysis on a cold cache.
        ItemStack sync = recipeFilterAggregate(helper, "rsf_first_sync_machine");
        setRecipeFilters(sync, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        IPatternDetails first = AggregatePatternExpander.expandFirst(sync, helper.getLevel());
        helper.assertTrue(first instanceof RoutingPatternMetadata,
                "expandFirst returned no child for a library with publishable recipes");
        assertValueEqual(helper, ((RoutingPatternMetadata) first).stableRouteId(), "rsf-decompress",
                "expandFirst on a cold cache returned the excluded duplicate");
        helper.succeed();
    }

    /** {@link #recipeFilterAggregate} recipes followed by enough distinct fillers to span several scheduled ticks. */
    private static ItemStack recipeFilterAggregateWithFillers(GameTestHelper helper, String machine, int fillers) {
        List<GenericStack> nineIngots = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            nineIngots.add(stack(Items.IRON_INGOT, 1));
        }
        List<AggregateRecipe> recipes = new ArrayList<>(List.of(
                ironCraftingRecipe("rsf-compress", new ResourceLocation("minecraft", "iron_block"),
                        nineIngots, stack(Items.IRON_BLOCK, 1)),
                ironCraftingRecipe("rsf-decompress", new ResourceLocation("minecraft", "iron_ingot_from_iron_block"),
                        List.of(stack(Items.IRON_BLOCK, 1)), stack(Items.IRON_INGOT, 9)),
                ironCraftingRecipe("rsf-compress-copy", new ResourceLocation("aeallpattern", "rsf_iron_block_copy"),
                        nineIngots, stack(Items.IRON_BLOCK, 1))));
        for (int index = 0; index < fillers; index++) {
            recipes.add(new AggregateRecipe(
                    "rsf-filler-" + machine + "-" + index,
                    new ResourceLocation("aeallpattern", "rsf_filler_" + machine + "_" + index),
                    AggregatePatternKind.PROCESSING,
                    List.of(stack(Items.COBBLESTONE, index + 1)),
                    List.of(stack(Items.GRAVEL, 1)),
                    1));
        }
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", machine),
                "block.aeallpattern.native_pattern_test_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        return aggregate;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void decodeColdWithRuleReturnsPendingMarker(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_pending_decode_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            IPatternDetails decoded = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
            helper.assertTrue(decoded instanceof AggregatePatternMarkerDetails marker
                            && marker.isPending() && marker.isPlaceholder(),
                    "cold decode with an active rule did not return a pending placeholder marker");
            boolean[] completed = {false};
            AggregatePatternExpander.ScheduledExpansion status = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(!status.complete(), "cold decode expanded the whole aggregate synchronously");
            helper.assertTrue(tickExpansionsUntil(helper, () -> completed[0]), "scheduled expansion never completed");
            IPatternDetails warm = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
            helper.assertTrue(warm instanceof AggregatePatternMarkerDetails marker
                            && !marker.isPlaceholder() && !marker.isPending()
                            && marker.delegate() instanceof RoutingPatternMetadata metadata
                            && metadata.stableRouteId().equals("rsf-decompress"),
                    "warm decode did not return the first kept child");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void partialChildrenHiddenWhileRuleActive(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregateWithFillers(helper, "rsf_partial_hidden_machine", 300);
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] completed = {false};
            AggregatePatternExpander.ScheduledExpansion started = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(!started.complete(), "cold scheduled expansion must not complete in the calling tick");
            int ticks = 0;
            while (!completed[0] && ticks++ < 400) {
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
                if (completed[0]) {
                    break;
                }
                AggregatePatternExpander.ScheduledExpansion partial = AggregatePatternExpander.expandScheduledWithStatus(
                        aggregate, helper.getLevel(), null);
                helper.assertTrue(!partial.complete() && partial.children().isEmpty(),
                        "unfiltered partial children leaked while a recipe set rule is active");
            }
            helper.assertTrue(completed[0], "scheduled expansion never completed");
            helper.assertTrue(ticks > 1, "expansion finished in one tick; the partial state was never observed");
            AggregatePatternExpander.ScheduledExpansion done = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), null);
            helper.assertTrue(done.complete(), "completed scheduled expansion reported incomplete");
            List<String> ids = childIds(done.children());
            assertValueEqual(helper, ids.size(), 302, "completed expansion did not publish the filtered children");
            assertValueEqual(helper, ids.subList(0, 2), List.of("rsf-decompress", "rsf-compress-copy"),
                    "completed expansion did not keep the filtered rsf children in order");
            helper.assertFalse(ids.contains("rsf-compress"), "excluded duplicate was published");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void decodeColdWithoutRuleKeepsFirstChildMarker(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_no_rule_decode_machine");
        AggregatePatternExpander.setSynchronous(false);
        IPatternDetails decoded;
        try {
            decoded = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.assertTrue(decoded instanceof AggregatePatternMarkerDetails marker
                        && !marker.isPlaceholder() && !marker.isPending(),
                "rules off must decode a cold aggregate to a normal marker");
        IPatternDetails expectedFirst = AggregatePatternExpander.expand(aggregate, helper.getLevel()).get(0);
        assertValueEqual(helper, ((AggregatePatternMarkerDetails) decoded).delegate(), expectedFirst,
                "rules off must keep the first child of the full expansion as the marker delegate");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void decodeWarmEmptyCacheWithRuleReturnsDeselectedPlaceholder(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_warm_empty_machine");
        // Only the reversible pair stays selected and DROP_BOTH excludes it: nothing is publishable.
        ModDataComponents.setAggregatePatternSelection(
                aggregate, AggregatePatternSelection.ALL_ENABLED.toggled("rsf-compress-copy"));
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.DROP_BOTH, false, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] completed = {false};
            AggregatePatternExpander.expandScheduledWithStatus(aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(tickExpansionsUntil(helper, () -> completed[0]), "scheduled expansion never completed");
            AggregatePatternExpander.ScheduledExpansion warm = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), null);
            helper.assertTrue(warm.complete() && warm.children().isEmpty(),
                    "every child should be excluded or deselected, got " + childIds(warm.children()));
            IPatternDetails decoded = PatternDetailsHelper.decodePattern(aggregate.copy(), helper.getLevel());
            helper.assertTrue(decoded instanceof AggregatePatternMarkerDetails marker
                            && marker.isPlaceholder() && !marker.isPending(),
                    "warm empty cache must decode to the deselected placeholder, not a pending marker");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    /** Pattern provider plus creative energy on one grid, for the pending-marker provider tests. */
    private static void placePendingProvider(GameTestHelper helper, BlockPos providerPos) {
        helper.setBlock(providerPos, AEBlocks.PATTERN_PROVIDER.block());
        helper.setBlock(providerPos.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
    }

    /**
     * Fails when the provider or its grid exposes anything a pending aggregate must hide: a
     * marker, the marker's stand-in output, or the excluded {@code rsf-compress} duplicate.
     */
    private static void assertNoPendingLeak(GameTestHelper helper, PatternProviderBlockEntity provider, String when) {
        List<IPatternDetails> available = provider.getLogic().getAvailablePatterns();
        helper.assertFalse(available.stream().anyMatch(AggregatePatternMarkerDetails.class::isInstance),
                "provider published an aggregate marker " + when);
        helper.assertFalse(childIds(available).contains("rsf-compress"),
                "provider published the excluded duplicate " + when);
        ICraftingService crafting = Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService();
        helper.assertFalse(crafting.isCraftable(AEItemKey.of(Items.STONE)),
                "grid can craft the pending marker's stand-in output " + when);
        for (IPatternDetails pattern : crafting.getCraftingFor(AEItemKey.of(Items.IRON_BLOCK))) {
            helper.assertFalse(pattern instanceof RoutingPatternMetadata metadata
                            && metadata.stableRouteId().equals("rsf-compress"),
                    "grid published the excluded duplicate " + when);
        }
    }

    private static final int PENDING_PROVIDER_FILLERS = 300;

    /** Ticks scheduled expansions, checking for leaks after every tick, until the kept children are published. */
    private static boolean tickUntilFilteredChildrenPublished(GameTestHelper helper, PatternProviderBlockEntity provider) {
        for (int tick = 0; tick < 1000; tick++) {
            AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            assertNoPendingLeak(helper, provider, "at scheduled tick " + tick);
            if (provider.getLogic().getAvailablePatterns().size() == PENDING_PROVIDER_FILLERS + 2) {
                return true;
            }
        }
        return false;
    }

    private static void assertFilteredChildrenPublished(GameTestHelper helper, PatternProviderBlockEntity provider) {
        List<String> ids = childIds(provider.getLogic().getAvailablePatterns());
        assertValueEqual(helper, ids.size(), PENDING_PROVIDER_FILLERS + 2,
                "provider did not publish exactly the kept children");
        assertValueEqual(helper, ids.subList(0, 2), List.of("rsf-decompress", "rsf-compress-copy"),
                "provider did not publish the kept rsf children in order");
        ICraftingService crafting = Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService();
        helper.assertTrue(crafting.isCraftable(AEItemKey.of(Items.IRON_INGOT)),
                "grid did not receive the kept children");
        helper.assertTrue(crafting.isCraftable(AEItemKey.of(Items.IRON_BLOCK)),
                "grid did not receive the kept duplicate copy");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pendingAggregatePublishesNothingUntilComplete(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            ItemStack aggregate = recipeFilterAggregateWithFillers(
                    helper, "rsf_pending_provider_machine", PENDING_PROVIDER_FILLERS);
            setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
            AggregatePatternExpander.setSynchronous(false);
            try {
                provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
                provider.getLogic().updatePatterns();
                assertNoPendingLeak(helper, provider, "right after insert");
                helper.assertTrue(provider.getLogic().getAvailablePatterns().isEmpty(),
                        "provider published children before the filtered expansion completed");
                helper.assertFalse(Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService()
                                .isCraftable(AEItemKey.of(Items.IRON_INGOT)),
                        "grid can craft a child of a still pending aggregate");
                helper.assertTrue(tickUntilFilteredChildrenPublished(helper, provider),
                        "provider never republished after the scheduled expansion completed");
                assertFilteredChildrenPublished(helper, provider);
            } finally {
                AggregatePatternExpander.setSynchronous(true);
            }
            helper.succeed();
        });
    }

    /** A job keeps the pattern it was planned with, so the one offered first must stay when the others follow. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void firstRecipeKeepsItsProviderOnceAllAreExpanded(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            ItemStack aggregate = recipeFilterAggregate(helper, "first_recipe_machine");
            var crafting = (appeng.me.service.CraftingService)
                    Objects.requireNonNull(provider.getMainNode().getGrid()).getCraftingService();
            AggregatePatternExpander.setSynchronous(false);
            try {
                provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
                var offered = crafting.getCraftingFor(AEItemKey.of(Items.IRON_BLOCK));
                assertValueEqual(helper, offered.size(), 1, "the first recipe was not offered at once");
                IPatternDetails planned = offered.iterator().next();
                helper.assertTrue(
                        tickExpansionsUntil(helper, () -> provider.getLogic().getAvailablePatterns().size() == 3),
                        "provider never published every recipe");
                helper.assertTrue(crafting.getProviders(planned).iterator().hasNext(),
                        "a job planned with the first recipe lost its provider when the others followed");
            } finally {
                AggregatePatternExpander.setSynchronous(true);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pendingAggregateRecoversAfterGenerationChange(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            ItemStack aggregate = recipeFilterAggregateWithFillers(
                    helper, "rsf_pending_reload_machine", PENDING_PROVIDER_FILLERS);
            setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
            AggregatePatternExpander.setSynchronous(false);
            try {
                provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
                provider.getLogic().updatePatterns();
                assertNoPendingLeak(helper, provider, "right after insert");
                // One budgeted tick (at most 256 of 303 recipes) leaves the job mid-way.
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
                assertNoPendingLeak(helper, provider, "mid-way through the first expansion");
                helper.assertTrue(provider.getLogic().getAvailablePatterns().isEmpty(),
                        "expansion completed in one tick; the reload would not hit a pending job");
                // Recipe reload while the expansion is still pending: the job is discarded.
                RecipeIndexService.invalidate();
                assertNoPendingLeak(helper, provider, "right after the recipe reload");
                helper.assertTrue(tickUntilFilteredChildrenPublished(helper, provider),
                        "provider never published the filtered children after the recipe reload");
                assertFilteredChildrenPublished(helper, provider);
            } finally {
                AggregatePatternExpander.setSynchronous(true);
            }
            helper.succeed();
        });
    }

    /** First leak a copy-logic host or its grid shows for a pending aggregate, or {@code null}. */
    private static String pendingFallbackLeak(FakeCopyLogicProvider host) {
        if (host.ownPatterns().stream().anyMatch(pattern ->
                pattern instanceof AggregatePatternMarkerDetails marker && !marker.isPending())) {
            return "host list holds a publishable marker: " + host.ownPatterns();
        }
        if (childIds(host.ownPatterns()).contains("rsf-compress")) {
            return "host list holds the excluded duplicate";
        }
        var grid = host.mainNode().getGrid();
        if (grid == null) {
            return null;
        }
        ICraftingService crafting = grid.getCraftingService();
        if (crafting.isCraftable(AEItemKey.of(Items.STONE))) {
            return "grid can craft the pending marker's stand-in output";
        }
        for (IPatternDetails pattern : crafting.getCraftingFor(AEItemKey.of(Items.IRON_BLOCK))) {
            if (pattern instanceof AggregatePatternMarkerDetails) {
                return "grid published an aggregate marker";
            }
            if (pattern instanceof RoutingPatternMetadata metadata && metadata.stableRouteId().equals("rsf-compress")) {
                return "grid published the excluded duplicate";
            }
        }
        return null;
    }

    /**
     * Universal fallback (copy-logic host without a compat layer): the host decodes the aggregate
     * to a pending marker. The fallback must schedule the expansion and register the completion
     * refresh, publish nothing meanwhile, and publish the filtered children once it completes.
     */
    @GameTest(batch = "provider_compat", template = "empty", timeoutTicks = 400)
    public static void pendingAggregateFallbackPublishesFilteredChildren(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        FakeCopyLogicProvider[] host = new FakeCopyLogicProvider[1];
        String[] leak = {null};
        boolean previousMode = AggregatePatternExpander.isSynchronous();
        java.util.function.Supplier<appeng.api.networking.IGridNode> energyNode = () -> {
            var cell = helper.getLevel().getBlockEntity(helper.absolutePos(energyPos));
            var node = cell instanceof appeng.me.helpers.IGridConnectedBlockEntity connected
                    ? connected.getMainNode().getNode() : null;
            helper.assertTrue(node != null && node.isActive(), "creative energy cell grid is not ready yet");
            return node;
        };
        helper.startSequence()
                .thenWaitUntil(energyNode::get)
                .thenExecute(() -> {
                    AggregatePatternExpander.setSynchronous(false);
                    try {
                        ItemStack aggregate = recipeFilterAggregateWithFillers(
                                helper, "rsf_pending_fallback_machine", PENDING_PROVIDER_FILLERS);
                        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
                        host[0] = new FakeCopyLogicProvider(helper.getLevel());
                        host[0].setPattern(aggregate);
                        helper.assertTrue(host[0].ownPatterns().size() == 1
                                        && host[0].ownPatterns().get(0) instanceof AggregatePatternMarkerDetails marker
                                        && marker.isPending(),
                                "cold rule-active aggregate did not decode to a pending marker");
                        host[0].connect(helper.absolutePos(energyPos.above()), energyNode.get());
                        leak[0] = pendingFallbackLeak(host[0]);
                    } finally {
                        AggregatePatternExpander.setSynchronous(previousMode);
                    }
                })
                .thenWaitUntil(() -> {
                    // Checked every tick; a leak is recorded instead of thrown so waiting cannot mask it.
                    if (leak[0] == null) {
                        leak[0] = pendingFallbackLeak(host[0]);
                    }
                    var grid = host[0].mainNode().getGrid();
                    helper.assertTrue(grid != null && grid.getCraftingService()
                                    .isCraftable(AEItemKey.of(Items.GRAVEL)),
                            "fallback never published the children after the expansion completed");
                })
                .thenExecute(() -> {
                    helper.assertTrue(leak[0] == null, "pending aggregate leaked: " + leak[0]);
                    List<String> ids = childIds(host[0].ownPatterns());
                    assertValueEqual(helper, ids.size(), PENDING_PROVIDER_FILLERS + 2,
                            "host list was not rewritten to exactly the kept children");
                    assertValueEqual(helper, ids.subList(0, 2), List.of("rsf-decompress", "rsf-compress-copy"),
                            "host list does not start with the kept rsf children in order");
                    ICraftingService crafting = host[0].mainNode().getGrid().getCraftingService();
                    helper.assertTrue(crafting.isCraftable(AEItemKey.of(Items.IRON_INGOT)),
                            "grid did not receive the kept children");
                    helper.assertTrue(pendingFallbackLeak(host[0]) == null,
                            "completed publication leaked: " + pendingFallbackLeak(host[0]));
                    host[0].destroy();
                })
                .thenSucceed();
    }

    /**
     * Addon host shaped like the Adv/Stable/Pigmee/Ae2cs/ExtendedAe mixins: it rebuilds its own
     * list through {@link AggregateProviderExpansion#expandSlots} and re-runs that refresh both
     * from the expansion completion callback and from the post-reload provider refresh.
     */
    private static final class ExpandSlotsHost {
        private final ItemStack[] slots = {ItemStack.EMPTY};
        private final appeng.api.inventories.InternalInventory inventory = new appeng.api.inventories.InternalInventory() {
            @Override
            public int size() {
                return slots.length;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return slots[slot];
            }

            @Override
            public void setItemDirect(int slot, ItemStack stack) {
                slots[slot] = stack;
            }
        };
        private final List<IPatternDetails> patterns = new ArrayList<>();
        private final net.minecraft.server.level.ServerLevel level;

        ExpandSlotsHost(net.minecraft.server.level.ServerLevel level, ItemStack aggregate) {
            this.level = level;
            inventory.setItemDirect(0, aggregate);
        }

        void updatePatterns() {
            patterns.clear();
            // Same as the addon mixins: the refresh callback is passed on re-runs too.
            AggregateProviderExpansion.expandSlots(inventory, level, this::rerunUpdatePatterns, patterns::add);
        }

        void rerunUpdatePatterns() {
            updatePatterns();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void rerunningHostRepublishesAfterReloadColdExpansion(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregateWithFillers(
                helper, "rsf_rerun_reload_machine", PENDING_PROVIDER_FILLERS);
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.OFF, true, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            ExpandSlotsHost host = new ExpandSlotsHost(helper.getLevel(), aggregate);
            host.updatePatterns();
            helper.assertTrue(tickExpansionsUntil(helper, () -> host.patterns.size() == PENDING_PROVIDER_FILLERS + 2),
                    "host never published the children of the first cold expansion");
            // Recipe reload: the cache key changes, and the provider refresh service re-runs the
            // host (exactly as AggregateProviderRefreshService does after the datapack sync).
            RecipeIndexService.invalidate();
            host.rerunUpdatePatterns();
            helper.assertTrue(host.patterns.isEmpty(),
                    "the post-reload expansion should still be cold right after the re-run");
            helper.assertTrue(tickExpansionsUntil(helper, () -> host.patterns.size() == PENDING_PROVIDER_FILLERS + 2),
                    "re-running host never republished the children after the post-reload cold expansion");
            assertValueEqual(helper, childIds(host.patterns).subList(0, 2), List.of("rsf-decompress", "rsf-compress-copy"),
                    "re-running host did not publish the kept rsf children in order");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void scheduledExpansionAppliesRecipeFilters(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_scheduled_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            boolean[] completed = {false};
            AggregatePatternExpander.ScheduledExpansion first = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), () -> completed[0] = true);
            helper.assertTrue(!first.complete(), "cold scheduled expansion must not complete in the calling tick");
            int guard = 0;
            while (!completed[0] && guard++ < 400) {
                AggregatePatternExpander.tickServer(helper.getLevel().getServer());
            }
            helper.assertTrue(completed[0], "scheduled expansion never completed");
            AggregatePatternExpander.ScheduledExpansion done = AggregatePatternExpander.expandScheduledWithStatus(
                    aggregate, helper.getLevel(), null);
            helper.assertTrue(done.complete(), "completed scheduled expansion reported incomplete");
            assertValueEqual(helper, childIds(done.children()), List.of("rsf-compress", "rsf-compress-copy"),
                    "scheduled expansion did not apply the recipe set filters");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    private static net.minecraft.server.level.ServerPlayer filterMenuPlayer(GameTestHelper helper, ItemStack aggregate) {
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "aap-filter-menu-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, aggregate);
        return player;
    }

    private static AggregatePatternSelectionMenu filterSelectionMenu(
            net.minecraft.server.level.ServerPlayer player, ItemStack aggregate, GameTestHelper helper) {
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        List<AggregateRecipe> recipes = AggregatePatternLibrary.get(server)
                .recipes(server, ModDataComponents.getAggregatePattern(aggregate).libraryId()).orElseGet(List::of);
        return new AggregatePatternSelectionMenu(1, player.getInventory(), InteractionHand.MAIN_HAND,
                AggregatePatternSelectionMenu.entriesFromRecipes(recipes),
                AggregatePatternRulesStore.load(aggregate, recipes.stream().map(AggregateRecipe::patternId).toList()));
    }

    private static ExclusionReason entryReason(AggregatePatternSelectionMenu menu, String patternId) {
        for (AggregatePatternSelectionMenu.Entry entry : menu.entries()) {
            if (entry.patternId().equals(patternId)) {
                return entry.excludedBy();
            }
        }
        return null;
    }

    /** Runs scheduled expansions until {@code done} holds; false when it never does. */
    private static boolean tickExpansionsUntil(GameTestHelper helper, java.util.function.BooleanSupplier done) {
        for (int guard = 0; guard < 400 && !done.getAsBoolean(); guard++) {
            AggregatePatternExpander.tickServer(helper.getLevel().getServer());
        }
        return done.getAsBoolean();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void cachedFilterResultNeverExpandsSynchronously(GameTestHelper helper) {
        ItemStack off = recipeFilterAggregate(helper, "rsf_cached_off_machine");
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_cached_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        AggregatePatternExpander.setSynchronous(false);
        try {
            helper.assertTrue(AggregatePatternExpander.cachedFilterResult(off, helper.getLevel(), null)
                            == RecipeSetFilterResult.EMPTY,
                    "inactive rules must report the empty filter result without scheduling");
            boolean[] ready = {false};
            helper.assertTrue(AggregatePatternExpander.cachedFilterResult(
                            aggregate, helper.getLevel(), () -> ready[0] = true) == null,
                    "a cold cache must not be expanded synchronously");
            helper.assertTrue(tickExpansionsUntil(helper, () -> ready[0]), "scheduled filter analysis never completed");
            RecipeSetFilterResult result = AggregatePatternExpander.cachedFilterResult(aggregate, helper.getLevel(), null);
            helper.assertTrue(result != null && result.reason("rsf-decompress") == ExclusionReason.REVERSIBLE,
                    "completed analysis was not returned from the cache");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void configMenuCountersArriveWithoutBlocking(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_config_counters_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        var player = filterMenuPlayer(helper, aggregate);
        AggregatePatternExpander.setSynchronous(false);
        try {
            var menu = new AggregatePatternConfigMenu(1, player.getInventory(), InteractionHand.MAIN_HAND);
            helper.assertTrue(AggregatePatternExpander.cachedFilterResult(aggregate, helper.getLevel(), null) == null,
                    "opening the settings menu expanded the aggregate synchronously");
            assertValueEqual(helper, menu.filterCounters().droppedReversible(), 0,
                    "counters must stay empty until the analysis is ready");
            helper.assertTrue(tickExpansionsUntil(helper, () -> menu.filterCounters().droppedReversible() == 1),
                    "settings counters were not refreshed when the scheduled analysis completed");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void selectionSearchRefreshesWhenAnalysisArrives(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_search_refresh_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        var player = filterMenuPlayer(helper, aggregate);
        AggregatePatternExpander.setSynchronous(false);
        try {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
            helper.assertTrue(AggregatePatternExpander.cachedFilterResult(aggregate, helper.getLevel(), null) == null,
                    "selection menu or search expanded the aggregate synchronously");
            helper.assertTrue(entryReason(menu, "rsf-decompress") == null,
                    "entries carried an exclusion reason before the analysis existed");
            helper.assertTrue(tickExpansionsUntil(helper,
                            () -> entryReason(menu, "rsf-decompress") == ExclusionReason.REVERSIBLE),
                    "search entries were not refreshed when the scheduled analysis completed");
            assertValueEqual(helper, menu.filterCounters().droppedReversible(), 1,
                    "selection counters were not refreshed when the scheduled analysis completed");
        } finally {
            AggregatePatternExpander.setSynchronous(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void selectionClicksRefreshFilterCounters(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_click_counters_machine");
        setRecipeFilters(aggregate, new RecipeFilterOptions(ReversibleMode.KEEP_COMPRESSING, false, false));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        assertValueEqual(helper, menu.filterCounters().droppedReversible(), 1, "initial counters are wrong");
        // Tile clicks force the block recipes off; resetting the manual states restores them.
        menu.clickTile(player, 0);
        menu.clickTile(player, 2);
        assertValueEqual(helper, menu.filterCounters().droppedReversible(), 0,
                "counters were not refreshed after forcing both block recipes off");
        menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL);
        assertValueEqual(helper, menu.filterCounters().droppedReversible(), 1,
                "counters were not refreshed after resetting the manual states");
        helper.succeed();
    }

    /** Runs {@code body} with a temporary preference; the body must finish within the same tick. */
    private static void withPreference(List<String> entries, Runnable body) {
        IngredientPreference previous = IngredientPreference.replaceCurrent(IngredientPreference.of(entries));
        try {
            body.run();
        } finally {
            IngredientPreference.replaceCurrent(previous);
        }
    }

    private static AggregateRecipe quartzFiberRecipe(String patternId) {
        return new AggregateRecipe(
                patternId, new ResourceLocation("ae2", "network/parts/quartz_fiber_part"),
                AggregatePatternKind.CRAFTING,
                List.of(stack(Items.BLACK_STAINED_GLASS, 6), stack(AEItems.CERTUS_QUARTZ_DUST.asItem(), 3)),
                List.of(stack(AEParts.QUARTZ_FIBER.asItem(), 3)), 1);
    }

    private static AggregateRecipe chestRecipe(String patternId) {
        return new AggregateRecipe(
                patternId, new ResourceLocation("minecraft", "chest"), AggregatePatternKind.CRAFTING,
                List.of(stack(Items.ACACIA_PLANKS, 8)), List.of(stack(Items.CHEST, 1)), 1);
    }

    /** A machine recipe that takes three of any planks, as a scan stores it. */
    private static AggregateRecipe planksProcessingRecipe(String patternId) {
        AggregateInputSlot planks = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 3)), Optional.of(new ResourceLocation("minecraft", "planks")));
        return new AggregateRecipe(
                patternId, new ResourceLocation("aeallpattern", "preference/" + patternId),
                AggregatePatternKind.PROCESSING, List.of(planks.primary()), List.of(planks),
                List.of(stack(Items.BARREL, 1)), 1);
    }

    /** The candidate AE2 tries first for the input that is needed {@code multiplier} times. */
    private static AEKey leadingInput(GameTestHelper helper, IPatternDetails pattern, long multiplier) {
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            if (input.getMultiplier() == multiplier) {
                return input.getPossibleInputs()[0].what();
            }
        }
        throw new GameTestAssertException("pattern has no input with multiplier " + multiplier);
    }

    private static IPatternDetails onlyChild(GameTestHelper helper, ItemStack aggregate) {
        List<IPatternDetails> children = AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, children.size(), 1, "unexpected number of published recipes");
        return children.get(0);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void craftingPatternPrefersPlainVanillaGlass(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_glass_machine", quartzFiberRecipe("pref-glass"));
        withPreference(List.of("minecraft"), () -> assertValueEqual(helper,
                leadingInput(helper, onlyChild(helper, aggregate), 6), AEItemKey.of(Items.GLASS),
                "quartz fiber does not lead with plain glass"));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void emptyPreferenceKeepsTheOldChoice(GameTestHelper helper) {
        var glassTag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("forge", "glass"));
        var firstById = java.util.stream.StreamSupport.stream(
                        BuiltInRegistries.ITEM.getTagOrEmpty(glassTag).spliterator(), false)
                .map(net.minecraft.core.Holder::value)
                .min(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
                .orElseThrow();
        helper.assertFalse(firstById == Items.GLASS, "the test needs a tag whose first id is not plain glass");
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_off_machine", quartzFiberRecipe("pref-off"));
        withPreference(List.of(), () -> assertValueEqual(helper,
                leadingInput(helper, onlyChild(helper, aggregate), 6), AEItemKey.of(firstById),
                "an empty preference changed the old choice"));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void exactIdDecidesTheChestPlanks(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_chest_machine", chestRecipe("pref-chest"));
        withPreference(List.of("minecraft", "minecraft:birch_planks"), () -> assertValueEqual(helper,
                leadingInput(helper, onlyChild(helper, aggregate), 8), AEItemKey.of(Items.BIRCH_PLANKS),
                "the listed planks do not lead the chest recipe"));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void processingTagLeadsWithThePreferredItem(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(
                helper, "preference_processing_machine", planksProcessingRecipe("pref-processing"));
        var planksTag = net.minecraft.tags.ItemTags.PLANKS;
        int members = 0;
        for (var ignored : BuiltInRegistries.ITEM.getTagOrEmpty(planksTag)) {
            members++;
        }
        int expectedCandidates = members;
        withPreference(List.of("minecraft:birch_planks"), () -> {
            IPatternDetails child = onlyChild(helper, aggregate);
            assertValueEqual(helper, leadingInput(helper, child, 3), AEItemKey.of(Items.BIRCH_PLANKS),
                    "the listed planks do not lead the machine recipe");
            assertValueEqual(helper, child.getInputs()[0].getPossibleInputs()[0].amount(), 1L,
                    "the input amount changed");
            assertValueEqual(helper, child.getInputs()[0].getPossibleInputs().length, expectedCandidates,
                    "the other tag members are no longer accepted");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void selectionScreenShowsTheUsedIngredient(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(
                helper, "preference_screen_machine", planksProcessingRecipe("pref-screen"));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft:birch_planks"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "=minecraft:birch_planks", AggregateSearchMode.INPUTS, 0, UUID.randomUUID());
            assertValueEqual(helper, menu.entries().size(), 1, "the search does not find the used ingredient");
            assertValueEqual(helper, menu.entries().get(0).inputs().get(0).what(),
                    leadingInput(helper, onlyChild(helper, aggregate), 3),
                    "the screen and the pattern use different ingredients");
            assertValueEqual(helper, menu.entries().get(0).inputs().get(0).what(), AEItemKey.of(Items.BIRCH_PLANKS),
                    "the screen shows another ingredient than the pattern uses");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void preferenceKeepsManualPinsAndPatternIds(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_pins_machine",
                planksProcessingRecipe("pref-pinned-off"), planksProcessingRecipe("pref-kept"));
        ModDataComponents.setAggregatePatternRules(aggregate, new AggregatePatternRules(
                List.of(), Map.of("pref-pinned-off", false), Map.of(), Set.of()));
        for (List<String> entries : List.of(List.<String>of(), List.of("minecraft:birch_planks"))) {
            withPreference(entries, () -> {
                RecipeIndexService.invalidate();
                assertValueEqual(helper, childIds(List.of(onlyChild(helper, aggregate))), List.of("pref-kept"),
                        "the pinned recipe set changed with preference " + entries);
            });
        }
        RecipeIndexService.invalidate();
        helper.succeed();
    }

    /** Nothing listed, or nothing at all: the pattern takes the first id, so the screen has to. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void unlistedIngredientIsTheSameOnScreenAndInThePattern(GameTestHelper helper) {
        List<AggregateInputSlot> slots = List.of(
                AggregateInputSlot.exact(stack(AEItems.FORMATION_CORE.asItem(), 1)),
                new AggregateInputSlot(List.of(stack(AEParts.MONITOR.asItem(), 1),
                        stack(AEParts.SEMI_DARK_MONITOR.asItem(), 1), stack(AEParts.DARK_MONITOR.asItem(), 1)),
                        Optional.empty()),
                AggregateInputSlot.exact(stack(AEItems.LOGIC_PROCESSOR.asItem(), 1)),
                AggregateInputSlot.exact(stack(AEItems.ANNIHILATION_CORE.asItem(), 1)));
        AggregateRecipe terminal = new AggregateRecipe(
                "pref-terminal", new ResourceLocation("ae2", "network/parts/terminals"),
                AggregatePatternKind.CRAFTING, slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                List.of(stack(AEParts.TERMINAL.asItem(), 1)), 1);
        Map<List<String>, net.minecraft.world.item.Item> expected = Map.of(
                List.of("minecraft"), AEParts.DARK_MONITOR.asItem(),
                List.of(), AEParts.DARK_MONITOR.asItem(),
                List.of("ae2"), AEParts.MONITOR.asItem());
        expected.forEach((entries, monitor) -> {
            String machine = "preference_terminal_machine_" + String.join("_", entries);
            ItemStack aggregate = rulesMenuAggregate(helper, machine, terminal);
            ModDataComponents.setAggregatePatternOptions(
                    aggregate, new AggregatePatternOptions(false, false, true, true, false, false, false));
            var player = filterMenuPlayer(helper, aggregate);
            withPreference(entries, () -> {
                RecipeIndexService.invalidate();
                var menu = filterSelectionMenu(player, aggregate, helper);
                menu.applySearch(player, "", AggregateSearchMode.INPUTS, 0, UUID.randomUUID());
                Set<AEKey> shown = menu.entries().get(0).inputs().stream()
                        .map(GenericStack::what).collect(java.util.stream.Collectors.toSet());
                IPatternDetails.IInput[] inputs = onlyChild(helper, aggregate).getInputs();
                Set<AEKey> used = java.util.Arrays.stream(inputs)
                        .map(input -> input.getPossibleInputs()[0].what())
                        .collect(java.util.stream.Collectors.toSet());
                assertValueEqual(helper, used, shown,
                        "the pattern uses another ingredient than the screen shows with " + entries);
                helper.assertTrue(used.contains(AEItemKey.of(monitor)), "unexpected panel with " + entries);
                List<AEKey> accepted = java.util.Arrays.stream(inputs)
                        .filter(input -> input.getPossibleInputs()[0].what().equals(AEItemKey.of(monitor)))
                        .flatMap(input -> java.util.Arrays.stream(input.getPossibleInputs()))
                        .map(GenericStack::what).toList();
                assertValueEqual(helper, accepted, List.of(AEItemKey.of(monitor)),
                        "without substitutions the panel input accepts other items with " + entries);
            });
        });
        RecipeIndexService.invalidate();
        helper.succeed();
    }

    /** An ingredient list without a tag, stored in another order than the recipe, which declares coal first. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void craftingPatternUsesTheIngredientTheScreenShows(GameTestHelper helper) {
        AggregateInputSlot fuel = new AggregateInputSlot(
                List.of(stack(Items.CHARCOAL, 1), stack(Items.COAL, 1)), Optional.empty());
        AggregateInputSlot stick = AggregateInputSlot.exact(stack(Items.STICK, 1));
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_torch_machine", new AggregateRecipe(
                "pref-torch", new ResourceLocation("minecraft", "torch"), AggregatePatternKind.CRAFTING,
                List.of(fuel.primary(), stick.primary()), List.of(fuel, stick),
                List.of(stack(Items.TORCH, 4)), 1));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            Set<AEKey> shown = menu.entries().get(0).inputs().stream()
                    .map(GenericStack::what).collect(java.util.stream.Collectors.toSet());
            Set<AEKey> used = java.util.Arrays.stream(onlyChild(helper, aggregate).getInputs())
                    .map(input -> input.getPossibleInputs()[0].what()).collect(java.util.stream.Collectors.toSet());
            assertValueEqual(helper, used, shown, "the pattern uses another ingredient than the screen shows");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void armorTrimPatternMakesTheShownArmor(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipeId = new ResourceLocation("minecraft", "coast_armor_trim_smithing_template_smithing_trim");
        var recipe = (net.minecraft.world.item.crafting.SmithingRecipe)
                level.getRecipeManager().byKey(recipeId).orElseThrow();
        var table = new net.minecraft.world.SimpleContainer(
                new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE),
                new ItemStack(Items.CHAINMAIL_BOOTS), new ItemStack(Items.AMETHYST_SHARD));
        GenericStack result = Objects.requireNonNull(
                GenericStack.fromItemStack(recipe.assemble(table, level.registryAccess())));
        List<AggregateInputSlot> slots = List.of(
                AggregateInputSlot.exact(stack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, 1)),
                new AggregateInputSlot(List.of(stack(Items.CHAINMAIL_BOOTS, 1)),
                        Optional.of(net.minecraft.tags.ItemTags.TRIMMABLE_ARMOR.location())),
                new AggregateInputSlot(List.of(stack(Items.AMETHYST_SHARD, 1)),
                        Optional.of(net.minecraft.tags.ItemTags.TRIM_MATERIALS.location())));
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_trim_machine", new AggregateRecipe(
                "pref-trim", recipeId, AggregatePatternKind.SMITHING,
                slots.stream().map(AggregateInputSlot::primary).toList(), slots, List.of(result), 1));
        withPreference(List.of("minecraft"), () -> assertValueEqual(helper,
                onlyChild(helper, aggregate).getOutputs()[0].what(), result.what(),
                "the pattern makes another armor than the screen shows"));
        helper.succeed();
    }

    /** A chest as a scan stores it: eight of any planks. */
    private static AggregateRecipe chestTagRecipe(String patternId) {
        AggregateInputSlot planks = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 8)), Optional.of(ItemTags.PLANKS.location()));
        return new AggregateRecipe(
                patternId, new ResourceLocation("minecraft", "chest"), AggregatePatternKind.CRAFTING,
                List.of(planks.primary()), List.of(planks), List.of(stack(Items.CHEST, 1)), 1);
    }

    private static AggregateRecipe barrelTagRecipe(String patternId) {
        List<AggregateInputSlot> slots = List.of(
                new AggregateInputSlot(
                        List.of(stack(Items.ACACIA_PLANKS, 6)), Optional.of(ItemTags.PLANKS.location())),
                new AggregateInputSlot(
                        List.of(stack(Items.ACACIA_SLAB, 2)), Optional.of(ItemTags.WOODEN_SLABS.location())));
        return new AggregateRecipe(
                patternId, new ResourceLocation("minecraft", "barrel"), AggregatePatternKind.CRAFTING,
                slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                List.of(stack(Items.BARREL, 1)), 1);
    }

    private static void chooseIngredients(ItemStack aggregate, IngredientChoices choices) {
        ModDataComponents.setAggregatePatternRules(
                aggregate, new AggregatePatternRules(List.of(), Map.of(), Map.of(), Set.of(), choices));
    }

    private static IngredientChoices forRecipe(String patternId, net.minecraft.world.item.Item item) {
        return new IngredientChoices(List.of(), Map.of(patternId, List.of(AEItemKey.of(item))));
    }

    private static IngredientChoices everywhere(net.minecraft.world.item.Item item) {
        return new IngredientChoices(List.of(AEItemKey.of(item)), Map.of());
    }

    private static IPatternDetails child(GameTestHelper helper, ItemStack aggregate, String patternId) {
        for (IPatternDetails child : AggregatePatternExpander.expand(aggregate, helper.getLevel())) {
            if (childIds(List.of(child)).get(0).equals(patternId)) {
                return child;
            }
        }
        throw new GameTestAssertException("recipe " + patternId + " was not published");
    }

    private static AEItemKey definition(GameTestHelper helper, ItemStack aggregate, String patternId) {
        return child(helper, aggregate, patternId).getDefinition();
    }

    private static boolean acceptsInput(
            GameTestHelper helper, IPatternDetails pattern, long multiplier, net.minecraft.world.item.Item item) {
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            if (input.getMultiplier() == multiplier) {
                return input.isValid(AEItemKey.of(item), helper.getLevel());
            }
        }
        throw new GameTestAssertException("pattern has no input with multiplier " + multiplier);
    }

    private static void disableItemSubstitutions(ItemStack aggregate) {
        ModDataComponents.setAggregatePatternOptions(
                aggregate, new AggregatePatternOptions(false, false, false, false, false, false, false));
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void chosenIngredientChangesOnlyItsRecipe(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_one_recipe_machine",
                chestTagRecipe("choice-chest"), barrelTagRecipe("choice-barrel"));
        withPreference(List.of("minecraft"), () -> {
            AEItemKey chest = definition(helper, aggregate, "choice-chest");
            AEItemKey barrel = definition(helper, aggregate, "choice-barrel");
            chooseIngredients(aggregate, forRecipe("choice-chest", Items.BIRCH_PLANKS));
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-chest"), 8),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the chest does not lead with the chosen planks");
            assertValueEqual(helper, definition(helper, aggregate, "choice-barrel"), barrel,
                    "the choice for the chest changed the barrel");
            helper.assertFalse(definition(helper, aggregate, "choice-chest").equals(chest),
                    "the chest kept its definition with another ingredient");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void patternChoiceReachesEveryRecipeThatAcceptsIt(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_everywhere_machine",
                chestTagRecipe("choice-all-chest"), planksProcessingRecipe("choice-all-machine"));
        withPreference(List.of("minecraft"), () -> {
            AEItemKey chest = definition(helper, aggregate, "choice-all-chest");
            AEItemKey machine = definition(helper, aggregate, "choice-all-machine");
            chooseIngredients(aggregate, everywhere(Items.BIRCH_PLANKS));
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-all-chest"), 8),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the pattern choice missed the crafting recipe");
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-all-machine"), 3),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the pattern choice missed the machine recipe");
            chooseIngredients(aggregate, new IngredientChoices(List.of(AEItemKey.of(Items.BIRCH_PLANKS)),
                    Map.of("choice-all-chest", List.of(AEItemKey.of(Items.SPRUCE_PLANKS)))));
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-all-chest"), 8),
                    AEItemKey.of(Items.SPRUCE_PLANKS), "the recipe's own choice does not win");
            chooseIngredients(aggregate, IngredientChoices.EMPTY);
            assertValueEqual(helper, definition(helper, aggregate, "choice-all-chest"), chest,
                    "removing the choices did not restore the chest");
            assertValueEqual(helper, definition(helper, aggregate, "choice-all-machine"), machine,
                    "removing the choices did not restore the machine recipe");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void choosingTheLeadingItemKeepsTheDefinition(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_leading_machine",
                chestTagRecipe("choice-lead-chest"), planksProcessingRecipe("choice-lead-machine"));
        withPreference(List.of("minecraft"), () -> {
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-lead-machine"), 3),
                    AEItemKey.of(Items.OAK_PLANKS), "the test needs oak planks to lead anyway");
            AEItemKey chest = definition(helper, aggregate, "choice-lead-chest");
            AEItemKey machine = definition(helper, aggregate, "choice-lead-machine");
            chooseIngredients(aggregate, everywhere(Items.OAK_PLANKS));
            assertValueEqual(helper, definition(helper, aggregate, "choice-lead-chest"), chest,
                    "picking the leading item replaced the chest pattern");
            assertValueEqual(helper, definition(helper, aggregate, "choice-lead-machine"), machine,
                    "picking the leading item replaced the machine pattern");

            chooseIngredients(aggregate, IngredientChoices.EMPTY);
            disableItemSubstitutions(aggregate);
            AEItemKey strict = definition(helper, aggregate, "choice-lead-machine");
            chooseIngredients(aggregate, everywhere(Items.OAK_PLANKS));
            helper.assertFalse(definition(helper, aggregate, "choice-lead-machine").equals(strict),
                    "without substitution the narrowed machine recipe kept its definition");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void withoutSubstitutionOnlyTheChoiceIsUsed(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_strict_machine",
                chestTagRecipe("choice-strict-chest"), planksProcessingRecipe("choice-strict-picked"),
                planksProcessingRecipe("choice-strict-open"));
        chooseIngredients(aggregate, new IngredientChoices(List.of(), Map.of(
                "choice-strict-chest", List.of(AEItemKey.of(Items.BIRCH_PLANKS)),
                "choice-strict-picked", List.of(AEItemKey.of(Items.BIRCH_PLANKS)))));
        withPreference(List.of("minecraft"), () -> {
            IPatternDetails substituting = child(helper, aggregate, "choice-strict-picked");
            assertValueEqual(helper, leadingInput(helper, substituting, 3), AEItemKey.of(Items.BIRCH_PLANKS),
                    "the chosen planks do not lead with substitution on");
            helper.assertTrue(acceptsInput(helper, substituting, 3, Items.OAK_PLANKS),
                    "with substitution on the other planks are gone");

            disableItemSubstitutions(aggregate);
            Map<String, Long> picked = Map.of("choice-strict-chest", 8L, "choice-strict-picked", 3L);
            picked.forEach((id, multiplier) -> {
                IPatternDetails strict = child(helper, aggregate, id);
                helper.assertTrue(acceptsInput(helper, strict, multiplier, Items.BIRCH_PLANKS),
                        id + " rejects the chosen planks");
                helper.assertFalse(acceptsInput(helper, strict, multiplier, Items.OAK_PLANKS),
                        id + " still accepts other planks");
            });
            IPatternDetails open = child(helper, aggregate, "choice-strict-open");
            helper.assertTrue(acceptsInput(helper, open, 3, Items.BIRCH_PLANKS)
                            && acceptsInput(helper, open, 3, Items.OAK_PLANKS),
                    "a recipe without a choice was narrowed");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void patternsOfOneCatalogChooseSeparately(GameTestHelper helper) {
        ItemStack plain = rulesMenuAggregate(
                helper, "choice_shared_machine", planksProcessingRecipe("choice-shared"));
        ItemStack picked = plain.copy();
        chooseIngredients(picked, forRecipe("choice-shared", Items.BIRCH_PLANKS));
        withPreference(List.of("minecraft"), () -> {
            // The choice goes first, so a result kept per catalog would show up in the other pattern.
            assertValueEqual(helper, leadingInput(helper, onlyChild(helper, picked), 3),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the choice is not used");
            assertValueEqual(helper, leadingInput(helper, onlyChild(helper, plain), 3),
                    AEItemKey.of(Items.OAK_PLANKS), "the choice reached the other pattern");
            assertValueEqual(helper, leadingInput(helper, onlyChild(helper, picked), 3),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the choice was lost");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aChoiceTheRecipeNoLongerAcceptsIsIgnored(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_stale_machine", chestTagRecipe("choice-stale"));
        withPreference(List.of("minecraft"), () -> {
            AEItemKey automatic = definition(helper, aggregate, "choice-stale");
            chooseIngredients(aggregate, forRecipe("choice-stale", Items.STONE));
            assertValueEqual(helper, definition(helper, aggregate, "choice-stale"), automatic,
                    "a choice the recipe rejects changed the pattern");
            chooseIngredients(aggregate, new IngredientChoices(List.of(AEItemKey.of(Items.BIRCH_PLANKS)),
                    Map.of("choice-stale", List.of(AEItemKey.of(Items.STONE)))));
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "choice-stale"), 8),
                    AEItemKey.of(Items.BIRCH_PLANKS), "a stale choice hides the pattern choice");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void choicesSurviveSavingTheItem(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "choice_saved_machine",
                chestTagRecipe("choice-saved-chest"), planksProcessingRecipe("choice-saved-machine-recipe"));
        chooseIngredients(aggregate, everywhere(Items.BIRCH_PLANKS));
        ItemStack loaded = ItemStack.of(aggregate.save(new net.minecraft.nbt.CompoundTag()));
        withPreference(List.of("minecraft"), () -> {
            assertValueEqual(helper,
                    leadingInput(helper, child(helper, loaded, "choice-saved-machine-recipe"), 3),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the saved pattern lost its choice");
            assertValueEqual(helper,
                    AggregatePatternExpander.expand(loaded, helper.getLevel()).stream()
                            .map(IPatternDetails::getDefinition).toList(),
                    AggregatePatternExpander.expand(aggregate, helper.getLevel()).stream()
                            .map(IPatternDetails::getDefinition).toList(),
                    "the saved pattern publishes other children");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void selectionScreenShowsTheChosenIngredient(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(
                helper, "choice_screen_machine", planksProcessingRecipe("choice-screen"));
        chooseIngredients(aggregate, forRecipe("choice-screen", Items.BIRCH_PLANKS));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "=minecraft:birch_planks", AggregateSearchMode.INPUTS, 0, UUID.randomUUID());
            assertValueEqual(helper, menu.entries().size(), 1, "the search does not find the chosen ingredient");
            assertValueEqual(helper, menu.entries().get(0).inputs().get(0).what(),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the tile does not show the chosen ingredient");
        });
        helper.succeed();
    }

    /** A datapack can narrow a recipe after the scan: the list still holds the picked item. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aStaleChoiceKeepsTheStonecuttingRecipe(GameTestHelper helper) {
        AggregateInputSlot input = new AggregateInputSlot(
                List.of(stack(Items.STONE, 1), stack(Items.COBBLESTONE, 1)), Optional.empty());
        assertStaleChoiceIsHarmless(helper, "choice_stale_cutting_machine", new AggregateRecipe(
                "choice-cutting", new ResourceLocation("minecraft", "stone_slab_from_stone_stonecutting"),
                AggregatePatternKind.STONECUTTING, List.of(input.primary()), List.of(input),
                List.of(stack(Items.STONE_SLAB, 2)), 1), Items.COBBLESTONE);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aStaleChoiceKeepsTheSmithingRecipe(GameTestHelper helper) {
        List<AggregateInputSlot> slots = List.of(
                AggregateInputSlot.exact(stack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1)),
                AggregateInputSlot.exact(stack(Items.DIAMOND_SWORD, 1)),
                new AggregateInputSlot(
                        List.of(stack(Items.NETHERITE_INGOT, 1), stack(Items.DIAMOND, 1)), Optional.empty()));
        assertStaleChoiceIsHarmless(helper, "choice_stale_smithing_machine", new AggregateRecipe(
                "choice-smithing", new ResourceLocation("minecraft", "netherite_sword_smithing"),
                AggregatePatternKind.SMITHING, slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                List.of(Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.NETHERITE_SWORD)))),
                1), Items.DIAMOND);
    }

    private static void assertStaleChoiceIsHarmless(
            GameTestHelper helper, String machine, AggregateRecipe recipe, net.minecraft.world.item.Item stale) {
        ItemStack aggregate = rulesMenuAggregate(helper, machine, recipe);
        withPreference(List.of("minecraft"), () -> {
            AEItemKey automatic = definition(helper, aggregate, recipe.patternId());
            chooseIngredients(aggregate, forRecipe(recipe.patternId(), stale));
            assertValueEqual(helper, definition(helper, aggregate, recipe.patternId()), automatic,
                    "a choice the recipe no longer accepts changed the pattern");
        });
        helper.succeed();
    }

    /** Three slots of any planks and one of redstone, as a scan stores a piston. */
    private static AggregateRecipe pistonRecipe(String patternId) {
        AggregateInputSlot planks = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 1)), Optional.of(ItemTags.PLANKS.location()));
        List<AggregateInputSlot> slots = List.of(
                planks, planks, planks, AggregateInputSlot.exact(stack(Items.REDSTONE, 1)));
        return new AggregateRecipe(
                patternId, new ResourceLocation("minecraft", "piston"), AggregatePatternKind.CRAFTING,
                slots.stream().map(AggregateInputSlot::primary).toList(), slots,
                List.of(stack(Items.PISTON, 1)), 1);
    }

    private static Change change(int slot, net.minecraft.world.item.Item own, net.minecraft.world.item.Item all) {
        return new Change(slot, own == null ? null : AEItemKey.of(own), all == null ? null : AEItemKey.of(all));
    }

    private static boolean ownMark(AggregatePatternSelectionMenu menu, String patternId) {
        return menu.tileState(entryIndex(menu, patternId)).ownIngredients();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void recipeWindowListsTheIngredients(GameTestHelper helper) {
        List<AggregateInputSlot> many = new ArrayList<>();
        BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR && item != Items.BARREL
                        && !new ItemStack(item).is(ItemTags.PLANKS))
                .limit(IngredientRow.MAX_ROWS + 1)
                .forEach(item -> many.add(AggregateInputSlot.exact(stack(item, 1))));
        many.add(new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1)), Optional.empty()));
        ItemStack aggregate = rulesMenuAggregate(helper, "window_rows_machine", pistonRecipe("window-piston"),
                new AggregateRecipe("window-many", new ResourceLocation("aeallpattern", "window_many"),
                        AggregatePatternKind.PROCESSING,
                        many.stream().map(AggregateInputSlot::primary).toList(), many,
                        List.of(stack(Items.BARREL, 1)), 1));
        var player = filterMenuPlayer(helper, aggregate);
        Set<AEItemKey> planks = helper.getLevel().registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.ITEM)
                .getTag(ItemTags.PLANKS).orElseThrow().stream()
                .map(holder -> AEItemKey.of(holder.value()))
                .collect(java.util.stream.Collectors.toSet());
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            List<IngredientRow> rows = menu.ingredientRows("window-piston");
            assertValueEqual(helper, rows.size(), 2, "slots of one ingredient did not form one row");
            IngredientRow wood = rows.get(0);
            assertValueEqual(helper, wood.slot(), 0, "wrong first slot of the planks");
            assertValueEqual(helper, wood.automatic(), stack(Items.OAK_PLANKS, 3), "wrong automatic planks");
            assertValueEqual(helper, wood.candidates().get(0), AEItemKey.of(Items.OAK_PLANKS),
                    "the leading planks are not offered first");
            assertValueEqual(helper, Set.copyOf(wood.candidates()), planks, "not all planks are offered");
            helper.assertTrue(wood.recipeChoice() == null && wood.patternChoice() == null,
                    "a pattern without choices reports one");
            assertValueEqual(helper, rows.get(1).slot(), 3, "wrong slot of the redstone");
            assertValueEqual(helper, rows.get(1).automatic(), stack(Items.REDSTONE, 1), "wrong redstone row");
            helper.assertFalse(rows.get(1).choosable(), "redstone has nothing to choose");

            List<IngredientRow> cut = menu.ingredientRows("window-many");
            assertValueEqual(helper, cut.size(), IngredientRow.MAX_ROWS, "too many rows were not cut");
            assertValueEqual(helper, cut.get(0).slot(), IngredientRow.MAX_ROWS + 1,
                    "the choosable row did not come first");
            assertValueEqual(helper, cut.get(1).slot(), 0, "the other rows lost their order");
            helper.assertTrue(menu.ingredientRows("window-unknown").isEmpty(), "an unknown recipe has rows");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ingredientRowsSurviveTheNetwork(GameTestHelper helper) {
        UUID requestId = UUID.randomUUID();
        List<AEItemKey> items = BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR).limit(1024).map(item -> AEItemKey.of(item)).toList();
        assertValueEqual(helper, items.size(), 1024, "the test needs 1,024 items");
        var fluid = new AggregateIngredientRowPayload(requestId, 0, 2, new IngredientRow(
                0, stack(AEFluidKey.of(Fluids.WATER), 1000), List.of(), null, null));
        var large = new AggregateIngredientRowPayload(requestId, 1, 2, new IngredientRow(
                2, stack(Items.OAK_PLANKS, 3), items, items.get(1), items.get(2)));
        var unknown = new AggregateIngredientRowPayload(requestId, 0, 0, null);
        for (var payload : List.of(fluid, large, unknown)) {
            var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            AggregateIngredientRowPayload.STREAM_CODEC.encode(buffer, payload);
            helper.assertTrue(buffer.readableBytes() < 32 * 1024,
                    "the row packet is too large: " + buffer.readableBytes());
            assertValueEqual(helper, AggregateIngredientRowPayload.STREAM_CODEC.decode(buffer), payload,
                    "the row changed on the way");
            buffer.release();
        }

        var player = helper.makeMockPlayer();
        var menu = new AggregatePatternSelectionMenu(
                1, player.getInventory(), null, List.of(), AggregatePatternRules.EMPTY);
        menu.receiveIngredient(requestId, 1, 2, large.row());
        helper.assertTrue(menu.ingredients(requestId) == null, "rows were complete with one missing");
        menu.receiveIngredient(requestId, 0, 2, fluid.row());
        assertValueEqual(helper, menu.ingredients(requestId), List.of(fluid.row(), large.row()),
                "the rows are not in order");
        helper.assertTrue(menu.ingredients(UUID.randomUUID()) == null, "another request has rows");
        UUID next = UUID.randomUUID();
        menu.receiveIngredient(next, 0, 0, null);
        assertValueEqual(helper, menu.ingredients(next), List.of(), "the empty answer is not complete");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void choosingInTheMenuChangesTileAndPattern(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "menu_choice_machine", pistonRecipe("menu-choice"));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
            menu.setIngredients(player, "menu-choice", List.of(change(0, Items.BIRCH_PLANKS, null)));
            assertValueEqual(helper, menu.entries().get(0).inputs().get(0).what(),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the tile does not lead with the choice");
            helper.assertTrue(ownMark(menu, "menu-choice"), "the tile has no mark");
            assertValueEqual(helper, leadingInput(helper, onlyChild(helper, aggregate), 3),
                    AEItemKey.of(Items.BIRCH_PLANKS), "the held pattern does not use the choice");
            IngredientRow row = menu.ingredientRows("menu-choice").get(0);
            assertValueEqual(helper, row.source(), IngredientRow.Source.RECIPE, "wrong source of the row");
            assertValueEqual(helper, row.shown(), AEItemKey.of(Items.BIRCH_PLANKS), "wrong item of the row");
            assertValueEqual(helper, row.automatic().what(), AEItemKey.of(Items.OAK_PLANKS),
                    "the choice changed the automatic item");

            // An item with another choice for the same ingredient replaces the earlier one.
            menu.setIngredients(player, "menu-choice", List.of(change(0, Items.SPRUCE_PLANKS, null)));
            assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate)
                    .ingredients().forRecipe("menu-choice"), List.of(AEItemKey.of(Items.SPRUCE_PLANKS)),
                    "the old pick was not replaced");

            menu.setIngredients(player, "menu-choice", List.of(change(0, null, null)));
            helper.assertFalse(ownMark(menu, "menu-choice"), "the mark stayed after clearing");
            helper.assertFalse(ModDataComponents.hasAggregatePatternRules(aggregate),
                    "clearing left rules on the item");

            chooseIngredients(aggregate, forRecipe("menu-choice", Items.STONE));
            var stale = filterSelectionMenu(player, aggregate, helper);
            stale.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
            helper.assertFalse(ownMark(stale, "menu-choice"), "a pick the recipe rejects marks the tile");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void choosingForTheWholePatternReachesOtherRecipes(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "menu_everywhere_machine",
                pistonRecipe("menu-all-piston"), barrelTagRecipe("menu-all-barrel"));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
            menu.setIngredients(player, "menu-all-piston", List.of(change(0, null, Items.BIRCH_PLANKS)));
            IngredientRow planks = menu.ingredientRows("menu-all-barrel").get(0);
            assertValueEqual(helper, planks.source(), IngredientRow.Source.PATTERN, "the choice did not reach");
            assertValueEqual(helper, planks.shown(), AEItemKey.of(Items.BIRCH_PLANKS), "wrong item");
            helper.assertFalse(ownMark(menu, "menu-all-barrel") || ownMark(menu, "menu-all-piston"),
                    "a choice of the pattern marks tiles");

            menu.setIngredients(player, "menu-all-barrel", List.of(change(1, null, Items.SPRUCE_SLAB)));
            // The planks of the pattern are unchanged here, so they must not move ahead of the slab.
            menu.setIngredients(player, "menu-all-barrel",
                    List.of(change(0, Items.OAK_PLANKS, Items.BIRCH_PLANKS)));
            assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate).ingredients().everywhere(),
                    List.of(AEItemKey.of(Items.SPRUCE_SLAB), AEItemKey.of(Items.BIRCH_PLANKS)),
                    "an unchanged choice of the pattern was written again");
            menu.setIngredients(player, "menu-all-barrel", List.of(change(0, null, null)));
            assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate).ingredients(),
                    new IngredientChoices(List.of(AEItemKey.of(Items.SPRUCE_SLAB)), Map.of()),
                    "clearing for the pattern left a choice of the ingredient");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void invalidIngredientChangesAreIgnored(GameTestHelper helper) {
        AggregateInputSlot planks = new AggregateInputSlot(
                List.of(stack(Items.ACACIA_PLANKS, 3)), Optional.of(ItemTags.PLANKS.location()));
        // Its product is one of the planks, so that item must never be its own ingredient.
        ItemStack aggregate = rulesMenuAggregate(helper, "menu_invalid_machine", new AggregateRecipe(
                "menu-invalid", new ResourceLocation("aeallpattern", "menu_invalid"),
                AggregatePatternKind.PROCESSING, List.of(planks.primary()), List.of(planks),
                List.of(stack(Items.SPRUCE_PLANKS, 1)), 1));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            var before = aggregate.save(new net.minecraft.nbt.CompoundTag());
            menu.setIngredients(player, "menu-invalid", List.of(
                    change(0, Items.STONE, null), change(0, null, Items.STONE),
                    change(0, Items.SPRUCE_PLANKS, null), change(0, Items.BIRCH_PLANKS, Items.STONE),
                    change(99, Items.BIRCH_PLANKS, null)));
            menu.setIngredients(player, "menu-unknown", List.of(change(0, Items.BIRCH_PLANKS, null)));
            assertValueEqual(helper, aggregate.save(new net.minecraft.nbt.CompoundTag()), before,
                    "an invalid change reached the item");
            menu.setIngredients(player, "menu-invalid", List.of(
                    change(99, Items.BIRCH_PLANKS, null), change(0, Items.BIRCH_PLANKS, null)));
            assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate).ingredients(),
                    forRecipe("menu-invalid", Items.BIRCH_PLANKS),
                    "the valid change next to an invalid one is missing");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aRescanKeepsTheOpenMenuUsable(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        ResourceLocation catalyst = new ResourceLocation("aeallpattern", "menu_rescan_machine");
        String machine = "block.aeallpattern.menu_rescan_machine";
        AggregatePatternRef ref = library.put(server, catalyst, machine, List.of(
                libraryRefreshRecipe("rescan-keep", Items.IRON_INGOT),
                libraryRefreshRecipe("rescan-lose", Items.GOLD_INGOT)));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        ModDataComponents.setAggregatePatternRules(aggregate,
                AggregatePatternRules.EMPTY.withManual("rescan-lose", ManualState.FORCED_OFF));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());

        library.replace(server, ref.libraryId(), catalyst, machine,
                List.of(libraryRefreshRecipe("rescan-keep", Items.IRON_INGOT)));
        AggregatePatternExpander.clearCaches();
        AggregatePatternExpander.expand(aggregate, helper.getLevel());

        menu.clickTile(player, entryIndex(menu, "rescan-keep"));
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of("rescan-keep", false)),
                "the click after the rescan was lost: " + stored);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aMenuWithoutItsPatternChangesNothing(GameTestHelper helper) {
        ItemStack first = rulesMenuAggregate(helper, "menu_swap_machine", pistonRecipe("menu-swap"));
        ItemStack otherCatalog = rulesMenuAggregate(helper, "menu_swap_other_machine", pistonRecipe("menu-swap"));
        ItemStack ownRules = first.copy();
        ModDataComponents.setAggregatePatternRules(ownRules,
                AggregatePatternRules.EMPTY.withManual("menu-swap", ManualState.FORCED_OFF));
        withPreference(List.of("minecraft"), () -> {
            for (ItemStack swapped : List.of(otherCatalog, ownRules)) {
                ItemStack opened = first.copy();
                var player = filterMenuPlayer(helper, opened);
                var menu = filterSelectionMenu(player, opened, helper);
                menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
                player.setItemInHand(InteractionHand.MAIN_HAND, swapped);
                var before = swapped.save(new net.minecraft.nbt.CompoundTag());

                menu.setIngredients(player, "menu-swap", List.of(change(0, Items.BIRCH_PLANKS, null)));
                assertValueEqual(helper, swapped.save(new net.minecraft.nbt.CompoundTag()), before,
                        "a choice reached the other pattern");
                menu.clickTile(player, 0);
                assertValueEqual(helper, swapped.save(new net.minecraft.nbt.CompoundTag()), before,
                        "a tile click reached the other pattern");
                menu.clickMenuButton(player, AggregatePatternSelectionMenu.optionButtonId(
                        AggregatePatternConfigMenu.TOGGLE_REMOVE_INPUT_FLUIDS));
                assertValueEqual(helper, swapped.save(new net.minecraft.nbt.CompoundTag()), before,
                        "an option reached the other pattern");
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void searchPagesCarryTheIngredientMark(GameTestHelper helper) {
        List<AggregatePatternSelectionMenu.Entry> entries = List.of(
                new AggregatePatternSelectionMenu.Entry(
                        "mark-own", List.of(stack(Items.STONE, 1)), List.of(stack(Items.STONE_SLAB, 2))),
                new AggregatePatternSelectionMenu.Entry(
                        "mark-none", List.of(stack(Items.STONE, 1)), List.of(stack(Items.STONE_BUTTON, 1))));
        List<AggregatePatternSelectionMenu.TileState> states = List.of(
                AggregatePatternSelectionMenu.TileState.of(
                        false, ManualState.FORCED_OFF, -1, OptionOverrides.NONE, -1, true),
                AggregatePatternSelectionMenu.TileState.of(
                        true, ManualState.FOLLOW, -1, OptionOverrides.NONE, -1, false));
        helper.assertTrue(states.get(0).clicked().ownIngredients(), "a click removed the mark");
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        AggregateSearchResultPayload.STREAM_CODEC.encode(buffer, new AggregateSearchResultPayload(
                UUID.randomUUID(), 0, 1, 0, 1, 2, 1, entries, states));
        assertValueEqual(helper, AggregateSearchResultPayload.STREAM_CODEC.decode(buffer).tileStates(), states,
                "the tile states changed on the way");
        buffer.release();
        helper.succeed();
    }

    /** Position says how many ingredients come before: each takes the leading item of its own slot. */
    @GameTest(template = "empty")
    public static void leadingItemFollowsTheSlotOfTheIngredient(GameTestHelper helper) {
        AggregateInputSlot birchFirst = new AggregateInputSlot(
                List.of(stack(Items.BIRCH_PLANKS, 1), stack(Items.OAK_PLANKS, 1)), Optional.empty());
        AggregateInputSlot oakFirst = new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1)), Optional.empty());
        AggregateRecipe recipe = new AggregateRecipe(
                "position", new ResourceLocation("aeallpattern", "position"), AggregatePatternKind.CRAFTING,
                List.of(birchFirst.primary(), oakFirst.primary()), List.of(birchFirst, oakFirst),
                List.of(stack(Items.CHEST, 1)), 1);
        List<ItemStack> accepted = List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS));
        assertValueEqual(helper, AggregatePatternExpander.leadingItem(accepted, 0, recipe).getItem(),
                Items.BIRCH_PLANKS, "the first ingredient ignores its slot");
        assertValueEqual(helper, AggregatePatternExpander.leadingItem(accepted, 1, recipe).getItem(),
                Items.OAK_PLANKS, "the second ingredient ignores its slot");
        helper.succeed();
    }

    /** Changes the config value and fires the event Forge sends when the file changed on disk. */
    private static void reloadPreference(List<String> entries) {
        AeAllPatternCommonConfig.INGREDIENT_PREFERENCE.set(entries);
        var config = net.minecraftforge.fml.config.ConfigTracker.INSTANCE.fileMap().values().stream()
                .filter(candidate -> candidate.getSpec() == AeAllPatternCommonConfig.SPEC)
                .findFirst().orElseThrow();
        net.minecraftforge.fml.ModList.get().getModContainerById(AeAllPattern.MOD_ID).orElseThrow()
                .dispatchConfigEvent(net.minecraftforge.fml.config.IConfigEvent.reloading(config));
    }

    private static AEKey providedChestPlanks(GameTestHelper helper, PatternProviderBlockEntity provider) {
        List<IPatternDetails> available = provider.getLogic().getAvailablePatterns();
        assertValueEqual(helper, available.size(), 1, "the provider does not publish exactly the chest recipe");
        return leadingInput(helper, available.get(0), 8);
    }

    /** Own batch: the preference stays changed across ticks, so no other test may run meanwhile. */
    @GameTest(batch = "ingredient_preference", template = "empty", timeoutTicks = 100)
    public static void changedPreferenceReachesAPlacedProvider(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        ItemStack aggregate = rulesMenuAggregate(helper, "preference_reload_machine", chestRecipe("pref-reload"));
        long[] generation = new long[1];
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
            provider.getLogic().updatePatterns();
            assertValueEqual(helper, providedChestPlanks(helper, provider), AEItemKey.of(Items.OAK_PLANKS),
                    "the default preference does not lead with the first vanilla planks");
            generation[0] = RecipeIndexService.generation();
            reloadPreference(List.of("minecraft"));
        });
        helper.runAfterDelay(15, () -> {
            assertValueEqual(helper, RecipeIndexService.generation(), generation[0],
                    "an unchanged preference rebuilt every catalog");
            reloadPreference(List.of("minecraft:birch_planks"));
        });
        helper.runAfterDelay(25, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            assertValueEqual(helper, providedChestPlanks(helper, provider), AEItemKey.of(Items.BIRCH_PLANKS),
                    "the placed provider did not observe the changed preference");
            helper.succeed();
        });
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "ingredient_preference")
    public static void restoreIngredientPreference(net.minecraft.server.level.ServerLevel level) {
        AeAllPatternCommonConfig.INGREDIENT_PREFERENCE.set(IngredientPreference.DEFAULT_ENTRIES);
        IngredientPreference.replaceCurrent(IngredientPreference.of(IngredientPreference.DEFAULT_ENTRIES));
        RecipeIndexService.invalidate();
    }

    /** An ingredient can list an empty stack, such as a tag with air; AE2 then offers a null candidate. */
    private static final ResourceLocation EMPTY_CANDIDATE_ID =
            new ResourceLocation("aeallpattern", "empty_candidate");

    static ShapelessRecipe emptyCandidateRecipe() {
        Ingredient logOrNothing = Ingredient.fromValues(Stream.of(
                new Ingredient.ItemValue(new ItemStack(Items.OAK_LOG)), new Ingredient.ItemValue(ItemStack.EMPTY)));
        return new ShapelessRecipe(EMPTY_CANDIDATE_ID, "", CraftingBookCategory.MISC,
                new ItemStack(Items.DIAMOND), NonNullList.of(Ingredient.EMPTY, logOrNothing));
    }

    /** A pattern whose first recipe has the empty candidate; it needs {@link #emptyCandidateRecipe} registered. */
    static ItemStack emptyCandidateAggregate(GameTestHelper helper, String machine) {
        return rulesMenuAggregate(helper, machine,
                new AggregateRecipe(machine + "-empty", EMPTY_CANDIDATE_ID, AggregatePatternKind.CRAFTING,
                        List.of(stack(Items.OAK_LOG, 1)), List.of(stack(Items.DIAMOND, 1)), 1),
                new AggregateRecipe(machine + "-planks", new ResourceLocation("minecraft", "oak_planks"),
                        AggregatePatternKind.CRAFTING,
                        List.of(stack(Items.OAK_LOG, 1)), List.of(stack(Items.OAK_PLANKS, 4)), 1));
    }

    /** A restored crafting job uses AE2's own pattern, which keeps the null candidate. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void craftingCpuSkipsEmptyCandidatesOfAe2Patterns(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipe = emptyCandidateRecipe();
        withRecipe(level.getServer(), recipe, () -> {
            ItemStack[] grid = new ItemStack[9];
            Arrays.fill(grid, ItemStack.EMPTY);
            grid[0] = new ItemStack(Items.OAK_LOG);
            ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern(
                    recipe, grid, new ItemStack(Items.DIAMOND), true, false);
            IPatternDetails pattern = Objects.requireNonNull(PatternDetailsHelper.decodePattern(encoded, level));
            IPatternDetails.IInput input = pattern.getInputs()[0];
            helper.assertTrue(Arrays.stream(input.getPossibleInputs()).anyMatch(Objects::isNull),
                    "the AE2 pattern has no null candidate, so this test proves nothing");
            ListCraftingInventory inventory = new ListCraftingInventory(changed -> { });
            inventory.insert(AEItemKey.of(Items.OAK_LOG), 1, Actionable.MODULATE);

            List<AEKey> templates = new ArrayList<>();
            CraftingCpuHelper.getValidItemTemplates(inventory, input, level)
                    .forEach(template -> templates.add(template.key()));
            // AE2 lists the encoded item and again the matching one.
            assertValueEqual(helper, Set.copyOf(templates), Set.of(AEItemKey.of(Items.OAK_LOG)), "wrong templates");
            helper.assertTrue(CraftingCpuHelper.extractPatternInputs(
                    pattern, inventory, level, new KeyCounter(), new KeyCounter()) != null,
                    "the CPU could not take the ingredient");
        });
        helper.succeed();
    }

    /** AE2's own updatePatterns loops over the candidates of the first child of an aggregate. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void patternProviderAcceptsARecipeWithAnEmptyCandidate(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            withRecipe(helper.getLevel().getServer(), emptyCandidateRecipe(), () -> {
                ItemStack aggregate = emptyCandidateAggregate(helper, "empty_candidate_provider");
                provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
                provider.getLogic().updatePatterns();
                assertValueEqual(helper, provider.getLogic().getAvailablePatterns().stream()
                                .map(pattern -> pattern.getOutputs()[0].what()).toList(),
                        List.of(AEItemKey.of(Items.DIAMOND), AEItemKey.of(Items.OAK_PLANKS)),
                        "not every recipe was published");
            });
            provider.getLogic().getPatternInv().setItemDirect(0, ItemStack.EMPTY);
            provider.getLogic().updatePatterns();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void unknownCatalogLeavesRulesAndOldSelectionAlone(GameTestHelper helper) {
        List<String> ids = List.of("a", "b", "c");
        ItemStack stored = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        AggregatePatternRules rules = AggregatePatternRules.EMPTY
                .withManual("a", ManualState.FORCED_OFF)
                .withRecipeOptions("b", OptionOverrides.NONE.with(3, true))
                .withIngredients(forRecipe("c", Items.BIRCH_PLANKS));
        ModDataComponents.setAggregatePatternRules(stored, rules);
        ModDataComponents.setAggregatePatternSelection(stored, new AggregatePatternSelection(false, List.of("c")));
        ModDataComponents.setAggregatePatternSelectionHash(stored, 1);
        net.minecraft.nbt.CompoundTag storedTag = stored.getTag().copy();
        assertValueEqual(helper, AggregatePatternRulesStore.load(stored, List.of()), rules, "rules were dropped");
        assertValueEqual(helper, stored.getTag(), storedTag, "the item was rewritten");

        ItemStack allOn = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePatternSelection(allOn, new AggregatePatternSelection(false, List.of("b")));
        ItemStack allOff = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePatternSelection(allOff, new AggregatePatternSelection(true, List.of("a")));
        for (ItemStack old : List.of(allOn, allOff)) {
            net.minecraft.nbt.CompoundTag before = old.getTag().copy();
            helper.assertTrue(AggregatePatternRulesStore.load(old, List.of()).isEmpty(), "migrated without ids");
            assertValueEqual(helper, old.getTag(), before, "the old selection was touched");
        }
        AggregatePatternRules on = AggregatePatternRulesStore.load(allOn, ids);
        assertValueEqual(helper, ids.stream().map(on::manualState).toList(),
                List.of(ManualState.FOLLOW, ManualState.FORCED_OFF, ManualState.FOLLOW), "all on with exceptions");
        AggregatePatternRules off = AggregatePatternRulesStore.load(allOff, ids);
        assertValueEqual(helper, ids.stream().map(off::manualState).toList(),
                List.of(ManualState.FORCED_ON, ManualState.FORCED_OFF, ManualState.FORCED_OFF),
                "all off with exceptions");
        helper.succeed();
    }

    /** A pack update can remove an item; the rescan that follows must find the settings again. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void unreadableCatalogKeepsSettingsForTheRescan(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var library = AggregatePatternLibrary.get(server);
        ResourceLocation catalyst = new ResourceLocation("aeallpattern", "lost_recipe_machine");
        String machine = "block.aeallpattern.lost_recipe_machine";
        List<AggregateRecipe> scanned = List.of(
                scannedRecipe("lost-1-raw", "kjs/lost", Items.RAW_IRON, 1),
                scannedRecipe("lost-1-nugget", "kjs/lost_2", Items.IRON_NUGGET, 1),
                scannedRecipe("lost-1-gold", "lost/gold", Items.GOLD_NUGGET, 1));
        AggregatePatternRef ref = library.put(server, catalyst, machine, scanned);
        loseRecipes(helper, ref.libraryId(), scanned.subList(0, 2));
        helper.assertTrue(library.recipes(server, ref.libraryId()).isEmpty(), "an incomplete catalog was returned");

        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        AggregatePatternRules rules = AggregatePatternRules.EMPTY
                .withManual("lost-1-raw", ManualState.FORCED_OFF)
                .withRecipeOptions("lost-1-nugget", OptionOverrides.NONE.with(3, true));
        ModDataComponents.setAggregatePatternRules(aggregate, rules);

        AggregatePatternExpander.expand(aggregate, helper.getLevel());
        assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate), rules,
                "publishing dropped the settings");
        var player = filterMenuPlayer(helper, aggregate);
        ModItems.AGGREGATE_PATTERN.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate), rules,
                "opening the menu dropped the settings");
        filterSelectionMenu(player, aggregate, helper).editRule(player, new AggregateRuleEditPayload(
                AggregateRuleEditPayload.Op.ADD, 0, new RecipeRule(
                        "@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE)));
        assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate), rules,
                "an edit without a catalog was stored");

        ItemStack waiting = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(waiting, ref);
        ModDataComponents.setAggregatePatternSelection(
                waiting, new AggregatePatternSelection(false, List.of("lost-1-raw")));
        var otherPlayer = filterMenuPlayer(helper, waiting);
        var openMenu = filterSelectionMenu(otherPlayer, waiting, helper);

        library.replace(server, ref.libraryId(), catalyst, machine, List.of(
                scannedRecipe("lost-2-nugget", "kjs/lost", Items.IRON_NUGGET, 1),
                scannedRecipe("lost-2-raw", "kjs/lost_2", Items.RAW_IRON, 1)));
        AggregatePatternExpander.clearCaches();
        // The rescan came while this menu was open, so its rules do not know the old selection.
        openMenu.editRule(otherPlayer, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.ADD, 0, new RecipeRule(
                "@minecraft", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE)));
        assertValueEqual(helper, firstInputs(AggregatePatternExpander.expand(waiting, helper.getLevel())),
                List.of(Items.IRON_NUGGET), "an edit replaced the old selection that waited for the catalog");
        assertValueEqual(helper, firstInputs(AggregatePatternExpander.expand(aggregate, helper.getLevel())),
                List.of(Items.IRON_NUGGET), "the pin no longer matches after the rescan");
        assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate), rules,
                "the rescan lost settings");
        helper.succeed();
    }

    /** Rewrites the only page of a catalog without some recipes, as a load that skips them would see it. */
    private static void loseRecipes(GameTestHelper helper, UUID libraryId, List<AggregateRecipe> readable) {
        try {
            Class<?> pageType = Class.forName(AggregatePatternLibrary.class.getName() + "$Page");
            var constructor = pageType.getDeclaredConstructor(List.class);
            constructor.setAccessible(true);
            helper.getLevel().getServer().overworld().getDataStorage().set(
                    AeAllPattern.MOD_ID + "_aggregate_" + libraryId.toString().replace("-", "") + "_0",
                    (net.minecraft.world.level.saveddata.SavedData) constructor.newInstance(readable));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to rewrite the library page", error);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aPickForTheWholePatternKeepsEarlierPicksOfOtherRecipes(GameTestHelper helper) {
        AggregateInputSlot two = new AggregateInputSlot(
                List.of(stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1)), Optional.empty());
        AggregateInputSlot three = new AggregateInputSlot(List.of(
                stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1), stack(Items.SPRUCE_PLANKS, 1)),
                Optional.empty());
        ItemStack aggregate = rulesMenuAggregate(helper, "menu_overlap_machine",
                new AggregateRecipe("overlap-two", new ResourceLocation("aeallpattern", "overlap_two"),
                        AggregatePatternKind.PROCESSING, List.of(two.primary()), List.of(two),
                        List.of(stack(Items.STICK, 1)), 1),
                new AggregateRecipe("overlap-three", new ResourceLocation("aeallpattern", "overlap_three"),
                        AggregatePatternKind.PROCESSING, List.of(three.primary()), List.of(three),
                        List.of(stack(Items.BOWL, 1)), 1));
        var player = filterMenuPlayer(helper, aggregate);
        withPreference(List.of("minecraft"), () -> {
            var menu = filterSelectionMenu(player, aggregate, helper);
            menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
            menu.setIngredients(player, "overlap-two", List.of(change(0, null, Items.BIRCH_PLANKS)));
            menu.setIngredients(player, "overlap-three", List.of(change(0, null, Items.SPRUCE_PLANKS)));
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "overlap-three"), 1),
                    AEItemKey.of(Items.SPRUCE_PLANKS), "the later pick does not lead");
            assertValueEqual(helper, leadingInput(helper, child(helper, aggregate, "overlap-two"), 1),
                    AEItemKey.of(Items.BIRCH_PLANKS), "a pick in another recipe removed the earlier one");
        });
        helper.succeed();
    }

    private static ItemStack rulesMenuAggregate(GameTestHelper helper, String machine, AggregateRecipe... recipes) {
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(
                server, new ResourceLocation("aeallpattern", machine), "block.aeallpattern." + machine, List.of(recipes));
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        return aggregate;
    }

    private static int entryIndex(AggregatePatternSelectionMenu menu, String patternId) {
        for (int index = 0; index < menu.entries().size(); index++) {
            if (menu.entries().get(index).patternId().equals(patternId)) {
                return index;
            }
        }
        throw new GameTestAssertException("entry " + patternId + " is not visible");
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void tileClickCyclesManualState(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "rules_tile_cycle_machine",
                libraryRefreshRecipe("tile-iron", Items.IRON_INGOT),
                libraryRefreshRecipe("tile-gold", Items.GOLD_INGOT));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.editRule(player, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.ADD, -1, new RecipeRule(
                "=minecraft:gold_ingot", AggregateSearchMode.OUTPUTS, RuleAction.EXCLUDE, OptionOverrides.NONE)));
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        int gold = entryIndex(menu, "tile-gold");

        var state = menu.tileState(gold);
        helper.assertTrue(state != null && !state.published() && state.manual() == ManualState.FOLLOW
                        && state.decider() == RuleEvaluator.Decider.RULE && state.ruleIndex() == 0,
                "excluded recipe did not follow its rule: " + state);
        assertValueEqual(helper, menu.selectedCount(), 1L, "excluded recipe was counted as published");

        helper.assertTrue(menu.clickTile(player, gold), "menu rejected the first tile click");
        state = menu.tileState(entryIndex(menu, "tile-gold"));
        helper.assertTrue(state != null && state.published() && state.manual() == ManualState.FORCED_ON
                        && state.decider() == RuleEvaluator.Decider.MANUAL,
                "first click on an excluded recipe did not force it on: " + state);
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of("tile-gold", true))
                        && stored.rules().size() == 1,
                "forced-on state was not stored with the rule: " + stored);
        helper.assertFalse(ModDataComponents.hasAggregatePatternSelection(aggregate),
                "nothing is switched off by hand, but the old selection key exists");

        helper.assertTrue(menu.clickTile(player, entryIndex(menu, "tile-gold")),
                "menu rejected the second tile click");
        state = menu.tileState(entryIndex(menu, "tile-gold"));
        helper.assertTrue(state != null && !state.published() && state.manual() == ManualState.FOLLOW,
                "second click did not return the recipe to its rule: " + state);
        stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().isEmpty(), "follow state stayed stored: " + stored);

        // A forced state the rules agree with flips instead of returning to FOLLOW, so every click
        // flips publication; the client's optimistic prediction matches the server each time.
        clickTileAndCheck(helper, player, menu, "tile-gold", true, ManualState.FORCED_ON);
        menu.editRule(player, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.DELETE, 0, null));
        clickTileAndCheck(helper, player, menu, "tile-gold", false, ManualState.FORCED_OFF);
        clickTileAndCheck(helper, player, menu, "tile-gold", true, ManualState.FOLLOW);
        clickTileAndCheck(helper, player, menu, "tile-gold", false, ManualState.FORCED_OFF);
        helper.succeed();
    }

    /** An older version put back has to find the clicks, and the next expansion has nothing left to write. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void tileClicksStayReadableForOlderVersions(GameTestHelper helper) {
        List<AggregateRecipe> recipes = new ArrayList<>();
        for (int index = 0; index < 12; index++) {
            recipes.add(libraryRefreshRecipe("mirror-" + index, Items.IRON_INGOT));
        }
        ItemStack aggregate = rulesAggregate(helper, "rules_mirror_machine", recipes);
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        // By hash these four would come in the order 11, 3, 2, 5.
        for (String id : List.of("mirror-5", "mirror-11", "mirror-3", "mirror-2")) {
            clickTileAndCheck(helper, player, menu, id, false, ManualState.FORCED_OFF);
        }
        assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(aggregate),
                new AggregatePatternSelection(false, List.of("mirror-2", "mirror-3", "mirror-5", "mirror-11")),
                "the old selection key does not hold the clicks in catalog order");

        net.minecraft.nbt.CompoundTag before = aggregate.getTag().copy();
        assertValueEqual(helper, AggregatePatternExpander.expand(aggregate, helper.getLevel()).size(), 8,
                "the expansion does not match the clicks");
        assertValueEqual(helper, aggregate.getTag(), before, "the expansion wrote the item again");
        helper.succeed();
    }

    /** Otherwise the old key of a pattern from an earlier beta is lost with the chunk, and older versions miss it. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void providerSavesWhatLoadingAPatternWrote(GameTestHelper helper) {
        BlockPos providerPos = new BlockPos(1, 1, 1);
        placePendingProvider(helper, providerPos);
        ItemStack aggregate = rulesAggregate(helper, "rules_saved_machine", List.of(
                libraryRefreshRecipe("saved-on", Items.IRON_INGOT), libraryRefreshRecipe("saved-off", Items.GOLD_INGOT),
                libraryRefreshRecipe("saved-too", Items.COPPER_INGOT)));
        helper.runAfterDelay(10, () -> {
            PatternProviderBlockEntity provider = Objects.requireNonNull(blockEntity(helper, providerPos));
            var logic = provider.getLogic();
            logic.getPatternInv().setItemDirect(0, aggregate);
            // As 0.2.11 beta 3 left it: rules, but nothing for older versions.
            ItemStack stored = logic.getPatternInv().getStackInSlot(0);
            ModDataComponents.setAggregatePatternRules(stored,
                    AggregatePatternRules.EMPTY.withManual("saved-off", ManualState.FORCED_OFF));

            // In one step, because other tests change blocks in the same chunk.
            var chunk = helper.getLevel().getChunkAt(helper.absolutePos(providerPos));
            chunk.setUnsaved(false);
            logic.updatePatterns();
            assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(stored),
                    new AggregatePatternSelection(false, List.of("saved-off")), "the old selection key is missing");
            helper.assertTrue(chunk.isUnsaved(), "the old selection key would not reach the disk");

            chunk.setUnsaved(false);
            logic.updatePatterns();
            helper.assertFalse(chunk.isUnsaved(), "a pattern that is up to date was saved again");

            // An older version lost the key. It comes back with the hash it had before.
            ModDataComponents.clearAggregatePatternSelection(stored);
            chunk.setUnsaved(false);
            logic.updatePatterns();
            assertValueEqual(helper, ModDataComponents.getAggregatePatternSelection(stored),
                    new AggregatePatternSelection(false, List.of("saved-off")), "the old selection key stayed away");
            helper.assertTrue(chunk.isUnsaved(), "the restored selection key would not reach the disk");

            chunk.setUnsaved(false);
            logic.updatePatterns();
            helper.assertFalse(chunk.isUnsaved(), "a restored pattern was saved again");
            chunk.setUnsaved(true);
            helper.succeed();
        });
    }

    private static void clickTileAndCheck(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
            AggregatePatternSelectionMenu menu, String patternId, boolean published, ManualState manual) {
        var before = menu.tileState(entryIndex(menu, patternId));
        helper.assertTrue(menu.clickTile(player, entryIndex(menu, patternId)), "menu rejected a tile click");
        var after = menu.tileState(entryIndex(menu, patternId));
        helper.assertTrue(after != null && after.published() == published && after.manual() == manual,
                "tile click produced " + after + " instead of " + manual + "/" + published + " from " + before);
        var predicted = before.clicked();
        helper.assertTrue(predicted.published() == after.published() && predicted.manual() == after.manual()
                        && predicted.decider() == after.decider(),
                "client prediction " + predicted + " differs from the server state " + after);
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void tileClickPayloadReachesLargeIndices(GameTestHelper helper) {
        List<AggregateRecipe> recipes = new ArrayList<>();
        for (int index = 0; index < 320; index++) {
            recipes.add(libraryRefreshRecipe("wide-" + index, Items.IRON_INGOT));
        }
        net.minecraft.server.MinecraftServer server = helper.getLevel().getServer();
        AggregatePatternRef ref = AggregatePatternLibrary.get(server).put(server,
                new ResourceLocation("aeallpattern", "rules_wide_click_machine"),
                "block.aeallpattern.rules_wide_click_machine", recipes);
        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        ModDataComponents.setAggregatePattern(aggregate, ref);
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        player.containerMenu = menu;
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        helper.assertTrue(menu.entries().size() >= 301, "the first page does not show 301 tiles");

        helper.assertFalse(menu.clickMenuButton(player, 200), "menu button ids still click tiles");
        helper.assertFalse(ModDataComponents.hasAggregatePatternRules(aggregate), "a menu button id changed a tile");

        String first = menu.entries().get(200).patternId();
        String second = menu.entries().get(300).patternId();
        helper.assertTrue(sendTileClick(player, 200), "tile 200 was not clicked");
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of(first, false)),
                "tile 200 click changed the wrong recipes: " + stored);
        helper.assertTrue(sendTileClick(player, 300), "tile 300 was not clicked");
        stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of(first, false, second, false)),
                "tile 300 click changed the wrong recipes: " + stored);
        helper.assertFalse(sendTileClick(player, recipes.size()), "an out-of-range tile was clicked");
        helper.assertTrue(sendTileClick(player, AggregatePatternSelectionMenu.RESET_MANUAL)
                        && !ModDataComponents.hasAggregatePatternRules(aggregate),
                "reset-manual payload did not clear the manual states");

        player.containerMenu = player.inventoryMenu;
        helper.assertFalse(sendTileClick(player, 0), "a tile click reached a closed menu");
        helper.succeed();
    }

    /** Sends a tile click through the payload codec and its server handler. */
    private static boolean sendTileClick(net.minecraft.server.level.ServerPlayer player, int index) {
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            AggregateTileClickPayload.STREAM_CODEC.encode(buffer, new AggregateTileClickPayload(index));
            AggregateTileClickPayload decoded = AggregateTileClickPayload.STREAM_CODEC.decode(buffer);
            return decoded != null && AggregateTileClickPayload.handle(decoded, player);
        } finally {
            buffer.release();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void resetManualWithSearchOnlyClearsHits(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "rules_reset_machine",
                libraryRefreshRecipe("reset-iron", Items.IRON_INGOT),
                libraryRefreshRecipe("reset-gold", Items.GOLD_INGOT),
                libraryRefreshRecipe("reset-copper", Items.COPPER_INGOT));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        menu.clickTile(player, entryIndex(menu, "reset-iron"));
        menu.clickTile(player, entryIndex(menu, "reset-gold"));
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of("reset-iron", false, "reset-gold", false)),
                "published recipes were not forced off by a click: " + stored);

        menu.applySearch(player, "=minecraft:iron_ingot", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        helper.assertTrue(menu.clickTile(player, AggregatePatternSelectionMenu.RESET_MANUAL),
                "menu rejected reset-manual");
        stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.manual().equals(Map.of("reset-gold", false)),
                "reset-manual with a search cleared more or less than its hits: " + stored);
        var iron = menu.tileState(entryIndex(menu, "reset-iron"));
        helper.assertTrue(iron != null && iron.published() && iron.manual() == ManualState.FOLLOW,
                "visible tile was not refreshed after the reset: " + iron);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ruleLimitEnforced(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "rules_limit_machine",
                libraryRefreshRecipe("limit-iron", Items.IRON_INGOT));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        for (int index = 0; index <= AggregatePatternRules.MAX_RULES; index++) {
            menu.editRule(player, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.ADD, -1, new RecipeRule(
                    "rule" + index, AggregateSearchMode.ALL, RuleAction.EXCLUDE, OptionOverrides.NONE)));
        }
        assertValueEqual(helper, menu.rules().size(), AggregatePatternRules.MAX_RULES, "the 33rd rule was accepted");
        var stored = ModDataComponents.getAggregatePatternRules(aggregate);
        helper.assertTrue(stored != null && stored.rules().size() == AggregatePatternRules.MAX_RULES
                        && stored.rules().get(AggregatePatternRules.MAX_RULES - 1).query().equals("rule31"),
                "stored rules are missing or corrupted after the limit: " + stored);
        // Invalid indices are ignored without touching the list.
        menu.editRule(player, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.DELETE, 99, null));
        menu.editRule(player, new AggregateRuleEditPayload(AggregateRuleEditPayload.Op.MOVE_UP, 0, null));
        assertValueEqual(helper, ModDataComponents.getAggregatePatternRules(aggregate), stored,
                "invalid rule edits changed the stored rules");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void previewCountMatchesSearchTotal(GameTestHelper helper) {
        ItemStack aggregate = rulesMenuAggregate(helper, "rules_preview_machine",
                libraryRefreshRecipe("preview-iron", Items.IRON_INGOT),
                libraryRefreshRecipe("preview-gold", Items.GOLD_INGOT),
                libraryRefreshRecipe("preview-certus", AEItems.CERTUS_QUARTZ_CRYSTAL.asItem()));
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        int preview = menu.previewRule(player, UUID.randomUUID(), "@minecraft", AggregateSearchMode.OUTPUTS);
        menu.applySearch(player, "@minecraft", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        assertValueEqual(helper, preview, menu.totalRecipeCount(), "preview count differs from the search total");
        assertValueEqual(helper, preview, 2, "preview counted the wrong recipes");
        assertValueEqual(helper, menu.previewRule(player, UUID.randomUUID(), "   ", AggregateSearchMode.OUTPUTS), -1,
                "a blank preview query was not answered with -1");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ruleToggleRefreshesSearchEntries(GameTestHelper helper) {
        ItemStack aggregate = recipeFilterAggregate(helper, "rsf_toggle_entries_machine");
        var player = filterMenuPlayer(helper, aggregate);
        var menu = filterSelectionMenu(player, aggregate, helper);
        menu.applySearch(player, "", AggregateSearchMode.OUTPUTS, 0, UUID.randomUUID());
        helper.assertTrue(entryReason(menu, "rsf-decompress") == null, "rules off must not mark entries");
        menu.clickMenuButton(player,
                AggregatePatternSelectionMenu.optionButtonId(AggregatePatternConfigMenu.CYCLE_REVERSIBLE_RECIPES));
        assertValueEqual(helper, entryReason(menu, "rsf-decompress"), ExclusionReason.REVERSIBLE,
                "search entries were not refreshed after a rule toggle");
        helper.succeed();
    }

    private static void assertValueEqual(
            GameTestHelper helper, Object actual, Object expected, String message) {
        helper.assertTrue(
                Objects.equals(actual, expected),
                message + " (expected " + expected + ", got " + actual + ")");
    }

    /** Mounts a synthetic provider into AE2 15's internal provider index for isolated planner tests. */
    private static void addGlobalCraftingProvider(ICraftingService service, ICraftingProvider provider) {
        try {
            var field = service.getClass().getDeclaredField("craftingProviders");
            field.setAccessible(true);
            Object providerIndex = field.get(service);
            java.lang.reflect.InvocationHandler handler = (proxy, method, arguments) -> switch (method.getName()) {
                case "getService" -> arguments != null && arguments.length == 1
                        && arguments[0] == ICraftingProvider.class ? provider : null;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> arguments != null && arguments.length == 1 && proxy == arguments[0];
                case "toString" -> "aeallpattern synthetic crafting provider";
                default -> throw new UnsupportedOperationException(method.getName());
            };
            IGridNode node = (IGridNode) java.lang.reflect.Proxy.newProxyInstance(
                    CoreGameTests.class.getClassLoader(), new Class<?>[]{IGridNode.class}, handler);
            providerIndex.getClass().getMethod("addProvider", IGridNode.class).invoke(providerIndex, node);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not mount synthetic AE2 crafting provider", error);
        }
    }

    private static List<String> configuredModIds(String property) {
        String value = System.getProperty(property, "");
        if (value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();
    }
}
