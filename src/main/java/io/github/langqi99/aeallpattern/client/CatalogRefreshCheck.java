package io.github.langqi99.aeallpattern.client;

/** A smaller automatic scan is authoritative only after two complete matching snapshots. */
final class CatalogRefreshCheck {
    enum Decision { ACCEPT, RETRY, KEEP_PREVIOUS }

    private int attempts;
    private String previous;

    Decision observe(int originalSize, int size, String fingerprint, boolean complete) {
        attempts++;
        if (complete && (size >= originalSize || fingerprint.equals(previous))) return Decision.ACCEPT;
        previous = complete ? fingerprint : null;
        return attempts < 3 ? Decision.RETRY : Decision.KEEP_PREVIOUS;
    }
}
