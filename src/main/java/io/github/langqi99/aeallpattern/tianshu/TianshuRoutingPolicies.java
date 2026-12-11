package io.github.langqi99.aeallpattern.tianshu;

import appeng.api.networking.IGrid;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/** Resolves the deterministic network default when more than one router is connected. */
public final class TianshuRoutingPolicies {
    private static final AtomicLong ROUTER_REVISION = new AtomicLong();
    private static final LongAdder RECOMPUTATIONS = new LongAdder();
    private static final Map<IGrid, CachedRouter> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    private TianshuRoutingPolicies() {
    }

    public static boolean isAvailable(IGrid grid) {
        return findRouter(grid) != null;
    }

    public static CraftingRoutePolicy resolve(IGrid grid) {
        TianshuPatternSelectorBlockEntity router = findRouter(grid);
        return router == null ? CraftingRoutePolicy.DEFAULT : router.getRoutingPolicy();
    }

    public static TianshuPatternSelectorBlockEntity findRouter(IGrid grid) {
        if (grid == null) {
            return null;
        }
        long revision = ROUTER_REVISION.get();
        CachedRouter cached = CACHE.get(grid);
        if (cached != null && cached.revision == revision && stillValid(cached.router.get(), grid)) {
            return cached.router.get();
        }
        TianshuPatternSelectorBlockEntity router = computeRouter(grid);
        CACHE.put(grid, new CachedRouter(revision, router));
        return router;
    }

    /** Must be called on every router lifecycle or node state event so cached lookups are recomputed. */
    static void invalidateRouters() {
        ROUTER_REVISION.incrementAndGet();
    }

    /** Number of uncached router computations, for tests. */
    public static long routerRecomputations() {
        return RECOMPUTATIONS.sum();
    }

    private static boolean stillValid(TianshuPatternSelectorBlockEntity router, IGrid grid) {
        // A cached "no router" result has a null referent and is valid for the unchanged revision.
        return router == null
                || !router.isRemoved() && router.getMainNode().isActive() && router.getMainNode().getGrid() == grid;
    }

    private static TianshuPatternSelectorBlockEntity computeRouter(IGrid grid) {
        RECOMPUTATIONS.increment();
        return grid.getActiveMachines(TianshuPatternSelectorBlockEntity.class).stream()
                .min(Comparator
                        .comparing((TianshuPatternSelectorBlockEntity router) ->
                                router.getLevel() == null ? "" : router.getLevel().dimension().location().toString())
                        .thenComparingLong(router -> router.getBlockPos().asLong()))
                .orElse(null);
    }

    private static final class CachedRouter {
        private final long revision;
        private final WeakReference<TianshuPatternSelectorBlockEntity> router;

        private CachedRouter(long revision, TianshuPatternSelectorBlockEntity router) {
            this.revision = revision;
            this.router = new WeakReference<>(router);
        }
    }
}
