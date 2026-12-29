package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ExactItemTagTest {
    private static final ResourceLocation TAG = ResourceLocation.fromNamespaceAndPath("c", "drinks/watery");

    @BeforeAll
    static void bindTag() {
        TestMinecraftBootstrap.initialize();
        BuiltInRegistries.ITEM.bindTags(Map.of(
                TagKey.create(Registries.ITEM, TAG), List.of(Items.POTION.builtInRegistryHolder())));
    }

    @AfterAll
    static void unbindTag() {
        BuiltInRegistries.ITEM.resetTags();
    }

    private static Optional<ResourceLocation> tagOf(ItemStack stack) {
        return ClientJeiAggregateScanner.exactItemTag(List.of(GenericStack.fromItemStack(stack)));
    }

    @Test
    void aTagOnlyStandsForItemsWithoutData() {
        assertEquals(Optional.of(TAG), tagOf(new ItemStack(Items.POTION)));
        // The server makes new items of a tag. The answer above is cached per item.
        assertEquals(Optional.empty(), tagOf(PotionContents.createItemStack(Items.POTION, Potions.HEALING)));
    }
}
