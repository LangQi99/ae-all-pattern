package io.github.langqi99.aeallpattern.compat.mekanism;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Pure block-id matching for Mekanism machines; free of Mekanism classes so it is unit-testable. */
final class MekanismMachineIds {
    /**
     * Namespaces whose tiered factories run Mekanism's own recipe types. Mekanism Extras adds
     * absolute/supreme/cosmic/infinite tiers ({@code mekanism_extras:absolute_crushing_factory}),
     * Mekanism More Machine adds its own tiers under {@code mekmm}.
     */
    private static final Set<String> FACTORY_NAMESPACES = Set.of("mekanism", "mekanism_extras", "mekmm");

    private MekanismMachineIds() {
    }

    /**
     * True for the single machine {@code machineNamespace:singleMachinePath} and for any tier of
     * {@code *_factorySuffix} from the machine's own namespace or a known factory addon.
     */
    static boolean matches(
            ResourceLocation blockId, String machineNamespace, String singleMachinePath, String factorySuffix) {
        String namespace = blockId.getNamespace();
        String path = blockId.getPath();
        if (namespace.equals(machineNamespace) && path.equals(singleMachinePath)) {
            return true;
        }
        return (namespace.equals(machineNamespace) || FACTORY_NAMESPACES.contains(namespace))
                && path.endsWith("_" + factorySuffix);
    }
}
