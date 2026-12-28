package io.github.langqi99.aeallpattern.aggregate;

import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** Refreshes loaded AE2 pattern providers after server recipes finish reloading. */
public final class AggregateProviderRefreshService {
    private static final Map<MinecraftServer, TrackedProviders> PROVIDERS =
            new WeakHashMap<>();
    private static final Map<MinecraftServer, Long> PENDING = new WeakHashMap<>();
    private static final Map<MinecraftServer, Long> REFRESHED = new WeakHashMap<>();

    private AggregateProviderRefreshService() {
    }

    /** Weakly held owner compared by identity; stays hashable after the owner is collected. */
    private static final class OwnerRef extends WeakReference<Object> {
        private final int hash;

        OwnerRef(Object owner, ReferenceQueue<Object> queue) {
            super(owner, queue);
            this.hash = System.identityHashCode(owner);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof OwnerRef ref)) {
                return false;
            }
            Object owner = get();
            return owner != null && owner == ref.get();
        }
    }

    /** Insertion-ordered, identity-keyed, weak set of providers with their refresh callbacks. */
    static final class TrackedProviders {
        private final Map<OwnerRef, Consumer<Object>> providers = new LinkedHashMap<>();
        private final ReferenceQueue<Object> collected = new ReferenceQueue<>();

        void track(Object owner, Consumer<Object> refresh) {
            purgeCollected();
            providers.putIfAbsent(new OwnerRef(owner, collected), refresh);
        }

        /** Live owners with their callbacks in tracking order. */
        List<Map.Entry<Object, Consumer<Object>>> snapshot() {
            purgeCollected();
            List<Map.Entry<Object, Consumer<Object>>> live = new ArrayList<>(providers.size());
            for (Map.Entry<OwnerRef, Consumer<Object>> entry : providers.entrySet()) {
                Object owner = entry.getKey().get();
                if (owner != null) {
                    live.add(Map.entry(owner, entry.getValue()));
                }
            }
            return live;
        }

        int size() {
            purgeCollected();
            return providers.size();
        }

        private void purgeCollected() {
            Reference<?> ref;
            while ((ref = collected.poll()) != null) {
                providers.remove(ref);
            }
        }
    }

    public static synchronized void track(MinecraftServer server, Object owner, Consumer<Object> refresh) {
        PROVIDERS.computeIfAbsent(server, ignored -> new TrackedProviders()).track(owner, refresh);
    }

    public static synchronized void onDatapackSync(OnDatapackSyncEvent event) {
        MinecraftServer server = event.getPlayerList().getServer();
        long generation = RecipeIndexService.generation();
        if (!REFRESHED.getOrDefault(server, 0L).equals(generation)) {
            PENDING.put(server, generation);
        }
    }

    /** Forgets the server's tracked providers and pending refreshes; called on server stop. */
    public static synchronized void clearServerState(MinecraftServer server) {
        PROVIDERS.remove(server);
        PENDING.remove(server);
        REFRESHED.remove(server);
    }

    /** Schedules every tracked provider to observe a replaced aggregate library entry. */
    public static synchronized void requestRefresh(MinecraftServer server) {
        PENDING.put(server, RecipeIndexService.generation());
    }

    /** Called one tick after datapack sync, when RecipeManager is stable again. */
    public static void tickServer(MinecraftServer server) {
        List<Map.Entry<Object, Consumer<Object>>> refresh;
        synchronized (AggregateProviderRefreshService.class) {
            Long generation = PENDING.remove(server);
            if (generation == null || generation != RecipeIndexService.generation()) {
                return;
            }
            REFRESHED.put(server, generation);
            TrackedProviders providers = PROVIDERS.get(server);
            if (providers == null) {
                return;
            }
            refresh = providers.snapshot();
        }
        for (Map.Entry<Object, Consumer<Object>> tracked : refresh) {
            tracked.getValue().accept(tracked.getKey());
        }
    }
}
