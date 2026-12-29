package io.github.langqi99.aeallpattern.compat.mekanism;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class MekanismMachineIdsTest {
    private static boolean crushing(String id) {
        return MekanismMachineIds.matches(ResourceLocation.parse(id), "mekanism", "crusher", "crushing_factory");
    }

    @Test
    void baseMachineAndBaseFactoriesMatch() {
        assertTrue(crushing("mekanism:crusher"));
        assertTrue(crushing("mekanism:basic_crushing_factory"));
        assertTrue(crushing("mekanism:ultimate_crushing_factory"));
    }

    @Test
    void mekanismExtrasFactoriesMatch() {
        assertTrue(crushing("mekanism_extras:absolute_crushing_factory"));
        assertTrue(crushing("mekanism_extras:infinite_crushing_factory"));
    }

    @Test
    void addonSingleMachineWithTheSamePathDoesNotMatch() {
        // Only factories are borrowed from addon namespaces; a single block must be the base one.
        assertFalse(crushing("mekanism_extras:crusher"));
    }

    @Test
    void otherOperationsAndUnknownNamespacesDoNotMatch() {
        assertFalse(crushing("mekanism:basic_enriching_factory"));
        assertFalse(crushing("othermod:basic_crushing_factory"));
        assertFalse(crushing("mekanism:crushing_factory_frame"));
    }

    @Test
    void addonOwnedMachineKeepsItsNamespace() {
        assertTrue(MekanismMachineIds.matches(ResourceLocation.parse("mekmm:cnc_lathe"),
                "mekmm", "cnc_lathe", "lathing_factory"));
        assertTrue(MekanismMachineIds.matches(ResourceLocation.parse("mekanism_extras:cosmic_lathing_factory"),
                "mekmm", "cnc_lathe", "lathing_factory"));
        assertFalse(MekanismMachineIds.matches(ResourceLocation.parse("mekanism:cnc_lathe"),
                "mekmm", "cnc_lathe", "lathing_factory"));
    }
}
