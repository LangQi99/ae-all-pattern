package io.github.langqi99.aeallpattern.mixin;

import appeng.helpers.patternprovider.PatternProviderLogic;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A provider holds the original aggregate child; accept its Smart Doubling scaled form too. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class ExtendedAePlusAggregatePushMixin {
    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"))
    private boolean aeallpattern$containsScaledAggregate(List<?> patterns, Object pattern, Operation<Boolean> original) {
        Object target = pattern instanceof ScaledAggregatePatternDetails scaled ? scaled.getOriginal() : pattern;
        return original.call(patterns, target);
    }
}
