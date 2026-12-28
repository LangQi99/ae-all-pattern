package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class KeyCategoryTest {
    @Test
    void classifiesBuiltinAndAddonTypes() {
        assertEquals(KeyCategory.ITEM,  KeyCategory.ofTypeId(ResourceLocation.fromNamespaceAndPath("ae2", "i")));
        assertEquals(KeyCategory.FLUID, KeyCategory.ofTypeId(ResourceLocation.fromNamespaceAndPath("ae2", "f")));
        assertEquals(KeyCategory.OTHER_GENERIC, KeyCategory.ofTypeId(ResourceLocation.fromNamespaceAndPath("appmek", "chemical")));
        assertEquals(KeyCategory.OTHER_GENERIC, KeyCategory.ofTypeId(ResourceLocation.fromNamespaceAndPath("example", "mana")));
    }
}
