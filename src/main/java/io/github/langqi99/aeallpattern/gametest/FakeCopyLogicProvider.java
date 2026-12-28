package io.github.langqi99.aeallpattern.gametest;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Pattern provider of an addon without a compat layer, modelled on the copy-logic hosts found in
 * the Project Infinity inventory (OmniSequence Molecular Center / Matter Fabrication, N5).
 *
 * <p>It keeps its own pattern list, rebuilds it in its own {@code updatePatterns} without calling
 * AE2's {@code PatternProviderLogic}, and like AE2 15.4.10 {@code PatternProviderLogic#pushPattern}
 * (line 298) refuses every pattern its own list does not contain.</p>
 */
public final class FakeCopyLogicProvider implements ICraftingProvider {
    private final List<ItemStack> inventory = new ArrayList<>();
    private final List<IPatternDetails> patterns = new ArrayList<>();
    private final Set<AEKey> patternInputs = new HashSet<>();
    private final List<IPatternDetails> pushed = new ArrayList<>();
    private final IManagedGridNode mainNode;
    private final ServerLevel level;
    private int availablePatternReads;

    public FakeCopyLogicProvider(ServerLevel level) {
        this.level = level;
        this.mainNode = GridHelper.createManagedNode(this, NodeListener.INSTANCE)
                .setInWorldNode(false)
                .setIdlePowerUsage(0)
                .addService(ICraftingProvider.class, this);
    }

    /** Joins the grid of {@code neighbour} (e.g. a creative energy cell's node). */
    public void connect(BlockPos pos, IGridNode neighbour) {
        mainNode.create(level, pos);
        GridHelper.createConnection(mainNode.getNode(), neighbour);
    }

    public void destroy() {
        mainNode.destroy();
    }

    public void setPattern(ItemStack stack) {
        inventory.clear();
        inventory.add(stack);
        updatePatterns();
    }

    /** Own refresh: decodes every slot itself and never calls AE2's provider logic. */
    public void updatePatterns() {
        patterns.clear();
        patternInputs.clear();
        for (ItemStack stack : inventory) {
            IPatternDetails details = PatternDetailsHelper.decodePattern(stack, level);
            if (details != null) {
                patterns.add(details);
            }
        }
        for (IPatternDetails pattern : patterns) {
            for (IPatternDetails.IInput input : pattern.getInputs()) {
                for (var possible : input.getPossibleInputs()) {
                    if (possible == null) continue;
                    patternInputs.add(possible.what().dropSecondary());
                }
            }
        }
        ICraftingProvider.requestUpdate(mainNode);
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        availablePatternReads++;
        return patterns;
    }

    @Override
    public boolean pushPattern(IPatternDetails patternDetails, KeyCounter[] inputHolders) {
        if (!mainNode.isActive() || !patterns.contains(patternDetails)) {
            return false;
        }
        pushed.add(patternDetails);
        return true;
    }

    @Override
    public boolean isBusy() {
        return false;
    }

    public List<IPatternDetails> ownPatterns() {
        return patterns;
    }

    public Set<AEKey> patternInputs() {
        return patternInputs;
    }

    public List<IPatternDetails> pushed() {
        return pushed;
    }

    /** How often AE2 mounted this provider (each mount reads the published list once). */
    public int availablePatternReads() {
        return availablePatternReads;
    }

    public IManagedGridNode mainNode() {
        return mainNode;
    }

    private enum NodeListener implements IGridNodeListener<FakeCopyLogicProvider> {
        INSTANCE;

        @Override
        public void onSaveChanges(FakeCopyLogicProvider owner, IGridNode node) {
        }
    }
}
