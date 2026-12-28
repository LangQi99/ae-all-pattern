package io.github.langqi99.aeallpattern.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.concurrent.locks.ReentrantLock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforgespi.language.IModInfo;

/** A loaded config without a file, for {@code ModConfigSpec.acceptConfig} in unit tests. */
public final class TestLoadedConfigs {
    private TestLoadedConfigs() {
    }

    public static IConfigSpec.ILoadedConfig of(IConfigSpec spec, CommentedConfig config) {
        // The interface is sealed and NeoForge creates its only implementation itself.
        try {
            var modInfo = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(),
                    new Class<?>[]{IModInfo.class},
                    (proxy, method, args) -> method.getReturnType() == String.class ? "aeallpattern" : null);
            var container = new ModContainer(modInfo) {
                @Override
                public IEventBus getEventBus() {
                    return null;
                }
            };
            var newModConfig = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class, IConfigSpec.class,
                    ModContainer.class, String.class, ReentrantLock.class);
            newModConfig.setAccessible(true);
            ModConfig modConfig = newModConfig.newInstance(
                    ModConfig.Type.COMMON, spec, container, "test.toml", new ReentrantLock());
            var newLoaded = Class.forName("net.neoforged.fml.config.LoadedConfig")
                    .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            newLoaded.setAccessible(true);
            return (IConfigSpec.ILoadedConfig) newLoaded.newInstance(config, null, modConfig);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not create a loaded config", error);
        }
    }
}
