package io.github.langqi99.aeallpattern.gametest.probe.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.helpers.patternprovider.PatternProviderLogic;
import io.github.langqi99.aeallpattern.gametest.probe.UpdatePatternsTailProbe;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GameTest-only TAIL injector, shaped like mae2's and ExtendedAE Plus' updatePatterns hooks. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class PatternProviderLogicTailProbeMixin {
    @Shadow
    @Final
    private List<IPatternDetails> patterns;

    @Inject(method = "updatePatterns", at = @At("TAIL"))
    private void aeallpatternProbe$recordTail(CallbackInfo callback) {
        UpdatePatternsTailProbe.record(this, patterns);
    }
}
