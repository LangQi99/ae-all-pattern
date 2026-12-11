package io.github.langqi99.aeallpattern.tianshu;

import appeng.api.networking.IGrid;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.CraftingRoutePolicy;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Resolves the deterministic network default when more than one router is connected. */
public final class TianshuRoutingPolicies {
    private static final AtomicLong ROUTER_REVISION = new AtomicLong();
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
        int size = grid.size();
        CachedRouter cached = CACHE.get(grid);
        if (cached != null && cached.revision == revision && cached.gridSize == size) {
            if (cached.router == null) {
                return null;
            }
            TianshuPatternSelectorBlockEntity router = cached.router.get();
            if (router != null && stillValid(router, grid)) {
                return router;
            }
        }
        TianshuPatternSelectorBlockEntity router = computeRouter(grid);
        CACHE.put(grid, new CachedRouter(revision, size, router, cached == null ? 1 : cached.computations + 1));
        return router;
    }

    /** Must be called on every router lifecycle or node state event so cached lookups are recomputed. */
    static void invalidateRouters() {
        ROUTER_REVISION.incrementAndGet();
    }

    /** Number of uncached router computations performed for this grid, for tests. */
    public static long routerRecomputations(IGrid grid) {
        CachedRouter cached = CACHE.get(grid);
        return cached == null ? 0 : cached.computations;
    }

    private static boolean stillValid(TianshuPatternSelectorBlockEntity router, IGrid grid) {
        return !router.isRemoved() && router.getMainNode().isActive() && router.getMainNode().getGrid() == grid;
    }

    private static TianshuPatternSelectorBlockEntity computeRouter(IGrid grid) {
        return grid.getActiveMachines(TianshuPatternSelectorBlockEntity.class).stream()
                .min(Comparator
                        .comparing((TianshuPatternSelectorBlockEntity router) ->
                                router.getLevel() == null ? "" : router.getLevel().dimension().location().toString())
                        .thenComparingLong(router -> router.getBlockPos().asLong()))
                .orElse(null);
    }

    private static final class CachedRouter {
        private final long revision;
        private final int gridSize;
        /** Null means the grid had no active router at compute time. */
        private final WeakReference<TianshuPatternSelectorBlockEntity> router;
        private final long computations;

        private CachedRouter(long revision, int gridSize, TianshuPatternSelectorBlockEntity router, long computations) {
            this.revision = revision;
            this.gridSize = gridSize;
            this.router = router == null ? null : new WeakReference<>(router);
            this.computations = computations;
        }
    }
}
