package io.github.langqi99.aeallpattern.mixin;

import appeng.util.inv.filter.IAEItemFilter;
import io.github.langqi99.aeallpattern.compat.AggregateAcceptingSlotFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * MEGA Cells' pattern provider restricts its slots to AE2 processing patterns, which rejects the aggregate
 * pattern item. The filter is wrapped so aggregates are accepted too; publication of the children then runs
 * through the core {@code PatternProviderLogicMixin} because MEGA uses AE2's own {@code PatternProviderLogic}.
 */
@Pseudo
@Mixin(targets = "gripe._90.megacells.block.MEGAPatternProviderBlock", remap = false)
public abstract class MegaPatternProviderBlockMixin {
    @ModifyArg(method = "createLogic",
            at = @At(value = "INVOKE",
                    target = "Lappeng/util/inv/AppEngInternalInventory;"
                            + "setFilter(Lappeng/util/inv/filter/IAEItemFilter;)V"),
            remap = false)
    private static IAEItemFilter aeallpattern$acceptAggregates(IAEItemFilter original) {
        return new AggregateAcceptingSlotFilter(original);
    }
}
