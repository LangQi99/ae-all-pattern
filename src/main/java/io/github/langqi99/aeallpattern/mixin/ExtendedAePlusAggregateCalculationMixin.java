package io.github.langqi99.aeallpattern.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.stacks.GenericStack;
import appeng.crafting.CraftingCalculation;
import io.github.langqi99.aeallpattern.compat.AggregateCalculationGrid;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the grid of a crafting calculation so the plan builder can look up providers. */
@Mixin(value = CraftingCalculation.class, remap = false)
public abstract class ExtendedAePlusAggregateCalculationMixin implements AggregateCalculationGrid {
    @Unique
    private IGrid aeallpattern$grid;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void aeallpattern$captureGrid(Level level, IGrid grid, ICraftingSimulationRequester requester,
                                          GenericStack output, CalculationStrategy strategy, CallbackInfo callback) {
        this.aeallpattern$grid = grid;
    }

    @Override
    public IGrid aeallpattern$getGrid() {
        return aeallpattern$grid;
    }
}
