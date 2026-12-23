package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.langqi99.aeallpattern.aggregate.AggregateMetadataView;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class AggregateStartupRefreshServiceTest {
    private static final ResourceLocation CATALYST =
            ResourceLocation.fromNamespaceAndPath("aeallpattern", "refresh_test");

    @Test
    void queuesOnlyPersistedSingleItemsStillPendingThisServerStartup() {
        var required = entry(true, 1);
        var alreadyDone = entry(false, 1);
        var legacyPart = entry(true, 2);

        assertEquals(List.of(required), AggregateStartupRefreshService.entriesNeedingRefresh(
                List.of(required, alreadyDone, legacyPart)));
    }

    private static AggregateMetadataView.Entry entry(boolean required, int batchCount) {
        String hash = "a".repeat(64);
        return new AggregateMetadataView.Entry(
                UUID.randomUUID(), CATALYST, "block.test", hash, 3,
                hash, 3, 0, batchCount, batchCount == 1 ? 3 : 6, required);
    }

    @Test
    void smallerCatalogNeedsTwoIdenticalCompleteScans() {
        var check = new CatalogRefreshCheck();
        assertEquals(CatalogRefreshCheck.Decision.RETRY, check.observe(300, 200, "partial", true));
        assertEquals(CatalogRefreshCheck.Decision.RETRY, check.observe(300, 200, "different", true));
        assertEquals(CatalogRefreshCheck.Decision.ACCEPT, check.observe(300, 200, "different", true));
        var emptied = new CatalogRefreshCheck();
        assertEquals(CatalogRefreshCheck.Decision.RETRY, emptied.observe(300, 0, "empty", true));
        assertEquals(CatalogRefreshCheck.Decision.ACCEPT, emptied.observe(300, 0, "empty", true));
    }

    @Test
    void abandonedScanCannotEraseACatalogAndRecoveryDoesNotRequireAnotherLogin() {
        var check = new CatalogRefreshCheck();
        assertEquals(CatalogRefreshCheck.Decision.RETRY, check.observe(300, 200, "", false));
        assertEquals(CatalogRefreshCheck.Decision.ACCEPT, check.observe(300, 300, "", true));
        var failures = new CatalogRefreshCheck();
        for (int i = 0; i < 2; i++) {
            assertEquals(CatalogRefreshCheck.Decision.RETRY, failures.observe(300, 0, "", false));
        }
        assertEquals(CatalogRefreshCheck.Decision.KEEP_PREVIOUS, failures.observe(300, 0, "", false));
    }
}
