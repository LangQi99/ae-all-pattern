package io.github.langqi99.aeallpattern.aggregate.rules;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Objects;
import java.util.stream.Stream;

/** Optional codec fields that fail when present but unreadable. */
final class StrictFields {
    private StrictFields() {
    }

    /**
     * Like {@link Codec#optionalFieldOf(String, Object)}, which silently turns an unreadable value
     * into the default; that would let the next write erase data this version cannot read.
     */
    static <T> MapCodec<T> optional(Codec<T> codec, String name, T defaultValue) {
        return new MapCodec<>() {
            @Override
            public <O> Stream<O> keys(DynamicOps<O> ops) {
                return Stream.of(ops.createString(name));
            }

            @Override
            public <O> DataResult<T> decode(DynamicOps<O> ops, MapLike<O> input) {
                O value = input.get(name);
                return value == null ? DataResult.success(defaultValue) : codec.parse(ops, value);
            }

            @Override
            public <O> RecordBuilder<O> encode(T value, DynamicOps<O> ops, RecordBuilder<O> prefix) {
                return Objects.deepEquals(value, defaultValue)
                        ? prefix
                        : prefix.add(name, codec.encodeStart(ops, value));
            }
        };
    }
}
