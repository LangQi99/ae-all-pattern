package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * AE2-terminal-style search over the full recipe list of an aggregate pattern.
 *
 * <p>Space-separated tokens are ANDed. Per-token prefixes select the matched field and a
 * leading {@code !} negates the token: {@code @} matches the mod id or display name,
 * {@code $} matches any item/fluid tag, {@code =} matches the registry id, {@code #}
 * matches the registry id too, and a bare token matches the display name. Matching is
 * case-insensitive. Used on the server against the complete recipe list so the client
 * picker can search every stored pattern, not just the initially synced subset.
 */
public final class AggregatePatternSearch {
    private AggregatePatternSearch() {
    }

    /** Filters the full recipe list; a blank query returns the leading recipes. */
    public static List<AggregatePatternSelectionMenu.Entry> filter(
            List<AggregateRecipe> recipes, String searchText, boolean searchOutputs, int limit) {
        return AggregatePatternSelectionMenu.entriesFromRecipes(filterRecipes(
                recipes, searchText, searchOutputs ? AggregateSearchMode.OUTPUTS : AggregateSearchMode.INPUTS, limit));
    }

    /** Filters by inputs and outputs together, matching AE terminal search behavior. */
    public static List<AggregatePatternSelectionMenu.Entry> filterAny(
            List<AggregateRecipe> recipes, String searchText, int limit) {
        return AggregatePatternSelectionMenu.entriesFromRecipes(
                filterRecipesAny(recipes, searchText, limit));
    }

    /** Returns matching recipes without converting them, allowing server-side UI paging. */
    public static List<AggregateRecipe> filterRecipesAny(
            List<AggregateRecipe> recipes, String searchText, int limit) {
        return filterRecipes(recipes, searchText, AggregateSearchMode.ALL, limit);
    }

    /** Searches the complete catalog in the chosen scope before any UI paging is applied. */
    public static List<AggregateRecipe> filterRecipes(
            List<AggregateRecipe> recipes, String searchText, AggregateSearchMode mode, int limit) {
        int safeLimit = Math.max(0, limit);
        if (searchText == null || searchText.isBlank()) {
            return recipes.subList(0, Math.min(safeLimit, recipes.size()));
        }
        SearchQuery query = SearchQuery.parse(searchText);
        Map<AEKey, String> names = new HashMap<>();
        Function<AEKey, String> lowerCaseName = key -> names.computeIfAbsent(key, AggregatePatternSearch::lowerCaseName);
        List<AggregateRecipe> matched = new ArrayList<>(Math.min(safeLimit, recipes.size()));
        for (AggregateRecipe recipe : recipes) {
            if (matched.size() >= safeLimit) {
                break;
            }
            if ((mode != AggregateSearchMode.OUTPUTS && matchesRecipe(recipe, query, false, lowerCaseName))
                    || (mode != AggregateSearchMode.INPUTS && matchesRecipe(recipe, query, true, lowerCaseName))) {
                matched.add(recipe);
            }
        }
        return List.copyOf(matched);
    }

    /** True when any input (or output, per mode) stack of the recipe matches the query. */
    public static boolean matchesRecipe(AggregateRecipe recipe, String searchText, boolean searchOutputs) {
        return matchesRecipe(recipe, SearchQuery.parse(searchText), searchOutputs,
                AggregatePatternSearch::lowerCaseName);
    }

    private static boolean matchesRecipe(AggregateRecipe recipe, SearchQuery query, boolean searchOutputs,
            Function<AEKey, String> lowerCaseName) {
        List<GenericStack> stacks = searchOutputs ? recipe.outputs() : recipe.inputs();
        if (stacks.isEmpty()) {
            return false;
        }
        for (GenericStack stack : stacks) {
            if (stack != null && stack.what() != null && query.matches(stack.what(), lowerCaseName)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesStack(AEKey key, String query) {
        return SearchQuery.parse(query).matches(key, AggregatePatternSearch::lowerCaseName);
    }

    private static String lowerCaseName(AEKey key) {
        return key.getDisplayName().getString().toLowerCase(Locale.ROOT);
    }

    private enum TokenKind { MOD, TAG, ID, NAME }

    private record Token(boolean negate, TokenKind kind, String term) {
    }

    /** A search string parsed once into its AND-ed, optionally negated tokens. */
    public record SearchQuery(List<Token> tokens) {
        public static SearchQuery parse(String raw) {
            List<Token> tokens = new ArrayList<>();
            for (String token : raw.toLowerCase(Locale.ROOT).split("\\s+")) {
                if (token.isEmpty()) {
                    continue;
                }
                boolean negate = token.charAt(0) == '!';
                String term = negate ? token.substring(1) : token;
                if (term.startsWith("@")) {
                    tokens.add(new Token(negate, TokenKind.MOD, term.substring(1)));
                } else if (term.startsWith("$")) {
                    tokens.add(new Token(negate, TokenKind.TAG, term.substring(1)));
                } else if (term.startsWith("=") || term.startsWith("#")) {
                    tokens.add(new Token(negate, TokenKind.ID, term.substring(1)));
                } else {
                    tokens.add(new Token(negate, TokenKind.NAME, term));
                }
            }
            return new SearchQuery(List.copyOf(tokens));
        }

        /** @param lowerCaseName lower-cased display name of a key, ideally cached per request */
        public boolean matches(AEKey key, Function<AEKey, String> lowerCaseName) {
            for (Token token : tokens) {
                boolean matched = switch (token.kind()) {
                    case MOD -> modMatches(key, token.term());
                    case TAG -> tagMatches(key, token.term());
                    case ID -> registryId(key).toString().contains(token.term());
                    case NAME -> lowerCaseName.apply(key).contains(token.term());
                };
                if (token.negate() == matched) {
                    return false;
                }
            }
            return true;
        }
    }

    private static boolean modMatches(AEKey key, String term) {
        String modId = registryId(key).getNamespace();
        if (modId.contains(term)) {
            return true;
        }
        return net.minecraftforge.fml.ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getDisplayName().toLowerCase(Locale.ROOT).contains(term))
                .orElse(false);
    }

    @SuppressWarnings("deprecation")
    private static boolean tagMatches(AEKey key, String term) {
        if (key instanceof AEItemKey itemKey) {
            return itemKey.getItem().builtInRegistryHolder().tags()
                    .anyMatch(tag -> tag.location().toString().contains(term));
        }
        if (key instanceof AEFluidKey fluidKey) {
            return fluidKey.getFluid().builtInRegistryHolder().tags()
                    .anyMatch(tag -> tag.location().toString().contains(term));
        }
        return false;
    }

    private static ResourceLocation registryId(AEKey key) {
        if (key instanceof AEItemKey itemKey) {
            return BuiltInRegistries.ITEM.getKey(itemKey.getItem());
        }
        if (key instanceof AEFluidKey fluidKey) {
            return BuiltInRegistries.FLUID.getKey(fluidKey.getFluid());
        }
        return key.getId();
    }
}
