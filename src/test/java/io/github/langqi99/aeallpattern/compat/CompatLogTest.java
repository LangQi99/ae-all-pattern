package io.github.langqi99.aeallpattern.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompatLogTest {
    private final List<String> warnings = new ArrayList<>();
    private final List<String> debugs = new ArrayList<>();

    static final class HostOne {
    }

    static final class HostTwo {
    }

    @BeforeEach
    void install() {
        CompatReport.resetForTests();
        CompatLog.resetForTests();
        CompatLog.setSinkForTests(new CompatLog.Sink() {
            @Override
            public void warn(String key, Throwable error) {
                warnings.add(key);
            }

            @Override
            public void debug(String key, Throwable error) {
                debugs.add(key);
            }
        });
    }

    @AfterEach
    void reset() {
        CompatLog.resetForTests();
        CompatReport.resetForTests();
    }

    @Test
    void warnOnceLogsOncePerHostAndReason() {
        RuntimeException error = new RuntimeException("field renamed");
        assertTrue(CompatLog.warnOnce(HostOne.class, "Could not expand", error));
        assertFalse(CompatLog.warnOnce(HostOne.class, "Could not expand", error));
        assertFalse(CompatLog.warnOnce(HostOne.class, "Could not expand", error));

        assertEquals(1, warnings.size());
        // Later failures are not dropped: they still reach DEBUG.
        assertEquals(2, debugs.size());
        assertEquals(Set.of(HostOne.class.getName() + ": Could not expand"), CompatReport.snapshot().degraded());
    }

    @Test
    void differentHostOrReasonWarnsAgain() {
        RuntimeException error = new RuntimeException();
        assertTrue(CompatLog.warnOnce(HostOne.class, "Could not expand", error));
        assertTrue(CompatLog.warnOnce(HostOne.class, "Could not refresh", error));
        assertTrue(CompatLog.warnOnce(HostTwo.class, "Could not expand", error));

        assertEquals(3, warnings.size());
        assertEquals(3, CompatReport.snapshot().degraded().size());
    }
}
