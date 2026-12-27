package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TagOrderTest {
    private static final String PLAIN = "minecraft:glass";
    private static final String BLACK = "minecraft:black_stained_glass";

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void onlyTheBrokenForgeVersionsAreRandom() {
        for (String version : List.of("47.1.25", "47.1.35", "47.2.6", "47.4.20", "48.0.1", "", "dev")) {
            assertEquals(TagOrder.DECLARED, TagOrder.of(version), version);
        }
        for (String version : List.of("47.1.36", "47.1.99", "47.2.0", "47.2.5")) {
            assertEquals(TagOrder.RANDOM, TagOrder.of(version), version);
        }
    }

    @Test
    void randomTagsFallBackToTheRegistryOrder() {
        IngredientPreference random = IngredientPreference.of(List.of("minecraft"), TagOrder.RANDOM);
        IngredientPreference declared = IngredientPreference.of(List.of("minecraft"), TagOrder.DECLARED);
        for (List<String> tag : List.of(List.of(PLAIN, BLACK), List.of(BLACK, PLAIN))) {
            assertEquals(Optional.of(PLAIN), random.leading(tag, ResourceLocation::new, id -> false));
            assertEquals(List.of(PLAIN, BLACK), random.order(tag, ResourceLocation::new, null));
            assertEquals(Optional.of(tag.get(0)), declared.leading(tag, ResourceLocation::new, id -> false));
            assertEquals(tag, declared.order(tag, ResourceLocation::new, null));
        }
    }
}
