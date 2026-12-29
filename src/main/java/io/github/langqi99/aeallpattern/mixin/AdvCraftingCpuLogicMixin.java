package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.energy.IEnergyService;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.ae.RestoredJobPatterns;
import io.github.langqi99.aeallpattern.util.Reflect;
import java.util.Map;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Advanced AE copies AE2's CPU logic for its quantum computer, so it needs its own {@link CraftingCpuLogicMixin}. */
@Pseudo
@Mixin(targets = "net.pedroksl.advanced_ae.common.logic.AdvCraftingCPULogic", remap = false)
public abstract class AdvCraftingCpuLogicMixin {
    @Unique
    private final RestoredJobPatterns aeallpattern$restoredPatterns = new RestoredJobPatterns();

    @Inject(method = "executeCrafting", at = @At("HEAD"))
    @SuppressWarnings("unchecked")
    private void aeallpattern$restorePatterns(
            int maxPatterns, CraftingService craftingService, IEnergyService energyService, Level level,
            CallbackInfoReturnable<Integer> callback) {
        Object job = Reflect.field(this, "job");
        Map<IPatternDetails, ?> tasks = job == null ? null : Reflect.field(job, "tasks", Map.class);
        if (tasks != null) {
            aeallpattern$restoredPatterns.restore(tasks, craftingService, level.getGameTime());
        }
    }
}
