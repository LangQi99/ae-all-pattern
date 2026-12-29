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

        network.restore(next, 101);

        assertEquals(Map.of(child("bricks"), 3L), next);
    }

    private static Map<IPatternDetails, Long> tasks(IPatternDetails pattern, long crafts) {
        return new HashMap<>(Map.of(pattern, crafts));
    }

    private static AEItemKey definition(String id) {
        ItemStack encoded = new ItemStack(Items.PAPER);
        encoded.set(ModDataComponents.VIRTUAL_PATTERN_ID.get(), id);
        return AEItemKey.of(encoded);
    }

    /** The pattern as a provider publishes it. */
    private static AggregatePatternDetails child(String id) {
        AEItemKey definition = definition(id);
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

        private void restore(Map<IPatternDetails, Long> tasks, long gameTime) {
            restored.restore(tasks, this::craftingFor, provided::contains, gameTime);
        }

        private Collection<IPatternDetails> craftingFor(AEKey output) {
            searches++;
            return output.equals(AEItemKey.of(Items.BRICKS)) ? published : List.of();
        }
    }
}
