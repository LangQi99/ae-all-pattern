package io.github.langqi99.aeallpattern.network;

import appeng.api.stacks.AEItemKey;
import io.github.langqi99.aeallpattern.aggregate.IngredientRow;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/** Client request to set the chosen items of some ingredients of one recipe. */
public record AggregateIngredientChoicePayload(String patternId, List<Change> changes) {
    /** The wanted state of one ingredient row; null stands for no choice. */
    public record Change(int slot, @Nullable AEItemKey recipeChoice, @Nullable AEItemKey patternChoice) {
        public Change {
            if (slot < 0) {
                throw new IllegalArgumentException("invalid ingredient slot: " + slot);
            }
        }
    }

    /** Decodes to null for malformed input, which the network layer then drops. */
    public static final FriendlyStreamCodec<AggregateIngredientChoicePayload> STREAM_CODEC =
            FriendlyStreamCodec.of(AggregateIngredientChoicePayload::encode, AggregateIngredientChoicePayload::decode);

    public AggregateIngredientChoicePayload {
        if (patternId == null || patternId.isBlank() || patternId.length() > AggregatePatternRules.MAX_ID_LENGTH) {
            throw new IllegalArgumentException("invalid ingredient choice pattern id");
        }
        if (changes == null || changes.isEmpty() || changes.size() > IngredientRow.MAX_ROWS) {
            throw new IllegalArgumentException("invalid ingredient choice changes");
        }
        changes = List.copyOf(changes);
    }

    private static void encode(FriendlyByteBuf buffer, AggregateIngredientChoicePayload payload) {
        buffer.writeUtf(payload.patternId(), AggregatePatternRules.MAX_ID_LENGTH);
        buffer.writeVarInt(payload.changes().size());
        for (Change change : payload.changes()) {
            buffer.writeVarInt(change.slot());
            writeItem(buffer, change.recipeChoice());
            writeItem(buffer, change.patternChoice());
        }
    }

    @Nullable
    private static AggregateIngredientChoicePayload decode(FriendlyByteBuf buffer) {
        try {
            String patternId = buffer.readUtf(AggregatePatternRules.MAX_ID_LENGTH);
            int count = buffer.readVarInt();
            if (count < 1 || count > IngredientRow.MAX_ROWS) {
                return null;
            }
            List<Change> changes = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                changes.add(new Change(buffer.readVarInt(), readItem(buffer), readItem(buffer)));
            }
            return new AggregateIngredientChoicePayload(patternId, changes);
        } catch (RuntimeException error) {
            return null;
        }
    }

    static void writeItem(FriendlyByteBuf buffer, @Nullable AEItemKey item) {
        buffer.writeBoolean(item != null);
        if (item != null) {
            item.writeToPacket(buffer);
        }
    }

    @Nullable
    static AEItemKey readItem(FriendlyByteBuf buffer) {
        return buffer.readBoolean() ? readPlain(buffer) : null;
    }

    /** AE2 reads a plain damageable item back with its damage value, which makes it another key. */
    static AEItemKey readPlain(FriendlyByteBuf buffer) {
        return IngredientChoices.plain(AEItemKey.fromPacket(buffer));
    }
}
