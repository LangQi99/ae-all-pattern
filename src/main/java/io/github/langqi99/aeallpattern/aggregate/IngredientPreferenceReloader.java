package io.github.langqi99.aeallpattern.aggregate;

import io.github.langqi99.aeallpattern.config.AeAllPatternCommonConfig;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/** Carries config changes over to {@link IngredientPreference} and to already placed patterns. */
public final class IngredientPreferenceReloader {
    private IngredientPreferenceReloader() {
    }

    public static void onLoading(ModConfigEvent.Loading event) {
        readConfig(event);
    }

    /** Fired on the config watcher thread. */
    public static void onReloading(ModConfigEvent.Reloading event) {
        readConfig(event);
    }

    private static void readConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() != AeAllPatternCommonConfig.SPEC) {
            return;
        }
        IngredientPreference next = AeAllPatternCommonConfig.ingredientPreference();
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            apply(null, next);
        } else {
            server.execute(() -> apply(server, next));
        }
    }

    /**
     * Activates {@code next}. With a running server this must be called on the server thread; it
     * takes the same path as {@code /reload}, so every provider publishes its patterns again.
     *
     * @return false when the preference did not change
     */
    static boolean apply(@Nullable MinecraftServer server, IngredientPreference next) {
        if (next.equals(IngredientPreference.current())) {
            return false;
        }
        IngredientPreference.replaceCurrent(next);
        if (server != null) {
            RecipeIndexService.invalidate();
            AggregateProviderRefreshService.requestRefresh(server);
        }
        return true;
    }
}
