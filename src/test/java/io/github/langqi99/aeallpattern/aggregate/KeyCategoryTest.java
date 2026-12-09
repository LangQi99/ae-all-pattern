package io.github.langqi99.aeallpattern.aggregate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class KeyCategoryTest {
    @Test
    void classifiesBuiltinAndAddonTypes() {
        assertEquals(KeyCategory.ITEM,  KeyCategory.ofTypeId(new ResourceLocation("ae2", "i")));
        assertEquals(KeyCategory.FLUID, KeyCategory.ofTypeId(new ResourceLocation("ae2", "f")));
        assertEquals(KeyCategory.OTHER_GENERIC, KeyCategory.ofTypeId(new ResourceLocation("appmek", "chemical")));
        assertEquals(KeyCategory.OTHER_GENERIC, KeyCategory.ofTypeId(new ResourceLocation("example", "mana")));
    }
}
