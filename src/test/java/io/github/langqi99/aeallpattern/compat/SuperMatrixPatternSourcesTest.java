package io.github.langqi99.aeallpattern.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import java.util.List;
import org.junit.jupiter.api.Test;

class SuperMatrixPatternSourcesTest {
    private static final InternalInventory A = InternalInventory.empty();
    private static final InternalInventory B = InternalInventory.empty();

    /** EAEP 1.6.1-f1 and 1.6.3 shape. */
    public static class NewShape {
        public InternalInventory[] getPatternInventories() {
            return new InternalInventory[] {A, null, B};
        }
    }

    public static class OldSource {
        public InternalInventory inventory() {
            return A;
        }
    }

    /** Pre-1.6 shape. */
    public static class OldShape {
        public List<OldSource> getPatternInventorySources() {
            return List.of(new OldSource());
        }
    }

    public static class BothShapes extends NewShape {
        public List<OldSource> getPatternInventorySources() {
            throw new AssertionError("old API must not be consulted when the new one exists");
        }
    }

    public static class NullInventories {
        public InternalInventory[] getPatternInventories() {
            return null;
        }
    }

    public static class NoShape {
    }

    @Test
    void usesGetPatternInventoriesAndSkipsNulls() throws Exception {
        List<InternalInventory> inventories = SuperMatrixPatternSources.inventories(new NewShape());
        assertEquals(2, inventories.size());
        assertSame(A, inventories.getFirst());
        assertSame(B, inventories.get(1));
    }

    @Test
    void prefersNewApiOverOld() throws Exception {
        assertEquals(2, SuperMatrixPatternSources.inventories(new BothShapes()).size());
    }

    @Test
    void fallsBackToOldSources() throws Exception {
        List<InternalInventory> inventories = SuperMatrixPatternSources.inventories(new OldShape());
        assertEquals(1, inventories.size());
        assertSame(A, inventories.getFirst());
    }

    @Test
    void nullInventoriesYieldEmptyResultWithoutLegacyLookup() throws Exception {
        assertEquals(List.of(), SuperMatrixPatternSources.inventories(new NullInventories()));
    }

    @Test
    void withoutMarkersDropsOnlyMarkedPatternsInOrder() {
        IPatternDetails marker = (IPatternDetails) java.lang.reflect.Proxy.newProxyInstance(
                IPatternDetails.class.getClassLoader(), new Class<?>[] {IPatternDetails.class},
                (proxy, method, args) -> null);
        IPatternDetails first = (IPatternDetails) java.lang.reflect.Proxy.newProxyInstance(
                IPatternDetails.class.getClassLoader(), new Class<?>[] {IPatternDetails.class},
                (proxy, method, args) -> null);
        IPatternDetails second = (IPatternDetails) java.lang.reflect.Proxy.newProxyInstance(
                IPatternDetails.class.getClassLoader(), new Class<?>[] {IPatternDetails.class},
                (proxy, method, args) -> null);
        List<IPatternDetails> result = SuperMatrixPatternSources.withoutMarkers(
                List.of(first, marker, second), pattern -> pattern == marker);
        assertEquals(2, result.size());
        assertSame(first, result.getFirst());
        assertSame(second, result.get(1));
    }

    @Test
    void failsLoudlyWhenNeitherApiExists() {
        assertThrows(ReflectiveOperationException.class, () -> SuperMatrixPatternSources.inventories(new NoShape()));
    }
}
