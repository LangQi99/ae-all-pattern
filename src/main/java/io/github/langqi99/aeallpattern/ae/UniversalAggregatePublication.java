package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import io.github.langqi99.aeallpattern.compat.CompatReport;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Universal fallback for pattern providers without an explicit compat layer.
 *
 * <p>Every provider reaches AE2's grid through {@code NetworkCraftingProviders$ProviderState},
 * which copies {@code getAvailablePatterns()}. Aggregate markers that arrive there come from a
 * host that published the decoder's single marker instead of the children. This class replaces
 * them with the expanded children, but only when the children can also be written into the
 * host's own list: copy-logic hosts check {@code contains} before accepting a push, so
 * publishing children they do not know would create patterns that can never be crafted. If the
 * host list cannot be found the marker is kept (old behaviour) and the host is reported.</p>
 *
 * <p>Runtime helper for the core mixins; it must stay outside the mixin package.</p>
 */
public final class UniversalAggregatePublication {
    private static final Logger LOGGER = LoggerFactory.getLogger("aeallpattern/fallback");
    private static final ThreadLocal<IGridNode> CURRENT_NODE = new ThreadLocal<>();
    private static final Set<String> LOGGED_HOSTS = Collections.synchronizedSet(new java.util.HashSet<>());
    private static final Set<String> WARNED_HOSTS = Collections.synchronizedSet(new java.util.HashSet<>());
    /** Ticks a completion refresh waits for a still-booting node before giving up. */
    private static final int MAX_DEFERRED_TICKS = 200;
    /** Nodes whose completion refresh waits for the grid to finish booting; value = ticks waited. */
    private static final Map<IGridNode, Integer> DEFERRED = new WeakHashMap<>();
    /** Game time of the last completion refresh per node; several jobs completing together refresh once. */
    private static final Map<IGridNode, Long> LAST_REFRESH = new WeakHashMap<>();

    private UniversalAggregatePublication() {
    }

    /**
     * Children of one marker, whether they are the complete list, and whether a recipe set rule
     * is active for the aggregate (then a marker is never published, only complete children).
     */
    record Expansion(List<IPatternDetails> children, boolean complete, boolean rulesActive) {
        Expansion(List<IPatternDetails> children, boolean complete) {
            this(children, complete, false);
        }
    }

    /** Installs the node whose provider {@code addProvider} is mounting; returns the previous one. */
    public static IGridNode enterNode(IGridNode node) {
        IGridNode previous = CURRENT_NODE.get();
        CURRENT_NODE.set(node);
        return previous;
    }

    /** Restores the node {@link #enterNode} replaced. */
    public static void exitNode(IGridNode previous) {
        if (previous == null) {
            CURRENT_NODE.remove();
        } else {
            CURRENT_NODE.set(previous);
        }
    }

    /**
     * Mixin entry from {@code ProviderState.<init>}: expands markers for the node currently being
     * mounted. Without a node, with the option disabled or without markers the original list is
     * returned unchanged.
     */
    public static List<IPatternDetails> publishForCurrentNode(ICraftingProvider provider,
            List<IPatternDetails> published) {
        IGridNode node = CURRENT_NODE.get();
        if (node == null || published == null || !hasMarker(published)) {
            return published;
        }
        try {
            if (!enabled()) {
                return published;
            }
            return publish(provider, published, node.getLevel(), () -> requestRefresh(node));
        } catch (RuntimeException error) {
            // Never let an unknown host break AE2's addProvider: keep its original publication.
            warnOnce(provider, error);
            return published;
        }
    }

    /**
     * Replaces aggregate markers in {@code published} with their children.
     *
     * @param onColdExpansionDone re-mounts the provider once a cold expansion has finished
     * @return {@code published} itself when it holds no marker
     */
    public static List<IPatternDetails> publish(ICraftingProvider provider, List<IPatternDetails> published,
            Level level, Runnable onColdExpansionDone) {
        if (level == null) {
            return published;
        }
        return publishWithStatus(provider, published, marker -> {
            var stack = marker.getDefinition().toStack();
            var result = AggregatePatternExpander.expandScheduledWithStatus(stack, level, onColdExpansionDone);
            return new Expansion(result.children(), result.complete(),
                    AggregatePatternExpander.recipeFiltersActive(stack));
        });
    }

    /** Test overload: the expander always returns the complete child list. */
    static List<IPatternDetails> publish(Object provider, List<IPatternDetails> published,
            Function<AggregatePatternMarkerDetails, List<IPatternDetails>> expander) {
        return publishWithStatus(provider, published, marker -> new Expansion(expander.apply(marker), true));
    }

    static List<IPatternDetails> publishWithStatus(Object provider, List<IPatternDetails> published,
            Function<AggregatePatternMarkerDetails, Expansion> expander) {
        if (published == null || !hasMarker(published)) {
            return published;
        }
        try {
            return expandMarkers(provider, published, expander);
        } catch (RuntimeException error) {
            // Unexpected host list (custom, typed, broken): fail closed with the original list.
            warnOnce(provider, error);
            CompatReport.markUnsupportedHost(provider.getClass().getName());
            return published;
        }
    }

    private static List<IPatternDetails> expandMarkers(Object provider, List<IPatternDetails> published,
            Function<AggregatePatternMarkerDetails, Expansion> expander) {
        // Snapshot first: the published list may be the host field the augmenter rewrites.
        List<IPatternDetails> snapshot = new ArrayList<>(published);
        Set<IPatternDetails> result = new LinkedHashSet<>(snapshot.size());
        for (IPatternDetails pattern : snapshot) {
            if (!(pattern instanceof AggregatePatternMarkerDetails marker)) {
                result.add(pattern);
                continue;
            }
            if (marker.isPlaceholder() && !marker.isPending()) {
                continue;
            }
            Expansion expansion = expander.apply(marker);
            if (marker.isPending() || (expansion != null && expansion.rulesActive())) {
                publishFiltered(provider, published, marker, expansion, result);
                continue;
            }
            List<IPatternDetails> children = expansion == null ? List.of() : expansion.children();
            boolean complete = expansion != null && expansion.complete();
            if (children.isEmpty()) {
                // Nothing is expanded yet. The first child goes to the grid, not the marker: a job keeps the
                // pattern it was planned with, and the marker is gone once the others follow.
                children = List.of(marker.delegate());
                complete = false;
            }
            if (HostPatternListAugmenter.augment(provider, published, marker, children, complete)) {
                result.addAll(children);
                logHandled(provider.getClass());
            } else {
                // Fail closed: the host would refuse children it does not hold itself.
                result.add(marker);
                CompatReport.markUnsupportedHost(provider.getClass().getName());
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Markers of an aggregate with a recipe set rule: a pending marker, or a normal one the host
     * may have decoded under an older recipe generation (its delegate can be excluded now). Only
     * the complete filtered children are published, never partial ones, and the marker itself
     * only as a fail-closed fallback while its delegate is still one of the kept children. The
     * caller has already called the expander, which scheduled the expansion and registered the
     * completion refresh that re-reads the host once it is done.
     */
    private static void publishFiltered(Object provider, List<IPatternDetails> published,
            AggregatePatternMarkerDetails marker, Expansion expansion, Set<IPatternDetails> result) {
        if (expansion == null || !expansion.complete() || expansion.children().isEmpty()) {
            return;
        }
        if (HostPatternListAugmenter.augment(provider, published, marker, expansion.children(), true)) {
            result.addAll(expansion.children());
            logHandled(provider.getClass());
        } else {
            // Fail closed: the host would refuse children it does not hold itself.
            if (!marker.isPlaceholder() && expansion.children().contains(marker.delegate())) {
                result.add(marker);
            }
            CompatReport.markUnsupportedHost(provider.getClass().getName());
        }
    }

    /** Drops completion refreshes still waiting for a grid; called on server stop. */
    public static void clearDeferredState() {
        synchronized (DEFERRED) {
            DEFERRED.clear();
        }
        synchronized (LAST_REFRESH) {
            LAST_REFRESH.clear();
        }
    }

    /** Server tick: runs completion refreshes that waited for their grid to boot. */
    public static void tickServer() {
        List<IGridNode> ready = new ArrayList<>();
        synchronized (DEFERRED) {
            if (DEFERRED.isEmpty()) {
                return;
            }
            Iterator<Map.Entry<IGridNode, Integer>> iterator = DEFERRED.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<IGridNode, Integer> entry = iterator.next();
                IGridNode node = entry.getKey();
                if (node == null) {
                    iterator.remove();
                } else if (node.isActive()) {
                    iterator.remove();
                    ready.add(node);
                } else if (entry.getValue() >= MAX_DEFERRED_TICKS) {
                    iterator.remove();
                } else {
                    entry.setValue(entry.getValue() + 1);
                }
            }
        }
        ready.forEach(UniversalAggregatePublication::refresh);
    }

    /** Completion callback of a cold expansion: re-mount the provider so it re-reads its host. */
    static void requestRefresh(IGridNode node) {
        if (node.isActive()) {
            refresh(node);
        } else if (gridOf(node) != null) {
            // Still booting: refresh once the node is active instead of losing the remaining children.
            synchronized (DEFERRED) {
                DEFERRED.putIfAbsent(node, 0);
            }
        }
    }

    private static void refresh(IGridNode node) {
        IGrid grid = gridOf(node);
        if (grid == null || !node.isActive()) {
            return;
        }
        long now = node.getLevel().getGameTime();
        synchronized (LAST_REFRESH) {
            Long last = LAST_REFRESH.put(node, now);
            if (last != null && last == now) {
                return;
            }
        }
        grid.getCraftingService().refreshNodeCraftingProvider(node);
    }

    private static IGrid gridOf(IGridNode node) {
        try {
            return node.getGrid();
        } catch (RuntimeException destroyed) {
            return null;
        }
    }

    private static boolean hasMarker(List<IPatternDetails> published) {
        for (IPatternDetails pattern : published) {
            if (pattern instanceof AggregatePatternMarkerDetails) {
                return true;
            }
        }
        return false;
    }

    /**
     * Test-only switch that wins over the config option. GameTests must not toggle the real
     * option: Forge autosaves the config file and its file watcher reloads it on another
     * thread, which can restore the disabled value after the test already reset it.
     */
    private static Boolean enabledOverride;

    public static void overrideEnabledForTests(Boolean value) {
        enabledOverride = value;
    }

    private static boolean enabled() {
        Boolean override = enabledOverride;
        if (override != null) {
            return override;
        }
        try {
            return AeAllPatternCommonConfig.UNIVERSAL_PROVIDER_FALLBACK.get();
        } catch (IllegalStateException notLoaded) {
            return AeAllPatternCommonConfig.UNIVERSAL_PROVIDER_FALLBACK.getDefault();
        }
    }

    private static void warnOnce(Object provider, RuntimeException error) {
        String host = provider == null ? "null" : provider.getClass().getName();
        if (WARNED_HOSTS.add(host)) {
            LOGGER.warn("universal fallback skipped for {}: unexpected pattern list", host, error);
        }
    }

    private static void logHandled(Class<?> host) {
        if (LOGGED_HOSTS.add(host.getName())) {
            LOGGER.info("handled via universal fallback: {} (pattern list field: {})",
                    host.getName(), HostPatternListAugmenter.cachedPath(host));
        }
    }
}
