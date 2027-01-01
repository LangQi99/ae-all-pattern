package io.github.langqi99.aeallpattern.gametest;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.me.helpers.IGridConnectedBlockEntity;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateInputSlot;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternKind;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderRefreshService;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.binding.BindingSavedData;
import io.github.langqi99.aeallpattern.binding.BlockEntityFingerprint;
import io.github.langqi99.aeallpattern.linker.LinkerOperationOptions;
import io.github.langqi99.aeallpattern.linker.PatternLinkerBlockEntity;
import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import io.github.langqi99.aeallpattern.registry.ModBlocks;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Crafting jobs that run while the server stops must finish after the next start.
 *
 * <p>The seed phase orders them without a working machine, so every craft is still open in the save.
 * The verify phase runs in a fresh process, lets the machine work and expects exactly the order.
 * Patterns are expanded across ticks here, as in a real game: they appear after the job is loaded.</p>
 */
@GameTestHolder(AeAllPattern.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RestartJobGameTests {
    private static final String BATCH = "restart_jobs";
    private static final String PHASE = System.getProperty("aeallpattern.persistencePhase", "");
    private static final String NUMBERED = "restart_job/";

    /**
     * One order on its own network: the provider at {@code pos}, an energy cell south of it and the CPU
     * below the cell, because Advanced AE's quantum core only connects upwards and downwards.
     *
     * @param crafts the expected plan: amount of the product one craft makes, to the number of crafts
     */
    private record Order(BlockPos pos, Block provider, Block cpu,
            List<GenericStack> ingredients, GenericStack products, Map<Long, Long> crafts) {
    }

    private interface Machine {
        /** Publishes the pattern. The machine must not take a craft before the restart. */
        void install(ServerLevel level, BlockPos provider);

        /** Called every tick after the restart until the job is done. */
        void work(ServerLevel level, BlockPos provider, IGrid grid);
    }

    private RestartJobGameTests() {
    }

    @BeforeBatch(batch = BATCH)
    public static void expandAcrossTicks(ServerLevel level) {
        AggregatePatternExpander.setSynchronous(false);
        if (!PHASE.isEmpty()) {
            setRecipes(level, Stream.concat(level.getRecipeManager().getRecipes().stream(), numberedRecipes()));
        }
    }

    @AfterBatch(batch = BATCH)
    public static void restoreExpansionMode(ServerLevel level) {
        AggregatePatternExpander.setSynchronous(true);
        if (!PHASE.isEmpty()) {
            setRecipes(level, level.getRecipeManager().getRecipes().stream()
                    .filter(recipe -> !recipe.id().getPath().startsWith(NUMBERED)));
        }
    }

    /** No chunk of these tests is loaded yet, so the CPUs read their jobs with the recipes set here. */
    private static void setRecipes(ServerLevel level, Stream<RecipeHolder<?>> recipes) {
        level.getRecipeManager().replaceRecipes(recipes.toList());
        RecipeIndexService.invalidate();
    }

    /**
     * Every product here can be made from paper and from feathers. KubeJS numbers such recipes anew on
     * every load; the restart swaps their ids, so the one of the paper belongs to the feathers then.
     */
    private static Stream<RecipeHolder<?>> numberedRecipes() {
        return Stream.of(Items.PAPER, Items.FEATHER).flatMap(item -> {
            var ingredient = Ingredient.of(item);
            return Stream.of(
                    new RecipeHolder<>(numberedId("emerald", item), new ShapelessRecipe("", CraftingBookCategory.MISC,
                            new ItemStack(Items.EMERALD, 2), NonNullList.withSize(1, ingredient))),
                    new RecipeHolder<>(numberedId("amethyst_shard", item), new StonecutterRecipe("",
                            ingredient, new ItemStack(Items.AMETHYST_SHARD, 2))),
                    new RecipeHolder<>(numberedId("echo_shard", item), new SmithingTransformRecipe(Ingredient.of(Items.FLINT),
                            ingredient, Ingredient.of(Items.STICK), new ItemStack(Items.ECHO_SHARD))),
                    new RecipeHolder<>(numberedId("diamond", item), new SmeltingRecipe("", CookingBookCategory.MISC,
                            ingredient, new ItemStack(Items.DIAMOND), 0, 200)));
        });
    }

    private static ResourceLocation numberedId(String product, Item ingredient) {
        boolean first = ingredient == (PHASE.equals("seed") ? Items.PAPER : Items.FEATHER);
        return id("aeallpattern:" + NUMBERED + product + (first ? "" : "_2"));
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 600)
    public static void craftingChildJobFinishesAfterRestart(GameTestHelper helper) {
        var order = new Order(new BlockPos(1160, 80, 1032),
                AEBlocks.PATTERN_PROVIDER.block(), AEBlocks.CRAFTING_STORAGE_1K.block(),
                List.of(stack(Items.OAK_LOG, 3)), stack(Items.OAK_PLANKS, 12), Map.of(4L, 3L));
        run(helper, "CRAFTING", order, new Machine() {
            @Override
            public void install(ServerLevel level, BlockPos provider) {
                insertAggregate(level, provider, new AggregateRecipe("restart-job-planks",
                        id("minecraft:oak_planks"), AggregatePatternKind.CRAFTING,
                        List.of(stack(Items.OAK_LOG, 1)), List.of(stack(Items.OAK_PLANKS, 4)), 1));
            }

            @Override
            public void work(ServerLevel level, BlockPos provider, IGrid grid) {
                place(level, provider.above(), AEBlocks.MOLECULAR_ASSEMBLER.block());
            }
        });
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 600)
    public static void machineChildJobFinishesAfterRestart(GameTestHelper helper) {
        machineChildJob(helper, "MACHINE", new BlockPos(1224, 80, 1032), AEBlocks.CRAFTING_STORAGE_1K.block());
    }

    /** Advanced AE runs jobs in its own copy of AE2's crafting CPU. */
    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 600)
    public static void quantumComputerJobFinishesAfterRestart(GameTestHelper helper) {
        var core = BuiltInRegistries.BLOCK.getOptional(id("advanced_ae:quantum_core"));
        if (core.isEmpty()) {
            helper.succeed();
            return;
        }
        machineChildJob(helper, "QUANTUM_COMPUTER", new BlockPos(1288, 80, 1032), core.get());
    }

    /** Only the second accepted ingredient is in stock, so AE2's own reading of the pattern cannot run. */
    private static void machineChildJob(GameTestHelper helper, String name, BlockPos pos, Block cpu) {
        var order = new Order(pos, AEBlocks.PATTERN_PROVIDER.block(), cpu,
                List.of(stack(Items.ANDESITE, 6)), stack(Items.BRICKS, 9), Map.of(3L, 3L));
        run(helper, name, order, new Machine() {
            @Override
            public void install(ServerLevel level, BlockPos provider) {
                var ingredient = new AggregateInputSlot(
                        List.of(stack(Items.COBBLESTONE, 2), stack(Items.ANDESITE, 2)), Optional.empty());
                insertAggregate(level, provider, new AggregateRecipe("restart-job-bricks",
                        id("aeallpattern:restart_job_bricks"), AggregatePatternKind.PROCESSING,
                        List.of(ingredient.primary()), List.of(ingredient), List.of(stack(Items.BRICKS, 3)), 1));
            }

            @Override
            public void work(ServerLevel level, BlockPos provider, IGrid grid) {
                workChest(level, provider.above(), grid, stack(Items.ANDESITE, 2), stack(Items.BRICKS, 3));
            }
        });
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 1200)
    public static void linkerJobFinishesAfterRestart(GameTestHelper helper) {
        linkerJob(helper, "LINKER", new BlockPos(1352, 80, 1032), Items.RAW_IRON, Items.IRON_INGOT);
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 2400)
    public static void renumberedLinkerJobFinishesAfterRestart(GameTestHelper helper) {
        linkerJob(helper, "RENUMBERED_LINKER", new BlockPos(1672, 80, 1032), Items.PAPER, Items.DIAMOND);
    }

    private static void linkerJob(GameTestHelper helper, String name, BlockPos pos, Item ingredient, Item product) {
        var order = new Order(pos, ModBlocks.PATTERN_LINKER.get(), AEBlocks.CRAFTING_STORAGE_1K.block(),
                List.of(stack(ingredient, 2)), stack(product, 2), Map.of(1L, 2L));
        run(helper, name, order, new Machine() {
            @Override
            public void install(ServerLevel level, BlockPos provider) {
                place(level, provider.above(), Blocks.FURNACE);
                var linker = (PatternLinkerBlockEntity) level.getBlockEntity(provider);
                var furnace = (FurnaceBlockEntity) level.getBlockEntity(provider.above());
                // A furnace with something else in its input slot takes no craft in blocking mode.
                furnace.setItem(0, new ItemStack(Items.DIRT));
                linker.setOperationOptions(new LinkerOperationOptions(true, true, true));
                var adapter = MachineAdapterRegistry.find(level, furnace).orElseThrow();
                BindingSavedData.get(level.getServer()).put(new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                        GlobalPos.of(level.dimension(), provider), GlobalPos.of(level.dimension(), furnace.getBlockPos()),
                        Direction.NORTH, BlockEntityFingerprint.of(linker), BlockEntityFingerprint.of(furnace),
                        adapter.id().toString(), adapter.schemaVersion(), level.getGameTime(), level.getGameTime()));
                linker.refreshPatterns();
            }

            @Override
            public void work(ServerLevel level, BlockPos provider, IGrid grid) {
                var furnace = (FurnaceBlockEntity) level.getBlockEntity(provider.above());
                if (furnace.getItem(0).is(Items.DIRT)) {
                    furnace.setItem(0, ItemStack.EMPTY);
                    furnace.setItem(1, new ItemStack(Items.COAL));
                }
            }
        });
    }

    /** The recipes are scanned again while the job runs, so its pattern has to be found twice. */
    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 2400)
    public static void renumberedCraftingJobFinishesAfterRestart(GameTestHelper helper) {
        renumberedJob(helper, "RENUMBERED_CRAFTING", new BlockPos(1480, 80, 1032),
                AggregatePatternKind.CRAFTING, Stream.of(Items.PAPER), Items.EMERALD, 2, 2);
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 2400)
    public static void renumberedStonecuttingJobFinishesAfterRestart(GameTestHelper helper) {
        renumberedJob(helper, "RENUMBERED_STONECUTTING", new BlockPos(1544, 80, 1032),
                AggregatePatternKind.STONECUTTING, Stream.of(Items.PAPER), Items.AMETHYST_SHARD, 2, 0);
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 2400)
    public static void renumberedSmithingJobFinishesAfterRestart(GameTestHelper helper) {
        renumberedJob(helper, "RENUMBERED_SMITHING", new BlockPos(1608, 80, 1032),
                AggregatePatternKind.SMITHING, Stream.of(Items.FLINT, Items.PAPER, Items.STICK), Items.ECHO_SHARD, 1, 0);
    }

    /**
     * Five crafts from paper in a Molecular Assembler.
     *
     * @param scanAfter products in stock when a player joins and the recipes are scanned again
     */
    private static void renumberedJob(GameTestHelper helper, String name, BlockPos pos, AggregatePatternKind kind,
            Stream<Item> ingredients, Item product, long perCraft, long scanAfter) {
        var items = ingredients.toList();
        var order = new Order(pos, AEBlocks.PATTERN_PROVIDER.block(), AEBlocks.CRAFTING_STORAGE_1K.block(),
                items.stream().map(item -> stack(item, 5)).toList(), stack(product, 5 * perCraft),
                Map.of(perCraft, 5L));
        run(helper, name, order, new Machine() {
            private boolean scanned;

            @Override
            public void install(ServerLevel level, BlockPos provider) {
                insertAggregate(level, provider, scan(level));
            }

            @Override
            public void work(ServerLevel level, BlockPos provider, IGrid grid) {
                place(level, provider.above(), AEBlocks.MOLECULAR_ASSEMBLER.block());
                var stock = grid.getStorageService().getInventory().getAvailableStacks();
                if (!scanned && stock.get(AEItemKey.of(product)) >= scanAfter) {
                    scan(level);
                    AggregatePatternExpander.clearCaches();
                    AggregateProviderRefreshService.requestRefresh(level.getServer());
                    scanned = true;
                }
            }

            /** Stores the recipes with the ids they have now, as the client of a player sends them. */
            private AggregatePatternRef scan(ServerLevel level) {
                var recipes = new ArrayList<AggregateRecipe>();
                for (Item main : List.of(Items.PAPER, Items.FEATHER)) {
                    var recipeId = numberedId(BuiltInRegistries.ITEM.getKey(product).getPath(), main);
                    recipes.add(new AggregateRecipe("restart-job-" + recipeId.getPath(), recipeId, kind,
                            items.stream().map(item -> stack(item == Items.PAPER ? main : item, 1)).toList(),
                            List.of(stack(product, perCraft)), 1));
                }
                return store(level, "restart-job-numbered-" + kind.name().toLowerCase(Locale.ROOT), recipes);
            }
        });
    }

    /** ExtendedAE Plus doubles the crafts: one of 64 and one of 36, both of the same pattern. */
    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 600)
    public static void doubledJobFinishesAfterRestart(GameTestHelper helper) {
        Class<?> doubling;
        try {
            doubling = Class.forName("com.extendedae_plus.api.smartDoubling.ISmartDoublingHolder");
        } catch (ClassNotFoundException absent) {
            helper.succeed();
            return;
        }
        var order = new Order(new BlockPos(1416, 80, 1032),
                AEBlocks.PATTERN_PROVIDER.block(), AEBlocks.CRAFTING_STORAGE_1K.block(),
                List.of(stack(Items.COBBLESTONE, 100)), stack(Items.STONE, 100), Map.of(64L, 1L, 36L, 1L));
        run(helper, "DOUBLED", order, new Machine() {
            @Override
            public void install(ServerLevel level, BlockPos provider) {
                var logic = ((PatternProviderBlockEntity) level.getBlockEntity(provider)).getLogic();
                try {
                    ProviderCompatibilityGameTests.setSmartDoubling(logic, true);
                    doubling.getMethod("eap$setProviderSmartDoublingLimit", int.class).invoke(logic, 64);
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
                insertAggregate(level, provider, new AggregateRecipe("restart-job-stone",
                        id("aeallpattern:restart_job_stone"), AggregatePatternKind.PROCESSING,
                        List.of(stack(Items.COBBLESTONE, 1)), List.of(stack(Items.STONE, 1)), 1));
            }

            @Override
            public void work(ServerLevel level, BlockPos provider, IGrid grid) {
                workChest(level, provider.above(), grid, stack(Items.COBBLESTONE, 1), stack(Items.STONE, 1));
            }
        });
    }

    private static void run(GameTestHelper helper, String name, Order order, Machine machine) {
        if (PHASE.isEmpty()) {
            helper.succeed();
            return;
        }
        ProviderCompatibilityGameTests.prepareRestartChunk(helper, order.pos());
        var sequence = helper.startSequence()
                .thenWaitUntil(() -> ProviderCompatibilityGameTests.assertRestartChunkTicking(helper, order.pos()));
        if (PHASE.equals("seed")) {
            startJob(helper, order, machine, sequence);
        } else {
            finishJob(helper, order, machine, sequence);
        }
        sequence.thenExecute(() -> AeAllPattern.LOGGER.info("RESTART_JOB_{}_{}_PASSED", name, PHASE)).thenSucceed();
    }

    private static void startJob(GameTestHelper helper, Order order, Machine machine, GameTestSequence sequence) {
        var level = helper.getLevel();
        var stock = new Stock();
        var plan = new AtomicReference<Future<ICraftingPlan>>();
        sequence.thenExecute(() -> {
                    place(level, order.pos(), order.provider());
                    place(level, order.pos().south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
                    place(level, order.pos().south().below(), order.cpu());
                })
                .thenWaitUntil(() -> network(helper, order))
                // Block entities tick once the chunk's entities are loaded. Until then a new Pattern Linker
                // still waits to look for its bindings, and misses one that is added meanwhile.
                .thenWaitUntil(() -> helper.assertTrue(
                        level.areEntitiesLoaded(ChunkPos.asLong(order.pos())), "block entities do not tick yet"))
                .thenIdle(2)
                .thenExecute(() -> machine.install(level, order.pos()))
                .thenWaitUntil(() -> helper.assertTrue(
                        network(helper, order).getCraftingService().isCraftable(order.products().what()),
                        "the pattern was not published"))
                .thenExecute(() -> {
                    var grid = network(helper, order);
                    order.ingredients().forEach(stock::add);
                    grid.getStorageService().addGlobalStorageProvider(mounts -> mounts.mount(stock));
                    plan.set(grid.getCraftingService().beginCraftingCalculation(level, requester(helper, order),
                            order.products().what(), order.products().amount(),
                            CalculationStrategy.REPORT_MISSING_ITEMS));
                })
                .thenWaitUntil(() -> helper.assertTrue(plan.get().isDone(), "the crafting calculation is still running"))
                .thenExecute(() -> {
                    var calculated = resultOf(plan.get());
                    helper.assertTrue(craftsOf(calculated).equals(order.crafts()),
                            "expected the crafts " + order.crafts() + ", planned " + craftsOf(calculated));
                    var result = network(helper, order).getCraftingService().submitJob(calculated, null, null, false,
                            requester(helper, order).getActionSource());
                    helper.assertTrue(result.successful(), "no CPU took the job: " + result.errorCode());
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(isBusy(network(helper, order)), "the job was already done before the restart");
                    helper.assertTrue(stock.contents.isEmpty(), "something was crafted before the restart: " + stock);
                });
    }

    private static void finishJob(GameTestHelper helper, Order order, Machine machine, GameTestSequence sequence) {
        var stock = new Stock();
        sequence.thenWaitUntil(() -> helper.assertTrue(
                        isBusy(network(helper, order)), "the crafting CPU came back without its job"))
                .thenExecute(() -> network(helper, order).getStorageService()
                        .addGlobalStorageProvider(mounts -> mounts.mount(stock)))
                .thenWaitUntil(() -> {
                    var grid = network(helper, order);
                    machine.work(helper.getLevel(), order.pos(), grid);
                    helper.assertTrue(!isBusy(grid) && stock.holdsOnly(order.products()),
                            "the restored job did not finish: CPU busy " + isBusy(grid) + ", in stock " + stock
                                    + ", ordered " + order.products());
                });
    }

    /** The provider's network, once it has power and the crafting CPU has joined it. */
    private static IGrid network(GameTestHelper helper, Order order) {
        var provider = helper.getLevel().getBlockEntity(order.pos());
        helper.assertTrue(provider instanceof IGridConnectedBlockEntity, "the provider is missing");
        var node = ((IGridConnectedBlockEntity) provider).getMainNode();
        helper.assertTrue(node.isActive(), "the provider is not online");
        helper.assertFalse(node.getGrid().getCraftingService().getCpus().isEmpty(), "the crafting CPU is not online");
        return node.getGrid();
    }

    private static boolean isBusy(IGrid grid) {
        return grid.getCraftingService().getCpus().stream().anyMatch(ICraftingCPU::isBusy);
    }

    private static ICraftingSimulationRequester requester(GameTestHelper helper, Order order) {
        var provider = (IActionHost) helper.getLevel().getBlockEntity(order.pos());
        return new ICraftingSimulationRequester() {
            @Override
            public IActionSource getActionSource() {
                return IActionSource.ofMachine(provider);
            }

            @Override
            public IGridNode getGridNode() {
                return provider.getActionableNode();
            }
        };
    }

    private static ICraftingPlan resultOf(Future<ICraftingPlan> plan) {
        try {
            return plan.get();
        } catch (InterruptedException | ExecutionException error) {
            throw new IllegalStateException("the crafting calculation failed", error);
        }
    }

    private static Map<Long, Long> craftsOf(ICraftingPlan plan) {
        Map<Long, Long> crafts = new HashMap<>();
        plan.patternTimes().forEach((pattern, times) ->
                crafts.merge(pattern.getPrimaryOutput().amount(), times, Long::sum));
        return crafts;
    }

    private static void insertAggregate(ServerLevel level, BlockPos pos, AggregateRecipe recipe) {
        // The library keeps one catalog per machine, so each recipe gets a machine of its own.
        insertAggregate(level, pos, store(level, recipe.patternId(), List.of(recipe)));
    }

    private static AggregatePatternRef store(ServerLevel level, String machine, List<AggregateRecipe> recipes) {
        var server = level.getServer();
        return AggregatePatternLibrary.get(server).put(server, id("aeallpattern:" + machine),
                "block.aeallpattern.restart_job_machine", recipes);
    }

    private static void insertAggregate(ServerLevel level, BlockPos pos, AggregatePatternRef catalog) {
        var aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        aggregate.set(ModDataComponents.AGGREGATE_PATTERN.get(), catalog);
        var provider = (PatternProviderBlockEntity) level.getBlockEntity(pos);
        provider.getLogic().getPatternInv().setItemDirect(0, aggregate);
        provider.setChanged();
    }

    /** A chest that turns what the provider puts in into products, as a machine beside it would. */
    private static void workChest(
            ServerLevel level, BlockPos pos, IGrid grid, GenericStack ingredients, GenericStack products) {
        place(level, pos, Blocks.CHEST);
        var chest = (ChestBlockEntity) level.getBlockEntity(pos);
        var ingredient = ((AEItemKey) ingredients.what()).getItem();
        int perCraft = (int) ingredients.amount();
        int crafts = chest.countItem(ingredient) / perCraft;
        if (crafts > 0) {
            ContainerHelper.clearOrCountMatchingItems(
                    chest, stack -> stack.is(ingredient), crafts * perCraft, false);
            grid.getStorageService().getInventory().insert(products.what(), crafts * products.amount(),
                    Actionable.MODULATE, IActionSource.empty());
        }
    }

    private static void place(ServerLevel level, BlockPos pos, Block block) {
        if (!level.getBlockState(pos).is(block)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }

    private static GenericStack stack(Item item, long amount) {
        return new GenericStack(AEItemKey.of(item), amount);
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    /** Network storage that is not saved: it holds the ingredients before the restart, the products after it. */
    private static final class Stock implements MEStorage {
        private final KeyCounter contents = new KeyCounter();

        private void add(GenericStack stack) {
            contents.add(stack.what(), stack.amount());
        }

        private boolean holdsOnly(GenericStack stack) {
            return contents.size() == 1 && contents.get(stack.what()) == stack.amount();
        }

        @Override
        public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (mode == Actionable.MODULATE) {
                contents.add(key, amount);
            }
            return amount;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            long extracted = Math.min(amount, contents.get(key));
            if (mode == Actionable.MODULATE) {
                contents.remove(key, extracted);
                contents.removeZeros();
            }
            return extracted;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            out.addAll(contents);
        }

        @Override
        public Component getDescription() {
            return Component.literal("restart job GameTest storage");
        }

        @Override
        public String toString() {
            var text = new StringBuilder("[");
            for (var entry : contents) {
                text.append(text.length() == 1 ? "" : ", ").append(entry.getLongValue()).append(' ').append(entry.getKey());
            }
            return text.append(']').toString();
        }
    }
}
