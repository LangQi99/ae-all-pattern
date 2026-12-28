package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GenerateAggregatePayloadTest {
    private static final ResourceLocation CATALYST =
            ResourceLocation.fromNamespaceAndPath("aeallpattern", "test_machine");

    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    @Test
    void emptyCatalogIsValidOnlyForAnExistingLibraryRefresh() {
        assertDoesNotThrow(() -> new GenerateAggregatePayload(
                UUID.randomUUID(), BlockPos.ZERO, CATALYST, "block.test",
                UUID.randomUUID(), 0, 1, 0, List.of()));

        assertThrows(IllegalArgumentException.class, () -> new GenerateAggregatePayload(
                UUID.randomUUID(), BlockPos.ZERO, CATALYST, "block.test",
                null, 0, 1, 0, List.of()));
    }

    @Test
    void emptyRefreshCannotPretendToBeOnePageOfANonEmptyCatalog() {
        assertThrows(IllegalArgumentException.class, () -> new GenerateAggregatePayload(
                UUID.randomUUID(), BlockPos.ZERO, CATALYST, "block.test",
                UUID.randomUUID(), 0, 1, 1, List.of()));
    }

    @Test
    void allPagesEncode() {
        assertTrue(encodesAll(List.of(page("block.test"), page("block.other"))));
        assertTrue(encodesAll(List.of()));
    }

    @Test
    void oneLaterPageThatFailsMakesTheWholeBatchFail() {
        // An upload sends nothing unless every page encodes, so a failing later page can never
        // leave earlier pages stranded on the server.
        assertFalse(encodesAll(List.of(page("block.test"), unencodablePage())));
    }

    /** The constructor accepts the id, but it is longer than a packet may write. */
    private static GenerateAggregatePayload unencodablePage() {
        return new GenerateAggregatePayload(
                UUID.randomUUID(), BlockPos.ZERO,
                ResourceLocation.fromNamespaceAndPath("aeallpattern", "x".repeat(40_000)), "block.test",
                UUID.randomUUID(), 0, 1, 0, List.of());
    }

    private static boolean encodesAll(List<GenerateAggregatePayload> pages) {
        return GenerateAggregatePayload.encodesAll(pages,
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), ConnectionType.NEOFORGE);
    }

    private static GenerateAggregatePayload page(String machineKey) {
        return new GenerateAggregatePayload(
                UUID.randomUUID(), BlockPos.ZERO, CATALYST, machineKey,
                UUID.randomUUID(), 0, 1, 0, List.of());
    }
}
