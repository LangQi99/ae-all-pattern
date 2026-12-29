package io.github.langqi99.aeallpattern.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Records which optional addon compatibility mixins were expected, loaded and applied, so a
 * broken addon update degrades to a warning instead of a crash and can be inspected through
 * {@code /aeallpattern status}.
 *
 * <p>Lives outside the mixin package on purpose: transformed targets must be able to reference it.
 * It deliberately avoids the mod main class so it is safe to touch during early mixin loading.</p>
 */
public final class CompatReport {
    private static final Logger LOGGER = LoggerFactory.getLogger("aeallpattern/compat");

    private static final Map<String, String> EXPECTED = new ConcurrentHashMap<>();
    private static final Set<String> TARGET_LOADED = ConcurrentHashMap.newKeySet();
    private static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> FAILED = new ConcurrentHashMap<>();
    private static final Set<String> UNSUPPORTED_HOSTS = ConcurrentHashMap.newKeySet();
    private static final Set<String> DEGRADED = ConcurrentHashMap.newKeySet();

    private CompatReport() {}

    /** A mixin that the plugin allowed to apply because its addon is installed. */
    public static void markExpected(String modId, String mixinClassName) {
        EXPECTED.put(mixinClassName, modId);
    }

    /** The mixin's target class went through the transformer (preApply fired). */
    public static void markTargetLoaded(String mixinClassName) {
        TARGET_LOADED.add(mixinClassName);
    }

    /** The mixin finished applying (postApply fired). */
    public static void markApplied(String mixinClassName) {
        TARGET_LOADED.add(mixinClassName);
        APPLIED.add(mixinClassName);
    }

    /** One of the mixin's injector targets does not exist in the addon. Logged once. */
    public static void markFailed(String mixinClassName, String reason) {
        if (FAILED.putIfAbsent(mixinClassName, reason) == null) {
            LOGGER.warn("Compat layer {} is inactive: {}", describe(mixinClassName), reason);
        }
    }

    public static void markUnsupportedHost(String hostClassName) {
        UNSUPPORTED_HOSTS.add(hostClassName);
    }

    /**
     * A compat layer applied but failed at runtime (an addon field or method changed). Recorded by
     * {@link CompatLog#warnOnce}; entries look like {@code "<host class>: <what>"}.
     */
    public static void markDegraded(String description) {
        DEGRADED.add(description);
    }

    /** Logs every missing layer once; called when the server has started. */
    public static void logMissing() {
        for (String line : snapshot().missing()) {
            LOGGER.warn("Compat layer expected but not active: {}", line);
        }
    }

    public static void resetForTests() {
        EXPECTED.clear();
        TARGET_LOADED.clear();
        APPLIED.clear();
        FAILED.clear();
        UNSUPPORTED_HOSTS.clear();
        DEGRADED.clear();
    }

    public static Snapshot snapshot() {
        List<String> applied = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> notLoaded = new ArrayList<>();
        for (Map.Entry<String, String> entry : new java.util.TreeMap<>(EXPECTED).entrySet()) {
            String mixin = entry.getKey();
            boolean failed = FAILED.containsKey(mixin);
            if (failed) {
                missing.add(describe(mixin));
            } else if (APPLIED.contains(mixin)) {
                applied.add(mixin);
            } else if (TARGET_LOADED.contains(mixin)) {
                missing.add(describe(mixin));
            } else {
                notLoaded.add(describe(mixin));
            }
        }
        return new Snapshot(
                Collections.unmodifiableList(applied),
                Collections.unmodifiableList(missing),
                Collections.unmodifiableList(notLoaded),
                Collections.unmodifiableSet(new TreeSet<>(UNSUPPORTED_HOSTS)),
                Collections.unmodifiableSet(new TreeSet<>(DEGRADED)));
    }

    private static String describe(String mixinClassName) {
        String modId = EXPECTED.get(mixinClassName);
        return modId == null ? mixinClassName : modId + ": " + mixinClassName;
    }

    /**
     * @param applied mixin class names that are active
     * @param missing {@code "<modId>: <mixin>"} for expected mixins that failed or whose target loaded without applying
     * @param notLoaded {@code "<modId>: <mixin>"} for expected mixins whose target class has not been loaded yet
     * @param degraded sorted {@code "<host class>: <what>"} for layers that applied but failed at runtime
     */
    public record Snapshot(List<String> applied, List<String> missing, List<String> notLoaded,
            Set<String> unsupportedHosts, Set<String> degraded) {}
}
