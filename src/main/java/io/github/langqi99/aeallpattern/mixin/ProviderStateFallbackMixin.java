package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.langqi99.aeallpattern.ae.UniversalAggregatePublication;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Universal fallback at AE2's common bottleneck: every provider's published list passes through
 * {@code ProviderState.<init>} ({@code new ArrayList<>(provider.getAvailablePatterns())}).
 * Aggregate markers of hosts without a compat layer are expanded here.
 */
@Mixin(targets = "appeng.me.service.helpers.NetworkCraftingProviders$ProviderState", remap = false)
public abstract class ProviderStateFallbackMixin {
    @WrapOperation(
            method = "<init>",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/networking/crafting/ICraftingProvider;getAvailablePatterns()Ljava/util/List;"))
    private List<IPatternDetails> aeallpattern$expandAggregateMarkers(
            ICraftingProvider provider, Operation<List<IPatternDetails>> original) {
        return UniversalAggregatePublication.publishForCurrentNode(provider, original.call(provider));
    }
}
