package io.github.langqi99.aeallpattern.gametest.probe;

import appeng.api.crafting.IPatternDetails;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * GameTest-only stand-in for other mods' TAIL injectors on AE2's {@code updatePatterns}
 * (mae2's P2P refresh, ExtendedAE Plus' smart doubling). Records the pattern list each logic
 * held when its TAIL ran. Loaded only through {@code aeallpattern.gametest.mixins.json}, which
 * the GameTest server run adds; neither ships in the release jar.
 */
public final class UpdatePatternsTailProbe {
    private static final Map<Object, List<IPatternDetails>> SEEN =
            Collections.synchronizedMap(new WeakHashMap<>());

    private UpdatePatternsTailProbe() {
    }

    public static void record(Object logic, List<IPatternDetails> patterns) {
        SEEN.put(logic, List.copyOf(patterns));
    }

    /** Pattern list at the last TAIL of {@code logic}'s updatePatterns, or null if TAIL never ran. */
    public static List<IPatternDetails> lastSeen(Object logic) {
        return SEEN.get(logic);
    }
}
