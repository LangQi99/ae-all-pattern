package io.github.langqi99.aeallpattern.registry;

import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.binding.AnchorSelection;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.aggregate.rules.StoredRules;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import com.mojang.serialization.Codec;
import org.jetbrains.annotations.Nullable;

public final class ModDataComponents {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, AeAllPattern.MOD_ID);

    /**
     * What reading the rules of one pattern may take. The usual 2 MiB end at about 19,700 recipes
     * switched off by hand; 0.2.8 allowed more, and a player holding such a pattern could not join.
     */
    private static final long MAX_RULES_BYTES = 16L << 20;

    /** Lies in vanilla's custom data: a component type of its own would keep out players with an older version. */
    private static final String VIRTUAL_PATTERN_MULTIPLIER = AeAllPattern.MOD_ID + ":virtual_pattern_multiplier";

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AnchorSelection>> ANCHOR_SELECTION =
            COMPONENTS.registerComponentType("anchor_selection", builder -> builder
                    .persistent(AnchorSelection.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(AnchorSelection.CODEC))
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> VIRTUAL_PATTERN_ID =
            COMPONENTS.registerComponentType("virtual_pattern_id", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.stringUtf8(160))
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AggregatePatternRef>> AGGREGATE_PATTERN =
            COMPONENTS.registerComponentType("aggregate_pattern", builder -> builder
                    .persistent(AggregatePatternRef.CODEC)
                    .networkSynchronized(AggregatePatternRef.STREAM_CODEC)
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AggregatePatternOptions>>
            AGGREGATE_PATTERN_OPTIONS = COMPONENTS.registerComponentType("aggregate_pattern_options", builder -> builder
                    .persistent(AggregatePatternOptions.CODEC)
                    .networkSynchronized(AggregatePatternOptions.STREAM_CODEC)
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AggregatePatternSelection>>
            AGGREGATE_PATTERN_SELECTION = COMPONENTS.registerComponentType("aggregate_pattern_selection", builder -> builder
                    .persistent(AggregatePatternSelection.CODEC)
                    .networkSynchronized(AggregatePatternSelection.STREAM_CODEC)
                    .cacheEncoding());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StoredRules>>
            AGGREGATE_PATTERN_RULES = COMPONENTS.registerComponentType("aggregate_pattern_rules", builder -> builder
                    .persistent(StoredRules.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(
                            StoredRules.CODEC, () -> NbtAccounter.create(MAX_RULES_BYTES)))
                    .cacheEncoding());

    private ModDataComponents() {
    }

    /** How many crafts of the pattern one task of a crafting job stands for. */
    public static long getVirtualPatternMultiplier(ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.contains(VIRTUAL_PATTERN_MULTIPLIER) ? data.copyTag().getLong(VIRTUAL_PATTERN_MULTIPLIER) : 1;
    }

    public static void setVirtualPatternMultiplier(ItemStack stack, long value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putLong(VIRTUAL_PATTERN_MULTIPLIER, value));
    }

    public static void clearVirtualPatternMultiplier(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(VIRTUAL_PATTERN_MULTIPLIER));
    }

    /** The stored rules, or null when there are none or this version cannot read them. */
    public static @Nullable AggregatePatternRules getAggregatePatternRules(ItemStack stack) {
        StoredRules stored = stack.get(AGGREGATE_PATTERN_RULES.get());
        return stored == null ? null : stored.rules();
    }

    /** Also true for rules that this version cannot read. */
    public static boolean hasAggregatePatternRules(ItemStack stack) {
        return stack.has(AGGREGATE_PATTERN_RULES.get());
    }

    public static void setAggregatePatternRules(ItemStack stack, AggregatePatternRules rules) {
        stack.set(AGGREGATE_PATTERN_RULES.get(), new StoredRules(rules, null));
    }

    public static void clearAggregatePatternRules(ItemStack stack) {
        stack.remove(AGGREGATE_PATTERN_RULES.get());
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
