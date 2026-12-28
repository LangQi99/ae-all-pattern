package io.github.langqi99.aeallpattern;

import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypesInternal;
import com.mojang.serialization.Lifecycle;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Minimal registry bootstrap for plain JUnit without starting NeoForge. */
public final class TestMinecraftBootstrap {
    private static boolean initialized;

    private TestMinecraftBootstrap() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        // The feature flags ask for the mod list, which only a real start of the game fills.
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registerDataComponents();
        syncRegistries();
        registerKeyTypes();
        registerMissingContent();
    }

    /** AE2's stack codec compares every key with this placeholder item. */
    private static void registerMissingContent() {
        var items = (MappedRegistry<Item>) BuiltInRegistries.ITEM;
        items.unfreeze();
        Registry.register(items, ResourceLocation.fromNamespaceAndPath("ae2", "missing_content"),
                new Item(new Item.Properties()));
    }

    /** NeoForge marks the vanilla registries whose ids may go into packets only while it starts. */
    private static void syncRegistries() {
        try {
            for (var registry : List.of(BuiltInRegistries.ITEM, BuiltInRegistries.DATA_COMPONENT_TYPE)) {
                var setSync = Class.forName("net.neoforged.neoforge.registries.BaseMappedRegistry")
                        .getDeclaredMethod("setSync", boolean.class);
                setSync.setAccessible(true);
                setSync.invoke(registry, true);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not mark the registries as synced", error);
        }
    }

    /** The codecs of AE2's stacks look up the key types, which AE2 registers only when the game starts. */
    private static void registerKeyTypes() {
        var types = new MappedRegistry<AEKeyType>(
                ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("ae2", "keytypes")),
                Lifecycle.stable());
        for (AEKeyType type : List.of(AEKeyType.items(), AEKeyType.fluids())) {
            Registry.register(types, type.getId(), type);
        }
        AEKeyTypesInternal.setRegistry(types);
    }

    private static void registerDataComponents() {
        var modBus = BusBuilder.builder().build();
        ModDataComponents.register(modBus);
        ((MappedRegistry<?>) BuiltInRegistries.DATA_COMPONENT_TYPE).unfreeze();
        try {
            var event = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
            event.setAccessible(true);
            modBus.post(event.newInstance(Registries.DATA_COMPONENT_TYPE, BuiltInRegistries.DATA_COMPONENT_TYPE));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not register the data components", error);
        }
    }
}
