package io.github.langqi99.aeallpattern.aggregate.rules;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * The rules as an item stores them. A value this version cannot read, for example from a later
 * version, is kept as it is instead of being dropped with the next save.
 */
public record StoredRules(@Nullable AggregatePatternRules rules, @Nullable Tag unreadable) {
    private static final Codec<Tag> ANY = Codec.PASSTHROUGH.xmap(
            value -> value.convert(NbtOps.INSTANCE).getValue(), tag -> new Dynamic<>(NbtOps.INSTANCE, tag));

    public static final Codec<StoredRules> CODEC = Codec.either(AggregatePatternRules.CODEC, ANY).xmap(
            value -> value.map(rules -> new StoredRules(rules, null), tag -> new StoredRules(null, tag)),
            stored -> stored.rules != null ? Either.left(stored.rules) : Either.right(stored.unreadable));

    public StoredRules {
        if ((rules == null) == (unreadable == null)) {
            throw new IllegalArgumentException("stored rules are either readable or not");
        }
    }
}
