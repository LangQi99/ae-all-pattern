package io.github.langqi99.aeallpattern.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Settings of this player's own client; the server neither reads nor needs them. */
public final class AeAllPatternClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue SHORT_MISSING_MESSAGE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("craftConfirm");
        SHORT_MISSING_MESSAGE = builder
                .comment("Whether AE's crafting confirmation shows a short message instead of the list of missing",
                        "ingredients. The button to the left of that screen switches it.")
                .define("shortMissingMessage", false);
        builder.pop();
        SPEC = builder.build();
    }

    private AeAllPatternClientConfig() {
    }

    /** The player's choice, or the default while the config is not loaded. */
    public static boolean shortMissingMessage() {
        return SPEC.isLoaded() ? SHORT_MISSING_MESSAGE.get() : SHORT_MISSING_MESSAGE.getDefault();
    }

    /** Stores the player's choice; no-op while the config is not loaded. */
    public static void setShortMissingMessage(boolean value) {
        if (SPEC.isLoaded()) {
            SHORT_MISSING_MESSAGE.set(value);
            SHORT_MISSING_MESSAGE.save();
        }
    }
}
