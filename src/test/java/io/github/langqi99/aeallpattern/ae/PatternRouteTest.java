package io.github.langqi99.aeallpattern.ae;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PatternRouteTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        TestMinecraftBootstrap.initialize();
    }

    private static BindingRecord binding() {
        return new BindingRecord(1, UUID.randomUUID(), UUID.randomUUID(),
                GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 64, 2)),
                GlobalPos.of(Level.OVERWORLD, new BlockPos(5, 64, 6)),
                Direction.NORTH, "aeallpattern:pattern_linker", "minecraft:furnace",
                "minecraft:furnace", 1, 100L, 120L);
    }

    private static RecipeFingerprint fingerprint(int index) {
        return new RecipeFingerprint("minecraft:furnace", "minecraft:recipe_" + index,
                "minecraft:raw_iron*1", "minecraft:iron_ingot*1", 1);
    }

    @Test
    void cachedKeyIsTheSameStringAsTheFingerprintHash() {
        RecipeFingerprint fingerprint = fingerprint(7);
        assertEquals(fingerprint.stableKey(), new PatternRoute(binding(), null, fingerprint).stableKey());
        // Pinned value: buffer keys and pattern ids persist in saves, so the hash must never change.
        assertEquals("f70f7767c5e032add1acba9ae53444ec0a50ae404bee36b7d567ab7f529ceaac", new PatternRoute(binding(), null, fingerprint).stableKey());
    }

    @Test
    void keyIsComputedOncePerRouteAndNeverAgainOnRepeatedReads() {
        BindingRecord binding = binding();
        List<PatternRoute> routes = new ArrayList<>();
        long before = RecipeFingerprint.stableKeyComputations();
        for (int i = 0; i < 1000; i++) {
            routes.add(new PatternRoute(binding, null, fingerprint(i)));
        }
        long afterBuild = RecipeFingerprint.stableKeyComputations();
        assertEquals(1000, afterBuild - before, "exactly one computation per route at build time");

        for (int call = 0; call < 1000; call++) {
            for (PatternRoute route : routes) {
                route.stableKey();
            }
        }
        assertEquals(afterBuild, RecipeFingerprint.stableKeyComputations(),
                "reading the cached key must not hash again");
    }
}
