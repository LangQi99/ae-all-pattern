package io.github.langqi99.aeallpattern.aggregate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Decides which candidate leads when a recipe input accepts several items.
 *
 * <p>Entries are registry ids ({@code minecraft:birch_planks}) or mod ids ({@code minecraft}).
 * Exact ids beat mod ids; within each group the earlier entry wins. Candidates of the same rank
 * keep the order of the recipe or tag (see TagOrder), so plain glass stays ahead of stained glass.</p>
 */
public final class IngredientPreference {
    public static final List<String> DEFAULT_ENTRIES = List.of("minecraft");

    private static volatile IngredientPreference current = of(DEFAULT_ENTRIES);

    private final List<String> entries;
    private final TagOrder tagOrder;
    private final Map<ResourceLocation, Integer> idRanks = new HashMap<>();
    private final Map<String, Integer> modRanks = new HashMap<>();

    private IngredientPreference(List<String> entries, TagOrder tagOrder) {
        this.entries = entries;
        this.tagOrder = tagOrder;
        for (int position = 0; position < entries.size(); position++) {
            String entry = entries.get(position);
            if (entry.indexOf(':') < 0) {
                modRanks.put(entry, entries.size() + position);
            } else {
                idRanks.put(new ResourceLocation(entry), position);
            }
        }
    }

    /** Builds a preference; invalid entries are ignored so one typo never disables the rest. */
    public static IngredientPreference of(List<? extends String> entries) {
        return of(entries, TagOrder.current());
    }

    static IngredientPreference of(List<? extends String> entries, TagOrder tagOrder) {
        return new IngredientPreference(entries.stream()
                .filter(IngredientPreference::isValidEntry)
                .map(IngredientPreference::normalize)
                .distinct()
                .toList(), tagOrder);
    }

    /** True for a mod id or a full registry id; upper case and surrounding spaces are accepted. */
    public static boolean isValidEntry(Object entry) {
        if (!(entry instanceof String text)) {
            return false;
        }
        String normalized = normalize(text);
        int separator = normalized.indexOf(':');
        if (separator < 0) {
            return !normalized.isEmpty() && ResourceLocation.isValidNamespace(normalized);
        }
        return separator > 0 && separator < normalized.length() - 1
                && ResourceLocation.isValidResourceLocation(normalized);
    }

    private static String normalize(String entry) {
        return entry.trim().toLowerCase(Locale.ROOT);
    }

    /** The preference used by this server; follows the common config. */
    public static IngredientPreference current() {
        return current;
    }

    /** Sets the active preference and returns the one it replaces. */
    public static synchronized IngredientPreference replaceCurrent(IngredientPreference next) {
        IngredientPreference previous = current;
        current = Objects.requireNonNull(next);
        return previous;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** The best listed candidate that is not {@code excluded}; empty when no entry matches one. */
    public <T> Optional<T> leading(
            Collection<T> declared,
            Function<? super T, ResourceLocation> id,
            Predicate<ResourceLocation> excluded) {
        T best = null;
        int bestRank = Integer.MAX_VALUE;
        for (T candidate : tagOrder.stable(declared, id)) {
            ResourceLocation candidateId = id.apply(candidate);
            int rank = rank(candidateId);
            // Strictly smaller, so the first declared candidate of a rank wins.
            if (rank < bestRank && !excluded.test(candidateId)) {
                best = candidate;
                bestRank = rank;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * The candidate that leads where the recipe does not name one: the best listed one, else the
     * first by {@code rest}. A product only leads when every candidate is one, or when the list is
     * empty, which keeps the choice of version 0.2.10.
     */
    public <T> Optional<T> automatic(
            Collection<T> accepted,
            Function<? super T, ResourceLocation> id,
            Comparator<? super T> rest,
            Predicate<ResourceLocation> products) {
        Optional<T> chosen = Optional.empty();
        if (!isEmpty()) {
            chosen = leading(accepted, id, products)
                    .or(() -> accepted.stream()
                            .filter(candidate -> !products.test(id.apply(candidate)))
                            .min(rest));
        }
        return chosen.or(() -> accepted.stream().min(rest));
    }

    /**
     * Preferred candidates first. Candidates that match no entry follow, sorted by {@code rest},
     * or in the given order when {@code rest} is null.
     */
    public <T> List<T> order(
            Collection<T> declared,
            Function<? super T, ResourceLocation> id,
            @Nullable Comparator<? super T> rest) {
        record Ranked<T>(T candidate, int rank) {
        }
        List<Ranked<T>> preferred = new ArrayList<>();
        List<T> others = new ArrayList<>();
        for (T candidate : tagOrder.stable(declared, id)) {
            int rank = rank(id.apply(candidate));
            if (rank == Integer.MAX_VALUE) {
                others.add(candidate);
            } else {
                preferred.add(new Ranked<>(candidate, rank));
            }
        }
        // Both sorts are stable: equal ranks keep the declared order.
        preferred.sort(Comparator.comparingInt(Ranked::rank));
        if (rest != null) {
            others.sort(rest);
        }
        List<T> result = new ArrayList<>(declared.size());
        preferred.forEach(ranked -> result.add(ranked.candidate()));
        result.addAll(others);
        return result;
    }

    private int rank(ResourceLocation id) {
        Integer exact = idRanks.get(id);
        return exact != null ? exact : modRanks.getOrDefault(id.getNamespace(), Integer.MAX_VALUE);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof IngredientPreference preference && entries.equals(preference.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    @Override
    public String toString() {
        return "IngredientPreference" + entries;
    }
}
