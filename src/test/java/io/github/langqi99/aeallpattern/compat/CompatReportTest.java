package io.github.langqi99.aeallpattern.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompatReportTest {
    private static final String STABLE = "io.github.langqi99.aeallpattern.mixin.StablePatternProviderLogicMixin";
    private static final String ADV = "io.github.langqi99.aeallpattern.mixin.AdvPatternProviderLogicMixin";

    @BeforeEach
    @AfterEach
    void reset() {
        CompatReport.resetForTests();
    }

    @Test
    void compatReportListsMissingLayer() {
        CompatReport.markExpected("ae2ltpp", STABLE);
        CompatReport.markExpected("advanced_ae", ADV);
        // The addon's target class was transformed, but only one mixin finished applying.
        CompatReport.markTargetLoaded(STABLE);
        CompatReport.markTargetLoaded(ADV);
        CompatReport.markApplied(ADV);

        CompatReport.Snapshot snapshot = CompatReport.snapshot();
        assertEquals(List.of(ADV), snapshot.applied());
        assertEquals(List.of("ae2ltpp: " + STABLE), snapshot.missing());
        assertTrue(snapshot.notLoaded().isEmpty());
    }

    @Test
    void unsupportedHostsAreDeduplicated() {
        CompatReport.markUnsupportedHost("a.b.HostOne");
        CompatReport.markUnsupportedHost("a.b.HostOne");
        CompatReport.markUnsupportedHost("a.b.HostTwo");

        assertEquals(Set.of("a.b.HostOne", "a.b.HostTwo"), CompatReport.snapshot().unsupportedHosts());
        assertEquals(2, CompatReport.snapshot().unsupportedHosts().size());
    }

    @Test
    void missingIgnoresTargetsThatNeverLoaded() {
        CompatReport.markExpected("ae2ltpp", STABLE);

        CompatReport.Snapshot snapshot = CompatReport.snapshot();
        assertTrue(snapshot.missing().isEmpty());
        assertEquals(List.of("ae2ltpp: " + STABLE), snapshot.notLoaded());
        assertTrue(snapshot.applied().isEmpty());
    }

    @Test
    void failedInjectorTargetIsMissing() {
        CompatReport.markExpected("ae2ltpp", STABLE);
        CompatReport.markFailed(STABLE, "injector target(s) not found: [renamedMethod]");
        // Mixin still reports the config as applied when defaultRequire is 0.
        CompatReport.markTargetLoaded(STABLE);
        CompatReport.markApplied(STABLE);

        CompatReport.Snapshot snapshot = CompatReport.snapshot();
        assertEquals(List.of("ae2ltpp: " + STABLE), snapshot.missing());
        assertTrue(snapshot.notLoaded().isEmpty());
        assertTrue(snapshot.applied().isEmpty());
    }

    @Test
    void degradedEntriesAreSortedAndClearedOnReset() {
        CompatReport.markDegraded("b.Host: Could not refresh");
        CompatReport.markDegraded("a.Host: Could not expand");
        CompatReport.markDegraded("a.Host: Could not expand");

        assertEquals(List.of("a.Host: Could not expand", "b.Host: Could not refresh"),
                List.copyOf(CompatReport.snapshot().degraded()));
        CompatReport.resetForTests();
        assertTrue(CompatReport.snapshot().degraded().isEmpty());
    }
}
