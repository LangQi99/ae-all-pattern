package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.AggregateMetadataView;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.compat.mekanism.RotaryCondensentratorSupport;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;

public final class AggregateMetadataSyncService {
    private AggregateMetadataSyncService() {
    }

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    public static void onDatapackSync(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) sendToOnlinePlayers(event.getPlayerList().getServer());
    }

    public static void send(ServerPlayer player) {
        var entries = AggregatePatternLibrary.get(Objects.requireNonNull(player.getServer())).entries().stream()
                .map(entry -> new AggregateMetadataView.Entry(
                        entry.libraryId(), entry.catalystId(), entry.machineTranslationKey(),
                        entry.contentHash(), entry.recipeCount(), entry.seriesHash(), entry.batchSize(),
                        entry.batchIndex(), entry.batchCount(), entry.totalRecipeCount(),
                        entry.variant(),
                        entry.batchCount() == 1
                                // A machine-state variant (a selectable mode) and the rotary
                                // direction are live state a position-less startup refresh cannot
                                // reproduce, so never re-scan those catalogs.
                                && entry.variant().isEmpty()
                                && !RotaryCondensentratorSupport.isRotaryCondensentrator(entry.catalystId())
                                && AggregateStartupRefreshState.isRequired(player.getServer(), entry.libraryId())))
                .toList();
        PacketDistributor.sendToPlayer(player, new AggregateMetadataPayload(entries, RecipeIndexService.generation()));
    }

    public static void sendToOnlinePlayers(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(AggregateMetadataSyncService::send);
    }
}
