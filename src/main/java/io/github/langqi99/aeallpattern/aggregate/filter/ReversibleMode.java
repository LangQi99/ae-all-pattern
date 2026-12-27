package io.github.langqi99.aeallpattern.aggregate.filter;

/** How reversible recipe pairs (A to B and B to A) are handled. */
public enum ReversibleMode {
    OFF,
    KEEP_COMPRESSING,
    DROP_BOTH;

    public ReversibleMode next() {
        return switch (this) {
            case OFF -> KEEP_COMPRESSING;
            case KEEP_COMPRESSING -> DROP_BOTH;
            case DROP_BOTH -> OFF;
        };
    }
}
