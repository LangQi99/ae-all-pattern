package io.github.langqi99.aeallpattern.network;

import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu.Entry;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelectionMenu.TileState;
import io.github.langqi99.aeallpattern.aggregate.filter.ExclusionReason;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.ManualState;
import io.github.langqi99.aeallpattern.aggregate.rules.OptionOverrides;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * One bounded page of a search result. A full result is several pages; the client assembles
 * them by request id and page index. Each page stays well below the protocol packet limit.
 */
public record AggregateSearchResultPayload(
        UUID requestId,
        int chunkIndex,
        int chunkCount,
        int resultPageIndex,
        int resultPageCount,
        int totalResults,
        int selectedResults,
        List<Entry> entries,
        List<TileState> tileStates)
        implements CustomPacketPayload {
    public static final int MAX_ENTRIES_PER_PAGE = 64;
    private static final int MAX_STACKS_PER_LIST = 81;

    public static final Type<AggregateSearchResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(AeAllPattern.MOD_ID, "aggregate_search_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AggregateSearchResultPayload> STREAM_CODEC =
            StreamCodec.of(AggregateSearchResultPayload::encode, AggregateSearchResultPayload::decode);

    public AggregateSearchResultPayload {
        entries = List.copyOf(entries);
        tileStates = List.copyOf(tileStates);
        if (chunkIndex < 0 || chunkCount < 1 || chunkIndex >= chunkCount
                || resultPageIndex < 0 || resultPageCount < 1 || resultPageIndex >= resultPageCount
                || totalResults < 0 || selectedResults < 0 || selectedResults > totalResults
                || entries.size() > MAX_ENTRIES_PER_PAGE || tileStates.size() != entries.size()) {
            throw new IllegalArgumentException("invalid aggregate search result page");
        }
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregateSearchResultPayload payload) {
        buffer.writeUUID(payload.requestId());
        buffer.writeVarInt(payload.chunkIndex());
        buffer.writeVarInt(payload.chunkCount());
        buffer.writeVarInt(payload.resultPageIndex());
        buffer.writeVarInt(payload.resultPageCount());
        buffer.writeVarInt(payload.totalResults());
        buffer.writeVarInt(payload.selectedResults());
        buffer.writeVarInt(payload.entries().size());
        for (int index = 0; index < payload.entries().size(); index++) {
            Entry entry = payload.entries().get(index);
            buffer.writeUtf(entry.patternId(), AggregatePatternSelection.MAX_ID_LENGTH);
            writeStacks(buffer, entry.inputs());
            writeStacks(buffer, entry.outputs());
            buffer.writeByte(entry.excludedBy() == null ? 0 : 1 + entry.excludedBy().ordinal());
            writeTileState(buffer, payload.tileStates().get(index));
        }
    }

    private static AggregateSearchResultPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID requestId = buffer.readUUID();
        int chunkIndex = buffer.readVarInt();
        int chunkCount = buffer.readVarInt();
        int resultPageIndex = buffer.readVarInt();
        int resultPageCount = buffer.readVarInt();
        int totalResults = buffer.readVarInt();
        int selectedResults = buffer.readVarInt();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_ENTRIES_PER_PAGE) {
            throw new IllegalArgumentException("invalid search result entry count: " + count);
        }
        List<Entry> entries = new ArrayList<>(count);
        List<TileState> tileStates = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            String patternId = buffer.readUtf(AggregatePatternSelection.MAX_ID_LENGTH);
            List<GenericStack> inputs = readStacks(buffer);
            List<GenericStack> outputs = readStacks(buffer);
            entries.add(new Entry(patternId, inputs, outputs, readReason(buffer)));
            tileStates.add(readTileState(buffer));
        }
        return new AggregateSearchResultPayload(
                requestId,
                chunkIndex,
                chunkCount,
                resultPageIndex,
                resultPageCount,
                totalResults,
                selectedResults,
                entries,
                tileStates);
    }

    /** Published flag in bit 0, manual state in bits 1-2, own ingredients in bit 3; the decider is implied. */
    private static void writeTileState(RegistryFriendlyByteBuf buffer, TileState state) {
        buffer.writeByte((state.published() ? 1 : 0) | state.manual().ordinal() << 1
                | (state.ownIngredients() ? 8 : 0));
        buffer.writeVarInt(state.ruleIndex() + 1);
        buffer.writeVarInt(state.recipeOptions().setMask());
        buffer.writeVarInt(state.recipeOptions().valueMask());
        buffer.writeVarInt(state.excludingRule() + 1);
    }

    private static TileState readTileState(RegistryFriendlyByteBuf buffer) {
        int bits = buffer.readUnsignedByte();
        ManualState[] manualStates = ManualState.values();
        int manual = bits >> 1 & 3;
        if (bits > 15 || manual >= manualStates.length) {
            throw new IllegalArgumentException("invalid tile state: " + bits);
        }
        int ruleIndex = buffer.readVarInt() - 1;
        if (ruleIndex < -1 || ruleIndex >= AggregatePatternRules.MAX_RULES) {
            throw new IllegalArgumentException("invalid tile rule index: " + ruleIndex);
        }
        OptionOverrides options = new OptionOverrides(buffer.readVarInt(), buffer.readVarInt());
        int excludingRule = buffer.readVarInt() - 1;
        if (excludingRule < -1 || excludingRule >= AggregatePatternRules.MAX_RULES) {
            throw new IllegalArgumentException("invalid tile excluding rule: " + excludingRule);
        }
        return TileState.of(
                (bits & 1) != 0, manualStates[manual], ruleIndex, options, excludingRule, (bits & 8) != 0);
    }

    private static ExclusionReason readReason(RegistryFriendlyByteBuf buffer) {
        int code = buffer.readUnsignedByte();
        ExclusionReason[] reasons = ExclusionReason.values();
        if (code > reasons.length) {
            throw new IllegalArgumentException("invalid exclusion reason code: " + code);
        }
        return code == 0 ? null : reasons[code - 1];
    }

    private static void writeStacks(RegistryFriendlyByteBuf buffer, List<GenericStack> stacks) {
        buffer.writeVarInt(stacks.size());
        stacks.forEach(stack -> GenericStack.STREAM_CODEC.encode(buffer, stack));
    }

    private static List<GenericStack> readStacks(RegistryFriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_STACKS_PER_LIST) {
            throw new IllegalArgumentException("invalid search result stack count: " + count);
        }
        List<GenericStack> stacks = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            stacks.add(GenericStack.STREAM_CODEC.decode(buffer));
        }
        return stacks;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
