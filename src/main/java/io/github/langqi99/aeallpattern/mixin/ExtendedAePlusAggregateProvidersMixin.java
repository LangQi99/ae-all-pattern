package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.me.service.CraftingService;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Providers are indexed by the original pattern, so look a scaled aggregate up by that. */
@Mixin(value = CraftingService.class, remap = false)
public abstract class ExtendedAePlusAggregateProvidersMixin {
    @ModifyArg(method = "getProviders(Lappeng/api/crafting/IPatternDetails;)Ljava/lang/Iterable;",
            at = @At(value = "INVOKE",
                    target = "Lappeng/me/service/helpers/NetworkCraftingProviders;"
                            + "getMediums(Lappeng/api/crafting/IPatternDetails;)Ljava/lang/Iterable;"),
            index = 0)
    private IPatternDetails aeallpattern$unwrapScaledAggregate(IPatternDetails pattern) {
        return pattern instanceof ScaledAggregatePatternDetails scaled ? scaled.getOriginal() : pattern;
    }
}
