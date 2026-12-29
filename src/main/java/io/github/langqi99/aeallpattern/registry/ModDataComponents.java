package io.github.langqi99.aeallpattern.registry;

import com.mojang.serialization.Codec;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternRef;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternSelection;
import io.github.langqi99.aeallpattern.aggregate.rules.AggregatePatternRules;
import io.github.langqi99.aeallpattern.binding.AnchorSelection;
import java.util.ArrayDeque;
import java.util.OptionalInt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 1.20.1 bridge for item metadata that uses data components on newer Minecraft. */
public final class ModDataComponents {
    private static final String ROOT = AeAllPattern.MOD_ID;
    private static final String ANCHOR_SELECTION = "anchor_selection";
    private static final String VIRTUAL_PATTERN_ID = "virtual_pattern_id";
    private static final String VIRTUAL_PATTERN_MULTIPLIER = "virtual_pattern_multiplier";
    private static final String AGGREGATE_PATTERN = "aggregate_pattern";
    private static final String AGGREGATE_PATTERN_OPTIONS = "aggregate_pattern_options";
    private static final String AGGREGATE_PATTERN_SELECTION = "aggregate_pattern_selection";
    private static final String AGGREGATE_PATTERN_SELECTION_HASH = "aggregate_pattern_selection_hash";
    private static final String AGGREGATE_PATTERN_RULES = "aggregate_pattern_rules";

    private static final int RULES_CACHE_SIZE = 32;
    private static final ArrayDeque<DecodedRules> RULES_CACHE = new ArrayDeque<>(RULES_CACHE_SIZE);

    private record DecodedRules(Tag source, @Nullable AggregatePatternRules value) {
    }

    private ModDataComponents() {
    }

    public static @Nullable AnchorSelection getAnchorSelection(ItemStack stack) {
        return read(stack, ANCHOR_SELECTION, AnchorSelection.CODEC);
    }

    public static void setAnchorSelection(ItemStack stack, AnchorSelection value) {
        write(stack, ANCHOR_SELECTION, AnchorSelection.CODEC, value);
    }

    public static boolean hasAnchorSelection(ItemStack stack) {
        return contains(stack, ANCHOR_SELECTION);
    }

    public static @Nullable AggregatePatternRef getAggregatePattern(ItemStack stack) {
        return read(stack, AGGREGATE_PATTERN, AggregatePatternRef.CODEC);
    }

    public static void setAggregatePattern(ItemStack stack, AggregatePatternRef value) {
        write(stack, AGGREGATE_PATTERN, AggregatePatternRef.CODEC, value);
    }

    public static boolean hasAggregatePattern(ItemStack stack) {
        return contains(stack, AGGREGATE_PATTERN);
    }

    public static @Nullable AggregatePatternOptions getAggregatePatternOptions(ItemStack stack) {
        return read(stack, AGGREGATE_PATTERN_OPTIONS, AggregatePatternOptions.CODEC);
    }

    public static AggregatePatternOptions getAggregatePatternOptionsOrDefault(ItemStack stack) {
        AggregatePatternOptions value = getAggregatePatternOptions(stack);
        return value == null ? AggregatePatternOptions.DEFAULT : value;
    }

    public static void setAggregatePatternOptions(ItemStack stack, AggregatePatternOptions value) {
        write(stack, AGGREGATE_PATTERN_OPTIONS, AggregatePatternOptions.CODEC, value);
    }

    public static @Nullable AggregatePatternSelection getAggregatePatternSelection(ItemStack stack) {
        return read(stack, AGGREGATE_PATTERN_SELECTION, AggregatePatternSelection.CODEC);
    }

    public static void setAggregatePatternSelection(ItemStack stack, AggregatePatternSelection value) {
        write(stack, AGGREGATE_PATTERN_SELECTION, AggregatePatternSelection.CODEC, value);
    }

    public static boolean hasAggregatePatternSelection(ItemStack stack) {
        return contains(stack, AGGREGATE_PATTERN_SELECTION);
    }

    public static void clearAggregatePatternSelection(ItemStack stack) {
        remove(stack, AGGREGATE_PATTERN_SELECTION);
    }

    /** The raw value or null. Every write puts a new tag there, so comparing references shows a write. */
    public static @Nullable Tag getAggregatePatternSelectionTag(ItemStack stack) {
        CompoundTag root = root(stack);
        return root == null ? null : root.get(AGGREGATE_PATTERN_SELECTION);
    }

    /** Hash of the selection as this version last stored it; older versions leave the key alone. */
    public static OptionalInt getAggregatePatternSelectionHash(ItemStack stack) {
        CompoundTag root = root(stack);
        return root != null && root.contains(AGGREGATE_PATTERN_SELECTION_HASH, CompoundTag.TAG_INT)
                ? OptionalInt.of(root.getInt(AGGREGATE_PATTERN_SELECTION_HASH))
                : OptionalInt.empty();
    }

    public static void setAggregatePatternSelectionHash(ItemStack stack, int value) {
        stack.getOrCreateTagElement(ROOT).putInt(AGGREGATE_PATTERN_SELECTION_HASH, value);
    }

    public static void clearAggregatePatternSelectionHash(ItemStack stack) {
        remove(stack, AGGREGATE_PATTERN_SELECTION_HASH);
    }

    /** The stored rules, or null when the key is absent or its value cannot be decoded. */
    public static @Nullable AggregatePatternRules getAggregatePatternRules(ItemStack stack) {
        CompoundTag root = root(stack);
        Tag tag = root == null ? null : root.get(AGGREGATE_PATTERN_RULES);
        return tag == null ? null : decodeRules(tag);
    }

    public static void setAggregatePatternRules(ItemStack stack, AggregatePatternRules value) {
        AggregatePatternRules.CODEC.encodeStart(NbtOps.INSTANCE, value)
                .resultOrPartial(message -> AeAllPattern.LOGGER.warn(
                        "Could not encode item metadata {}: {}", AGGREGATE_PATTERN_RULES, message))
                .ifPresent(tag -> {
                    remember(tag.copy(), value);
                    stack.getOrCreateTagElement(ROOT).put(AGGREGATE_PATTERN_RULES, tag);
                });
    }

    /**
     * Decodes a rules value through a small cache keyed by tag equality, so expansion cache hits
     * and per-frame tooltips do not decode large manual-state lists again. Undecodable values are
     * cached as null and logged once per value.
     */
    private static @Nullable AggregatePatternRules decodeRules(Tag tag) {
        synchronized (RULES_CACHE) {
            for (var iterator = RULES_CACHE.iterator(); iterator.hasNext(); ) {
                DecodedRules entry = iterator.next();
                if (entry.source().equals(tag)) {
                    if (entry != RULES_CACHE.peekFirst()) {
                        iterator.remove();
                        RULES_CACHE.addFirst(entry);
                    }
                    return entry.value();
                }
            }
        }
        var result = AggregatePatternRules.CODEC.parse(NbtOps.INSTANCE, tag);
        AggregatePatternRules value = result.result().orElse(null);
        if (value == null) {
            AeAllPattern.LOGGER.debug("Ignoring undecodable item metadata {}: {}", AGGREGATE_PATTERN_RULES,
                    result.error().map(error -> error.message()).orElse("unknown error"));
        }
        remember(tag.copy(), value);
        return value;
    }

    private static void remember(Tag source, @Nullable AggregatePatternRules value) {
        synchronized (RULES_CACHE) {
            RULES_CACHE.removeIf(entry -> entry.source().equals(source));
            if (RULES_CACHE.size() >= RULES_CACHE_SIZE) {
                RULES_CACHE.removeLast();
            }
            RULES_CACHE.addFirst(new DecodedRules(source, value));
        }
    }

    public static boolean hasAggregatePatternRules(ItemStack stack) {
        return contains(stack, AGGREGATE_PATTERN_RULES);
    }

    public static void clearAggregatePatternRules(ItemStack stack) {
        remove(stack, AGGREGATE_PATTERN_RULES);
    }

    public static @Nullable String getVirtualPatternId(ItemStack stack) {
        CompoundTag root = root(stack);
        return root != null && root.contains(VIRTUAL_PATTERN_ID, CompoundTag.TAG_STRING)
                ? root.getString(VIRTUAL_PATTERN_ID)
                : null;
    }

    public static void setVirtualPatternId(ItemStack stack, String value) {
        stack.getOrCreateTagElement(ROOT).putString(VIRTUAL_PATTERN_ID, value);
    }

    /** How many crafts of the pattern one task of a crafting job stands for. */
    public static long getVirtualPatternMultiplier(ItemStack stack) {
        CompoundTag root = root(stack);
        return root != null && root.contains(VIRTUAL_PATTERN_MULTIPLIER, CompoundTag.TAG_LONG)
                ? root.getLong(VIRTUAL_PATTERN_MULTIPLIER)
                : 1;
    }

    public static void setVirtualPatternMultiplier(ItemStack stack, long value) {
        stack.getOrCreateTagElement(ROOT).putLong(VIRTUAL_PATTERN_MULTIPLIER, value);
    }

    public static void clearVirtualPatternMultiplier(ItemStack stack) {
        remove(stack, VIRTUAL_PATTERN_MULTIPLIER);
    }

    private static boolean contains(ItemStack stack, String key) {
        CompoundTag root = root(stack);
        return root != null && root.contains(key);
    }

    private static @Nullable CompoundTag root(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(ROOT, CompoundTag.TAG_COMPOUND) ? tag.getCompound(ROOT) : null;
    }

    private static <T> @Nullable T read(ItemStack stack, String key, Codec<T> codec) {
        CompoundTag root = root(stack);
        if (root == null || !root.contains(key)) {
            return null;
        }
        return codec.parse(NbtOps.INSTANCE, root.get(key))
                .resultOrPartial(message -> AeAllPattern.LOGGER.warn("Invalid item metadata {}: {}", key, message))
                .orElse(null);
    }

    private static <T> void write(ItemStack stack, String key, Codec<T> codec, T value) {
        codec.encodeStart(NbtOps.INSTANCE, value)
                .resultOrPartial(message -> AeAllPattern.LOGGER.warn("Could not encode item metadata {}: {}", key, message))
                .ifPresent(tag -> stack.getOrCreateTagElement(ROOT).put(key, tag));
    }

    private static void remove(ItemStack stack, String key) {
        CompoundTag root = root(stack);
        if (root == null) {
            return;
        }
        root.remove(key);
        if (root.isEmpty()) {
            CompoundTag tag = stack.getTag();
            if (tag != null) {
                tag.remove(ROOT);
            }
        }
    }
}
