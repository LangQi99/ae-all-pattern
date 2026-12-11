package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.IPatternDetailsDecoder;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.lang.ref.WeakReference;
import java.util.Objects;

/** Registers aggregate patterns as encoded patterns and supplies a marker for expansion. */
public final class AggregatePatternDecoder implements IPatternDetailsDecoder {
    public static void register() {
        PatternDetailsHelper.registerDecoder(new AggregatePatternDecoder());
    }

    @Override
    public boolean isEncodedPattern(ItemStack stack) {
        return stack.is(ModItems.AGGREGATE_PATTERN.get())
                && ModDataComponents.hasAggregatePattern(stack);
    }

    @Override
    public IPatternDetails decodePattern(AEItemKey key, Level level) {
        // AE2 asks every registered decoder to decode empty molecular-assembler
        // pattern slots as well. AEItemKey.of(ItemStack.EMPTY) is null.
        if (key == null) {
            return null;
        }
        ItemStack stack = key.toStack();
        if (!isEncodedPattern(stack)) {
            return null;
        }
        // Only the first child is needed for a marker: expanding every child here would make
        // slot-validity checks pay the full aggregate cost on every decode (thousands of
        // recipes), which caused "cannot insert when all selected" timeouts on addon hosts.
        // With a recipe set rule active and a cold cache the first child is unknown until the
        // scheduled full expansion completes; the decoder then answers with a pending marker.
        AggregatePatternExpander.FirstChild first = AggregatePatternExpander.firstChildOrPending(stack, level);
        if (first.child() != null) {
            return new AggregatePatternMarkerDetails(key, first.child());
        }
        // Nothing is published right now (e.g. every child was deselected, or the filtered list
        // is still pending). The stand-in keeps the item valid inside pattern slots; it is
        // flagged so providers never publish it.
        IPatternDetails standIn = standIn(level);
        if (standIn == null) {
            return null;
        }
        return first.pending()
                ? AggregatePatternMarkerDetails.pending(key, standIn)
                : new AggregatePatternMarkerDetails(key, standIn, true);
    }

    /**
     * The cobblestone to stone stand-in, built once per server instead of on every pending or
     * deselected decode (slot-validity checks decode often). Keyed by the level's server so a new
     * integrated server (or a client level, whose server is {@code null}) rebuilds it.
     */
    private static IPatternDetails standIn(Level level) {
        MinecraftServer server = level == null ? null : level.getServer();
        StandIn cached = standIn;
        if (cached != null && cached.server().get() == server) {
            return cached.pattern();
        }
        ItemStack encoded = PatternDetailsHelper.encodeProcessingPattern(
                new GenericStack[]{Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.COBBLESTONE)))},
                new GenericStack[]{Objects.requireNonNull(GenericStack.fromItemStack(new ItemStack(Items.STONE)))});
        IPatternDetails pattern = encoded.isEmpty() ? null : PatternDetailsHelper.decodePattern(encoded, level);
        if (pattern != null) {
            standIn = new StandIn(new WeakReference<>(server), pattern);
        }
        return pattern;
    }

    /** Weak so a stopped integrated server is not kept alive by the decoder. */
    private record StandIn(WeakReference<MinecraftServer> server, IPatternDetails pattern) {
    }

    /** Last built stand-in; replaced (never mutated) when the server changes. */
    private static volatile StandIn standIn;

    @Override
    public IPatternDetails decodePattern(ItemStack stack, Level level, boolean tryRecovery) {
        AEItemKey key = AEItemKey.of(stack);
        return key == null ? null : decodePattern(key, level);
    }
}
