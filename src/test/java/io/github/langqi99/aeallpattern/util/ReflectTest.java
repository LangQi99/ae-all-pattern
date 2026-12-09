package io.github.langqi99.aeallpattern.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ReflectTest {
    static class Base {
        private final String inherited;

        Base(String inherited) {
            this.inherited = inherited;
        }
    }

    static final class CachedFields extends Base {
        private final int value;

        CachedFields(int value) {
            super("base-" + value);
            this.value = value;
        }
    }

    static final class MissingFields {
    }

    public static final class Methods {
        public int twice(int value) {
            return value * 2;
        }

        public String twice(String value) {
            return value + value;
        }
    }

    @Test
    void reflectCachesFieldLookupsPerClass() {
        CachedFields first = new CachedFields(1);
        CachedFields second = new CachedFields(2);
        long before = Reflect.lookupCountForTests();
        for (int index = 0; index < 5; index++) {
            assertEquals(1, Reflect.field(first, "value"));
            assertEquals(2, Reflect.field(second, "value"));
        }
        assertEquals(1, Reflect.lookupCountForTests() - before);
        // Inherited fields still resolve through the superclass walk.
        assertEquals("base-2", Reflect.field(second, "inherited", String.class));
    }

    @Test
    void reflectCachesMissingFields() {
        MissingFields target = new MissingFields();
        long before = Reflect.lookupCountForTests();
        for (int index = 0; index < 3; index++) {
            assertNull(Reflect.field(target, "absent"));
        }
        assertEquals(1, Reflect.lookupCountForTests() - before);
    }

    @Test
    void invokeCachesPerNameAndParameterTypes() throws Exception {
        Methods target = new Methods();
        long before = Reflect.lookupCountForTests();
        for (int index = 0; index < 3; index++) {
            assertEquals(8, Reflect.invoke(target, "twice", 4));
            assertEquals("abab", Reflect.invoke(target, "twice", "ab"));
        }
        assertEquals(2, Reflect.lookupCountForTests() - before);
    }

    @Test
    void invokeOfMissingMethodKeepsThrowingNoSuchMethod() {
        Methods target = new Methods();
        long before = Reflect.lookupCountForTests();
        for (int index = 0; index < 3; index++) {
            assertThrows(NoSuchMethodException.class, () -> Reflect.invoke(target, "absent"));
        }
        assertEquals(1, Reflect.lookupCountForTests() - before);
    }
}
