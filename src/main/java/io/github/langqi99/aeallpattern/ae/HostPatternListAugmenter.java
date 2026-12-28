package io.github.langqi99.aeallpattern.ae;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Writes expanded aggregate children back into an unknown host's own pattern list.
 *
 * <p>Copy-logic hosts (their own list, their own {@code updatePatterns}, a {@code contains}
 * check in {@code pushPattern}) refuse any pattern they did not publish themselves. Publishing
 * the children to the grid is therefore only safe when the host list holds them too. The list is
 * located by reflection on the provider and its fields up to depth 2 (superclass fields included)
 * and the resulting field path is cached per host class.</p>
 */
public final class HostPatternListAugmenter {
    private static final int MAX_DEPTH = 2;
    private static final AtomicInteger SEARCHES = new AtomicInteger();
    private static final ClassValue<AtomicReference<FieldPath>> PATHS = new ClassValue<>() {
        @Override
        protected AtomicReference<FieldPath> computeValue(Class<?> type) {
            return new AtomicReference<>();
        }
    };

    private HostPatternListAugmenter() {
    }

    /** Replaces {@code marker} with the complete {@code children} in the host's own list. */
    public static boolean augment(Object provider, IPatternDetails marker, List<IPatternDetails> children) {
        return augment(provider, null, marker, children, true);
    }

    /**
     * Writes {@code children} into the host list that holds {@code marker}.
     *
     * @param published the list the host returned from {@code getAvailablePatterns()}; when it is
     *                  itself a host field it is preferred over every other candidate
     * @param complete  {@code true} replaces the marker; {@code false} (cold expansion still
     *                  running) keeps the marker for the completion refresh and only appends the
     *                  children that are missing
     * @return {@code false} when no mutable host list holds the marker, the host then cannot accept
     *         the children and the caller must keep publishing the marker
     */
    public static boolean augment(Object provider, List<IPatternDetails> published, IPatternDetails marker,
            List<IPatternDetails> children, boolean complete) {
        if (provider == null || marker == null) {
            return false;
        }
        Located located = locate(provider, published, marker);
        if (located == null) {
            return false;
        }
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) located.list();
        List<Object> updated = rewrite(list, marker, children, complete);
        if (!updated.equals(list)) {
            List<Object> original = new ArrayList<>(list);
            try {
                list.clear();
                list.addAll(updated);
            } catch (RuntimeException rejected) {
                // Immutable, typed or custom list: put the host's own patterns back and fail closed.
                restore(list, original);
                return false;
            }
        }
        fillPatternInputs(located.owner(), children);
        return true;
    }

    private static void restore(List<Object> list, List<Object> original) {
        try {
            if (list.size() == original.size() && list.equals(original)) {
                return;
            }
            list.clear();
            for (Object element : original) {
                list.add(element);
            }
        } catch (RuntimeException ignored) {
            // Nothing more can be done for a list that rejects its own former contents.
        }
    }

    /** Number of uncached field searches so far (tests verify the per-class cache with it). */
    static int searchCount() {
        return SEARCHES.get();
    }

    /** Cached field path of a host class, e.g. {@code logic.patterns}; {@code null} if none yet. */
    public static String cachedPath(Class<?> type) {
        FieldPath path = PATHS.get(type).get();
        return path == null ? null : path.describe();
    }

    private static List<Object> rewrite(List<?> list, IPatternDetails marker, List<IPatternDetails> children,
            boolean complete) {
        List<Object> updated = new ArrayList<>(list.size() + children.size());
        if (complete) {
            Set<IPatternDetails> childSet = new LinkedHashSet<>(children);
            boolean replaced = false;
            for (Object element : list) {
                if (element == marker) {
                    if (!replaced) {
                        updated.addAll(childSet);
                        replaced = true;
                    }
                } else if (!childSet.contains(element)) {
                    updated.add(element);
                }
            }
            return updated;
        }
        updated.addAll(list);
        Set<Object> present = new HashSet<>(list);
        for (IPatternDetails child : children) {
            if (present.add(child)) {
                updated.add(child);
            }
        }
        return updated;
    }

    private static void fillPatternInputs(Object owner, List<IPatternDetails> children) {
        Object value = readNamedField(owner, "patternInputs");
        if (!(value instanceof Set<?> raw)) {
            return;
        }
        @SuppressWarnings("unchecked")
        Set<AEKey> inputs = (Set<AEKey>) raw;
        try {
            for (IPatternDetails child : children) {
                for (IPatternDetails.IInput input : child.getInputs()) {
                    for (GenericStack possible : input.getPossibleInputs()) {
                        if (possible == null) continue;
                        inputs.add(possible.what().dropSecondary());
                    }
                }
            }
        } catch (UnsupportedOperationException | ClassCastException ignored) {
            // The host keeps a read-only or differently typed set; the list itself is what counts.
        }
    }

    private record Located(Object owner, List<?> list) {
    }

    private static Located locate(Object provider, List<IPatternDetails> published, IPatternDetails marker) {
        AtomicReference<FieldPath> cache = PATHS.get(provider.getClass());
        FieldPath cached = cache.get();
        if (cached != null) {
            Located located = cached.resolve(provider);
            if (located != null && containsIdentity(located.list(), marker)) {
                return located;
            }
        }
        SEARCHES.incrementAndGet();
        List<Candidate> candidates = candidates(provider);
        Candidate chosen = null;
        if (published != null) {
            for (Candidate candidate : candidates) {
                if (candidate.value() == published) {
                    chosen = candidate;
                    break;
                }
            }
        }
        if (chosen == null) {
            for (Candidate candidate : candidates) {
                if (candidate.value() instanceof List<?> list && containsIdentity(list, marker)
                        && allPatterns(list)) {
                    chosen = candidate;
                    break;
                }
            }
        }
        if (chosen == null || !containsIdentity((List<?>) chosen.value(), marker)) {
            return null;
        }
        cache.set(chosen.path());
        return new Located(chosen.owner(), (List<?>) chosen.value());
    }

    private record Candidate(FieldPath path, Object owner, Object value) {
    }

    /** Breadth first: every field of the provider, then the fields of those field values. */
    private static List<Candidate> candidates(Object provider) {
        List<Candidate> result = new ArrayList<>();
        List<Candidate> frontier = List.of(new Candidate(new FieldPath(new Field[0]), null, provider));
        for (int depth = 1; depth <= MAX_DEPTH; depth++) {
            List<Candidate> next = new ArrayList<>();
            for (Candidate parent : frontier) {
                Object owner = parent.value();
                if (owner == null || (depth > 1 && !descendable(owner))) {
                    continue;
                }
                for (Field field : fields(owner.getClass())) {
                    Object value;
                    try {
                        value = field.get(owner);
                    } catch (IllegalAccessException | RuntimeException inaccessible) {
                        continue;
                    }
                    if (value == null || value == provider) {
                        continue;
                    }
                    Candidate candidate = new Candidate(parent.path().append(field), owner, value);
                    result.add(candidate);
                    next.add(candidate);
                }
            }
            frontier = next;
        }
        return result;
    }

    /** JDK containers and value types never hold a host's pattern list as a field. */
    private static boolean descendable(Object value) {
        if (value instanceof Collection<?> || value instanceof Map<?, ?> || value instanceof CharSequence
                || value instanceof Number || value instanceof Boolean || value instanceof Enum<?>
                || value.getClass().isArray()) {
            return false;
        }
        String name = value.getClass().getName();
        return !(name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.")
                || name.startsWith("sun.") || name.startsWith("com.sun."));
    }

    private static List<Field> fields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                } catch (RuntimeException inaccessible) {
                    continue;
                }
                result.add(field);
            }
        }
        return result;
    }

    private static Object readNamedField(Object owner, String name) {
        for (Field field : fields(owner.getClass())) {
            if (field.getName().equals(name)) {
                try {
                    return field.get(owner);
                } catch (IllegalAccessException | RuntimeException inaccessible) {
                    return null;
                }
            }
        }
        return null;
    }

    private static boolean containsIdentity(List<?> list, Object marker) {
        for (Object element : list) {
            if (element == marker) {
                return true;
            }
        }
        return false;
    }

    private static boolean allPatterns(List<?> list) {
        for (Object element : list) {
            if (!(element instanceof IPatternDetails)) {
                return false;
            }
        }
        return true;
    }

    /** Field chain from the provider to its pattern list. */
    private record FieldPath(Field[] fields) {
        FieldPath append(Field field) {
            Field[] extended = java.util.Arrays.copyOf(fields, fields.length + 1);
            extended[fields.length] = field;
            return new FieldPath(extended);
        }

        Located resolve(Object root) {
            Object owner = null;
            Object value = root;
            try {
                for (Field field : fields) {
                    if (value == null) {
                        return null;
                    }
                    owner = value;
                    value = field.get(value);
                }
            } catch (IllegalAccessException | RuntimeException stale) {
                return null;
            }
            return value instanceof List<?> list ? new Located(owner, list) : null;
        }

        String describe() {
            StringBuilder builder = new StringBuilder();
            for (Field field : fields) {
                if (!builder.isEmpty()) {
                    builder.append('.');
                }
                builder.append(field.getName());
            }
            return builder.toString();
        }
    }
}
