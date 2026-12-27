package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ShortMissingMessageTest {
    @BeforeAll
    static void bootstrap() {
        TestMinecraftBootstrap.initialize();
    }

    private static TranslatableContents message(GenericStack order) {
        return assertInstanceOf(TranslatableContents.class, ShortMissingMessage.text(order).getContents());
    }

    @Test
    void namesTheOrderedItemWithItsAmount() {
        AEItemKey iron = AEItemKey.of(Items.IRON_INGOT);
        TranslatableContents contents = message(new GenericStack(iron, 64));
        assertEquals("gui.aeallpattern.short_missing.message", contents.getKey());
        assertArrayEquals(
                new Object[] {Component.literal("64× ").append(iron.getDisplayName())}, contents.getArgs());
    }

    @Test
    void fluidsBringTheirUnit() {
        assertEquals("2 B ", ShortMissingMessage.amount(new GenericStack(AEFluidKey.of(Fluids.WATER), 2000)));
    }

    @Test
    void anUnknownOrderIsNotNamed() {
        assertEquals("gui.aeallpattern.short_missing.message_unknown", message(null).getKey());
    }
}
