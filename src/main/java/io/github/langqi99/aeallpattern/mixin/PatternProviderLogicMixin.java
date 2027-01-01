package io.github.langqi99.aeallpattern.mixin;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEKey;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.util.inv.AppEngInternalInventory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderRefreshService;
import io.github.langqi99.aeallpattern.compat.TechStartPatternCompat;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

/** Expands one aggregate item into every child recipe published by the provider. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class PatternProviderLogicMixin {
    @Shadow
    @Final
    private PatternProviderLogicHost host;

    @Shadow
    @Final
    private AppEngInternalInventory patternInventory;

    @Shadow
    @Final
    private List<IPatternDetails> patterns;

    @Shadow
    @Final
    private Set<AEKey> patternInputs;

    @Invoker("updatePatterns")
    public abstract void aeallpattern$rerunUpdatePatterns();

    @org.spongepowered.asm.mixin.Unique
    private List<IPatternDetails> aeallpattern$lastPublished = List.of();

    /**
     * Runs right before AE2's own {@code updatePatterns} hands the list to the grid. AE2's body has
     * already decoded every slot (an aggregate decodes to its marker); this replaces that list with
     * the published children, so the grid never sees a marker. The method is not cancelled, so
     * other mods' TAIL injectors on {@code updatePatterns} (mae2, ExtendedAE Plus) still run and see
     * the children.
     */
    @WrapOperation(method = "updatePatterns",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/networking/crafting/ICraftingProvider;"
                            + "requestUpdate(Lappeng/api/networking/IManagedGridNode;)V"))
    private void aeallpattern$expandAggregatePatterns(IManagedGridNode node, Operation<Void> requestUpdate) {
        var blockEntity = host.getBlockEntity();
        if (blockEntity.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            AggregateProviderRefreshService.track(
                    serverLevel.getServer(), this,
                    owner -> ((PatternProviderLogicMixin) owner).aeallpattern$rerunUpdatePatterns());
        }
        patterns.clear();
        patternInputs.clear();
        var level = blockEntity.getLevel();
        if (level != null) {
            for (var stack : patternInventory) {
                var expanded = TechStartPatternCompat.expand(stack, level);
                if (expanded.isEmpty()) {
                    // Cold expansions of large aggregates are spread across ticks with a tiny
                    // budget; the callback re-runs this refresh once the complete list is ready.
                    Tag selection = ModDataComponents.getAggregatePatternSelectionTag(stack);
                    OptionalInt selectionHash = ModDataComponents.getAggregatePatternSelectionHash(stack);
                    expanded = AggregatePatternExpander.expandScheduled(
                            stack, level, this::aeallpattern$rerunUpdatePatterns);
                    // Expanding stored the selection for older versions, and an idle chunk is not saved by itself.
                    if (selection != ModDataComponents.getAggregatePatternSelectionTag(stack)
                            || !selectionHash.equals(ModDataComponents.getAggregatePatternSelectionHash(stack))) {
                        host.saveChanges();
                    }
                }
                if (expanded.isEmpty()) {
                    var decoded = PatternDetailsHelper.decodePattern(stack, level);
                    // A fully deselected aggregate decodes to a placeholder marker, and so does one
                    // whose rule-filtered children are still pending: it keeps the slot valid but
                    // must never reach the network. A pending one needs no extra work here: the
                    // expandScheduled call above already registered the refresh that republishes
                    // the filtered children once the expansion completes.
                    if (decoded instanceof AggregatePatternMarkerDetails marker) {
                        if (marker.isPlaceholder()) {
                            continue;
                        }
                        // A job keeps the pattern it was planned with. The first child stays when the others
                        // follow, the marker would not.
                        patterns.add(marker.delegate());
                    } else if (decoded != null) {
                        patterns.add(decoded);
                    }
                } else {
                    patterns.addAll(expanded);
                }
            }
        }

        for (IPatternDetails pattern : patterns) {
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                for (var possibleInput : input.getPossibleInputs()) {
                    if (possibleInput == null) continue;
                    patternInputs.add(possibleInput.what().dropSecondary());
                }
            }
        }
        // Skip the network refresh when nothing actually changed: with an 18k-pattern aggregate
        // every unconditional requestUpdate forces AE2 to rebuild its whole crafting index on
        // the next terminal open, which is the reported lag. Only publish on real changes.
        if (!aeallpattern$lastPublished.equals(patterns)) {
            aeallpattern$lastPublished = List.copyOf(patterns);
            requestUpdate.call(node);
        }
    }
}
