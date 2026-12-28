package io.github.langqi99.aeallpattern.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.langqi99.aeallpattern.TestMinecraftBootstrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.core.RegistryAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BindingSavedDataIndexTest {
    private static final int ANCHORS = 4;

    @BeforeAll
    static void bootstrapMinecraft() {
        TestMinecraftBootstrap.initialize();
    }

    private static GlobalPos anchor(int index) {
        return GlobalPos.of(Level.OVERWORLD, new BlockPos(index, 64, 0));
    }

    private static BindingRecord record(UUID id, int anchorIndex) {
        return new BindingRecord(
                1,
                id,
                UUID.randomUUID(),
                anchor(anchorIndex),
                GlobalPos.of(Level.OVERWORLD, new BlockPos(100 + anchorIndex, 64, 5)),
                Direction.NORTH,
                "aeallpattern:pattern_linker",
                "minecraft:furnace",
                "minecraft:furnace",
                1,
                1L,
                2L);
    }

    private static void assertMatchesLinearScan(BindingSavedData data) {
        for (int i = 0; i < ANCHORS + 1; i++) {
            GlobalPos anchor = anchor(i);
            List<BindingRecord> expected = data.all().stream()
                    .filter(record -> record.anchor().equals(anchor))
                    .toList();
            assertEquals(expected, data.byAnchor(anchor), "anchor " + i);
        }
    }

    @Test
    void byAnchorMatchesLinearScan() {
        Random random = new Random(42);
        BindingSavedData data = new BindingSavedData();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            ids.add(new UUID(0L, i));
        }
        for (int step = 0; step < 500; step++) {
            UUID id = ids.get(random.nextInt(ids.size()));
            switch (random.nextInt(4)) {
                case 0, 1 -> data.put(record(id, random.nextInt(ANCHORS)));
                case 2 -> data.remove(id);
                default -> data.removeByAnchor(anchor(random.nextInt(ANCHORS)));
            }
            assertMatchesLinearScan(data);
        }
    }

    @Test
    void rebindMovesRecordBetweenAnchors() {
        BindingSavedData data = new BindingSavedData();
        UUID first = new UUID(0L, 1);
        UUID second = new UUID(0L, 2);
        data.put(record(first, 0));
        data.put(record(second, 1));
        BindingRecord rebound = record(first, 1);
        data.put(rebound);

        assertTrue(data.byAnchor(anchor(0)).isEmpty());
        // first keeps its original position in insertion order, ahead of second.
        assertEquals(List.of(rebound, data.find(second).orElseThrow()), data.byAnchor(anchor(1)));
        assertMatchesLinearScan(data);
    }

    @Test
    void removeByAnchorClearsIndex() {
        BindingSavedData data = new BindingSavedData();
        data.put(record(new UUID(0L, 1), 0));
        data.put(record(new UUID(0L, 2), 0));
        data.put(record(new UUID(0L, 3), 1));

        assertEquals(2, data.removeByAnchor(anchor(0)));
        assertTrue(data.byAnchor(anchor(0)).isEmpty());
        assertEquals(1, data.byAnchor(anchor(1)).size());
        assertMatchesLinearScan(data);
    }

    @Test
    void returnedListIsUnmodifiableSnapshot() {
        BindingSavedData data = new BindingSavedData();
        data.put(record(new UUID(0L, 1), 0));
        List<BindingRecord> snapshot = data.byAnchor(anchor(0));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(record(new UUID(0L, 9), 0)));
        data.put(record(new UUID(0L, 2), 0));
        assertEquals(1, snapshot.size());
        assertEquals(2, data.byAnchor(anchor(0)).size());
    }

    @Test
    void loadRebuildsIndex() {
        BindingSavedData data = new BindingSavedData();
        for (int i = 0; i < 9; i++) {
            data.put(record(new UUID(0L, i), i % 3));
        }
        BindingSavedData loaded = BindingSavedData.load(
                data.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);

        assertEquals(9, loaded.all().size());
        for (int i = 0; i < 3; i++) {
            assertEquals(3, loaded.byAnchor(anchor(i)).size());
        }
        assertMatchesLinearScan(loaded);
    }
}
