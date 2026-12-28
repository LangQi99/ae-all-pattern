package io.github.langqi99.aeallpattern.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Advanced AE copies AE2's provider logic, so it needs its own unwrap of scaled aggregates. */
@Pseudo
@Mixin(targets = "net.pedroksl.advanced_ae.common.logic.AdvPatternProviderLogic", remap = false)
public abstract class ExtendedAePlusAdvAggregatePushMixin {
    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"))
    private boolean aeallpattern$containsScaledAggregate(List<?> patterns, Object pattern, Operation<Boolean> original) {
        Object target = pattern instanceof ScaledAggregatePatternDetails scaled ? scaled.getOriginal() : pattern;
        return original.call(patterns, target);
    }
}
