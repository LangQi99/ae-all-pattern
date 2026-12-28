package io.github.langqi99.aeallpattern.aggregate;

/** Splits an int into 16-bit halves, because container data values travel to the client as shorts. */
public final class IntDataSlots {
    private IntDataSlots() {
    }

    public static int low(int value) {
        return value & 0xFFFF;
    }

    public static int high(int value) {
        return (value >>> 16) & 0xFFFF;
    }

    public static int join(int low, int high) {
        return (low & 0xFFFF) | ((high & 0xFFFF) << 16);
    }
}
