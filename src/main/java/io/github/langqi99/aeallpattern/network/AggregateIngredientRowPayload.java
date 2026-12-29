package io.github.langqi99.aeallpattern.network;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Server answer with one ingredient row of a recipe. A row per packet keeps every packet small,
 * however many candidates an ingredient has. {@code count} 0 means that the recipe is unknown.
 */
public record AggregateIngredientRowPayload(UUID requestId, int index, int count, @Nullable IngredientRow row)
        implements CustomPacketPayload {
    public static final Type<AggregateIngredientRowPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_ingredient_row"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateIngredientRowPayload> STREAM_CODEC =
            StreamCodec.of(AggregateIngredientRowPayload::encode, AggregateIngredientRowPayload::decode);

    public AggregateIngredientRowPayload {
        boolean empty = count == 0 && index == 0 && row == null;
        boolean filled = count <= IngredientRow.MAX_ROWS && index >= 0 && index < count && row != null;
        if (requestId == null || !empty && !filled) {
            throw new IllegalArgumentException("invalid ingredient row packet");
        }
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateIngredientRowPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeVarInt(payload.index());
        buffer.writeVarInt(payload.count());
        IngredientRow row = payload.row();
        if (row == null) {
            return;
        }
        buffer.writeVarInt(row.slot());
        GenericStack.STREAM_CODEC.encode(buffer, row.automatic());
        buffer.writeVarInt(row.candidates().size());
        row.candidates().forEach(item -> item.writeToPacket(buffer));
        AggregateIngredientChoicePayload.writeItem(buffer, row.recipeChoice());
        AggregateIngredientChoicePayload.writeItem(buffer, row.patternChoice());
    }

    private static AggregateIngredientRowPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID requestId = buffer.readUUID();
        int index = buffer.readVarInt();
        int count = buffer.readVarInt();
        if (count == 0) {
            return new AggregateIngredientRowPayload(requestId, index, count, null);
        }
        int slot = buffer.readVarInt();
        GenericStack automatic = GenericStack.STREAM_CODEC.decode(buffer);
        int size = buffer.readVarInt();
        // Every candidate takes at least one byte, so a larger number is never honest.
        if (size < 0 || size > buffer.readableBytes()) {
            throw new IllegalArgumentException("invalid ingredient candidate count: " + size);
        }
        List<AEItemKey> candidates = new ArrayList<>(size);
        for (int item = 0; item < size; item++) {
            candidates.add(AEItemKey.fromPacket(buffer));
        }
        return new AggregateIngredientRowPayload(requestId, index, count, new IngredientRow(
                slot, automatic, candidates,
                AggregateIngredientChoicePayload.readItem(buffer),
                AggregateIngredientChoicePayload.readItem(buffer)));
    }
}
