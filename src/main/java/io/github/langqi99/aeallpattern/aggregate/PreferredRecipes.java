package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.aggregate.rules.IngredientChoices;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/**
 * Stored recipes as patterns use them: in every input slot the candidate the pattern leads with
 * comes first. Recipe ids never change, because selections, pins and rules refer to them.
 */
final class PreferredRecipes {
    private PreferredRecipes() {
    }

    /**
     * @param tagMembers items of an item tag in tag order; empty when the tag does not exist
     * @return the recipes in the same order; recipes without a better candidate are the same objects
     */
    static List<AggregateRecipe> view(
            List<AggregateRecipe> stored,
            IngredientPreference preference,
            Function<ResourceLocation, List<Item>> tagMembers) {
        Function<ResourceLocation, List<Item>> members = cached(tagMembers);
        List<AggregateRecipe> result = new ArrayList<>(stored.size());
        for (AggregateRecipe recipe : stored) {
            result.add(withPreferredInputs(recipe, preference, members));
        }
        return List.copyOf(result);
    }

    /**
     * The items a player may pick for one ingredient, the leading one first; empty when there is
     * nothing to pick.
     */
    static List<AEItemKey> choosable(
            AggregateRecipe recipe, int slot, Function<ResourceLocation, List<Item>> tagMembers) {
        return resultCopiesInputs(recipe)
                ? List.of()
                : candidates(recipe, recipe.inputSlots().get(slot), productIds(recipe), inTriedOrder(tagMembers));
    }

    /**
     * The view with the items a player picked in front. An item picked for the recipe beats one
     * picked for the whole pattern; among several, the latest pick wins.
     *
     * @return the recipes in the same order; recipes without a matching choice are the same objects
     */
    static List<AggregateRecipe> withChoices(
            List<AggregateRecipe> view,
            IngredientChoices choices,
            Function<ResourceLocation, List<Item>> tagMembers) {
        if (choices.isEmpty()) {
            return view;
        }
        // Resolved and ordered once, however many slots share a tag.
        Function<ResourceLocation, List<Item>> members = cached(inTriedOrder(tagMembers));
        Picks everywhere = Picks.of(choices.everywhere());
        List<AggregateRecipe> result = new ArrayList<>(view.size());
        for (AggregateRecipe recipe : view) {
            Picks own = Picks.of(choices.forRecipe(recipe.patternId()));
            result.add(own.isEmpty() && everywhere.isEmpty()
                    ? recipe
                    : withPicks(recipe, own, everywhere, members));
        }
        return List.copyOf(result);
    }

    /** The items of one list of choices, ready to be looked up among thousands of candidates. */
    private record Picks(Set<Item> items, Map<AEItemKey, Integer> ranks) {
        private static final Picks NONE = new Picks(Set.of(), Map.of());

        static Picks of(List<AEItemKey> picked) {
            if (picked.isEmpty()) {
                return NONE;
            }
            Set<Item> items = new HashSet<>();
            Map<AEItemKey, Integer> ranks = new HashMap<>();
            for (AEItemKey key : picked) {
                items.add(key.getItem());
                ranks.putIfAbsent(IngredientChoices.plain(key), ranks.size());
            }
            return new Picks(items, ranks);
        }

        boolean isEmpty() {
            return ranks.isEmpty();
        }

        /** The candidate that was picked last, or null when none of them was. */
        @Nullable AEItemKey first(List<AEItemKey> candidates) {
            AEItemKey best = null;
            int bestRank = Integer.MAX_VALUE;
            for (AEItemKey candidate : candidates) {
                Integer rank = ranks.get(candidate);
                if (rank != null && rank < bestRank) {
                    best = candidate;
                    bestRank = rank;
                }
            }
            return best;
        }
    }

    private static AggregateRecipe withPicks(
            AggregateRecipe recipe,
            Picks own,
            Picks everywhere,
            Function<ResourceLocation, List<Item>> tagMembers) {
        Set<ResourceLocation> products = null;
        List<AggregateInputSlot> slots = null;
        for (int index = 0; index < recipe.inputSlots().size(); index++) {
            AggregateInputSlot slot = recipe.inputSlots().get(index);
            if (!mayAccept(slot, own.items(), everywhere.items(), tagMembers)) {
                continue;
            }
            if (products == null) {
                if (resultCopiesInputs(recipe)) {
                    return recipe;
                }
                products = productIds(recipe);
            }
            List<AEItemKey> candidates = candidates(recipe, slot, products, tagMembers);
            AEItemKey picked = own.first(candidates);
            if (picked == null) {
                picked = everywhere.first(candidates);
            }
            if (picked != null) {
                if (slots == null) {
                    slots = new ArrayList<>(recipe.inputSlots());
                }
                slots.set(index, leadingWith(slot, picked));
            }
        }
        return slots == null ? recipe : recipe.withInputSlots(slots);
    }

    /** A cheap test without allocations: most slots of a catalog accept none of the picked items. */
    private static boolean mayAccept(
            AggregateInputSlot slot,
            Set<Item> own,
            Set<Item> everywhere,
            Function<ResourceLocation, List<Item>> tagMembers) {
        if (slot.itemTag().isPresent()) {
            List<Item> members = tagMembers.apply(slot.itemTag().orElseThrow());
            if (!members.isEmpty()) {
                for (Item member : members) {
                    if (own.contains(member) || everywhere.contains(member)) {
                        return true;
                    }
                }
                return false;
            }
        }
        for (GenericStack stack : slot.alternatives()) {
            if (stack.what() instanceof AEItemKey key
                    && (own.contains(key.getItem()) || everywhere.contains(key.getItem()))) {
                return true;
            }
        }
        return false;
    }

    private static List<AEItemKey> candidates(
            AggregateRecipe recipe,
            AggregateInputSlot slot,
            Set<ResourceLocation> products,
            Function<ResourceLocation, List<Item>> tagMembers) {
        if (slot.alternatives().stream().anyMatch(stack -> !(stack.what() instanceof AEItemKey))
                || keepsItsCandidate(recipe.kind(), slot, products)) {
            return List.of();
        }
        List<Item> members = slot.itemTag().map(tagMembers).orElse(List.of());
        Stream<AEItemKey> keys;
        if (members.isEmpty()) {
            keys = slot.alternatives().stream()
                    .map(stack -> IngredientChoices.plain((AEItemKey) stack.what()));
        } else {
            Item leading = ((AEItemKey) slot.primary().what()).getItem();
            keys = Stream.concat(
                            members.stream().filter(member -> member == leading),
                            members.stream().filter(member -> member != leading))
                    .map(member -> AEItemKey.of(member));
        }
        List<AEItemKey> result = keys
                .filter(key -> !products.contains(key.getId()))
                .distinct()
                .limit(AggregateInputSlot.configuredAlternativeLimit())
                .toList();
        return result.size() < 2 ? List.of() : result;
    }

    /** The slot with {@code picked}, one of its candidates, in front. */
    private static AggregateInputSlot leadingWith(AggregateInputSlot slot, AEItemKey picked) {
        if (slot.itemTag().isPresent()) {
            GenericStack primary = slot.primary();
            GenericStack leading = isPlainly(primary, picked)
                    ? primary
                    : new GenericStack(picked, primary.amount());
            return new AggregateInputSlot(List.of(leading), slot.itemTag(), slot.viewerCatalyst(), true);
        }
        List<GenericStack> ordered = new ArrayList<>(slot.alternatives());
        for (int index = 0; index < ordered.size(); index++) {
            if (isPlainly(ordered.get(index), picked)) {
                ordered.add(0, ordered.remove(index));
                break;
            }
        }
        return new AggregateInputSlot(ordered, slot.itemTag(), slot.viewerCatalyst(), true);
    }

    private static boolean isPlainly(GenericStack stack, AEItemKey plain) {
        return stack.what() instanceof AEItemKey key && IngredientChoices.plain(key).equals(plain);
    }

    private static Function<ResourceLocation, List<Item>> cached(
            Function<ResourceLocation, List<Item>> tagMembers) {
        Map<ResourceLocation, List<Item>> membersByTag = new HashMap<>();
        return tag -> membersByTag.computeIfAbsent(tag, tagMembers);
    }

    /** Tag members in the order AE2 tries them after the leading one, which also decides the limit. */
    private static Function<ResourceLocation, List<Item>> inTriedOrder(
            Function<ResourceLocation, List<Item>> tagMembers) {
        IngredientPreference preference = IngredientPreference.current();
        return tag -> AggregateInputSlot.orderedMembers(
                tagMembers.apply(tag), null, preference, Integer.MAX_VALUE);
    }

    private static Set<ResourceLocation> productIds(AggregateRecipe recipe) {
        return recipe.outputs().stream()
                .map(output -> output.what().getId())
                .collect(Collectors.toSet());
    }

    /**
     * The outputs of a machine recipe were recorded for this candidate, for example a tool that
     * comes back. With another candidate they would be wrong.
     */
    private static boolean keepsItsCandidate(
            AggregatePatternKind kind, AggregateInputSlot slot, Set<ResourceLocation> products) {
        return kind == AggregatePatternKind.PROCESSING && products.contains(slot.primary().what().getId());
    }

    private static AggregateRecipe withPreferredInputs(
            AggregateRecipe recipe,
            IngredientPreference preference,
            Function<ResourceLocation, List<Item>> tagMembers) {
        if (resultCopiesInputs(recipe)) {
            return recipe;
        }
        Set<ResourceLocation> products = productIds(recipe);
        List<AggregateInputSlot> slots = null;
        for (int index = 0; index < recipe.inputSlots().size(); index++) {
            AggregateInputSlot slot = recipe.inputSlots().get(index);
            AggregateInputSlot preferred = withPreferredCandidate(slot, recipe.kind(), products, preference, tagMembers);
            if (preferred != slot) {
                if (slots == null) {
                    slots = new ArrayList<>(recipe.inputSlots());
                }
                slots.set(index, preferred);
            }
        }
        return slots == null ? recipe : recipe.withInputSlots(slots);
    }

    /**
     * True when the stored result carries data of the stored inputs, for example an armor trim or a
     * dyed item. Other inputs would make another result than the screen shows.
     */
    private static boolean resultCopiesInputs(AggregateRecipe recipe) {
        if (recipe.kind() == AggregatePatternKind.PROCESSING) {
            return false;
        }
        return recipe.outputs().stream().anyMatch(output -> output.what() instanceof AEItemKey result
                && carriesData(result)
                && (recipe.kind() == AggregatePatternKind.SMITHING
                        || recipe.inputs().stream().anyMatch(input -> input.what().getId().equals(result.getId()))));
    }

    /** A new damageable item already has a tag, {@code {Damage:0}}; that is not data of an input. */
    static boolean carriesData(AEItemKey item) {
        return item.hasTag() && IngredientChoices.plain(item).hasTag();
    }

    private static AggregateInputSlot withPreferredCandidate(
            AggregateInputSlot slot,
            AggregatePatternKind kind,
            Set<ResourceLocation> products,
            IngredientPreference preference,
            Function<ResourceLocation, List<Item>> tagMembers) {
        GenericStack primary = slot.primary();
        ResourceLocation primaryId = primary.what().getId();
        if (keepsItsCandidate(kind, slot, products)) {
            return slot;
        }
        // The pattern of a crafting recipe picks the ingredient itself, so the screen needs the same
        // rule. Every other pattern takes the first candidate of the slot.
        boolean crafting = kind == AggregatePatternKind.CRAFTING;
        if (slot.itemTag().isPresent()) {
            List<Item> members = tagMembers.apply(slot.itemTag().orElseThrow());
            Optional<Item> first = crafting || kind == AggregatePatternKind.PROCESSING
                    ? preference.automatic(members, PreferredRecipes::itemId,
                            Comparator.comparing(item -> identity(itemId(item), null)), products::contains)
                    : preference.leading(members, PreferredRecipes::itemId, products::contains);
            return first.filter(item -> !itemId(item).equals(primaryId))
                    .map(item -> new AggregateInputSlot(
                            List.of(new GenericStack(AEItemKey.of(item), primary.amount())),
                            slot.itemTag(), slot.viewerCatalyst()))
                    .orElse(slot);
        }
        if (slot.alternatives().size() == 1) {
            return slot;
        }
        Function<GenericStack, ResourceLocation> stackId = stack -> stack.what().getId();
        Optional<GenericStack> leading = crafting
                ? preference.automatic(slot.alternatives(), stackId,
                        Comparator.comparing(PreferredRecipes::identity), products::contains)
                : preference.leading(slot.alternatives(), stackId, products::contains);
        if (leading.isEmpty()) {
            return slot;
        }
        List<GenericStack> ordered = preference.order(slot.alternatives(), stackId, null);
        ordered.remove(leading.orElseThrow());
        ordered.add(0, leading.orElseThrow());
        return ordered.equals(slot.alternatives())
                ? slot
                : new AggregateInputSlot(ordered, slot.itemTag(), slot.viewerCatalyst());
    }

    private static String identity(GenericStack stack) {
        return identity(stack.what().getId(), stack.what() instanceof AEItemKey item ? item.getTag() : null);
    }

    /** Orders candidates that the preference does not rank: registry id, then NBT text. */
    static String identity(ResourceLocation id, @Nullable CompoundTag tag) {
        return id + "*" + tag;
    }

    private static ResourceLocation itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }
}
