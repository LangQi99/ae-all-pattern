package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.inv.CraftingSimulationState;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = CraftingSimulationState.class, remap = false)
public interface ExtendedAePlusAggregateCraftsAccessor {
    @Accessor("crafts")
    Map<IPatternDetails, Long> aeallpattern$crafts();
}
