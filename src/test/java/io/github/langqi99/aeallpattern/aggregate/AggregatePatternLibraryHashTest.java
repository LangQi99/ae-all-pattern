package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AggregatePatternLibraryHashTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static AggregateRecipe recipe(boolean hidden) {
        return new AggregateRecipe("hash-test", ResourceLocation.fromNamespaceAndPath("aeallpattern", "hash_test"),
                AggregatePatternKind.PROCESSING, List.of(new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1)), List.of(),
                List.of(new GenericStack(AEItemKey.of(Items.STONE), 1)), 0, 1, hidden);
    }

    @Test
    void hiddenMarkChangesContentHash() {
        assertNotEquals(AggregatePatternLibrary.contentHash(List.of(recipe(false))),
                AggregatePatternLibrary.contentHash(List.of(recipe(true))));
    }

    @Test
    void unhiddenRecipeKeepsExistingHash() throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update("hash-test".getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        assertEquals(HexFormat.of().formatHex(digest.digest()),
                AggregatePatternLibrary.contentHash(List.of(recipe(false))));
    }

    @Test
    void keptIdsMakeTheHashFollowTheScan() {
        List<AggregateRecipe> scanned = List.of(recipe(false));
        List<AggregateRecipe> kept = List.of(recipe(false).withPatternId("earlier-scan"));

        assertEquals(AggregatePatternLibrary.contentHash(scanned),
                AggregatePatternLibrary.contentHash(scanned, scanned));
        assertNotEquals(AggregatePatternLibrary.contentHash(scanned),
                AggregatePatternLibrary.contentHash(scanned, kept));
        assertNotEquals(AggregatePatternLibrary.contentHash(kept),
                AggregatePatternLibrary.contentHash(scanned, kept));
    }
}
