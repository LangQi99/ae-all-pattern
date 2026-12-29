package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Coarse classification of AE key types used by the aggregate removal filters.
 * Items and fluids have dedicated options; every other key type (Mekanism chemicals,
 * FE, Mana, EMC or any other addon type) falls into {@link #OTHER_GENERIC}.
 */
public enum KeyCategory {
    ITEM,
    FLUID,
    OTHER_GENERIC;

    private static final ResourceLocation ITEM_TYPE = ResourceLocation.fromNamespaceAndPath("ae2", "i");
    private static final ResourceLocation FLUID_TYPE = ResourceLocation.fromNamespaceAndPath("ae2", "f");

    public static KeyCategory ofTypeId(ResourceLocation id) {
        if (ITEM_TYPE.equals(id)) {
            return ITEM;
        }
        if (FLUID_TYPE.equals(id)) {
            return FLUID;
        }
        return OTHER_GENERIC;
    }

    public static KeyCategory of(AEKey key) {
        return ofTypeId(key.getType().getId());
    }
}
