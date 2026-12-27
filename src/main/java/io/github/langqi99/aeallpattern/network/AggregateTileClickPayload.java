package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client click on the visible tile at {@code index} of the open aggregate pattern menu, or
 * {@link AggregatePatternSelectionMenu#RESET_MANUAL}. A VarInt index, unlike a menu button id,
 * reaches every tile of a large result page.
 */
public record AggregateTileClickPayload(int index) {
    /** Decodes to null for malformed input, which the network layer then drops. */
    public static final FriendlyStreamCodec<AggregateTileClickPayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateTileClickPayload::encode, AggregateTileClickPayload::decode);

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

    private static void encode(FriendlyByteBuf buffer, AggregateTileClickPayload payload) {
        buffer.writeVarInt(payload.index());
    }

    @Nullable
    private static AggregateTileClickPayload decode(FriendlyByteBuf buffer) {
        try {
            return new AggregateTileClickPayload(buffer.readVarInt());
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
            return null;
        }
    }
}
