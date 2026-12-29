package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateMetadataView;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import io.github.langqi99.aeallpattern.client.ClientBindingState;
import io.github.langqi99.aeallpattern.client.ClientNetworkHandlers;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class BindingNetwork {
    private static final String PROTOCOL = "7";

    private BindingNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(PROTOCOL);
        registrar.playToClient(
                BindingSyncPayload.TYPE,
                BindingSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientBindingState.replace(payload.entries())));
        registrar.playToClient(
                AggregateMetadataPayload.TYPE,
                AggregateMetadataPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        AggregateMetadataView.replace(payload.entries())));
        registrar.playToClient(
                RotaryDirectionPayload.TYPE,
                RotaryDirectionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        io.github.langqi99.aeallpattern.client.ClientJeiAggregateScanner
                                .acceptRotaryDirection(payload)));
        registrar.playToClient(
                AggregateSearchResultPayload.TYPE,
                AggregateSearchResultPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientNetworkHandlers.handle(payload)));
        registrar.playToClient(
                AggregateRulePreviewResultPayload.TYPE,
                AggregateRulePreviewResultPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientNetworkHandlers.handle(payload)));
        registrar.playToClient(
                AggregateRulesSyncPayload.TYPE,
                AggregateRulesSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientNetworkHandlers.handle(payload)));
        registrar.playToClient(
                AggregateIngredientRowPayload.TYPE,
                AggregateIngredientRowPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientNetworkHandlers.handle(payload)));

        toServer(registrar, GenerateAggregatePayload.TYPE, GenerateAggregatePayload.STREAM_CODEC,
                AggregateGenerationService::handle);
        toServer(registrar, RotaryDirectionQueryPayload.TYPE, RotaryDirectionQueryPayload.STREAM_CODEC,
                (payload, player) -> RotaryDirectionService.handle(player, payload.pos()));
        toServer(registrar, AggregateTileClickPayload.TYPE, AggregateTileClickPayload.STREAM_CODEC,
                AggregateTileClickPayload::handle);
        toMenu(registrar, AggregateSearchPayload.TYPE, AggregateSearchPayload.STREAM_CODEC,
                (menu, player, payload) -> menu.applySearch(player, payload.searchText(), payload.searchMode(),
                        payload.resultPageIndex(), payload.requestId()));
        toMenu(registrar, AggregateRuleEditPayload.TYPE, AggregateRuleEditPayload.STREAM_CODEC,
                (menu, player, payload) -> menu.editRule(player, payload));
        toMenu(registrar, AggregateRecipeOptionsPayload.TYPE, AggregateRecipeOptionsPayload.STREAM_CODEC,
                (menu, player, payload) -> menu.setRecipeOptions(player, payload.patternId(), payload.overrides()));
        toMenu(registrar, AggregateRulePreviewPayload.TYPE, AggregateRulePreviewPayload.STREAM_CODEC,
                (menu, player, payload) -> menu.previewRule(
                        player, payload.requestId(), payload.query(), payload.scope()));
        toMenu(registrar, AggregateIngredientsRequestPayload.TYPE, AggregateIngredientsRequestPayload.STREAM_CODEC,
                (menu, player, payload) -> menu.sendIngredients(player, payload.requestId(), payload.patternId()));
        toMenu(registrar, AggregateIngredientChoicePayload.TYPE, AggregateIngredientChoicePayload.STREAM_CODEC,
                (menu, player, payload) -> menu.setIngredients(player, payload.patternId(), payload.changes()));
    }

    private interface MenuHandler<T> {
        void handle(AggregatePatternSelectionMenu menu, ServerPlayer player, T payload);
    }

    /** Requests of the aggregate pattern screen; ignored once the player closed it. */
    private static <T extends CustomPacketPayload> void toMenu(
            PayloadRegistrar registrar,
            CustomPacketPayload.Type<T> type,
            StreamCodec<RegistryFriendlyByteBuf, T> codec,
            MenuHandler<T> handler) {
        toServer(registrar, type, codec, (payload, player) -> {
            if (player.containerMenu instanceof AggregatePatternSelectionMenu menu) {
                handler.handle(menu, player, payload);
            }
        });
    }

    private static <T extends CustomPacketPayload> void toServer(
            PayloadRegistrar registrar,
            CustomPacketPayload.Type<T> type,
            StreamCodec<RegistryFriendlyByteBuf, T> codec,
            BiConsumer<T, ServerPlayer> handler) {
        registrar.playToServer(type, codec, (payload, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            try {
                handler.accept(payload, player);
            } catch (IllegalArgumentException error) {
                // Invalid request data from a client is ignored, never fatal.
                AeAllPattern.LOGGER.debug("Ignored invalid {}: {}", type.id(), error.getMessage());
            }
        }));
    }
}
