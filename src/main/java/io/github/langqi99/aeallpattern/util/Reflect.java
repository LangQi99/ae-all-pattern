package io.github.langqi99.aeallpattern.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Tiny reflection helper for addon-targeted mixins.
 *
 * <p>Addon classes change field types between releases, so a {@code @Shadow} of the wrong type
 * fails the whole mixin application and crashes the game at startup. Reflection degrades
 * gracefully instead: a missing member only disables the optional part of a mixin.</p>
 *
 * <p>Field lookup walks the class hierarchy because most targets inherit the members we need.
 * Resolved members are cached per runtime class (misses too), because these helpers run inside
 * {@code updatePatterns} for every provider; the cache dies with the class.</p>
 *
 * <p>This class must live outside the mixin package declared in {@code aeallpattern.mixins.json}:
 * every class under a mixin package is owned by the mixin config and throws {@code
 * IllegalClassLoadError} the moment a transformed target class references it at runtime.</p>
 */
public final class Reflect {
    private static final ClassValue<Map<String, Optional<Field>>> FIELDS = new ClassValue<>() {
        @Override
        protected Map<String, Optional<Field>> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };
    private static final ClassValue<Map<MethodKey, Optional<Method>>> METHODS = new ClassValue<>() {
        @Override
        protected Map<MethodKey, Optional<Method>> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };
    private static final LongAdder LOOKUPS = new LongAdder();

    private Reflect() {
    }

    /** Reads a declared field from the target or any of its superclasses; {@code null} if absent. */
    public static Object field(Object target, String name) {
        Class<?> type = target.getClass();
        Optional<Field> field = FIELDS.get(type).computeIfAbsent(name, key -> resolveField(type, key));
        if (field.isEmpty()) {
            return null;
        }
        try {
            return field.get().get(target);
        } catch (IllegalAccessException error) {
            return null;
        }
    }

    /** Typed variant of {@link #field(Object, String)}. */
    @SuppressWarnings("unchecked")
    public static <T> T field(Object target, String name, Class<T> expected) {
        Object value = field(target, name);
        return expected.isInstance(value) ? (T) value : null;
    }

    /** Invokes a method resolved against the runtime class, mapping primitives for lookup. */
    public static Object invoke(Object target, String name, Object... args)
            throws ReflectiveOperationException {
        Class<?>[] types = new Class<?>[args.length];
        for (int index = 0; index < args.length; index++) {
            types[index] = primitive(args[index].getClass());
        }
        Class<?> owner = target.getClass();
        Optional<Method> method = METHODS.get(owner).computeIfAbsent(
                new MethodKey(name, List.of(types)), key -> resolveMethod(owner, key));
        if (method.isEmpty()) {
            throw new NoSuchMethodException(owner.getName() + "." + name + Arrays.toString(types));
        }
        return method.get().invoke(target, args);
    }

    /** Number of uncached member resolutions so far; lets tests prove the cache is hit. */
    static long lookupCountForTests() {
        return LOOKUPS.sum();
    }

    private static Optional<Field> resolveField(Class<?> owner, String name) {
        LOOKUPS.increment();
        Class<?> type = owner;
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return Optional.of(field);
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        return Optional.empty();
    }

    private static Optional<Method> resolveMethod(Class<?> owner, MethodKey key) {
        LOOKUPS.increment();
        try {
            Method method = owner.getMethod(key.name(), key.parameterTypes().toArray(new Class<?>[0]));
            method.setAccessible(true);
            return Optional.of(method);
        } catch (NoSuchMethodException missing) {
            return Optional.empty();
        }
    }

    private record MethodKey(String name, List<Class<?>> parameterTypes) {
    }

    private static Class<?> primitive(Class<?> type) {
        if (type == Integer.class) return int.class;
        if (type == Boolean.class) return boolean.class;
        if (type == Long.class) return long.class;
        if (type == Double.class) return double.class;
        if (type == Float.class) return float.class;
        if (type == Short.class) return short.class;
        if (type == Byte.class) return byte.class;
        if (type == Character.class) return char.class;
        return type;
    }
}
