package io.github.langqi99.aeallpattern.ae;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.api.crafting.IPatternDetails;
import appeng.api.ids.AEComponents;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.EncodedCraftingPattern;
import appeng.crafting.pattern.EncodedProcessingPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RestoredJobPatternsTest {
    private final Network network = new Network();
    private final RestoredJobPatterns restored = new RestoredJobPatterns();

    @BeforeAll
    static void bootstrap() {
        TestPatterns.bootstrap();
    }

    @Test
    void aTaskGetsThePublishedPatternWithItsDefinition() {
        network.publish(child("planks"), child("bricks"));
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(definition("bricks")), 3L);

        network.restore(tasks, 100);

        assertEquals(Map.of(child("bricks"), 3L), tasks);
    }

    /** ExtendedAE Plus splits 100 crafts into one of 64 and one of 36. The save must tell them apart. */
    @Test
    void doubledTasksKeepTheirMultipliers() {
        network.publish(child("bricks"));
        IPatternDetails of64 = new ScaledAggregatePatternDetails(child("bricks"), 64);
        IPatternDetails of36 = new ScaledAggregatePatternDetails(child("bricks"), 36);
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(of64.getDefinition()), 1L);
        tasks.put(new Decoded(of36.getDefinition()), 1L);

        network.restore(tasks, 100);

        assertEquals(Map.of(of64, 1L, of36, 1L), tasks);
    }

    @Test
    void aTaskWaitsUntilItsPatternIsPublished() {
        IPatternDetails decoded = new Decoded(definition("bricks"));
        Map<IPatternDetails, Long> tasks = tasks(decoded, 3L);

        network.restore(tasks, 100);
        assertEquals(Map.of(decoded, 3L), tasks);

        network.publish(child("bricks"));
        network.restore(tasks, 120);
        assertEquals(Map.of(child("bricks"), 3L), tasks);
    }

    @Test
    void patternsThatAreNotOursStayAsTheyAre() {
        AEItemKey definition = AEItemKey.of(Items.PAPER);
        IPatternDetails decoded = new Decoded(definition);
        network.publish(new AggregatePatternDetails("bricks", definition, decoded, 1, List.of()));
        Map<IPatternDetails, Long> tasks = tasks(decoded, 3L);

        network.restore(tasks, 100);

        assertEquals(Map.of(decoded, 3L), tasks);
    }

    @Test
    void aTaskWithAProviderStaysAsItIs() {
        IPatternDetails provided = new Decoded(definition("bricks"));
        network.publish(child("bricks"));
        network.provided.add(provided);
        Map<IPatternDetails, Long> tasks = tasks(provided, 3L);

        network.restore(tasks, 100);

        assertEquals(Map.of(provided, 3L), tasks);
    }

    @Test
    void aMissingPatternIsSearchedOncePerSecond() {
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(definition("bricks")), 3L);

        for (long tick = 100; tick < 160; tick++) {
            network.restore(tasks, tick);
        }

        assertEquals(3, network.searches);
    }

    @Test
    void theNextJobOfTheCpuIsRestoredToo() {
        network.publish(child("planks"), child("bricks"));
        network.restore(tasks(new Decoded(definition("planks")), 1L), 100);
        Map<IPatternDetails, Long> next = tasks(new Decoded(definition("bricks")), 3L);

        network.restore(next, 120);

        assertEquals(Map.of(child("bricks"), 3L), next);
    }

    /** KubeJS numbers the recipes of one product anew on every load: paper and feather swapped their ids. */
    @Test
    void aRecipeWithAnotherIdIsKnownByWhatItMakesFromWhat() {
        IPatternDetails paper = child("aggregate:second:options=1", "paper", "kjs/emerald_2");
        network.publish(child("aggregate:first:options=1", "feather", "kjs/emerald"), paper);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald")), 3L);

        network.run(tasks, 0, 700);

        assertEquals(Map.of(paper, 3L), tasks);
    }

    /** The id of a Pattern Linker recipe is a hash of all its data, the recipe id included. */
    @Test
    void aRecipeOfThePatternLinkerIsKnownByWhatItMakesFromWhat() {
        IPatternDetails renumbered = new Decoded(definition("linker:furnace:after:options=1:inputs=a", "paper", ""));
        network.publish(new Decoded(definition("linker:furnace:other:options=1:inputs=b", "feather", "")), renumbered);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("linker:furnace:before:options=1:inputs=a", "paper", "")), 3L);

        network.run(tasks, 0, 700);

        assertEquals(Map.of(renumbered, 3L), tasks);
    }

    /** A second machine can offer the same craft while the job's own pattern is still being expanded. */
    @Test
    void theOwnPatternHasTimeToAppear() {
        IPatternDetails decoded = new Decoded(definition("aggregate:furnace:options=1", "paper", ""));
        network.publish(child("aggregate:blast-furnace:options=1", "paper", ""));
        Map<IPatternDetails, Long> tasks = tasks(decoded, 3L);

        network.run(tasks, 0, 590);
        assertEquals(Map.of(decoded, 3L), tasks);

        IPatternDetails own = child("aggregate:furnace:options=1", "paper", "");
        network.publish(own);
        network.run(tasks, 590, 620);
        assertEquals(Map.of(own, 3L), tasks);
    }

    /** The first player who joins scans the recipes again, and the patterns get their present recipe ids. */
    @Test
    void aTaskIsFoundAgainWhenItsPatternChangesLater() {
        network.publish(child("aggregate:second:options=1", "paper", "kjs/emerald_2"));
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald")), 3L);
        network.run(tasks, 0, 700);

        IPatternDetails scanned = child("aggregate:first:options=1", "paper", "kjs/emerald_2");
        network.publishOnly(scanned);
        network.run(tasks, 700, 1400);

        assertEquals(Map.of(scanned, 3L), tasks);
    }

    @Test
    void otherSettingsAreAnotherCraft() {
        IPatternDetails decoded = new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald"));
        network.publish(child("aggregate:first:options=2", "paper", "kjs/emerald"),
                child("aggregate:first:options=1:inputs=a", "paper", "kjs/emerald"));
        Map<IPatternDetails, Long> tasks = tasks(decoded, 3L);

        network.run(tasks, 0, 1400);

        assertEquals(Map.of(decoded, 3L), tasks);
    }

    /** If both took the only pattern, the crafts of one would be lost. */
    @Test
    void ofTwoTasksWithOneCraftTheSecondWaitsForTheFirst() {
        IPatternDetails published = child("aggregate:third:options=1", "paper", "");
        network.publish(published);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("aggregate:first:options=1", "paper", "")), 3L);
        tasks.put(new Decoded(definition("aggregate:second:options=1", "paper", "")), 3L);

        network.run(tasks, 0, 1400);
        assertEquals(2, tasks.size());
        assertEquals(3L, tasks.remove(published));

        network.run(tasks, 1400, 2100);
        assertEquals(Map.of(published, 3L), tasks);
    }

    /** A pattern of the Pattern Linker cannot be doubled, so it would make one instead of 64. */
    @Test
    void doubledTasksKeepTheirMultipliersUnderAnotherId() {
        AggregatePatternDetails published = child("aggregate:second:options=1", "paper", "");
        network.publish(new Decoded(definition("linker:furnace:key:options=1", "paper", "")), published);
        IPatternDetails before = new ScaledAggregatePatternDetails(child("aggregate:first:options=1", "paper", ""), 64);
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(before.getDefinition()), 1L);

        network.run(tasks, 0, 700);

        assertEquals(Map.of(new ScaledAggregatePatternDetails(published, 64), 1L), tasks);
    }

    private static Map<IPatternDetails, Long> tasks(IPatternDetails pattern, long crafts) {
        return new HashMap<>(Map.of(pattern, crafts));
    }

    private static AEItemKey definition(String id) {
        ItemStack encoded = new ItemStack(Items.PAPER);
        encoded.set(ModDataComponents.VIRTUAL_PATTERN_ID.get(), id);
        return AEItemKey.of(encoded);
    }

    /** AE2 stores what goes in and, for a crafting table, the id of the recipe. */
    private static AEItemKey definition(String id, String ingredient, String recipeId) {
        ItemStack encoded = definition(id).toStack();
        var input = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(ingredient)));
        if (recipeId.isEmpty()) {
            encoded.set(AEComponents.ENCODED_PROCESSING_PATTERN, new EncodedProcessingPattern(
                    List.of(new GenericStack(AEItemKey.of(input), 1)), List.of()));
        } else {
            encoded.set(AEComponents.ENCODED_CRAFTING_PATTERN, new EncodedCraftingPattern(
                    List.of(input), new ItemStack(Items.BRICKS), ResourceLocation.parse(recipeId), false, false));
        }
        return AEItemKey.of(encoded);
    }

    /** The pattern as a provider publishes it. */
    private static AggregatePatternDetails child(String id) {
        return child(id, definition(id));
    }

    private static AggregatePatternDetails child(String id, String ingredient, String recipeId) {
        return child(id, definition(id, ingredient, recipeId));
    }

    private static AggregatePatternDetails child(String id, AEItemKey definition) {
        return new AggregatePatternDetails(id, definition, new Decoded(definition), 1, List.of());
    }

    /** The same pattern as AE2 reads it from the saved job. */
    private record Decoded(AEItemKey definition) implements IPatternDetails {
        @Override
        public AEItemKey getDefinition() {
            return definition;
        }

        @Override
        public IInput[] getInputs() {
            return new IInput[0];
        }

        @Override
        public List<GenericStack> getOutputs() {
            return List.of(new GenericStack(AEItemKey.of(Items.BRICKS), 1));
        }
    }

    private final class Network {
        private final List<IPatternDetails> published = new ArrayList<>();
        private final Set<IPatternDetails> provided = new HashSet<>();
        private int searches;

        private void publish(IPatternDetails... patterns) {
            for (IPatternDetails pattern : patterns) {
                published.add(pattern);
                provided.add(pattern);
            }
        }

        private void publishOnly(IPatternDetails... patterns) {
            published.clear();
            provided.clear();
            publish(patterns);
        }

        /** The CPU asks on every tick, the last one excluded. */
        private void run(Map<IPatternDetails, Long> tasks, long from, long to) {
            for (long tick = from; tick < to; tick++) {
                restore(tasks, tick);
            }
        }

        private void restore(Map<IPatternDetails, Long> tasks, long gameTime) {
            restored.restore(tasks, this::craftingFor, provided::contains, gameTime);
        }

        private Collection<IPatternDetails> craftingFor(AEKey output) {
            searches++;
            return output.equals(AEItemKey.of(Items.BRICKS)) ? published : List.of();
        }
    }
}
