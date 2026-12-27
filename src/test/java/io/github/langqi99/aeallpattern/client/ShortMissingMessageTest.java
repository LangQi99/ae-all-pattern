package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import io.github.langqi99.aeallpattern.client.ShortMissingMessage.Lines;
import java.util.List;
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

    /** A row is 23 px high: AE2 shows five of them, UELM two at first and more with another terminal style. */
    @Test
    void aLowTableLeavesOutTheHintFirst() {
        List<String> message = List.of("Not enough resources to craft", "64× Iron Ingot");
        List<String> hint = List.of("The list button on the left shows", "what is missing.");
        assertEquals(new Lines<>(message, hint), Lines.fit(message, hint, 5 * 23));
        assertEquals(new Lines<>(message, hint), Lines.fit(message, hint, 3 * 23));
        assertEquals(new Lines<>(message, List.of()), Lines.fit(message, hint, 2 * 23));
    }

    @Test
    void aVeryLongNameIsCutAtTheEndOfTheTable() {
        List<String> message = List.of("Not enough resources to craft", "name 1", "name 2", "name 3");
        var shown = Lines.fit(message, List.of("hint"), 2 * 23);
        assertEquals(new Lines<>(message.subList(0, 3), List.of()), shown);
        assertEquals(45, shown.boxHeight());
    }
}
