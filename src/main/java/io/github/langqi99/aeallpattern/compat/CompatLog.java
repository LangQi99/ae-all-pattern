package io.github.langqi99.aeallpattern.compat;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Logs failures inside optional addon compatibility code so they are visible without flooding the
 * log: the first failure per {@code (host, what)} is a WARN and marks the layer as degraded in
 * {@link CompatReport} ({@code /aeallpattern status}); every later one goes to DEBUG.
 *
 * <p>Lives outside the mixin package so transformed addon classes can reference it, and avoids the
 * mod main class so it is safe during early loading.</p>
 */
public final class CompatLog {
    private static final Logger LOGGER = LoggerFactory.getLogger("aeallpattern/compat");
    private static final Sink DEFAULT_SINK = new Sink() {
        @Override
        public void warn(String key, Throwable error) {
            LOGGER.warn("Compat layer degraded: {} (further failures are logged at DEBUG)", key, error);
        }

        @Override
        public void debug(String key, Throwable error) {
            LOGGER.debug("Compat layer failure: {}", key, error);
        }
    };
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile Sink sink = DEFAULT_SINK;

    private CompatLog() {
    }

    /**
     * Reports a failure of compatibility code for {@code host}.
     *
     * @param host the addon class whose structure the code depends on
     * @param what a stable description such as {@code "Could not expand aggregate patterns"}
     * @return {@code true} if this call logged the WARN
     */
    public static boolean warnOnce(Class<?> host, String what, Throwable error) {
        String key = Objects.requireNonNull(host, "host").getName() + ": " + what;
        if (WARNED.add(key)) {
            CompatReport.markDegraded(key);
            sink.warn(key, error);
            return true;
        }
        sink.debug(key, error);
        return false;
    }

    static void setSinkForTests(Sink testSink) {
        sink = Objects.requireNonNull(testSink);
    }

    static void resetForTests() {
        WARNED.clear();
        sink = DEFAULT_SINK;
    }

    interface Sink {
        void warn(String key, Throwable error);

        void debug(String key, Throwable error);
    }
}
