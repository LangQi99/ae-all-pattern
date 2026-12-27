package io.github.langqi99.aeallpattern.mixin;

import appeng.api.stacks.GenericStack;
import appeng.crafting.execution.CraftingCpuHelper;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.langqi99.aeallpattern.util.PossibleInputs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A crafting job restored after a restart uses the pattern as AE2 decodes it, not our cleaned
 * details; a {@code null} candidate would then crash the CPU at every server start.
 */
@Mixin(value = CraftingCpuHelper.class, remap = false)
public abstract class CraftingCpuHelperMixin {
    @ModifyExpressionValue(method = "getValidItemTemplates",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/crafting/IPatternDetails$IInput;getPossibleInputs()"
                            + "[Lappeng/api/stacks/GenericStack;"),
            require = 0)
    private static GenericStack[] aeallpattern$skipEmptyCandidates(GenericStack[] possible) {
        return PossibleInputs.nonNull(possible);
    }
}
