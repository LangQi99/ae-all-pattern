package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

/**
 * Client click on the visible tile at {@code index} of the open aggregate pattern menu, or
 * {@link AggregatePatternSelectionMenu#RESET_MANUAL}. A VarInt index, unlike a menu button id,
 * reaches every tile of a large result page.
 */
public record AggregateTileClickPayload(int index) implements CustomPacketPayload {
    public static final Type<AggregateTileClickPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_tile_click"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateTileClickPayload> STREAM_CODEC =
            StreamCodec.of(AggregateTileClickPayload::encode, AggregateTileClickPayload::decode);

    public AggregateTileClickPayload {
        if (index < AggregatePatternSelectionMenu.RESET_MANUAL) {
            throw new IllegalArgumentException("invalid tile index: " + index);
        }
    }

    /** Server side: forwards the click to the player's open aggregate pattern menu, if any. */
    public static boolean handle(AggregateTileClickPayload payload, ServerPlayer player) {
        return player.containerMenu instanceof AggregatePatternSelectionMenu menu
                && menu.clickTile(player, payload.index());
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateTileClickPayload payload) {
        buffer.writeVarInt(payload.index());
    }

    private static AggregateTileClickPayload decode(RegistryFriendlyByteBuf buffer) {
        return new AggregateTileClickPayload(buffer.readVarInt());
    }
}
