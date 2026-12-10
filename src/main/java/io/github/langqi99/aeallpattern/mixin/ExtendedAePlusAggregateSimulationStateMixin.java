package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.CraftingCalculation;
import appeng.crafting.CraftingPlan;
import appeng.crafting.inv.CraftingSimulationState;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.compat.AggregateCalculationGrid;
import io.github.langqi99.aeallpattern.compat.AggregateSmartDoubling;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies Smart Doubling to aggregate children, which ExtendedAE Plus's own plan splitter skips
 * because they are not AEProcessingPatterns. Aggregate entries are replaced by scaled wrappers,
 * which the EAP splitter ignores, so nothing is scaled twice.
 */
@Mixin(value = CraftingSimulationState.class, remap = false)
public abstract class ExtendedAePlusAggregateSimulationStateMixin {
    @Inject(method = "buildCraftingPlan", at = @At("HEAD"))
    private static void aeallpattern$splitAggregateCrafts(CraftingSimulationState state,
            CraftingCalculation calculation, long calculatedAmount, CallbackInfoReturnable<CraftingPlan> callback) {
        try {
            Map<IPatternDetails, Long> crafts = ((ExtendedAePlusAggregateCraftsAccessor) state).aeallpattern$crafts();
            Map<IPatternDetails, Long> split = AggregateSmartDoubling.split(
                    crafts, ((AggregateCalculationGrid) calculation).aeallpattern$getGrid());
            if (split != crafts) {
                crafts.clear();
                crafts.putAll(split);
            }
        } catch (RuntimeException error) {
            AeAllPattern.LOGGER.warn("Could not apply Smart Doubling to aggregate crafts", error);
        }
    }
}
