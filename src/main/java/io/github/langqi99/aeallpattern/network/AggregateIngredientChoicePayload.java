package io.github.langqi99.aeallpattern.network;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Client request to set the chosen items of some ingredients of one recipe. */
public record AggregateIngredientChoicePayload(String patternId, List<Change> changes) implements CustomPacketPayload {
    /** The wanted state of one ingredient row; null stands for no choice. */
    public record Change(int slot, @Nullable AEItemKey recipeChoice, @Nullable AEItemKey patternChoice) {
        public Change {
            if (slot < 0) {
                throw new IllegalArgumentException("invalid ingredient slot: " + slot);
            }
        }
    }

    public static final Type<AggregateIngredientChoicePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_ingredient_choice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateIngredientChoicePayload> STREAM_CODEC =
            StreamCodec.of(AggregateIngredientChoicePayload::encode, AggregateIngredientChoicePayload::decode);

    public AggregateIngredientChoicePayload {
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid ingredient choice pattern id");
        }
        if (changes == null || changes.isEmpty() || changes.size() > IngredientRow.MAX_ROWS) {
            throw new IllegalArgumentException("invalid ingredient choice changes");
        }
        changes = List.copyOf(changes);
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateIngredientChoicePayload payload) {
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
        buffer.writeVarInt(payload.changes().size());
        for (Change change : payload.changes()) {
            buffer.writeVarInt(change.slot());
            writeItem(buffer, change.recipeChoice());
            writeItem(buffer, change.patternChoice());
        }
    }

    private static AggregateIngredientChoicePayload decode(RegistryFriendlyByteBuf buffer) {
        String patternId = buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH);
        int count = buffer.readVarInt();
        if (count < 1 || count > IngredientRow.MAX_ROWS) {
            throw new IllegalArgumentException("invalid ingredient choice count: " + count);
        }
        List<Change> changes = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            changes.add(new Change(buffer.readVarInt(), readItem(buffer), readItem(buffer)));
        }
        return new AggregateIngredientChoicePayload(patternId, changes);
    }

    static void writeItem(RegistryFriendlyByteBuf buffer, @Nullable AEItemKey item) {
        buffer.writeBoolean(item != null);
        if (item != null) {
            item.writeToPacket(buffer);
        }
    }

    @Nullable
    static AEItemKey readItem(RegistryFriendlyByteBuf buffer) {
        return buffer.readBoolean() ? AEItemKey.fromPacket(buffer) : null;
    }
}
