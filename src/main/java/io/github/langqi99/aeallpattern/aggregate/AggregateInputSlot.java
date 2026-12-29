package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;

import java.util.*;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import io.github.langqi99.aeallpattern.network.FriendlyStreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * One logical recipe input whose alternatives are OR choices, never separate recipes.
 *
 * @param chosen the player picked the primary; only set on the way to a pattern, never stored or sent
 */
@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
public record AggregateInputSlot(
        List<GenericStack> alternatives,
        Optional<ResourceLocation> itemTag,
        boolean viewerCatalyst,
        boolean chosen) {
    public static final int MAX_ALTERNATIVES = Integer.MAX_VALUE;

    /** Whether a tag can stand for this stack: it names items only, so the data of a potion would be lost. */
    public static boolean fitsTag(GenericStack stack) {
        return stack.what() instanceof AEItemKey item && !PreferredRecipes.carriesData(item);
    }

    public static int configuredAlternativeLimit() {
        return AeAllPatternCommonConfig.TAG_EXPANSION_LIMIT.get();
    }

    private static final Codec<List<GenericStack>> ALTERNATIVES_CODEC = GenericStackCodec.CODEC.listOf()
            .flatXmap(AggregateInputSlot::validateAlternatives, DataResult::success);
    public static final Codec<AggregateInputSlot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ALTERNATIVES_CODEC.fieldOf("alternatives").forGetter(AggregateInputSlot::alternatives),
            ResourceLocation.CODEC.optionalFieldOf("item_tag").forGetter(AggregateInputSlot::itemTag),
            Codec.BOOL.optionalFieldOf("viewer_catalyst", false).forGetter(AggregateInputSlot::viewerCatalyst)
    ).apply(instance, AggregateInputSlot::new));
    public static final FriendlyStreamCodec<AggregateInputSlot> STREAM_CODEC = FriendlyStreamCodec.of(
            AggregateInputSlot::encode,
            AggregateInputSlot::decode);

    public AggregateInputSlot {
        alternatives = copyAndValidate(alternatives);
        if (itemTag.isPresent() && !(alternatives.get(0).what() instanceof AEItemKey)) {
            throw new IllegalArgumentException("only item inputs can reference an item tag");
        }
        if (itemTag.isPresent() && !alternatives.stream().allMatch(AggregateInputSlot::fitsTag)) {
            itemTag = Optional.empty();
        }
    }

    public AggregateInputSlot(
            List<GenericStack> alternatives, Optional<ResourceLocation> itemTag, boolean viewerCatalyst) {
        this(alternatives, itemTag, viewerCatalyst, false);
    }

    /** Old callers and saved catalogs have no positive viewer evidence. */
    public AggregateInputSlot(List<GenericStack> alternatives, Optional<ResourceLocation> itemTag) {
        this(alternatives, itemTag, false);
    }

    public AggregateInputSlot withViewerCatalyst(boolean value) {
        return new AggregateInputSlot(alternatives, itemTag, value, chosen);
    }

    /** A chosen slot accepts only the chosen item; used where substitution is off. */
    public AggregateInputSlot onlyChosen() {
        return chosen
                ? new AggregateInputSlot(List.of(primary()), Optional.empty(), viewerCatalyst, true)
                : this;
    }

    public static AggregateInputSlot exact(GenericStack stack) {
        return new AggregateInputSlot(List.of(stack), Optional.empty());
    }

    public static AggregateInputSlot fromSavedData(
            List<GenericStack> alternatives, Optional<ResourceLocation> itemTag) {
        int limit = configuredAlternativeLimit();
        if (alternatives.size() > limit) {
            alternatives = alternatives.subList(0, limit);
        }
        return new AggregateInputSlot(alternatives, itemTag);
    }

    public GenericStack primary() {
        return alternatives.get(0);
    }

    /** Resolves a saved tag against the current datapack; explicit candidates are the safe fallback. */
    public List<GenericStack> resolve(Level level) {
        if (itemTag.isEmpty()) {
            return alternatives;
        }
        var registry = level.registryAccess().registryOrThrow(Registries.ITEM);
        var tag = registry.getTag(TagKey.create(Registries.ITEM, itemTag.orElseThrow()));
        if (tag.isEmpty()) {
            return alternatives;
        }
        long amount = primary().amount();
        LinkedHashMap<Object, GenericStack> resolved = new LinkedHashMap<>();
        orderedMembers(
                tag.orElseThrow().stream().map(Holder::value).toList(),
                ((AEItemKey) primary().what()).getItem(),
                IngredientPreference.current(), configuredAlternativeLimit())
                .forEach(item -> {
                    GenericStack stack = new GenericStack(AEItemKey.of(item), amount);
                    resolved.putIfAbsent(stack.what(), stack);
                });
        return resolved.isEmpty() ? alternatives : List.copyOf(resolved.values());
    }

    /**
     * Tag members in the order AE2 should try them, cut to {@code limit}. The {@code leading}
     * candidate of the slot goes first: the catalog view already chose it, and the screen shows it.
     * Then come the listed members, and the unlisted ones sorted by id.
     */
    static List<Item> orderedMembers(
            Collection<Item> declared, Item leading, IngredientPreference preference, int limit) {
        List<Item> ordered = preference.order(declared, BuiltInRegistries.ITEM::getKey,
                Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()));
        if (ordered.remove(leading)) {
            ordered.add(0, leading);
        }
        return List.copyOf(ordered.subList(0, Math.min(limit, ordered.size())));
    }

    public boolean hasAlternatives() {
        return itemTag.isPresent() || alternatives.size() > 1;
    }

    /**
     * Hash of the alternatives and their amounts that may be saved. {@link #hashCode()} may not: it uses
     * the identity hash of the item objects, which is another one after every start of the game.
     */
    int stableHash() {
        int hash = 1;
        for (GenericStack stack : alternatives) {
            hash = 31 * hash + stableHash(stack.what());
            hash = 31 * hash + Long.hashCode(stack.amount());
        }
        return hash;
    }

    private static int stableHash(AEKey key) {
        // A tag can list a thousand items, and nearly all of them are plain: no NBT is built for those.
        return key instanceof AEItemKey item && !item.hasTag()
                ? key.getId().hashCode()
                : key.toTagGeneric().hashCode();
    }

    /** Splits n units into n slots, each retaining the complete candidate set. */
    public List<AggregateInputSlot> splitUnits(Level level) {
        List<GenericStack> resolved = resolve(level);
        if (resolved.stream().anyMatch(stack -> !(stack.what() instanceof AEItemKey))) {
            return List.of(new AggregateInputSlot(resolved, Optional.empty(), viewerCatalyst));
        }
        long amount = resolved.get(0).amount();
        if (amount <= 1 || resolved.stream().anyMatch(stack -> stack.amount() != amount)) {
            return List.of(new AggregateInputSlot(resolved, Optional.empty(), viewerCatalyst));
        }
        if (amount > AggregatePatternExpander.MAX_SPLIT_ITEM_INPUTS) {
            throw new IllegalArgumentException("split input exceeds safety limit: " + amount);
        }
        List<GenericStack> units = resolved.stream()
                .map(stack -> new GenericStack(stack.what(), 1))
                .toList();
        AggregateInputSlot unit = new AggregateInputSlot(units, Optional.empty(), viewerCatalyst);
        List<AggregateInputSlot> result = new ArrayList<>((int) amount);
        for (int index = 0; index < amount; index++) {
            result.add(unit);
        }
        return List.copyOf(result);
    }

    private static DataResult<List<GenericStack>> validateAlternatives(List<GenericStack> alternatives) {
        try {
            return DataResult.success(copyAndValidate(alternatives));
        } catch (IllegalArgumentException error) {
            return DataResult.error(error::getMessage);
        }
    }

    private static List<GenericStack> copyAndValidate(List<GenericStack> alternatives) {
        if (alternatives == null || alternatives.isEmpty() || alternatives.size() > MAX_ALTERNATIVES) {
            throw new IllegalArgumentException("input slot must contain 1-" + MAX_ALTERNATIVES + " alternatives");
        }
        List<GenericStack> result = List.copyOf(alternatives);
        if (result.stream().anyMatch(stack -> stack == null || stack.what() == null || stack.amount() <= 0)) {
            throw new IllegalArgumentException("input alternatives must be non-empty");
        }
        return result;
    }

    private static void encode(FriendlyByteBuf buffer, AggregateInputSlot slot) {
        buffer.writeVarInt(slot.alternatives.size());
        slot.alternatives.forEach(stack -> GenericStack.writeBuffer(stack, buffer));
        buffer.writeBoolean(slot.itemTag.isPresent());
        slot.itemTag.ifPresent(buffer::writeResourceLocation);
        buffer.writeBoolean(slot.viewerCatalyst);
    }

    private static AggregateInputSlot decode(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 1 || count > MAX_ALTERNATIVES) {
            throw new IllegalArgumentException("invalid input alternative count: " + count);
        }
        // The client sends the count, so it must not decide how much memory is reserved.
        List<GenericStack> alternatives = new ArrayList<>(Math.min(count, 256));
        for (int index = 0; index < count; index++) {
            alternatives.add(java.util.Objects.requireNonNull(GenericStack.readBuffer(buffer)));
        }
        Optional<ResourceLocation> tag = buffer.readBoolean()
                ? Optional.of(buffer.readResourceLocation())
                : Optional.empty();
        return new AggregateInputSlot(alternatives, tag, buffer.readBoolean());
    }
}
