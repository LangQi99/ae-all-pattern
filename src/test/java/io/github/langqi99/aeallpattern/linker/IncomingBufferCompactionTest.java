package io.github.langqi99.aeallpattern.linker;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class IncomingBufferCompactionTest {
    @Test void removesMarkedEntriesAndKeepsOrderOfTheRest() {
        List<String> list = new ArrayList<>(List.of("a", "b", "c", "d", "e", "f"));
        BitSet marked = new BitSet();
        marked.set(0);
        marked.set(2);
        marked.set(3);
        marked.set(5);
        IncomingBuffer.removeMarked(list, marked);
        assertEquals(List.of("b", "e"), list);
    }

    @Test void matchesRepeatedRemoveIndexDecrement() {
        java.util.Random random = new java.util.Random(7);
        for (int round = 0; round < 200; round++) {
            int size = random.nextInt(40);
            List<Integer> expected = new ArrayList<>();
            for (int i = 0; i < size; i++) expected.add(i);
            List<Integer> actual = new ArrayList<>(expected);
            BitSet marked = new BitSet();
            // Old loop: scan in order, remove(index--) for each dispatched entry.
            int original = 0;
            for (int index = 0; index < expected.size(); index++, original++) {
                if (random.nextBoolean()) {
                    marked.set(original);
                    expected.remove(index--);
                }
            }
            IncomingBuffer.removeMarked(actual, marked);
            assertEquals(expected, actual);
        }
    }

    @Test void nothingMarkedLeavesListUntouched() {
        List<String> list = new ArrayList<>(List.of("a", "b"));
        IncomingBuffer.removeMarked(list, new BitSet());
        assertEquals(List.of("a", "b"), list);
        List<String> empty = new ArrayList<>();
        IncomingBuffer.removeMarked(empty, new BitSet());
        assertTrue(empty.isEmpty());
    }
}
