package io.github.langqi99.aeallpattern.mixin;

import appeng.api.networking.IGridNode;
import appeng.me.service.helpers.NetworkCraftingProviders;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.langqi99.aeallpattern.ae.UniversalAggregatePublication;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Remembers which grid node AE2 is mounting while {@code addProvider} runs, so the
 * {@code ProviderState} constructor (which only receives the provider) can schedule a re-mount
 * of exactly that node once a cold aggregate expansion has finished.
 */
@Mixin(value = NetworkCraftingProviders.class, remap = false)
public abstract class NetworkCraftingProvidersFallbackMixin {
    @WrapMethod(method = "addProvider")
    private void aeallpattern$trackMountedNode(IGridNode node, Operation<Void> original) {
        IGridNode previous = UniversalAggregatePublication.enterNode(node);
        try {
            original.call(node);
        } finally {
            UniversalAggregatePublication.exitNode(previous);
        }
    }
}
