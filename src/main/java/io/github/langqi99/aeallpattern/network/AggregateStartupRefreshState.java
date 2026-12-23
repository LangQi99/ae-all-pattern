package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;

/**
 * Server-session-only record of catalogs already supplied by a recipe-viewer client.
 *
 * <p>Nothing is written to the save: a new server instance deliberately starts with an empty
 * set, making every persisted catalog eligible for one refresh. Catalogs created or refreshed
 * for this recipe generation are marked complete until the next datapack reload.</p>
 */
final class AggregateStartupRefreshState {
    private static final Map<MinecraftServer, Map<UUID, Long>> REFRESHED = new WeakHashMap<>();

    private AggregateStartupRefreshState() {
    }

    static synchronized boolean isRequired(MinecraftServer server, UUID libraryId) {
        return REFRESHED.getOrDefault(server, Map.of()).getOrDefault(libraryId, -1L)
                != RecipeIndexService.generation();
    }

    static synchronized void markComplete(MinecraftServer server, UUID libraryId) {
        REFRESHED.computeIfAbsent(server, ignored -> new HashMap<>()).put(libraryId, RecipeIndexService.generation());
    }
}
