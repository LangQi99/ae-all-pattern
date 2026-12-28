package io.github.langqi99.aeallpattern.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.stacks.GenericStack;
import appeng.crafting.CraftingCalculation;
import appeng.crafting.CraftingPlan;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.compat.AggregateSmartDoubling;
import io.github.langqi99.aeallpattern.internal.routing.ae2.crafting.ByproductPlanWarnings;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scale the final plan once. Tianshu bypasses AE2's CraftingSimulationState.buildCraftingPlan. */
@Mixin(value = CraftingCalculation.class, remap = false)
public abstract class ExtendedAePlusAggregateCalculationMixin {
    @Unique
    private IGrid aeallpattern$grid;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void aeallpattern$captureGrid(Level level, IGrid grid, ICraftingSimulationRequester requester,
                                          GenericStack output, CalculationStrategy strategy, CallbackInfo callback) {
        this.aeallpattern$grid = grid;
    }

    @Inject(method = "computePlan", at = @At("RETURN"), cancellable = true)
    private void aeallpattern$scaleAggregateCrafts(CallbackInfoReturnable<ICraftingPlan> callback) {
        if (!(callback.getReturnValue() instanceof CraftingPlan plan)) {
            return;
        }
        try {
            var crafts = AggregateSmartDoubling.split(plan.patternTimes(), aeallpattern$grid);
            if (crafts == plan.patternTimes()) {
                return;
            }
            // Preserve the original plan as a stable key for side metadata and cached simulations.
            var scaled = new CraftingPlan(plan.finalOutput(), plan.bytes(), plan.simulation(), plan.multiplePaths(),
                    plan.usedItems(), plan.emittedItems(), plan.missingItems(), crafts);
            ByproductPlanWarnings.attach(scaled, ByproductPlanWarnings.get(plan));
            callback.setReturnValue(scaled);
        } catch (RuntimeException error) {
            AeAllPattern.LOGGER.warn("Could not apply Smart Doubling to aggregate crafts", error);
        }
    }
}
