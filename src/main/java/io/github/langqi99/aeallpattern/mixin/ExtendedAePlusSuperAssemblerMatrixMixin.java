package io.github.langqi99.aeallpattern.mixin;


import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderExpansion;
import io.github.langqi99.aeallpattern.compat.CompatLog;
import io.github.langqi99.aeallpattern.compat.SuperMatrixPatternSources;
import io.github.langqi99.aeallpattern.util.Reflect;
import java.util.List;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds aggregate children to ExtendedAE Plus super assembler matrices. */
@Pseudo
@Mixin(targets = "com.extendedae_plus.content.matrix.supermatrix.SuperAssemblerMatrixCluster", remap = false)
public abstract class ExtendedAePlusSuperAssemblerMatrixMixin {
    @org.spongepowered.asm.mixin.Unique
    private final Runnable aeallpattern$refresh = this::aeallpattern$refreshCraftingProvider;

    @Inject(method = "getAvailablePatterns", at = @At("RETURN"), cancellable = true, remap = false)
    private void aeallpattern$expandAggregatePatterns(
            CallbackInfoReturnable<List<IPatternDetails>> callback) {
        try {
            Object core = Reflect.field(this, "core");
            if (core == null) {
                return;
            }
            Level level = core instanceof BlockEntity entity ? entity.getLevel() : null;
            List<InternalInventory> inventories = SuperMatrixPatternSources.inventories(this);
            List<IPatternDetails> patterns = SuperMatrixPatternSources.withoutMarkers(
                    callback.getReturnValue(), SuperMatrixPatternSources::isAggregateMarker);
            for (InternalInventory inventory : inventories) {
                AggregateProviderExpansion.expandSlots(inventory, level, aeallpattern$refresh, pattern -> {
                    if (pattern instanceof IMolecularAssemblerSupportedPattern) {
                        patterns.add(pattern);
                    }
                });
            }
            callback.setReturnValue(List.copyOf(patterns));
        } catch (ReflectiveOperationException | RuntimeException error) {
            CompatLog.warnOnce(getClass(), "Could not expand super assembler-matrix aggregate patterns; "
                    + "aggregate patterns will not appear in this ExtendedAE Plus version", error);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private void aeallpattern$refreshCraftingProvider() {
        try {
            Reflect.invoke(this, "refreshCraftingProvider");
        } catch (ReflectiveOperationException | RuntimeException error) {
            CompatLog.warnOnce(getClass(), "Could not refresh super assembler matrix", error);
        }
    }
}
