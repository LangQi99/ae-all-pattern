package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import net.minecraft.resources.ResourceLocation;

/** Break ties among legal inputs. Never broadens a recipe's tag or drops components. */
public final class MaterialPreference {
    private MaterialPreference() {}

    public static int rank(AEKey key) {
        return key instanceof AEItemKey item ? rank(item.getId()) : 2;
    }

    public static int rank(ResourceLocation id) {
        if (!id.getNamespace().equals("minecraft")) return 2;
        return switch (id.getPath()) {
            case "glass", "glass_pane", "sand", "stone", "cobblestone", "stick",
                    "iron_ingot", "gold_ingot", "copper_ingot", "redstone", "quartz" -> 0;
            case "tinted_glass" -> 3;
            default -> id.getPath().endsWith("_stained_glass") || id.getPath().endsWith("_stained_glass_pane")
                    ? 3 : 1;
        };
    }

    public static int stackRank(GenericStack stack) {
        return rank(stack.what());
    }
}
