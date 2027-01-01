package io.github.langqi99.aeallpattern.ae;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternDetails;
import io.github.langqi99.aeallpattern.aggregate.ScaledAggregatePatternDetails;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** UELM's build of AE2 stores an author in every pattern, and a job can be older than the switch to it. */
    @Test
    void anAuthorDoesNotMakeAnotherPattern() {
        ItemStack encoded = definition("bricks").toStack();
        encoded.getOrCreateTag().putString("author", "");
        AggregatePatternDetails published = child("bricks", AEItemKey.of(encoded));
        network.publish(published);
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(definition("bricks")), 3L);
        tasks.put(new Decoded(new ScaledAggregatePatternDetails(child("bricks"), 64).getDefinition()), 1L);

        network.restore(tasks, 100);

        assertEquals(Map.of(published, 3L, new ScaledAggregatePatternDetails(published, 64), 1L), tasks);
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

    /**
     * The id of a Pattern Linker recipe is a hash of all its data, the recipe id included. The machine and the craft
     * tell that it is the same one.
     */
    @Test
    void aRecipeOfThePatternLinkerIsKnownByWhatItMakesFromWhat() {
        IPatternDetails renumbered = new Decoded(definition("linker:furnace:after:options=1:inputs=a", "paper", ""));
        network.publish(new Decoded(definition("linker:smoker:after:options=1:inputs=a", "paper", "")),
                new Decoded(definition("linker:furnace:other:options=1:inputs=b", "feather", "")), renumbered);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("linker:furnace:before:options=1:inputs=a", "paper", "")), 3L);

        network.restore(tasks, 100);

        assertEquals(Map.of(renumbered, 3L), tasks);
    }

    /** The chunk of a bound machine can load long after the crafting CPU. Any other one can do its work. */
    @Test
    void anotherMachineOfThePatternLinkerStandsIn() {
        IPatternDetails smoker = new Decoded(definition("linker:smoker:after:options=1:inputs=a", "paper", ""));
        network.publish(smoker);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("linker:furnace:before:options=1:inputs=a", "paper", "")), 3L);
        network.run(tasks, 0, 700);
        assertEquals(Map.of(smoker, 3L), tasks);

        IPatternDetails furnace = new Decoded(definition("linker:furnace:after:options=1:inputs=a", "paper", ""));
        network.publish(furnace);
        network.run(tasks, 700, 720);
        assertEquals(Map.of(furnace, 3L), tasks);
    }

    /** Another provider can offer the same craft while the job's own pattern is still being expanded. */
    @Test
    void theOwnPatternHasTimeToAppear() {
        IPatternDetails decoded = new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald"));
        network.publish(child("aggregate:second:options=1", "paper", "kjs/emerald_2"));
        Map<IPatternDetails, Long> tasks = tasks(decoded, 3L);

        network.run(tasks, 0, 590);
        assertEquals(Map.of(decoded, 3L), tasks);

        IPatternDetails own = child("aggregate:first:options=1", "paper", "kjs/emerald");
        network.publish(own);
        network.run(tasks, 590, 620);
        assertEquals(Map.of(own, 3L), tasks);
    }

    /** The chunk of a provider can be unloaded for a while. A stand-in that cannot work must not keep the task. */
    @Test
    void aTaskReturnsToItsOwnPattern() {
        IPatternDetails own = child("aggregate:first:options=1", "paper", "kjs/emerald");
        IPatternDetails other = child("aggregate:second:options=1", "paper", "kjs/emerald_2");
        network.publish(other);
        Map<IPatternDetails, Long> tasks = tasks(own, 3L);
        network.run(tasks, 0, 700);
        assertEquals(Map.of(other, 3L), tasks);

        network.publish(own);
        network.run(tasks, 700, 720);
        assertEquals(Map.of(own, 3L), tasks);
    }

    @Test
    void theNextJobKeepsThePatternsItWasPlannedWith() {
        IPatternDetails own = child("aggregate:first:options=1", "paper", "kjs/emerald");
        IPatternDetails other = child("aggregate:second:options=1", "paper", "kjs/emerald_2");
        network.publish(other);
        network.run(tasks(own, 3L), 0, 700);

        network.publish(own);
        Map<IPatternDetails, Long> next = tasks(other, 3L);
        network.run(next, 700, 1400);

        assertEquals(Map.of(other, 3L), next);
    }

    /** One task whose provider is gone for good must not shorten the time of the others. */
    @Test
    void everyTaskWaitsForItsOwnPattern() {
        IPatternDetails gone = child("aggregate:gone:options=1", "feather", "kjs/emerald_3");
        IPatternDetails own = child("aggregate:first:options=1", "paper", "kjs/emerald");
        IPatternDetails other = child("aggregate:second:options=1", "paper", "kjs/emerald_2");
        network.publish(own);
        Map<IPatternDetails, Long> tasks = tasks(own, 3L);
        tasks.put(gone, 1L);
        network.run(tasks, 0, 590);

        network.publishOnly(other);
        network.run(tasks, 590, 1180);
        assertEquals(Map.of(own, 3L, gone, 1L), tasks);

        network.run(tasks, 1180, 1300);
        assertEquals(Map.of(other, 3L, gone, 1L), tasks);
    }

    /** Another machine may make the product only by chance, or its provider may refuse doubled crafts. */
    @Test
    void aMachineRecipeWaitsForItsOwnPattern() {
        AggregatePatternDetails own = child("aggregate:furnace:options=1", "paper", "");
        IPatternDetails single = new Decoded(own.getDefinition());
        IPatternDetails doubled = new Decoded(new ScaledAggregatePatternDetails(own, 64).getDefinition());
        network.publish(child("aggregate:blast-furnace:options=1", "paper", ""));
        Map<IPatternDetails, Long> tasks = tasks(single, 3L);
        tasks.put(doubled, 1L);

        network.run(tasks, 0, 1400);

        assertEquals(Map.of(single, 3L, doubled, 1L), tasks);
    }

    /** A scan can change the hash of the selection or the rules, and with it the ids of all recipes of a pattern. */
    @Test
    void aMachineRecipeIsKnownUnderOtherRules() {
        AggregatePatternDetails all = child("aggregate:furnace:options=1", "paper", "");
        Map<IPatternDetails, Long> tasks = tasks(new Decoded(all.getDefinition()), 3L);
        tasks.put(new Decoded(new ScaledAggregatePatternDetails(all, 64).getDefinition()), 1L);

        AggregatePatternDetails selected = child("aggregate:furnace:sel=b2:options=1", "paper", "");
        network.publish(child("aggregate:blast-furnace:sel=b2:options=1", "paper", ""), selected);
        network.run(tasks, 0, 700);
        assertEquals(Map.of(selected, 3L, new ScaledAggregatePatternDetails(selected, 64), 1L), tasks);

        AggregatePatternDetails ruled = child("aggregate:furnace:rules=c3:options=1", "paper", "");
        network.publishOnly(child("aggregate:furnace:rules=c3:options=2", "paper", ""), ruled);
        network.run(tasks, 700, 1400);
        assertEquals(Map.of(ruled, 3L, new ScaledAggregatePatternDetails(ruled, 64), 1L), tasks);
    }

    /** Smart Doubling plans tasks for many crafts at once, while providers publish the pattern of a single one. */
    @Test
    void aDoubledTaskIsKnownUnderOtherRules() {
        AggregatePatternDetails own = child("aggregate:furnace:options=1", "paper", "");
        Map<IPatternDetails, Long> tasks = tasks(new ScaledAggregatePatternDetails(own, 64), 3L);
        AggregatePatternDetails selected = child("aggregate:furnace:sel=b2:options=1", "paper", "");
        network.publish(selected);
        network.run(tasks, 0, 700);
        assertEquals(Map.of(new ScaledAggregatePatternDetails(selected, 64), 3L), tasks);

        network.publishOnly(own);
        network.run(tasks, 700, 720);
        assertEquals(Map.of(new ScaledAggregatePatternDetails(own, 64), 3L), tasks);
    }

    /** A stonecutting pattern does not say how many pieces it makes. */
    @Test
    void anotherAmountIsAnotherCraft() {
        IPatternDetails four = new Decoded(definition("aggregate:first:options=1", "paper", "kjs/slab"), 4);
        network.publish(new Decoded(definition("aggregate:second:options=1", "paper", "kjs/slab_2"), 2));
        Map<IPatternDetails, Long> tasks = tasks(four, 3L);

        network.run(tasks, 0, 1400);

        assertEquals(Map.of(four, 3L), tasks);
    }

    /** The first player who joins scans the recipes again, and the patterns get their present recipe ids. */
    @Test
    void theOwnPatternIsKnownUnderAnotherRecipeId() {
        network.publish(child("aggregate:second:options=1", "paper", "kjs/emerald_2"));
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald")), 3L);
        network.run(tasks, 0, 700);

        IPatternDetails scanned = child("aggregate:first:options=1", "paper", "kjs/emerald_2");
        network.publish(scanned);
        network.run(tasks, 700, 720);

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
        IPatternDetails published = child("aggregate:third:options=1", "paper", "kjs/emerald_3");
        network.publish(published);
        Map<IPatternDetails, Long> tasks =
                tasks(new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald")), 3L);
        tasks.put(new Decoded(definition("aggregate:second:options=1", "paper", "kjs/emerald_2")), 3L);

        network.run(tasks, 0, 1400);
        assertEquals(2, tasks.size());
        assertEquals(3L, tasks.remove(published));

        network.run(tasks, 1400, 2100);
        assertEquals(Map.of(published, 3L), tasks);
    }

    /** The stand-in of a finished task must not move a later owner of the same pattern. */
    @Test
    void aFinishedStandInLeavesNothingBehind() {
        IPatternDetails first = new Decoded(definition("aggregate:first:options=1", "paper", "kjs/emerald"));
        IPatternDetails second = new Decoded(definition("aggregate:second:options=1", "paper", "kjs/emerald_2"));
        Map<IPatternDetails, Long> tasks = new LinkedHashMap<>();
        tasks.put(first, 3L);
        tasks.put(second, 1L);
        network.run(tasks, 0, 600);

        IPatternDetails other = child("aggregate:second:options=1", "paper", "kjs/emerald_2");
        network.publish(other);
        network.run(tasks, 600, 620);
        assertEquals(3L, tasks.remove(other), "the first task did not take the pattern of the second");
        network.run(tasks, 620, 640);
        assertEquals(Map.of(other, 1L), tasks);

        network.publish(child("aggregate:first:options=1", "paper", "kjs/emerald"));
        network.run(tasks, 640, 660);
        assertEquals(Map.of(other, 1L), tasks);
    }

    private static Map<IPatternDetails, Long> tasks(IPatternDetails pattern, long crafts) {
        return new HashMap<>(Map.of(pattern, crafts));
    }

    private static AEItemKey definition(String id) {
        ItemStack encoded = new ItemStack(Items.PAPER);
        ModDataComponents.setVirtualPatternId(encoded, id);
        return AEItemKey.of(encoded);
    }

    /** AE2 stores what goes in and, for a crafting table, the id of the recipe. */
    private static AEItemKey definition(String id, String ingredient, String recipeId) {
        ItemStack encoded = definition(id).toStack();
        encoded.getOrCreateTag().putString("in", ingredient);
        if (!recipeId.isEmpty()) {
            encoded.getOrCreateTag().putString("recipe", recipeId);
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
    private record Decoded(AEItemKey definition, int amount) implements IPatternDetails {
        private Decoded(AEItemKey definition) {
            this(definition, 1);
        }

        @Override
        public AEItemKey getDefinition() {
            return definition;
        }

        @Override
        public IInput[] getInputs() {
            return new IInput[0];
        }

        @Override
        public GenericStack[] getOutputs() {
            return new GenericStack[]{new GenericStack(AEItemKey.of(Items.BRICKS), amount)};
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
