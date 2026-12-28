package io.github.langqi99.aeallpattern.linker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LinkerThroughputGovernorTest {
    private static final double FULL_SPEED = 30.0;   // 20 TPS
    private static final double LAGGING = 80.0;      // 12.5 TPS
    private static final double SLIGHTLY_LOW = 1000.0 / 18.5; // between threshold 18 and recovery 19

    private static long run(LinkerThroughputGovernor governor, double mspt, long from, long ticks) {
        for (long tick = from; tick < from + ticks; tick++) {
            governor.sample(mspt, tick);
        }
        return from + ticks;
    }

    @Test
    void unboundedWhileTheServerKeepsUp() {
        var governor = new LinkerThroughputGovernor(18.0, 100);
        run(governor, FULL_SPEED, 0, 10_000);
        assertEquals(Integer.MAX_VALUE, governor.budget());
        assertFalse(governor.throttled());
    }

    @Test
    void shortLagSpikesDoNotThrottle() {
        var governor = new LinkerThroughputGovernor(18.0, 100);
        long tick = 0;
        for (int spike = 0; spike < 20; spike++) {
            tick = run(governor, LAGGING, tick, 99);
            tick = run(governor, FULL_SPEED, tick, 1);
        }
        assertFalse(governor.throttled());
    }

    @Test
    void sustainedLagHalvesOncePerWindowDownToTheFloor() {
        var governor = new LinkerThroughputGovernor(18.0, 100);
        long tick = run(governor, LAGGING, 0, 101);
        assertEquals(512, governor.budget());
        tick = run(governor, LAGGING, tick, 100);
        assertEquals(256, governor.budget());
        run(governor, LAGGING, tick, 100_000);
        assertEquals(16, governor.budget());
    }

    @Test
    void recoversStepwiseToUnboundedAfterStableTps() {
        var governor = new LinkerThroughputGovernor(18.0, 100);
        long tick = run(governor, LAGGING, 0, 201);
        assertEquals(256, governor.budget());
        tick = run(governor, FULL_SPEED, tick, 50);
        assertEquals(256, governor.budget(), "recovered before a full window");
        tick = run(governor, FULL_SPEED, tick, 51);
        assertEquals(512, governor.budget());
        run(governor, FULL_SPEED, tick, 1_000);
        assertEquals(Integer.MAX_VALUE, governor.budget());
        assertFalse(governor.throttled());
    }

    @Test
    void holdsBetweenThresholdAndRecovery() {
        var governor = new LinkerThroughputGovernor(18.0, 100);
        long tick = run(governor, LAGGING, 0, 101);
        run(governor, SLIGHTLY_LOW, tick, 10_000);
        assertEquals(512, governor.budget());
        assertTrue(governor.throttled());
    }
}
