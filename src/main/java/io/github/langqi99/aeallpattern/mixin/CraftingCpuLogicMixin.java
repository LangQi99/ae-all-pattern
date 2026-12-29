package io.github.langqi99.aeallpattern.mixin;

import appeng.api.networking.energy.IEnergyService;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.ae.RestoredJobPatterns;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a crafting job go on after a server restart, before the CPU looks for providers. */
@Mixin(value = CraftingCpuLogic.class, remap = false)
public abstract class CraftingCpuLogicMixin {
    @Shadow
    private ExecutingCraftingJob job;

    @Unique
    private final RestoredJobPatterns aeallpattern$restoredPatterns = new RestoredJobPatterns();

    @Inject(method = "executeCrafting", at = @At("HEAD"))
    private void aeallpattern$restorePatterns(
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level,
            CallbackInfoReturnable<Integer> callback) {
        if (job != null) {
            aeallpattern$restoredPatterns.restore(
                    ((ExecutingCraftingJobAccessor) job).aeallpattern$getTasks(), craftingService, level.getGameTime());
        }
    }
}
