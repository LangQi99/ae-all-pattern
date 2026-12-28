package io.github.langqi99.aeallpattern.aggregate.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternOptions;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

/**
 * Per-option overrides over the pattern-wide {@link AggregatePatternOptions}. Only bits 0-13 of
 * {@link AggregatePatternOptions#flags()} are overridable; recipe set filters stay pattern-wide.
 */
public record OptionOverrides(int setMask, int valueMask) {
    public static final int OVERRIDABLE_MASK = 0x3FFF;
    public static final OptionOverrides NONE = new OptionOverrides(0, 0);

    public static final Codec<OptionOverrides> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StrictFields.optional(Codec.INT, "set", 0).forGetter(OptionOverrides::setMask),
            StrictFields.optional(Codec.INT, "value", 0).forGetter(OptionOverrides::valueMask)
    ).apply(instance, OptionOverrides::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, OptionOverrides> STREAM_CODEC = StreamCodec.of(
            (buffer, overrides) -> {
                buffer.writeVarInt(overrides.setMask);
                buffer.writeVarInt(overrides.valueMask);
            },
            buffer -> new OptionOverrides(buffer.readVarInt(), buffer.readVarInt()));

    public OptionOverrides {
        setMask &= OVERRIDABLE_MASK;
        valueMask &= setMask;
    }

    /** The override for one option bit, or null when the bit follows the pattern-wide value. */
    @Nullable
    public Boolean get(int bit) {
        int flag = flag(bit);
        return (setMask & flag) == 0 ? null : (valueMask & flag) != 0;
    }

    /** Copy with the bit overridden to {@code value}, or cleared when {@code value} is null. */
    public OptionOverrides with(int bit, @Nullable Boolean value) {
        int flag = flag(bit);
        if (value == null) {
            return new OptionOverrides(setMask & ~flag, valueMask & ~flag);
        }
        return new OptionOverrides(setMask | flag, value ? valueMask | flag : valueMask & ~flag);
    }

    public boolean isEmpty() {
        return setMask == 0;
    }

    public int count() {
        return Integer.bitCount(setMask);
    }

    public AggregatePatternOptions applyTo(AggregatePatternOptions base) {
        return AggregatePatternOptions.fromFlags((base.flags() & ~setMask) | valueMask);
    }

    private static int flag(int bit) {
        if (bit < 0 || bit > 13) {
            throw new IllegalArgumentException("option bit not overridable: " + bit);
        }
        return 1 << bit;
    }
}
