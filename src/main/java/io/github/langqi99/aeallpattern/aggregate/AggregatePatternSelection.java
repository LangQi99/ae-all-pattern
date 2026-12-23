package io.github.langqi99.aeallpattern.aggregate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.RandomAccess;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Per-item publication selection for one aggregate pattern.
 *
 * <p>The component stores a compact ID list whose meaning depends on {@link #inverted()}:
 * when {@code inverted == false} the IDs are <em>disabled</em> patterns (default: everything
 * is published); when {@code inverted == true} the IDs are the only <em>enabled</em> patterns.
 * That way both extremes ("all selected" and "nothing selected") stay tiny: selecting
 * everything removes the component, deselecting everything is an inverted empty list.</p>
 */
public record AggregatePatternSelection(boolean inverted, List<String> ids, String countedCatalog, int enabledCount) {
    public AggregatePatternSelection(boolean inverted, List<String> ids) {
        this(inverted, ids, "", -1);
    }

    /** The tooltip count is a hint for exactly one snapshot, never the publication policy. */
    public int countFor(String catalogHash, int total) {
        if (isAllEnabled()) return total;
        if (isNoneEnabled()) return 0;
        return countedCatalog.equals(catalogHash) && enabledCount <= total ? enabledCount : -1;
    }

    public static final int MAX_IDS = Integer.MAX_VALUE;
    public static final int MAX_ID_LENGTH = 160;

    public static final AggregatePatternSelection ALL_ENABLED = new AggregatePatternSelection(false, List.of());
    public static final AggregatePatternSelection NONE_ENABLED = new AggregatePatternSelection(true, List.of());

    public static final Codec<AggregatePatternSelection> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("inverted", false).forGetter(AggregatePatternSelection::inverted),
            Codec.STRING.listOf().optionalFieldOf("ids", List.of()).forGetter(AggregatePatternSelection::ids),
            Codec.STRING.optionalFieldOf("counted_catalog", "").forGetter(AggregatePatternSelection::countedCatalog),
            Codec.INT.optionalFieldOf("enabled_count", -1).forGetter(AggregatePatternSelection::enabledCount)
    ).apply(instance, AggregatePatternSelection::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AggregatePatternSelection> STREAM_CODEC =
            StreamCodec.of(AggregatePatternSelection::encode, AggregatePatternSelection::decode);

    public AggregatePatternSelection {
        if (countedCatalog == null || countedCatalog.length() != 64 || enabledCount < 0) {
            countedCatalog = "";
            enabledCount = -1;
        }
        if (ids == null) {
            ids = List.of();
        }
        if (ids.size() > MAX_IDS) {
            throw new IllegalArgumentException("aggregate pattern selection exceeds " + MAX_IDS + " ids");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>(ids.size());
        for (String id : ids) {
            if (id == null || id.isBlank() || id.length() > MAX_ID_LENGTH) {
                throw new IllegalArgumentException("invalid aggregate pattern selection id");
            }
            distinct.add(id);
        }
        ids = distinct.size() <= 32 ? List.copyOf(distinct) : new IndexedIds(distinct);
    }

    /** Keep the list codec and iteration order, but avoid quadratic expansion of large allow lists. */
    private static final class IndexedIds extends AbstractList<String> implements RandomAccess {
        private final List<String> values;
        private final Set<String> membership;
        private final int hash;

        IndexedIds(LinkedHashSet<String> ids) {
            values = List.copyOf(ids);
            membership = ids;
            hash = values.hashCode();
        }

        @Override public String get(int index) { return values.get(index); }
        @Override public int size() { return values.size(); }
        @Override public boolean contains(Object id) { return membership.contains(id); }
        @Override public int hashCode() { return hash; }
    }

    /** True when the aggregate should publish this child pattern. */
    public boolean isEnabled(String patternId) {
        return inverted == ids.contains(patternId);
    }

    /** True when every pattern is published; an absent component behaves the same way. */
    public boolean isAllEnabled() {
        return !inverted && ids.isEmpty();
    }

    /** True when nothing is published. */
    public boolean isNoneEnabled() {
        return inverted && ids.isEmpty();
    }

    /** Selection with the given pattern's publication state flipped. */
    public AggregatePatternSelection toggled(String patternId) {
        if (patternId == null || patternId.isBlank() || patternId.length() > MAX_ID_LENGTH) {
            return this;
        }
        List<String> updated = new ArrayList<>(ids);
        if (ids.contains(patternId)) {
            updated.remove(patternId);
        } else if (updated.size() < MAX_IDS) {
            updated.add(patternId);
        } else {
            return this;
        }
        return new AggregatePatternSelection(inverted, updated);
    }

    /** Selection with every supplied pattern set to the same publication state. */
    public AggregatePatternSelection withEnabled(Collection<String> patternIds, boolean enabled) {
        LinkedHashSet<String> updated = new LinkedHashSet<>(ids);
        for (String patternId : patternIds) {
            if (patternId == null || patternId.isBlank() || patternId.length() > MAX_ID_LENGTH) {
                continue;
            }
            if (enabled == inverted) {
                updated.add(patternId);
            } else {
                updated.remove(patternId);
            }
        }
        return new AggregatePatternSelection(inverted, List.copyOf(updated));
    }

    /**
     * Produces a temporary view only. Persisting this result would lose missing IDs and
     * change the policy for future recipes. Removes absent IDs and chooses whichever side is
     * smaller. The existing mode decides the state of newly discovered ids before compaction:
     * a disabled-id list enables new recipes, while an enabled-id list keeps them disabled.
     */
    public AggregatePatternSelection reconciled(Collection<String> currentPatternIds) {
        LinkedHashSet<String> current = new LinkedHashSet<>();
        for (String patternId : currentPatternIds) {
            if (patternId != null && !patternId.isBlank() && patternId.length() <= MAX_ID_LENGTH) {
                current.add(patternId);
            }
        }
        if (current.isEmpty()) {
            return inverted ? NONE_ENABLED : ALL_ENABLED;
        }

        List<String> enabled = new ArrayList<>();
        List<String> disabled = new ArrayList<>();
        for (String patternId : current) {
            (isEnabled(patternId) ? enabled : disabled).add(patternId);
        }
        if (enabled.size() < disabled.size()) {
            return new AggregatePatternSelection(true, enabled);
        }
        if (disabled.size() < enabled.size()) {
            return new AggregatePatternSelection(false, disabled);
        }
        // A tie has equal storage cost. Preserve the old mode so the default state of recipes
        // added by a later catalog refresh does not change merely because we compacted it.
        return inverted
                ? new AggregatePatternSelection(true, enabled)
                : new AggregatePatternSelection(false, disabled);
    }

    public AggregatePatternSelection toggled(String patternId, Collection<String> currentPatternIds) {
        return toggled(patternId).reconciled(currentPatternIds);
    }

    public AggregatePatternSelection withEnabled(
            Collection<String> patternIds,
            boolean enabled,
            Collection<String> currentPatternIds) {
        return withEnabled(patternIds, enabled).reconciled(currentPatternIds);
    }

    private static void encode(RegistryFriendlyByteBuf buffer, AggregatePatternSelection selection) {
        buffer.writeBoolean(selection.inverted);
        buffer.writeUtf(selection.countedCatalog, 64);
        buffer.writeVarInt(selection.enabledCount);
        buffer.writeVarInt(selection.ids.size());
        for (String id : selection.ids) {
            buffer.writeUtf(id, MAX_ID_LENGTH);
        }
    }

    private static AggregatePatternSelection decode(RegistryFriendlyByteBuf buffer) {
        boolean inverted = buffer.readBoolean();
        String countedCatalog = buffer.readUtf(64);
        int enabledCount = buffer.readVarInt();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_IDS) {
            throw new IllegalArgumentException("invalid aggregate pattern selection count: " + count);
        }
        List<String> ids = new ArrayList<>(Math.min(count, 16384));
        for (int index = 0; index < count; index++) {
            ids.add(buffer.readUtf(MAX_ID_LENGTH));
        }
        return new AggregatePatternSelection(inverted, ids, countedCatalog, enabledCount);
    }
}
