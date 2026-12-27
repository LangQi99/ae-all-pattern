package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.client.ClientNetworkHandlers;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Forge 1.20.1 SimpleChannel transport for the same bounded payloads as main. */
public final class BindingNetwork {
    private static final String PROTOCOL = "6";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AeAllPattern.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);
    private static int nextId;

    private BindingNetwork() {
    }

    public static void register() {
        register(BindingSyncPayload.class, BindingSyncPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(AggregateMetadataPayload.class, AggregateMetadataPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(GenerateAggregatePayload.class, GenerateAggregatePayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null) {
                        AggregateGenerationService.handle(payload, player);
                    }
                });
        register(AggregateSearchPayload.class, AggregateSearchPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.applySearch(player, payload.searchText(), payload.searchMode(),
                                payload.resultPageIndex(), payload.requestId());
                    }
                });
        register(AggregateSearchResultPayload.class, AggregateSearchResultPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(AggregateRuleEditPayload.class, AggregateRuleEditPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.editRule(player, payload);
                    }
                });
        register(AggregateRecipeOptionsPayload.class, AggregateRecipeOptionsPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.setRecipeOptions(player, payload.patternId(), payload.overrides());
                    }
                });
        register(AggregateTileClickPayload.class, AggregateTileClickPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null) {
                        AggregateTileClickPayload.handle(payload, player);
                    }
                });
        register(AggregateRulePreviewPayload.class, AggregateRulePreviewPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.previewRule(player, payload.requestId(), payload.query(), payload.scope());
                    }
                });
        register(AggregateRulePreviewResultPayload.class, AggregateRulePreviewResultPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(AggregateRulesSyncPayload.class, AggregateRulesSyncPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(AggregateIngredientsRequestPayload.class, AggregateIngredientsRequestPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.sendIngredients(player, payload.requestId(), payload.patternId());
                    }
                });
        register(AggregateIngredientRowPayload.class, AggregateIngredientRowPayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_CLIENT, (payload, context) -> client(() ->
                        ClientNetworkHandlers.handle(payload)));
        register(AggregateIngredientChoicePayload.class, AggregateIngredientChoicePayload.STREAM_CODEC,
                NetworkDirection.PLAY_TO_SERVER, (payload, context) -> {
                    ServerPlayer player = context.getSender();
                    if (player != null && player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                        menu.setIngredients(player, payload.patternId(), payload.changes());
                    }
                });
    }

    private static <T> void register(
            Class<T> type,
            FriendlyStreamCodec<T> codec,
            NetworkDirection direction,
            java.util.function.BiConsumer<T, NetworkEvent.Context> handler) {
        CHANNEL.registerMessage(
                nextId++, type,
                (payload, buffer) -> codec.encode(buffer, payload),
                codec::decode,
                (payload, contextSupplier) -> {
                    NetworkEvent.Context context = contextSupplier.get();
                    // Client requests decode to null when malformed; such packets are dropped.
                    if (payload != null) {
                        context.enqueueWork(() -> {
                            try {
                                handler.accept(payload, context);
                            } catch (IllegalArgumentException error) {
                                // Invalid request data from a client is ignored, never fatal.
                                AeAllPattern.LOGGER.debug("Ignored invalid {}: {}",
                                        type.getSimpleName(), error.getMessage());
                            }
                        });
                    }
                    context.setPacketHandled(true);
                },
                Optional.of(direction));
    }

    private static void client(Runnable action) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> action.run());
    }

    public static void sendToPlayer(ServerPlayer player, Object payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }

    public static void sendToServer(Object payload) {
        CHANNEL.sendToServer(payload);
    }
}
