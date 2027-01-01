package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.filter.PatternShapes;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilter;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterResult;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeSetFilterSettings;
import io.github.langqi99.aeallpattern.aggregate.filter.RecipeShape;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRulesStore;
import io.github.langqi99.aeallpattern.aggregate.rules.CompiledRules;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import io.github.langqi99.aeallpattern.aggregate.rules.RuleEvaluator;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.entity.player.Player;

public final class AggregatePatternExpander {
    static final int MAX_SPLIT_ITEM_INPUTS = 4096;
    static final TagKey<Item> PROCESSING_CATALYSTS = TagKey.create(
            Registries.ITEM, new ResourceLocation("aeallpattern", "processing_catalysts"));
    /** Starts the id of a pattern that a Pattern Linker publishes; the id of the bound machine follows. */
    public static final String LINKER = "linker:";
    /** Start the hash of the selection or of the rules in the ids of all children of an aggregate pattern. */
    private static final String SELECTION = ":sel=";
    private static final String RULES = ":rules=";
    /** Starts the settings in the id of a published pattern. */
    private static final String OPTIONS = ":options=";

    /**
     * Expanding one child costs an encode+decode round trip through encoded pattern NBT, so a
     * large aggregate would otherwise re-do thousands of those on every provider refresh, for
     * every provider. Expanded details are immutable and shareable, so cache them server-wide
     * keyed by everything the result can depend on. The cap counts aggregates, not children,
     * and comes from {@code aggregateExpansionCacheEntries} (read when a server's cache is
     * created): an evicted aggregate would re-expand everything on the next terminal open, so
     * bases with many aggregates (e.g. Crazy Pattern Providers) need it large.
     */
    private static final Map<MinecraftServer, LinkedHashMap<CacheKey, Expansion>> EXPANSION_CACHE =
            new WeakHashMap<>();

    /**
     * Single-child cache used by {@link #expandRecipe}. Live linker providers re-expand every
     * child on every refresh, so without this a 2000-recipe machine would re-do the whole
     * encode+decode round trip each time. Keyed by everything the result can depend on:
     * the virtual id prefix (caller), the recipe, the option flags and the recipe generation.
     * Sized well above any realistic aggregate recipe count (18k+ is common in kitchen-sink
     * packs) so a full expansion stays cached instead of thrashing.
     */
    private static final int RECIPE_CACHE_MAX_ENTRIES = 200_000;
    private static final Map<MinecraftServer, LinkedHashMap<RecipeCacheKey, IPatternDetails>> RECIPE_EXPANSION_CACHE =
            new WeakHashMap<>();

    /**
     * Cold expansions run across server ticks with a small budget per tick so a multi-thousand
     * recipe aggregate never freezes the server thread. Provider hosts use this path, and so do
     * decoders while a recipe set rule is active ({@link #firstChildOrPending} answers pending on
     * a cold cache); with rules off decoders expand only the first child synchronously, and tests
     * (synchronous mode) keep the full synchronous {@link #expand}.
     */
    private static final long SCHEDULED_BUDGET_NANOS = 2_000_000L;
    private static final int SCHEDULED_MAX_STEPS_PER_TICK = 256;
    private static final Map<MinecraftServer, List<PendingExpansion>> PENDING = new WeakHashMap<>();

    /** True in GameTest runs: the scheduled path then behaves like the synchronous one. */
    private static volatile boolean synchronousMode;

    /**
     * Advances whenever the caches are cleared. A job of an older epoch may hold recipes of a
     * replaced catalog, even when its {@link CacheKey} equals the current one.
     */
    private static long epoch;

    private record CacheKey(
            UUID libraryId, long recipeGeneration, String contentHash, int recipeCount,
            int optionsFlags, int selectionHash, IngredientChoices choices) {
    }

    /** Published children of one aggregate plus the recipe set filter analysis that shaped them. */
    private record Expansion(List<IPatternDetails> children, RecipeSetFilterResult filter) {
    }

    /**
     * Key for the per-child cache: the caller's virtual id prefix plus the whole recipe. The
     * pattern id alone is not enough, a refreshed catalog keeps it while the content changes.
     */
    private record RecipeCacheKey(String prefix, AggregateRecipe recipe, int optionsFlags, long generation) {
    }

    /** Resolved inputs of one expansion request, shared by both paths. */
    private record ExpansionContext(
            AggregatePatternRef ref,
            net.minecraft.server.level.ServerLevel level,
            List<AggregateRecipe> recipes,
            AggregatePatternOptions options,
            CompiledRules rules,
            String virtualIdSuffix,
            CacheKey key,
            Map<CacheKey, Expansion> cache) {
    }

    private static final class PendingExpansion {
        final CacheKey key;
        final long epoch;
        final net.minecraft.server.level.ServerLevel level;
        final AggregatePatternOptions options;
        final CompiledRules rules;
        final String virtualIdSuffix;
        final List<AggregateRecipe> recipes;
        final List<IPatternDetails> partial = new ArrayList<>();
        /** Source recipe of each {@link #partial} child, for the recipe set filters on completion. */
        final List<AggregateRecipe> partialSources = new ArrayList<>();
        final List<Runnable> completionCallbacks = new ArrayList<>();
        int cursor;

        PendingExpansion(ExpansionContext context) {
            this.key = context.key();
            this.epoch = AggregatePatternExpander.epoch;
            this.level = context.level();
            this.options = context.options();
            this.rules = context.rules();
            this.virtualIdSuffix = context.virtualIdSuffix();
            this.recipes = context.recipes();
        }
    }

    private AggregatePatternExpander() {
    }

    /**
     * Drops every cached expansion and outdates the running ones; called when the recipe datapack
     * generation advances or a catalog is replaced.
     */
    public static void clearCaches() {
        epoch++;
        EXPANSION_CACHE.clear();
        RECIPE_EXPANSION_CACHE.clear();
    }

    /**
     * Drops the server's pending scheduled expansions (without running their callbacks, which
     * point at providers of the stopped world) and both expansion caches. Called on server stop
     * so a singleplayer world reload does not keep the old world's providers reachable.
     */
    public static void clearServerState(MinecraftServer server) {
        PENDING.remove(server);
        EXPANSION_CACHE.remove(server);
        RECIPE_EXPANSION_CACHE.remove(server);
    }

    /** GameTest hook: forces the scheduled path to complete synchronously. */
    public static void setSynchronous(boolean value) {
        synchronousMode = value;
    }

    public static boolean isSynchronous() {
        return synchronousMode;
    }

    private static ExpansionContext resolveContext(ItemStack aggregateStack, Level level) {
        AggregatePatternRef ref = ModDataComponents.getAggregatePattern(aggregateStack);
        if (!aggregateStack.is(ModItems.AGGREGATE_PATTERN.get()) || ref == null
                || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return null;
        }
        MinecraftServer server = serverLevel.getServer();
        List<AggregateRecipe> recipes = AggregatePatternLibrary.get(server)
                .preferredRecipes(server, ref.libraryId()).orElse(List.of());
        AggregatePatternOptions savedOptions =
                ModDataComponents.getAggregatePatternOptions(aggregateStack);
        AggregatePatternOptions options = savedOptions == null ? AggregatePatternOptions.DEFAULT : savedOptions;
        // The store migrates a legacy selection and reconciles stored rules with the catalog.
        // Plain patterns skip it, so they never build the id list.
        List<String> currentIds = null;
        AggregatePatternRules rules = AggregatePatternRules.EMPTY;
        if (ModDataComponents.hasAggregatePatternRules(aggregateStack)
                || ModDataComponents.hasAggregatePatternSelection(aggregateStack)) {
            currentIds = recipes.stream().map(AggregateRecipe::patternId).toList();
            rules = AggregatePatternRulesStore.load(aggregateStack, currentIds);
        }
        CompiledRules compiled = CompiledRules.of(rules);
        String virtualIdSuffix = virtualIdSuffix(rules, compiled, currentIds);

        int selectionHash = rules.isEmpty() ? 0 : compiled.stableHash();
        CacheKey key = new CacheKey(
                ref.libraryId(), RecipeIndexService.generation(),
                AggregatePatternLibrary.get(server).find(ref.libraryId())
                        .map(AggregatePatternLibrary.Entry::contentHash).orElse("missing"),
                recipes.size(), options.flags(), selectionHash, rules.ingredients());
        // The choices change no ids, so the rules above were loaded against the view without them.
        recipes = AggregatePatternLibrary.get(server)
                .preferredRecipes(server, ref.libraryId(), rules.ingredients()).orElse(List.of());
        Map<CacheKey, Expansion> cache = expansionCache(server);
        return new ExpansionContext(ref, serverLevel, recipes, options, compiled, virtualIdSuffix, key, cache);
    }

    /**
     * Pattern-wide part of every child's virtual id. Folding the rules into it makes providers
     * observe rule changes the same way they observe option-flag changes. Patterns with manual
     * states only keep the legacy selection suffix, so migrated patterns publish byte-identical
     * virtual ids and running crafting jobs keep their patterns.
     */
    private static String virtualIdSuffix(
            AggregatePatternRules rules, CompiledRules compiled, List<String> currentIds) {
        if (rules.isEmpty()) {
            return "";
        }
        if (rules.hasRulesOrOptions()) {
            return RULES + Integer.toUnsignedString(compiled.stableHash(), 16);
        }
        AggregatePatternSelection legacy = rules.legacySelection(currentIds);
        return legacy.isAllEnabled() ? "" : SELECTION + Integer.toUnsignedString(legacy.hashCode(), 16);
    }

    private static Map<CacheKey, Expansion> expansionCache(MinecraftServer server) {
        return EXPANSION_CACHE.computeIfAbsent(server, ignored -> {
            int maxEntries = AeAllPatternCommonConfig.aggregateExpansionCacheEntries();
            return new LinkedHashMap<>(16, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<CacheKey, Expansion> eldest) {
                    return size() > maxEntries;
                }
            };
        });
    }

    /**
     * One child expansion shared by both the synchronous and the scheduled path; {@code null}
     * when the rules do not publish the recipe or it cannot be expanded.
     */
    private static IPatternDetails expandOne(
            AggregateRecipe recipe,
            AggregatePatternOptions options,
            CompiledRules rules,
            String virtualIdSuffix,
            net.minecraft.server.level.ServerLevel level) {
        try {
            AggregatePatternOptions effective = options;
            if (!rules.isEmpty()) {
                RuleEvaluator.Resolution resolution = rules.resolve(recipe, options);
                if (!resolution.published()) {
                    return null;
                }
                effective = resolution.options();
            }
            return expandRecipe(recipe, effective, level, "aggregate:" + recipe.patternId() + virtualIdSuffix);
        } catch (RuntimeException error) {
            AeAllPattern.LOGGER.debug(
                    "Failed to expand aggregate child {} as {}", recipe.recipeId(), recipe.kind(), error);
            return null;
        }
    }

    /**
     * First publishable child of an aggregate, or {@code pending} when it cannot be known
     * without a full expansion that is now running on the scheduled path.
     */
    public record FirstChild(IPatternDetails child, boolean pending) {
        static final FirstChild NONE = new FirstChild(null, false);
    }

    /**
     * Expands only the first publishable child (cached if possible). Decoders use this instead
     * of the full expansion so slot-validity checks never pay the cost of expanding every child.
     * With a recipe set rule active the first child depends on every child, so a cold cache
     * schedules the full expansion and answers {@code pending} instead of blocking (synchronous
     * mode still expands immediately).
     */
    public static FirstChild firstChildOrPending(ItemStack aggregateStack, Level level) {
        ExpansionContext context = resolveContext(aggregateStack, level);
        if (context == null) {
            return FirstChild.NONE;
        }
        Expansion cached = context.cache().get(context.key());
        if (cached != null) {
            return cached.children().isEmpty() ? FirstChild.NONE : new FirstChild(cached.children().get(0), false);
        }
        if (context.options().recipeFilters().toSettings().isActive()) {
            if (!synchronousMode) {
                expandScheduledWithStatus(aggregateStack, level, null);
                return new FirstChild(null, true);
            }
            List<IPatternDetails> children = expansion(context).children();
            return children.isEmpty() ? FirstChild.NONE : new FirstChild(children.get(0), false);
        }
        for (AggregateRecipe recipe : context.recipes()) {
            IPatternDetails details = expandOne(
                    recipe, context.options(), context.rules(), context.virtualIdSuffix(), context.level());
            if (details != null) {
                return new FirstChild(details, false);
            }
        }
        return FirstChild.NONE;
    }

    /** {@link #firstChildOrPending} reduced to the child; {@code null} while pending. */
    public static IPatternDetails expandFirst(ItemStack aggregateStack, Level level) {
        return firstChildOrPending(aggregateStack, level).child();
    }

    /**
     * Recipe set filter analysis behind the published children: what the rules excluded and why.
     * Expands synchronously when the aggregate is not cached yet; {@code EMPTY} when no rule is active.
     * Server-thread callers outside tests use {@link #cachedFilterResult} instead.
     */
    public static RecipeSetFilterResult filterResult(ItemStack aggregateStack, Level level) {
        if (!recipeFiltersActive(aggregateStack)) {
            return RecipeSetFilterResult.EMPTY;
        }
        ExpansionContext context = resolveContext(aggregateStack, level);
        if (context == null) {
            return RecipeSetFilterResult.EMPTY;
        }
        return expansion(context).filter();
    }

    /**
     * Non-blocking {@link #filterResult} for menus and searches: the cached analysis, {@code EMPTY}
     * when no rule is active, or {@code null} while the aggregate is not expanded yet. A cold
     * aggregate is then expanded on the scheduled path and {@code onReady} (if given) runs once
     * that expansion completes. In synchronous mode the analysis is computed immediately.
     */
    public static RecipeSetFilterResult cachedFilterResult(ItemStack aggregateStack, Level level, Runnable onReady) {
        if (!recipeFiltersActive(aggregateStack)) {
            return RecipeSetFilterResult.EMPTY;
        }
        ExpansionContext context = resolveContext(aggregateStack, level);
        if (context == null) {
            return RecipeSetFilterResult.EMPTY;
        }
        Expansion cached = context.cache().get(context.key());
        if (cached != null) {
            return cached.filter();
        }
        if (synchronousMode) {
            return expansion(context).filter();
        }
        expandScheduledWithStatus(aggregateStack, level, onReady);
        return null;
    }

    /** Cheap check on the stack's own options, before any library lookup. */
    public static boolean recipeFiltersActive(ItemStack aggregateStack) {
        AggregatePatternOptions options = ModDataComponents.getAggregatePatternOptions(aggregateStack);
        return options != null && options.recipeFilters().toSettings().isActive();
    }

    public static List<IPatternDetails> expand(ItemStack aggregateStack, Level level) {
        ExpansionContext context = resolveContext(aggregateStack, level);
        if (context == null) {
            return List.of();
        }
        return expansion(context).children();
    }

    private static Expansion expansion(ExpansionContext context) {
        Expansion cached = context.cache().get(context.key());
        if (cached != null) {
            return cached;
        }

        List<IPatternDetails> expanded = new ArrayList<>(context.recipes().size());
        List<AggregateRecipe> sources = new ArrayList<>(context.recipes().size());
        for (AggregateRecipe recipe : context.recipes()) {
            IPatternDetails details = expandOne(
                    recipe, context.options(), context.rules(), context.virtualIdSuffix(), context.level());
            if (details != null) {
                expanded.add(details);
                sources.add(recipe);
            }
        }
        Expansion result = applyRecipeFilters(sources, expanded, context.options());
        context.cache().put(context.key(), result);
        return result;
    }

    /**
     * Runs the recipe set rules over the published children (after the recipe rules and the
     * per-recipe filters) and drops the excluded ones. With every rule off the children pass
     * through untouched.
     */
    private static Expansion applyRecipeFilters(
            List<AggregateRecipe> sources, List<IPatternDetails> children, AggregatePatternOptions options) {
        RecipeSetFilterSettings settings = options.recipeFilters().toSettings();
        if (!settings.isActive()) {
            return new Expansion(List.copyOf(children), RecipeSetFilterResult.EMPTY);
        }
        List<RecipeShape<AEKey>> shapes = new ArrayList<>(children.size());
        for (int index = 0; index < children.size(); index++) {
            // Unanalysable children (overflowing amounts) stay out of the analysis and are kept.
            RecipeShape<AEKey> shape = PatternShapes.of(sources.get(index), children.get(index));
            if (shape != null) {
                shapes.add(shape);
            }
        }
        RecipeSetFilterResult filter = RecipeSetFilter.analyze(shapes, settings);
        List<IPatternDetails> kept = new ArrayList<>(children.size());
        for (int index = 0; index < children.size(); index++) {
            if (!filter.isExcluded(sources.get(index).patternId())) {
                kept.add(children.get(index));
            }
        }
        return new Expansion(List.copyOf(kept), filter);
    }

    /**
     * Provider-facing expansion. Returns whatever children are published right now; a cold
     * expansion is spread over the following ticks with a tiny per-tick budget, and the given
     * callback re-runs the provider refresh once the complete list is ready. The synchronous
     * {@link #expand} path (and GameTest mode) keeps full immediacy.
     */
    public static List<IPatternDetails> expandScheduled(
            ItemStack aggregateStack, Level level, Runnable onCompletion) {
        return expandScheduledWithStatus(aggregateStack, level, onCompletion).children();
    }

    /**
     * Children published right now plus whether they are the complete list.
     *
     * @param complete {@code false} while a cold expansion is still running; the callback then
     *                 fires once the full list is cached
     */
    public record ScheduledExpansion(List<IPatternDetails> children, boolean complete) {
    }

    /** {@link #expandScheduled} that also reports whether the returned list is complete. */
    public static ScheduledExpansion expandScheduledWithStatus(
            ItemStack aggregateStack, Level level, Runnable onCompletion) {
        ExpansionContext context = resolveContext(aggregateStack, level);
        if (context == null) {
            return new ScheduledExpansion(List.of(), true);
        }
        Expansion cached = context.cache().get(context.key());
        if (cached != null) {
            return new ScheduledExpansion(cached.children(), true);
        }
        if (synchronousMode) {
            return new ScheduledExpansion(expand(aggregateStack, level), true);
        }

        MinecraftServer server = context.level().getServer();
        List<PendingExpansion> jobs = PENDING.computeIfAbsent(server, ignored -> new ArrayList<>());
        for (PendingExpansion job : jobs) {
            if (job.epoch == epoch && job.key.equals(context.key())) {
                if (onCompletion != null) {
                    job.completionCallbacks.add(onCompletion);
                }
                return partialExpansion(job);
            }
        }
        PendingExpansion job = new PendingExpansion(context);
        if (onCompletion != null) {
            job.completionCallbacks.add(onCompletion);
        }
        jobs.add(job);
        return partialExpansion(job);
    }

    /**
     * Incomplete result of a running job. Recipe set rules are applied only on completion, so
     * while one is active the partial children may still contain excluded ones: publish none.
     */
    private static ScheduledExpansion partialExpansion(PendingExpansion job) {
        if (job.options.recipeFilters().toSettings().isActive()) {
            return new ScheduledExpansion(List.of(), false);
        }
        return new ScheduledExpansion(List.copyOf(job.partial), false);
    }

    /** Advances every pending scheduled expansion within the per-tick budget. Server thread only. */
    public static void tickServer(MinecraftServer server) {
        List<PendingExpansion> jobs = PENDING.get(server);
        if (jobs == null || jobs.isEmpty()) {
            return;
        }
        long deadline = System.nanoTime() + SCHEDULED_BUDGET_NANOS;
        List<Runnable> completions = new ArrayList<>();
        java.util.Iterator<PendingExpansion> iterator = jobs.iterator();
        while (iterator.hasNext()) {
            PendingExpansion job = iterator.next();
            if (job.epoch != epoch) {
                iterator.remove();
                completions.addAll(job.completionCallbacks);
                continue;
            }
            int steps = 0;
            while (job.cursor < job.recipes.size() && steps < SCHEDULED_MAX_STEPS_PER_TICK) {
                AggregateRecipe recipe = job.recipes.get(job.cursor++);
                steps++;
                IPatternDetails details = expandOne(recipe, job.options, job.rules, job.virtualIdSuffix, job.level);
                if (details != null) {
                    job.partial.add(details);
                    job.partialSources.add(recipe);
                }
                if (System.nanoTime() >= deadline) {
                    runCompletions(completions);
                    return;
                }
            }
            if (job.cursor >= job.recipes.size()) {
                // Recipe set rules apply here, once; partial lists are withheld while one is active.
                expansionCache(server).put(
                        job.key, applyRecipeFilters(job.partialSources, job.partial, job.options));
                iterator.remove();
                AeAllPattern.LOGGER.info(
                        "Aggregate expansion completed: library={}, recipes={}, callbacks={}",
                        job.key.libraryId(), job.recipes.size(), job.completionCallbacks.size());
                completions.addAll(job.completionCallbacks);
            }
        }
        runCompletions(completions);
    }

    private static void runCompletions(List<Runnable> completions) {
        for (Runnable callback : completions) {
            try {
                callback.run();
            } catch (RuntimeException error) {
                AeAllPattern.LOGGER.debug("Aggregate expansion completion callback failed", error);
            }
        }
    }

    /** Shared child-pattern path used by aggregate items and live linker providers. */
    public static IPatternDetails expandRecipe(
            AggregateRecipe recipe,
            AggregatePatternOptions options,
            net.minecraft.server.level.ServerLevel level,
            String virtualIdPrefix) {
        Map<RecipeCacheKey, IPatternDetails> cache =
                RECIPE_EXPANSION_CACHE.computeIfAbsent(level.getServer(), ignored -> new LinkedHashMap<>(256, 0.75F, true) {
                    @Override
                    protected boolean removeEldestEntry(Map.Entry<RecipeCacheKey, IPatternDetails> eldest) {
                        return size() > RECIPE_CACHE_MAX_ENTRIES;
                    }
                });
        RecipeCacheKey key = new RecipeCacheKey(
                virtualIdPrefix, recipe, options.flags(), RecipeIndexService.generation());
        IPatternDetails cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        IPatternDetails expanded = expandRecipeUncached(recipe, options, level, virtualIdPrefix);
        if (expanded != null) {
            cache.put(key, expanded);
        }
        return expanded;
    }

    private static IPatternDetails expandRecipeUncached(
            AggregateRecipe recipe,
            AggregatePatternOptions options,
            net.minecraft.server.level.ServerLevel level,
            String virtualIdPrefix) {
        if (options.skipProbabilisticMainOutput() && recipe.isProbabilisticOutput(0)) {
            return null;
        }
        // Check the integration-supplied recipe before output metadata is normalized below.
        // On 1.20.1 item damage is stored in NBT, so ignoreOutputComponents would otherwise
        // erase the damaged-tool remainder before the durability filter can recognize it.
        if (options.skipDurabilityConsumingRecipes() && consumesDurability(recipe)) {
            return null;
        }
        if (recipe.kind() == AggregatePatternKind.PROCESSING
                && recipe.outputs().stream().allMatch(stack -> removeOutput(stack.what(), options))) {
            return null;
        }
        AggregateRecipe configuredRecipe = configureOutputs(recipe, options);
        List<AggregateInputSlot> configuredInputs = configuredProcessingInputs(
                configuredRecipe, options, level);
        if (filtersProcessingInputs(options)
                && configuredRecipe.kind() == AggregatePatternKind.PROCESSING
                && configuredInputs.isEmpty()) {
            return null;
        }
        ItemStack encoded = encode(configuredRecipe, level, options);
        if (encoded.isEmpty()) {
            return null;
        }
        IPatternDetails delegate = PatternDetailsHelper.decodePattern(encoded, level);
        if (delegate == null) {
            return null;
        }
        if (options.skipDurabilityConsumingRecipes() && consumesDurability(delegate)) {
            return null;
        }

        ModDataComponents.setVirtualPatternId(encoded, virtualPatternId(virtualIdPrefix, options, configuredInputs));
        AEItemKey definition = AEItemKey.of(encoded);
        if (delegate instanceof IMolecularAssemblerSupportedPattern assemblerPattern) {
            return new AggregateAssemblerPatternDetails(
                    recipe.patternId(), definition, assemblerPattern, recipe.processingTicks());
        }
        return new AggregatePatternDetails(
                recipe.patternId(), definition, delegate, recipe.processingTicks(), configuredInputs,
                options.ignoreInputComponents() && recipe.kind() == AggregatePatternKind.PROCESSING);
    }

    /**
     * Uses AE2's resolved remainder semantics, so crafting recipes supplied by other mods are
     * detected without maintaining a recipe or tool whitelist.
     */
    static boolean consumesDurability(IPatternDetails details) {
        for (IPatternDetails.IInput input : details.getInputs()) {
            for (GenericStack candidate : input.getPossibleInputs()) {
                if (candidate == null) continue;
                if (isDurabilityLoss(candidate.what(), input.getRemainingKey(candidate.what()))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Processing integrations may expose the damaged tool as an ordinary recipe output. */
    static boolean consumesDurability(AggregateRecipe recipe) {
        for (AggregateInputSlot slot : recipe.inputSlots()) {
            for (GenericStack input : slot.alternatives()) {
                for (GenericStack output : recipe.outputs()) {
                    if (isDurabilityLoss(input.what(), output.what())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean isDurabilityLoss(AEKey input, AEKey remainder) {
        if (!(input instanceof AEItemKey before)
                || !(remainder instanceof AEItemKey after)
                || before.getItem() != after.getItem()) {
            return false;
        }
        ItemStack beforeStack = before.getReadOnlyStack();
        ItemStack afterStack = after.getReadOnlyStack();
        return beforeStack.isDamageableItem()
                && afterStack.isDamageableItem()
                && afterStack.getDamageValue() > beforeStack.getDamageValue();
    }

    private static AggregateRecipe configureOutputs(
            AggregateRecipe recipe, AggregatePatternOptions options) {
        if (!options.ignoreOutputComponents()
                && !options.ignoreProbabilisticByproducts()
                && !options.removeOutputFluids()
                && !options.removeOutputChemicals()) {
            return recipe;
        }

        List<GenericStack> outputs = new ArrayList<>(recipe.outputs().size());
        int probabilisticOutputMask = 0;
        for (int sourceIndex = 0; sourceIndex < recipe.outputs().size(); sourceIndex++) {
            boolean probabilistic = recipe.isProbabilisticOutput(sourceIndex);
            if (sourceIndex > 0 && probabilistic && options.ignoreProbabilisticByproducts()) {
                continue;
            }
            GenericStack stack = recipe.outputs().get(sourceIndex);
            if (recipe.kind() == AggregatePatternKind.PROCESSING && removeOutput(stack.what(), options)) {
                continue;
            }
            if (options.ignoreOutputComponents()
                    && stack.what() instanceof AEItemKey itemKey) {
                stack = new GenericStack(AEItemKey.of(itemKey.getItem()), stack.amount());
            }
            if (probabilistic) {
                probabilisticOutputMask |= 1 << outputs.size();
            }
            outputs.add(stack);
        }
        return new AggregateRecipe(
                recipe.patternId(), recipe.recipeId(), recipe.kind(),
                recipe.inputs(), recipe.inputSlots(), outputs,
                probabilisticOutputMask, recipe.processingTicks(), recipe.hiddenIngredients());
    }

    /**
     * Resolves processing-slot alternatives at expansion time so tags follow the current datapack.
     * A custom input view is only needed for alternatives or unit splitting; exact legacy inputs keep
     * delegating to AE2 so their normal container-item semantics remain untouched.
     */
    private static List<AggregateInputSlot> configuredProcessingInputs(
            AggregateRecipe recipe,
            AggregatePatternOptions options,
            net.minecraft.server.level.ServerLevel level) {
        if (recipe.kind() != AggregatePatternKind.PROCESSING) {
            return List.of();
        }

        boolean filtersInputs = filtersProcessingInputs(options);
        List<AggregateInputSlot> slots = filtersInputs
                ? recipe.inputSlots().stream()
                        .filter(slot -> !removeInput(slot, options, level))
                        .toList()
                : recipe.inputSlots();
        if (!options.allowItemSubstitutions()) {
            // Without substitution a picked item is the only one; automatic ones stay open.
            slots = slots.stream().map(AggregateInputSlot::onlyChosen).toList();
        }

        if (options.splitSameItems()) {
            List<AggregateInputSlot> result = new ArrayList<>();
            for (AggregateInputSlot slot : slots) {
                result.addAll(slot.splitUnits(level));
                if (result.size() > MAX_SPLIT_ITEM_INPUTS) {
                    throw new IllegalArgumentException(
                            "split item input count exceeds safety limit " + MAX_SPLIT_ITEM_INPUTS);
                }
            }
            return swapFirstAndLastIfRequested(List.copyOf(result), options);
        }

        if (!filtersInputs
                && !options.swapFirstAndLastInputs()
                && slots.stream().noneMatch(AggregateInputSlot::hasAlternatives)) {
            return List.of();
        }
        List<AggregateInputSlot> resolved = slots.stream()
                .map(slot -> new AggregateInputSlot(slot.resolve(level), Optional.empty()))
                .toList();
        return swapFirstAndLastIfRequested(resolved, options);
    }

    private static List<AggregateInputSlot> swapFirstAndLastIfRequested(
            List<AggregateInputSlot> inputs, AggregatePatternOptions options) {
        if (!options.swapFirstAndLastInputs() || inputs.size() < 2) {
            return inputs;
        }
        List<AggregateInputSlot> reordered = new ArrayList<>(inputs);
        AggregateInputSlot first = reordered.get(0);
        int lastIndex = reordered.size() - 1;
        reordered.set(0, reordered.get(lastIndex));
        reordered.set(lastIndex, first);
        return List.copyOf(reordered);
    }

    private static boolean filtersProcessingInputs(AggregatePatternOptions options) {
        return options.removeProcessingCatalysts()
                || options.removeInputFluids()
                || options.removeInputChemicals();
    }

    private static boolean removeInput(
            AggregateInputSlot slot, AggregatePatternOptions options, Level level) {
        if (options.removeProcessingCatalysts() && slot.viewerCatalyst()) {
            return true;
        }
        return slot.resolve(level).stream().allMatch(stack -> {
            AEKey key = stack.what();
            return options.removeInputFluids() && key instanceof AEFluidKey
                    || options.removeInputChemicals() && isOtherGeneric(key)
                    || options.removeProcessingCatalysts()
                            && key instanceof AEItemKey itemKey
                            && itemKey.toStack().is(PROCESSING_CATALYSTS);
        });
    }

    private static boolean removeOutput(AEKey key, AggregatePatternOptions options) {
        return options.removeOutputFluids() && key instanceof AEFluidKey
                || options.removeOutputChemicals() && isOtherGeneric(key);
    }

    private static boolean isOtherGeneric(AEKey key) {
        return KeyCategory.of(key) == KeyCategory.OTHER_GENERIC;
    }

    /** Expands every item count n into exactly n independent unit inputs. */
    static List<GenericStack> splitItemInputs(List<GenericStack> inputs) {
        long expandedSize = 0;
        for (GenericStack input : inputs) {
            expandedSize += input.what() instanceof AEItemKey ? input.amount() : 1;
            if (expandedSize > MAX_SPLIT_ITEM_INPUTS) {
                throw new IllegalArgumentException(
                        "split item input count exceeds safety limit " + MAX_SPLIT_ITEM_INPUTS);
            }
        }

        List<GenericStack> expanded = new ArrayList<>((int) expandedSize);
        for (GenericStack input : inputs) {
            if (input.what() instanceof AEItemKey) {
                for (long index = 0; index < input.amount(); index++) {
                    expanded.add(new GenericStack(input.what(), 1));
                }
            } else {
                expanded.add(input);
            }
        }
        return List.copyOf(expanded);
    }

    private static String virtualPatternId(
            String prefix,
            AggregatePatternOptions options,
            List<AggregateInputSlot> configuredInputs) {
        String value = prefix + OPTIONS + options.flags();
        if (!configuredInputs.isEmpty()) {
            // Makes refreshed providers observe datapack/tag membership changes without regenerating the item.
            // Crafting jobs are saved with this id, so it must be the same after a restart.
            int hash = 1;
            for (AggregateInputSlot slot : configuredInputs) {
                hash = 31 * hash + slot.stableHash();
            }
            value += ":inputs=" + Integer.toUnsignedString(hash, 16);
        }
        if (value.length() <= 160) {
            return value;
        }
        String suffix = Integer.toUnsignedString(value.hashCode(), 16);
        return value.substring(0, 159 - suffix.length()) + ":" + suffix;
    }

    /** The settings in an id made by {@link #virtualPatternId}. An id that had to be cut only equals itself. */
    static String settingsOf(String virtualPatternId) {
        return virtualPatternId.substring(Math.max(0, virtualPatternId.lastIndexOf(OPTIONS)));
    }

    /**
     * An id made by {@link #virtualPatternId} without the hash that can change while the recipe stays the same: for
     * the Pattern Linker the one that covers the recipe id, otherwise the one of the selection or the rules.
     */
    static String withoutHash(String virtualPatternId) {
        int options = virtualPatternId.lastIndexOf(OPTIONS);
        int hash = virtualPatternId.startsWith(LINKER)
                ? virtualPatternId.lastIndexOf(':', options - 1)
                : Math.max(virtualPatternId.indexOf(SELECTION), virtualPatternId.indexOf(RULES));
        return hash < 0 || options < hash
                ? virtualPatternId
                : virtualPatternId.substring(0, hash) + virtualPatternId.substring(options);
    }

    private static ItemStack encode(
            AggregateRecipe recipe,
            net.minecraft.server.level.ServerLevel level,
            AggregatePatternOptions options) {
        return switch (recipe.kind()) {
            case PROCESSING -> PatternDetailsHelper.encodeProcessingPattern(
                    recipe.inputs().toArray(GenericStack[]::new), recipe.outputs().toArray(GenericStack[]::new));
            case CRAFTING -> encodeCrafting(recipe, level, options);
            case STONECUTTING -> encodeStonecutting(recipe, level, options);
            case SMITHING -> encodeSmithing(recipe, level, options);
        };
    }

    private static ItemStack encodeCrafting(
            AggregateRecipe aggregate,
            net.minecraft.server.level.ServerLevel level,
            AggregatePatternOptions options) {
        ItemStack[] storedGrid = storedCraftingGrid(aggregate.inputs());
        Optional<CraftingRecipe> found = craftingRecipe(aggregate, storedGrid, level);
        if (found.isEmpty()) {
            return ItemStack.EMPTY;
        }
        CraftingRecipe recipe = found.orElseThrow();
        ItemStack[] grid = recipe.getIngredients().isEmpty()
                ? storedGrid
                : craftingGrid(recipe, aggregate);
        if (Arrays.stream(grid).allMatch(ItemStack::isEmpty)) {
            return ItemStack.EMPTY;
        }
        ItemStack output = itemStack(aggregate.outputs().get(0));
        if (output.isEmpty()) {
            output = recipe.getResultItem(level.registryAccess()).copy();
        }
        if (output.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return PatternDetailsHelper.encodeCraftingPattern(
                recipe, grid, output,
                options.allowItemSubstitutions(), options.allowFluidSubstitutions());
    }

    private static Optional<CraftingRecipe> craftingRecipe(
            AggregateRecipe aggregate,
            ItemStack[] storedGrid,
            net.minecraft.server.level.ServerLevel level) {
        Optional<? extends Recipe<?>> byId = level.getRecipeManager().byKey(aggregate.recipeId());
        if (byId.isPresent() && byId.orElseThrow() instanceof CraftingRecipe recipe) {
            return Optional.of(recipe);
        }
        if (Arrays.stream(storedGrid).allMatch(ItemStack::isEmpty)) {
            return Optional.empty();
        }
        return level.getRecipeManager().getRecipeFor(
                RecipeType.CRAFTING,
                craftingContainer(storedGrid),
                level);
    }

    private static ItemStack encodeStonecutting(
            AggregateRecipe aggregate,
            net.minecraft.server.level.ServerLevel level,
            AggregatePatternOptions options) {
        Optional<? extends Recipe<?>> rawRecipe = level.getRecipeManager().byKey(aggregate.recipeId());
        if (rawRecipe.isEmpty() || !(rawRecipe.orElseThrow() instanceof StonecutterRecipe recipe)) {
            return ItemStack.EMPTY;
        }
        AEItemKey input = acceptedItem(aggregate, recipe.getIngredients().get(0)::test, level);
        AEItemKey output = itemKey(aggregate.outputs().get(0));
        // AE2 reads the product from the recipe, and a shifted id can name another cut of the same input.
        if (input == null || output == null
                || !recipe.getResultItem(level.registryAccess()).is(output.getItem())) {
            return ItemStack.EMPTY;
        }
        return PatternDetailsHelper.encodeStonecuttingPattern(
                recipe, input, output, options.allowItemSubstitutions());
    }

    private static ItemStack encodeSmithing(
            AggregateRecipe aggregate,
            net.minecraft.server.level.ServerLevel level,
            AggregatePatternOptions options) {
        Optional<? extends Recipe<?>> rawRecipe = level.getRecipeManager().byKey(aggregate.recipeId());
        if (rawRecipe.isEmpty() || !(rawRecipe.orElseThrow() instanceof SmithingRecipe recipe)) {
            return ItemStack.EMPTY;
        }
        AEItemKey template = acceptedItem(aggregate, recipe::isTemplateIngredient, level);
        AEItemKey base = acceptedItem(aggregate, recipe::isBaseIngredient, level);
        AEItemKey addition = acceptedItem(aggregate, recipe::isAdditionIngredient, level);
        AEItemKey output = itemKey(aggregate.outputs().get(0));
        if (template == null || base == null || addition == null || output == null) {
            return ItemStack.EMPTY;
        }
        return PatternDetailsHelper.encodeSmithingTablePattern(
                recipe, template, base, addition, output,
                options.allowItemSubstitutions());
    }

    private static ItemStack[] craftingGrid(CraftingRecipe recipe, AggregateRecipe aggregate) {
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        List<Ingredient> ingredients = recipe.getIngredients();
        if (recipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            int height = shaped.getHeight();
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    int ingredientIndex = row * width + column;
                    if (ingredientIndex < ingredients.size()) {
                        grid[row * 3 + column] = chooseItem(ingredients, ingredientIndex, aggregate);
                    }
                }
            }
        } else {
            for (int index = 0; index < Math.min(grid.length, ingredients.size()); index++) {
                grid[index] = chooseItem(ingredients, index, aggregate);
            }
        }
        return grid;
    }

    private static ItemStack[] storedCraftingGrid(List<GenericStack> inputs) {
        ItemStack[] grid = new ItemStack[9];
        Arrays.fill(grid, ItemStack.EMPTY);
        for (int index = 0; index < Math.min(grid.length, inputs.size()); index++) {
            AEItemKey key = itemKey(inputs.get(index));
            if (key == null) {
                Arrays.fill(grid, ItemStack.EMPTY);
                return grid;
            }
            grid[index] = key.toStack(1);
        }
        return grid;
    }

    /**
     * The item that leads an ingredient of a recipe built from the recipe manager. It follows the
     * catalog view, so that the pattern uses the item the screen shows. Old catalogs store no
     * alternatives, and a recipe can change after the scan; then the preference decides here.
     *
     * @param position number of non-empty ingredients of the recipe before this one
     * @return one of {@code accepted}; the empty stack only when that list is empty
     */
    public static ItemStack leadingItem(List<ItemStack> accepted, int position, AggregateRecipe aggregate) {
        return shownItem(accepted, position, aggregate)
                .or(() -> automaticItem(accepted, aggregate))
                .orElse(ItemStack.EMPTY);
    }

    /** The accepted item that the view shows; the slot of the ingredient itself is asked first. */
    private static Optional<ItemStack> shownItem(
            List<ItemStack> accepted, int position, AggregateRecipe aggregate) {
        List<AggregateInputSlot> slots = aggregate.inputSlots();
        return Stream.concat(slots.stream().skip(position).limit(1), slots.stream())
                .filter(AggregateInputSlot::hasAlternatives)
                .flatMap(slot -> accepted.stream().filter(stack -> isPrimary(slot, stack)).limit(1))
                .findFirst();
    }

    private static boolean isPrimary(AggregateInputSlot slot, ItemStack stack) {
        if (!(slot.primary().what() instanceof AEItemKey primary)) {
            return false;
        }
        // Tag members are stored without data, while a new tool already carries {Damage:0}.
        return slot.itemTag().isPresent() ? stack.is(primary.getItem()) : primary.matches(stack);
    }

    private static Optional<ItemStack> automaticItem(List<ItemStack> accepted, AggregateRecipe aggregate) {
        Set<ResourceLocation> products = aggregate.outputs().stream()
                .map(output -> output.what().getId())
                .collect(Collectors.toSet());
        return IngredientPreference.current().automatic(
                accepted, stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()),
                Comparator.comparing(AggregatePatternExpander::itemIdentity), products::contains);
    }

    private static ItemStack chooseItem(List<Ingredient> ingredients, int index, AggregateRecipe aggregate) {
        List<ItemStack> accepted = Arrays.stream(ingredients.get(index).getItems())
                .filter(stack -> !stack.isEmpty())
                .toList();
        int position = (int) ingredients.subList(0, index).stream()
                .filter(ingredient -> !ingredient.isEmpty())
                .count();
        return leadingItem(accepted, position, aggregate).copyWithCount(1);
    }

    private static String itemIdentity(ItemStack stack) {
        return PreferredRecipes.identity(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getTag());
    }

    /**
     * The stored item that goes into an ingredient of a stonecutting or smithing pattern. The leading
     * items come first, so a pattern that works keeps its definition. A datapack can narrow a recipe
     * after the scan; then another candidate of a slot takes over, but never a product.
     *
     * @return null when the recipe accepts none of them
     */
    static AEItemKey acceptedItem(AggregateRecipe aggregate, Predicate<ItemStack> accepted, Level level) {
        Set<ResourceLocation> products = aggregate.outputs().stream()
                .map(output -> output.what().getId())
                .collect(Collectors.toSet());
        return Stream.concat(
                        aggregate.inputs().stream(),
                        aggregate.inputSlots().stream()
                                .flatMap(slot -> slot.resolve(level).stream())
                                .filter(stack -> !products.contains(stack.what().getId())))
                .map(AggregatePatternExpander::itemKey)
                .filter(key -> key != null && accepted.test(key.getReadOnlyStack()))
                .findFirst()
                .orElse(null);
    }

    private static AEItemKey itemKey(GenericStack stack) {
        return stack.what() instanceof AEItemKey itemKey ? itemKey : null;
    }

    private static ItemStack itemStack(GenericStack stack) {
        AEItemKey key = itemKey(stack);
        if (key == null) {
            return ItemStack.EMPTY;
        }
        return key.toStack((int) Math.min(Integer.MAX_VALUE, stack.amount()));
    }

    static TransientCraftingContainer craftingContainer(ItemStack[] grid) {
        AbstractContainerMenu menu = new RecipeLookupMenu();
        var items = net.minecraft.core.NonNullList.withSize(9, ItemStack.EMPTY);
        for (int index = 0; index < Math.min(grid.length, items.size()); index++) {
            items.set(index, grid[index]);
        }
        return new TransientCraftingContainer(menu, 3, 3, items);
    }

    /**
     * A named class avoids javac generating an anonymous constructor from Forge's mapped
     * parameter names. Some clean Linux mapping artifacts expose both super-constructor
     * parameters as {@code o}, which makes that generated source-level signature invalid.
     */
    private static final class RecipeLookupMenu extends AbstractContainerMenu {
        private RecipeLookupMenu() {
            super(null, -1);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return false;
        }
    }
}
