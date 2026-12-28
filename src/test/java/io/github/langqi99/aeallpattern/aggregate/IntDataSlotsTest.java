package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IntDataSlotsTest {
    @Test
    void roundTripsEighteenBitFlags() {
        for (int v : new int[] {0, 16383, 1 << 14 | 1 << 17, 0x3FFFF}) {
            int low = IntDataSlots.low(v);
            int high = IntDataSlots.high(v);
            assertTrue(low >= 0 && low <= 0xFFFF, "low out of range for " + v);
            assertTrue(high >= 0 && high <= 0xFFFF, "high out of range for " + v);
            assertEquals(v, IntDataSlots.join(low, high));
        }
    }

    @Test
    void joinIgnoresSignExtensionFromShortTransport() {
        int v = 0x3FFFF;
        assertEquals(v, IntDataSlots.join((short) IntDataSlots.low(v), (short) IntDataSlots.high(v)));
        assertEquals(0x8001, IntDataSlots.join((short) 0x8001, 0) & 0xFFFF);
    }
}
