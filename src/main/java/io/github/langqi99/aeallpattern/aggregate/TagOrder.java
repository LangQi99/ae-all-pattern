package io.github.langqi99.aeallpattern.aggregate;

import java.util.Collection;
import java.util.Comparator;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLLoader;
import org.apache.maven.artifact.versioning.ComparableVersion;

/**
 * Whether the order of the members of a tag means something. Forge 47.1.36 to 47.2.5 collect tags
 * in a hash set, so there the order differs after every start
 * (<a href="https://github.com/MinecraftForge/MinecraftForge/issues/9774">issue 9774</a>).
 */
enum TagOrder {
    DECLARED,
    RANDOM;

    private static final ComparableVersion FIRST_RANDOM = new ComparableVersion("47.1.36");
    private static final ComparableVersion FIRST_FIXED = new ComparableVersion("47.2.6");

    static TagOrder of(String forgeVersion) {
        ComparableVersion version = new ComparableVersion(forgeVersion);
        return version.compareTo(FIRST_RANDOM) >= 0 && version.compareTo(FIRST_FIXED) < 0 ? RANDOM : DECLARED;
    }

    /** The order of the running Forge; unit tests run without one. */
    static TagOrder current() {
        return Running.ORDER;
    }

    /**
     * The members in an order that survives a restart. The numeric item ids are saved with the
     * world, and they keep plain glass before stained glass and oak before the other planks.
     */
    <T> Collection<T> stable(Collection<T> declared, Function<? super T, ResourceLocation> id) {
        if (this == DECLARED) {
            return declared;
        }
        Function<T, Integer> registryId =
                member -> BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(id.apply(member)));
        return declared.stream().sorted(Comparator.comparing(registryId)).toList();
    }

    /** Read once, on first use. */
    private static final class Running {
        static final TagOrder ORDER = FMLLoader.versionInfo() == null
                ? DECLARED
                : of(FMLLoader.versionInfo().forgeVersion());
    }
}
