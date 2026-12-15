package com.moakiee.thunderbolt.ae2.crafting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import appeng.crafting.CraftingPlan;
import appeng.crafting.inv.ChildCraftingSimulationState;
import appeng.crafting.inv.CraftingSimulationState;
import appeng.me.service.CraftingService;

import com.moakiee.thunderbolt.ae2.overload.model.MatchMode;
import com.moakiee.thunderbolt.ae2.overload.pattern.OverloadPatternDetails;
import com.moakiee.thunderbolt.ae2.overload.pattern.OverloadedProviderOnlyPatternDetails;
import com.moakiee.thunderbolt.core.planner.BoundedCombinations;
import com.moakiee.thunderbolt.core.planner.CraftGraph;
import com.moakiee.thunderbolt.core.planner.CraftInput;
import com.moakiee.thunderbolt.core.planner.CraftOutput;
import com.moakiee.thunderbolt.core.planner.CraftPattern;
import com.moakiee.thunderbolt.core.planner.CraftPlan;
import com.moakiee.thunderbolt.core.planner.CraftPlannerV2;
import com.moakiee.thunderbolt.core.planner.DurabilityChain;
import com.moakiee.thunderbolt.core.planner.Sat;

/**
 * Bridges one of AE2's per-amount crafting attempts ({@code CraftingCalculation#runCraftAttempt})
 * to the linear {@link CraftPlanner} fast path, producing AE2-compatible {@link CraftingPlan}s.
 *
 * <p>Hooking the per-amount attempt (rather than the whole {@code computePlan}) lets AE2 keep driving
 * its own strategy/binary-search loop while we replace only the expensive tree simulation of each
 * attempt. The contract of {@code runCraftAttempt(simulate, amount)} is mirrored exactly:
 * {@code simulate=false} returns a feasible plan or {@code null} (this amount can't be made);
 * {@code simulate=true} must return a non-null plan carrying the missing items.
 *
 * <p>Engine: the v2 planner ({@link CraftPlannerV2}) — a linear topological backbone with a bounded
 * backtracking fallback for contention. It natively handles byproducts and multiple competing recipes.
 *
 * <p>Correctness rules:
 * <ul>
 *   <li>Modeled in-engine (no decline): byproducts (shared pool), hard-fuzzy substitution (OR
 *       expansion), catalysts/non-degrading containers ({@code returned}), filled containers
 *       (consumed + leftover byproduct, e.g. bucket→empty), durability tools (use-token chain), and
 *       emittable items (infinite on-demand source → {@code emittedItems}). A recipe step we still
 *       cannot model (e.g. a durability chain longer than the cyclic budget) is dropped so its item
 *       surfaces as <em>missing</em> rather than declining the whole attempt.</li>
 *   <li><b>Recursion / cycle</b> → handled in-engine: the v2 planner breaks back-edges ("去头尾") so a
 *       compress/decompress pair (1 block ⇄ 9 ingots) is planned directly instead of declining. The
 *       reverse side resolves from stock/missing; cuts only remove options, never overstate feasibility.</li>
 *   <li>A <b>feasible</b> plan is always safe to return (mass-balanced ⇒ executable), even with
 *       byproducts and multiple recipe choices.</li>
 *   <li><b>Infeasible</b>: best-effort, never declined (Policy A). {@code simulate=false}→null,
 *       {@code simulate=true}→partial plan with missing items. We do NOT fall back to AE2's exhaustive
 *       simulator even if the bounded search hit its per-node cap — that slow path is exactly what this
 *       engine replaces; the per-node cap keeps work bounded and our result is mass-balanced/safe.</li>
 * </ul>
 *
 * <p><b>Execution-time contract (fuzzy substitution).</b> For a hard-fuzzy slot the planner commits to a
 * <em>concrete</em> substitute (the most-available option in the chosen combination) and charges that exact
 * key as used. AE2 still fires the single real {@link IPatternDetails}, and at extraction time its fuzzy
 * matcher may pull a <em>different</em> acceptable stack than the one the plan charged (e.g. a different
 * NBT/damage variant, or a different tag member that happened to be in the same slot). The plan stays
 * mass-balanced for the key it charged, but the network can end up consuming a sibling substitute instead.
 * This is an <b>execution-time</b> concern, not a planning one: reconciling "what the plan charged" with
 * "what the fuzzy slot actually resolved" is the responsibility of the executing CPU (the batch crafting
 * CPU logic), which sees the real extraction. The planner intentionally does not try to predict AE2's
 * runtime fuzzy resolution here — see the batch CPU logic for the execution-side fix.
 *
 * <p><b>Planning-side ID_ONLY (ignore-NBT) aggregation.</b> Overload patterns may mark an input slot
 * {@code ID_ONLY}: at execution any stack sharing the item id is accepted regardless of NBT. For such a
 * slot the planner expands the candidate set with every same-item stack already in the network (via
 * {@code findFuzzyTemplates}/{@code IGNORE_ALL}) so the slot's available stock is counted as the
 * cross-NBT sum. Without this the planner would only see the exact declared template and report a false
 * shortfall whenever the item is held under a different NBT variant.
 *
 * <p>Byte accounting reproduces AE2's formulas (see {@code CraftingTreeNode#request},
 * {@code CraftingTreeProcess#request} and {@code ICraftingSimulationState#addStackBytes}) over the
 * memoized DAG: byte-identical to AE2 for jobs without shared sub-graphs, smaller otherwise.
 */
public final class FastCraftingPlanner {

    /**
     * Hard-fuzzy budget: an input slot that accepts several substitutes is expanded into the cartesian
     * product of concrete choices, each becoming a competing recipe the v2 planner selects among by
     * availability. If a pattern's product of substitute counts exceeds this, we DON'T drop the recipe
     * (that would be a false negative for something AE2 can craft); instead we greedily keep the best
     * {@code FUZZY_NONCYCLE_STEPS} combinations — the lowest rank-sum over per-slot, most-available-first
     * ordered options — bounding the graph without losing the cheapest routes ("贪心前 N" for non-cyclic
     * fuzzy).
     */
    static final long FUZZY_NONCYCLE_STEPS = 64;

    /**
     * Cyclic-fuzzy budget. A durability tool {@code 1·A(n) + 1·B → 1·C + A(n-1)} forms a degradation
     * chain {@code A(n)→A(n-1)→…→broken}. We walk that chain once via {@code getRemainingKey}, capping
     * the walk here ("超步报缺失" → decline to AE2), then reduce it to the closed form
     * {@code uses = chainLen} so a batch costs {@code ceil(times / uses)} full tools instead of one
     * firing per durability point. Also bounds the secondary-fuzzy (re-fuzzy output) collapse.
     */
    static final long FUZZY_CYCLE_STEPS = 8192;

    private FastCraftingPlanner() {
    }

    /** Outcome of an attempt: either declined (run AE2) or handled (use {@link #plan}, may be null). */
    public record FastAttempt(boolean handled, @Nullable CraftingPlan plan) {
        static FastAttempt decline() {
            return new FastAttempt(false, null);
        }

        static FastAttempt handled(@Nullable CraftingPlan plan) {
            return new FastAttempt(true, plan);
        }
    }

    /**
     * Try to satisfy a single {@code runCraftAttempt(simulate, amount)} call.
     */
    public static FastAttempt tryAttempt(ICraftingService craftingService,
                                         CraftingSimulationState networkInv,
                                         Level level,
                                         AEKey output,
                                         long amount,
                                         boolean simulate) {
        return tryAttempt(
                craftingService, networkInv, level, output, amount, simulate, CraftingRoutePolicy.DEFAULT);
    }

    public static FastAttempt tryAttempt(ICraftingService craftingService,
                                         CraftingSimulationState networkInv,
                                         Level level,
                                         AEKey output,
                                         long amount,
                                         boolean simulate,
                                         CraftingRoutePolicy routePolicy) {
        if (amount <= 0) {
            return FastAttempt.decline();
        }

        // Snapshot inventory the same way AE2 does: a child view that ignores the requested output
        // (existing output stock is never consumed; the full amount is always crafted).
        ChildCraftingSimulationState snapshot = new ChildCraftingSimulationState(networkInv);
        snapshot.ignore(output);

        CraftGraph.Builder<AEKey> builder = CraftGraph.builder();
        boolean[] multiplePaths = {false};
        Map<AEKey, DurabilityChain<AEKey>> durability = new HashMap<>();
        Set<AEKey> emittable = new HashSet<>();
        Map<CraftPattern<AEKey>, List<CraftOutput<AEKey>>> secondaryRoutes = new IdentityHashMap<>();
        CraftingRoutePolicy effectivePolicy = routePolicy == null ? CraftingRoutePolicy.DEFAULT : routePolicy;
        if (!buildGraph(
                craftingService, snapshot, level, output, builder, multiplePaths,
                durability, emittable, effectivePolicy, secondaryRoutes)) {
            // Rare hard declines only: e.g. a key used both as a durability carrier (priced in uses)
            // and as a plain whole-item input — two unit systems on one pool. AE2's exact simulator
            // handles those correctly, and correctness beats speed for the odd setup that hits this.
            return FastAttempt.decline();
        }

        CraftPlan<AEKey> plan = CraftPlannerV2.plan(
                builder.build(), output, amount, effectivePolicy);

        boolean multi = multiplePaths[0];
        // Emittable shortfalls are supplied by emitters, not crafted, so they don't make a plan
        // infeasible — only a non-emittable shortfall does.
        if (plan.feasible() || noNonEmittableMissing(plan, emittable)) {
            return FastAttempt.handled(toAe2Plan(
                    output, amount, plan, multi, false, durability, emittable, secondaryRoutes));
        }
        // Infeasible at this amount. Best-effort policy (Policy A): we never fall back to AE2's
        // exhaustive simulator for performance — that is the slow path this engine exists to avoid.
        // Cycles are broken in-engine and the per-node visit cap bounds the search, so the result is
        // both fast and safe: a feasible plan is always mass-balanced, and an infeasible one reports
        // the shortfall we found (even if the bounded search hit its cap, we trust our best effort
        // rather than risk hanging the calculator).
        if (!simulate) {
            return FastAttempt.handled(null); // this amount can't be made within our bounded search
        }
        return FastAttempt.handled(toAe2Plan(
                output, amount, plan, multi, true, durability, emittable, secondaryRoutes)); // partial + missing
    }

    private static boolean noNonEmittableMissing(CraftPlan<AEKey> plan, Set<AEKey> emittable) {
        for (AEKey k : plan.missing().keySet()) {
            if (!emittable.contains(k)) {
                return false;
            }
        }
        return true;
    }

    /** Possible inputs without {@code null} entries; the same array when none is null. */
    private static GenericStack[] nonNullPossible(GenericStack[] possible) {
        for (GenericStack stack : possible) {
            if (stack == null) {
                return Arrays.stream(possible).filter(java.util.Objects::nonNull).toArray(GenericStack[]::new);
            }
        }
        return possible;
    }

    private static boolean sameItem(AEKey a, AEKey b) {
        return a instanceof AEItemKey ai && b instanceof AEItemKey bi && ai.getItem() == bi.getItem();
    }

    /** BFS the reachable recipe graph; returns false to decline the fast path. */
    private static boolean buildGraph(ICraftingService craftingService,
                                      ChildCraftingSimulationState snapshot,
                                      Level level,
                                      AEKey root,
                                      CraftGraph.Builder<AEKey> builder,
                                      boolean[] multiplePaths,
                                      Map<AEKey, DurabilityChain<AEKey>> durability,
                                      Set<AEKey> emittable,
                                      CraftingRoutePolicy routePolicy,
                                      Map<CraftPattern<AEKey>, List<CraftOutput<AEKey>>> secondaryRoutes) {
        Set<AEKey> seen = new HashSet<>();
        Deque<AEKey> queue = new ArrayDeque<>();
        // Memoized "how much is already in the network" per key (SIMULATE probe), used to rank fuzzy
        // substitutes most-available-first so the bounded keep-best-32 picks the cheapest routes.
        Map<AEKey, Long> availability = new HashMap<>();
        // Unit-system bookkeeping. A durability chain prices its links in USES (carrier pool); every
        // other node is priced in whole ITEMS. The same physical stock must never be counted under
        // both systems (or under two incompatible chains), so we track:
        //   itemUnitKeys — keys stocked/consumed as whole items (BFS-polled nodes + plain inputs);
        //   linkOwner    — every link of every registered chain -> that chain (uses-priced keys).
        // linkOwner doubles as the merge index: a slot whose declared start key is a mid-chain link of
        // an already-built chain reuses that chain when their step granularities line up ("相接"),
        // instead of building a second, overlapping chain. Any overlap that ISN'T such a clean merge
        // (a link priced as a whole item, or two chains stepping the same tool at different
        // durability-per-craft granularities) is a genuine conflict -> decline to AE2's simulator.
        Set<AEKey> itemUnitKeys = new HashSet<>();
        Map<AEKey, DurabilityChain<AEKey>> linkOwner = new HashMap<>();
        seen.add(root);
        queue.add(root);

        while (!queue.isEmpty()) {
            AEKey key = queue.poll();

            // Durability carrier: a finite-use token resource. Its stock (= aggregate uses over the
            // whole chain, 链长×数量) was set once at capture, so we don't re-stock it here — but we DO
            // craft it: a normal tool is craftable, and one crafted (full) tool yields n uses, so the
            // tool's real pattern is registered with its output scaled by n (优先按链长×数量).
            DurabilityChain<AEKey> carrier = durability.get(key);
            long outputScale = 1;
            if (carrier != null) {
                outputScale = carrier.n();
            } else {
                long available = snapshot.extract(key, Long.MAX_VALUE, Actionable.SIMULATE);
                if (available > 0) {
                    builder.stock(key, available);
                }
                itemUnitKeys.add(key); // this node is priced in whole items from here on
            }

            // Emitable items (e.g. via level/energy emitters) are an infinite on-demand source: keep
            // them as a leaf with their current real stock, and treat any shortfall as emitted (handled
            // in toAe2Plan) rather than crafted. Never decline just because an item is emittable.
            if (craftingService.canEmitFor(key)) {
                emittable.add(key);
                continue;
            }

            Collection<IPatternDetails> indexedPatterns = craftingService.getCraftingFor(key);
            Collection<IPatternDetails> patterns;
            if (routePolicy.allowByproductOrders() && key.equals(root)
                    && craftingService instanceof SecondaryOutputPatternSource secondarySource) {
                Set<IPatternDetails> combined = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
                combined.addAll(indexedPatterns);
                combined.addAll(secondarySource.thunderbolt$getSecondaryCraftingFor(key));
                patterns = combined;
            } else {
                patterns = indexedPatterns;
            }
            // Count only the primary-output views we actually register (see restriction below); the raw
            // getCraftingFor count would over-report "multiple paths" for secondary-output aliases.
            int registeredForKey = 0;

            for (IPatternDetails details : patterns) {
                // Secondary outputs are only promoted for the order's root, and only behind the explicit
                // qualification switch. Intermediate byproducts still live solely in the shared pool.
                // This prevents an innocent dependency search from deciding to build an entire unrelated
                // machine merely because it happens to emit the requested intermediate.
                GenericStack declaredPrimary = details.getPrimaryOutput();
                boolean secondaryRoute = declaredPrimary == null || !key.equals(declaredPrimary.what());
                if (secondaryRoute && (!routePolicy.allowByproductOrders() || !key.equals(root))) {
                    continue;
                }
                List<GenericStack> outputs = details.getOutputs();
                long routedOutputAmount = 0;
                List<CraftOutput<AEKey>> byproducts = new ArrayList<>(Math.max(0, outputs.size() - 1));
                for (GenericStack out : outputs) {
                    if (key.equals(out.what())) {
                        routedOutputAmount = Sat.add(routedOutputAmount, out.amount());
                    } else {
                        byproducts.add(CraftOutput.of(out.what(), out.amount()));
                    }
                }
                if (routedOutputAmount <= 0) {
                    continue; // defensive: requested output not enumerated by this pattern
                }

                // Per-slot acceptable concrete options for the hard-fuzzy (OR) expansion.
                IPatternDetails.IInput[] inputs = details.getInputs();
                // Overload patterns expose per-slot match modes; an ID_ONLY (ignore-NBT) slot accepts any
                // stack sharing the item id, so its available stock is the SUM across NBT variants. The
                // slot index here lines up with how Ae2OverloadPatternDetails wrapped getInputs().
                OverloadPatternDetails overloadView = details instanceof OverloadedProviderOnlyPatternDetails op
                        ? op.overloadPatternDetailsView()
                        : null;
                List<List<CraftInput<AEKey>>> slotOptions = new ArrayList<>(inputs.length);
                long combos = 1;
                boolean patternUnsatisfiable = false;
                for (int slot = 0; slot < inputs.length; slot++) {
                    IPatternDetails.IInput in = inputs[slot];
                    // Durability tool slot: collapse the degradation chain to one finite-use token.
                    ChainLookup lookup = durabilityChain(in, craftingService, snapshot, level, builder,
                            durability, linkOwner, itemUnitKeys);
                    if (lookup.conflict()) {
                        return false; // incompatible durability semantics -> AE2's exact simulator
                    }
                    DurabilityChain<AEKey> chain = lookup.chain();
                    if (chain != null) {
                        // Chain "uses" per firing = tools in the slot x multiplier. One chain step
                        // already encodes this slot's per-craft durability cost (the chain was built
                        // from this slot's own getRemainingKey), so a 2-durability-per-craft recipe
                        // simply produces a chain whose length is the firings a full tool survives.
                        long usesPerFiring = Sat.mul(
                                Math.max(1, nonNullPossible(in.getPossibleInputs()).length == 0 ? 1
                                        : nonNullPossible(in.getPossibleInputs())[0].amount()),
                                Math.max(1, in.getMultiplier()));
                        slotOptions.add(List.of(CraftInput.of(chain.carrier(), usesPerFiring)));
                        continue; // single deterministic option, never enqueued for crafting
                    }
                    boolean idOnly = overloadView != null && overloadView.inputMode(slot) == MatchMode.ID_ONLY;
                    List<GenericStack> templates = idOnlyTemplates(in, idOnly, snapshot);
                    List<CraftInput<AEKey>> opts = new ArrayList<>(templates.size());
                    for (GenericStack template : templates) {
                        AEKey inputKey = template.what();
                        if (linkOwner.containsKey(inputKey)) {
                            // Whole-item consumption of a key some chain prices in uses (its carrier
                            // OR any mid-chain damaged variant) would mix the two unit systems.
                            return false;
                        }
                        itemUnitKeys.add(inputKey);
                        long amt = Sat.mul(template.amount(), in.getMultiplier());
                        AEKey remaining = in.getRemainingKey(inputKey) instanceof AEKey r ? r : null;
                        if (remaining == null) {
                            opts.add(CraftInput.of(inputKey, amt));
                        } else if (remaining.equals(inputKey)) {
                            // Returned unchanged: a true catalyst / non-degrading container. One seed
                            // serves the whole batch (AE2's limitQty), modelled as a returned input.
                            opts.add(CraftInput.returned(inputKey, amt));
                        } else if (sameItem(inputKey, remaining)) {
                            // Same item, lower durability, but durabilityChain declined it (chain longer
                            // than the cyclic budget). Report missing rather than decline: drop the option.
                            // If it was the slot's only option the pattern becomes unsatisfiable below.
                        } else {
                            // Different leftover item (e.g. filled bucket -> empty bucket): consume the
                            // full input and hand back the remainder as a byproduct, so refilling it
                            // closes a cycle the planner resolves instead of declining.
                            opts.add(CraftInput.consumedReturning(inputKey, amt, remaining));
                        }
                    }
                    if (opts.isEmpty()) {
                        patternUnsatisfiable = true; // this recipe can't be fired; surfaces as missing
                        break;
                    }
                    // Rank substitutes according to the order's material-surplus direction before the
                    // bounded cartesian product is trimmed. Positive/default consumes abundant stock;
                    // negative consumes the least-abundant *stocked* candidate first. Zero-stock choices
                    // stay behind stocked choices in the negative mode so feasibility remains fixed first.
                    if (opts.size() > 1) {
                        for (CraftInput<AEKey> o : opts) {
                            availability.computeIfAbsent(o.key(),
                                k -> Math.max(0L, snapshot.extract(k, Long.MAX_VALUE, Actionable.SIMULATE)));
                        }
                        opts.sort((a, b) -> compareSubstituteAvailability(
                                availability.get(a.key()), availability.get(b.key()),
                                routePolicy.stockSurplusPreference()));
                    }
                    slotOptions.add(opts);
                    // Saturating product: a raw `combos *= opts.size()` can overflow Long for patterns
                    // with many fuzzy slots over large tags, wrapping to a small value that slips past
                    // the budget check below. Sat.mul clamps so the budget comparison stays correct.
                    combos = Sat.mul(combos, opts.size());
                }
                if (patternUnsatisfiable) {
                    continue; // skip this recipe; if nothing else makes `key` it surfaces as missing
                }
                if (combos > 1) {
                    multiplePaths[0] = true; // fuzzy expanded into competing recipes
                }
                // For a craftable durability tool, one firing makes one full tool = n uses.
                long outAmount = Sat.mul(routedOutputAmount, outputScale);
                // Keep the best (lowest rank-sum) up to FUZZY_NONCYCLE_STEPS combinations; when the
                // product is within budget this emits all of them, otherwise it greedily keeps the front.
                ProviderAvailability providers = providerAvailability(craftingService, details);
                emitBestCombinations(
                        builder, seen, queue, key, outAmount, byproducts, slotOptions, details, providers,
                        secondaryRoute ? byproducts : List.of(), secondaryRoutes);
                registeredForKey++;
            }
            if (registeredForKey > 1) {
                multiplePaths[0] = true; // genuinely distinct recipes whose primary output is `key`
            }
        }
        return true;
    }

    /** Orders fuzzy candidates while keeping the mandatory feasibility preference ahead of scarcity. */
    static int compareSubstituteAvailability(long a, long b, int stockSurplusPreference) {
        if (stockSurplusPreference < 0) {
            if ((a > 0) != (b > 0)) {
                return a > 0 ? -1 : 1;
            }
            return Long.compare(a, b);
        }
        return Long.compare(b, a);
    }

    /**
     * Concrete templates to consider for one input slot. A normal slot uses the pattern's declared
     * possible inputs verbatim. An ID_ONLY (ignore-NBT) overload slot additionally pulls every same-item
     * stack already in the network ({@code findFuzzyTemplates} uses {@code FuzzyMode.IGNORE_ALL} = same
     * item id regardless of NBT/damage), each carrying the slot's per-craft amount. The v2 planner then
     * treats them as competing inputs and splits firings across them, so the slot's effective stock is the
     * cross-NBT sum — eliminating false "missing" when the item is only held under an NBT variant the
     * pattern never enumerated. Crafting still works because the original declared template is kept first
     * (so its pattern is discovered) and AE2's executing CPU reconciles the actually-extracted variant.
     */
    private static List<GenericStack> idOnlyTemplates(IPatternDetails.IInput in, boolean idOnly,
                                                      ChildCraftingSimulationState snapshot) {
        GenericStack[] possible = nonNullPossible(in.getPossibleInputs());
        if (!idOnly) {
            return Arrays.asList(possible);
        }
        LinkedHashMap<AEKey, GenericStack> byKey = new LinkedHashMap<>();
        for (GenericStack template : possible) {
            byKey.putIfAbsent(template.what(), template);
            for (AEKey fuzzy : snapshot.findFuzzyTemplates(template.what())) {
                byKey.putIfAbsent(fuzzy, new GenericStack(fuzzy, template.amount()));
            }
        }
        return new ArrayList<>(byKey.values());
    }

    /** Result of a durability-slot probe: a usable chain, nothing, or a unit conflict (decline). */
    private record ChainLookup(@Nullable DurabilityChain<AEKey> chain, boolean conflict) {
        static final ChainLookup NONE = new ChainLookup(null, false);
        static final ChainLookup CONFLICT = new ChainLookup(null, true);
    }

    /**
     * Detect a durability-tool input and capture its degradation chain once, delegating the chain
     * building / reduction to the engine ({@link DurabilityChain}).
     *
     * <p>The only AE2-specific bits are the two lambdas: {@code remaining} follows
     * {@code getRemainingKey} but returns {@code null} when the step leaves the tool's own {@link Item}
     * (a container like a bucket degrades into a <em>different</em> item → not durability), and
     * {@code stock} probes each exact variant's count (so partial tools are counted). The aggregate uses
     * become the carrier's stock in the graph.
     *
     * <p><b>Chains are matched to SLOT semantics, not just to the item.</b> {@code getRemainingKey} is
     * per-input: one recipe may cost 1 durability per craft, another 2. The chain is built by stepping
     * <em>this slot's</em> rule, so a 2-per-craft slot yields a chain whose length is the firings a full
     * tool survives — self-consistent on its own.
     *
     * <p><b>Anchoring at the fullest tool.</b> A slot's declared template need not be the full tool: an
     * overload pattern is captured from real items the player inserts, so its template is frequently a
     * <em>partially used</em> tool, while the tool that will actually refill the pool is crafted brand
     * new (full). Building the chain straight from a damaged template would miss the fuller variants
     * above it and, worse, never discover the tool's own craft recipe (that recipe's output is the full
     * key, which nothing else would poll). {@link #fullestAnchor} therefore relocates the anchor to the
     * fullest same-item variant the slot accepts (craftable variant first, à la AE2's
     * {@code CraftingTreeNode.findCraftedStack}, otherwise the longest-downward-walk stock variant). That
     * makes the fullest tool the single carrier for every slot on the orbit, so discovery order stops
     * mattering and we never need to re-anchor a chain backward.
     *
     * <p><b>Merge by connectivity ("相接"), not by item identity.</b> {@code linkOwner} indexes every
     * link of every already-built chain back to that chain. When a slot's (anchored) start key is
     * already a link of an existing chain we <em>reuse</em> that chain — but only when this slot's own
     * step from that link lands on the chain's <em>next</em> link, i.e. the two share the same
     * durability-per-craft granularity and lie on one orbit. That is precisely the case where two slots
     * start at different damage levels of the same tool yet connect into one chain, so pooling their
     * stock once is sound. If the step lands elsewhere (e.g. a 2-per-craft slot meeting a 1-per-craft
     * chain), the same physical tools would be priced in two incompatible "uses" units on one pool with
     * no sound linear split, so it reports a {@linkplain ChainLookup#CONFLICT conflict} and declines to
     * AE2. The same conflict is reported when a fresh chain's links overlap keys already priced as whole
     * items ({@code itemUnitKeys}) or links owned by another chain: with the fullest-anchor above, any
     * remaining overlap is a genuine unit-system clash, and declining is always safe.
     *
     * <p>Returns {@link ChainLookup#NONE} when this slot is not a reducible durability tool (plain
     * item, container, or a chain longer than {@link #FUZZY_CYCLE_STEPS}).
     */
    private static ChainLookup durabilityChain(IPatternDetails.IInput in,
                                               ICraftingService craftingService,
                                               ChildCraftingSimulationState snapshot,
                                               Level level,
                                               CraftGraph.Builder<AEKey> builder,
                                               Map<AEKey, DurabilityChain<AEKey>> registry,
                                               Map<AEKey, DurabilityChain<AEKey>> linkOwner,
                                               Set<AEKey> itemUnitKeys) {
        GenericStack[] possible = nonNullPossible(in.getPossibleInputs());
        if (possible.length == 0 || !(possible[0].what() instanceof AEItemKey template)) {
            return ChainLookup.NONE;
        }
        // Unbreakable / non-degrading tool: getRemainingKey hands the very same key back. It's a pure
        // catalyst, so let the plain-input path model it as a `returned` input (one seed serves the
        // whole batch). Detecting it here also skips fullestAnchor's fuzzy stock scan — pure waste for
        // a tool that never forms a chain.
        if (template.equals(in.getRemainingKey(template))) {
            return ChainLookup.NONE;
        }
        Item item = template.getItem();
        AEItemKey full = fullestAnchor(in, craftingService, snapshot, level, template, item);
        // One degradation step under THIS slot's rule (null = consumed outright / leaves the item).
        AEKey step = in.getRemainingKey(full) instanceof AEItemKey next && next.getItem() == item
                ? next
                : null;

        // Merge index: is this slot's start key already a link of some built chain?
        DurabilityChain<AEKey> owner = linkOwner.get(full);
        if (owner != null) {
            if (step == null) {
                return ChainLookup.NONE; // plain consumption; the caller's linkOwner check declines
            }
            // "相接": stepping this slot's rule from `full` must land on the chain's next link, i.e.
            // both step at the same durability-per-craft granularity along the same orbit.
            List<AEKey> links = owner.links();
            int idx = links.indexOf(full);
            AEKey chainNext = idx >= 0 && idx + 1 < links.size() ? links.get(idx + 1) : null;
            return step.equals(chainNext)
                    ? new ChainLookup(owner, false)
                    : ChainLookup.CONFLICT; // same tool link, different per-craft granularity
        }
        if (step == null) {
            return ChainLookup.NONE;
        }

        DurabilityChain<AEKey> chain = DurabilityChain.build(
                full,
                k -> in.getRemainingKey(k) instanceof AEItemKey next && next.getItem() == item ? next : null,
                k -> snapshot.extract(k, Long.MAX_VALUE, Actionable.SIMULATE),
                FUZZY_CYCLE_STEPS);
        if (chain == null) {
            return ChainLookup.NONE;
        }
        for (AEKey link : chain.links()) {
            if (itemUnitKeys.contains(link) || linkOwner.containsKey(link)) {
                return ChainLookup.CONFLICT; // stock already counted under another unit system / chain
            }
        }
        registry.put(chain.carrier(), chain); // carrier == full == links[0]
        for (AEKey link : chain.links()) {
            linkOwner.put(link, chain);
        }
        builder.stock(full, chain.totalUses()); // carrier stock = aggregate uses (set once)
        return new ChainLookup(chain, false);
    }

    /**
     * Pick the fullest (most-uses-remaining) same-item variant this slot accepts, to anchor its chain.
     *
     * <p>The relative durability of two variants is decided <em>structurally</em> — the one whose
     * downward {@code getRemainingKey} walk is longer takes more crafts to break, so it has more uses
     * left — never by reading a damage value (modded tools may not use vanilla durability at all).
     *
     * <p>A craftable variant, when present, is the absolute fullest: a freshly crafted tool is at max
     * durability, so no stock variant can beat it. So we take AE2's {@code getFuzzyCraftable} answer
     * directly when it exists (and skip the potentially expensive stock scan). Only when nothing
     * craftable is valid for the slot do we widen the search to same-item stock variants (fuzzy,
     * ignore-NBT) and the declared template, keeping the one with the longest downward walk. Any variant
     * that turns out to sit off this slot's step lattice simply isn't reached by the anchor's walk and
     * is left uncounted — an undercount, which is safe (it can only over-report missing, never
     * over-promise).
     */
    private static AEItemKey fullestAnchor(IPatternDetails.IInput in, ICraftingService craftingService,
                                           ChildCraftingSimulationState snapshot, Level level,
                                           AEItemKey template, Item item) {
        if (craftingService.getFuzzyCraftable(template, k -> in.isValid(k, level)) instanceof AEItemKey craftable
                && craftable.getItem() == item) {
            return craftable; // craftable == full durability == absolute fullest; no scan needed
        }
        AEItemKey anchor = template;
        long best = downwardLength(in, template, item);
        for (AEKey variant : snapshot.findFuzzyTemplates(template)) {
            if (!(variant instanceof AEItemKey ik) || ik.getItem() != item || ik.equals(anchor)) {
                continue;
            }
            long len = downwardLength(in, ik, item);
            if (len > best) {
                best = len;
                anchor = ik;
            }
        }
        return anchor;
    }

    /** Number of links on {@code from}'s downward chain (uses left + 1), capped at the cyclic budget. */
    private static long downwardLength(IPatternDetails.IInput in, AEItemKey from, Item item) {
        long len = 1;
        Set<AEKey> guard = new HashSet<>();
        AEKey cur = from;
        guard.add(cur);
        while (in.getRemainingKey(cur) instanceof AEItemKey next && next.getItem() == item && guard.add(next)) {
            cur = next;
            if (++len > FUZZY_CYCLE_STEPS) {
                break;
            }
        }
        return len;
    }

    /**
     * Emit up to {@link #FUZZY_NONCYCLE_STEPS} {@link CraftPattern}s for the per-slot substitute options,
     * choosing the lowest rank-sum (most-available-first) combinations when the full cartesian product
     * exceeds the budget. All share the same {@code source} {@link IPatternDetails} (so AE2 fires the one
     * real pattern and resolves the fuzzy slot from whatever the plan charged as used); the v2 planner
     * treats them as competing recipes and picks per availability.
     */
    private static void emitBestCombinations(CraftGraph.Builder<AEKey> builder, Set<AEKey> seen, Deque<AEKey> queue,
                                         AEKey key, long outputAmount, List<CraftOutput<AEKey>> byproducts,
                                         List<List<CraftInput<AEKey>>> slotOptions, IPatternDetails source,
                                         ProviderAvailability providers,
                                         List<CraftOutput<AEKey>> secondaryWarningOutputs,
                                         Map<CraftPattern<AEKey>, List<CraftOutput<AEKey>>> secondaryRoutes) {
        for (List<CraftInput<AEKey>> coreInputs
                : BoundedCombinations.bestFirst(slotOptions, (int) FUZZY_NONCYCLE_STEPS)) {
            // A container option (consume full, return empty) contributes its leftover as a byproduct of
            // THIS combination, so we copy the shared byproduct list and append per-chosen-option leftovers.
            List<CraftOutput<AEKey>> combo = byproducts;
            for (CraftInput<AEKey> opt : coreInputs) {
                if (seen.add(opt.key())) {
                    queue.add(opt.key());
                }
                if (opt.remainder() != null) {
                    if (combo == byproducts) {
                        combo = new ArrayList<>(byproducts);
                    }
                    combo.add(CraftOutput.of(opt.remainder(), opt.amount()));
                    if (seen.add(opt.remainder())) {
                        queue.add(opt.remainder());
                    }
                }
            }
            CraftPattern<AEKey> pattern = new CraftPattern<>(
                    key, outputAmount, coreInputs, combo, source,
                    providers.idle(), providers.total());
            builder.pattern(pattern);
            if (!secondaryWarningOutputs.isEmpty()) {
                secondaryRoutes.put(pattern, List.copyOf(secondaryWarningOutputs));
            }
        }
    }

    private static ProviderAvailability providerAvailability(
            ICraftingService craftingService, IPatternDetails details) {
        if (!(craftingService instanceof CraftingService service)) {
            return ProviderAvailability.UNKNOWN;
        }
        int idle = 0;
        int total = 0;
        try {
            for (ICraftingProvider provider : service.getProviders(details)) {
                total++;
                if (!provider.isBusy()) {
                    idle++;
                }
            }
        } catch (RuntimeException ignored) {
            // Provider lists may change as nodes join or leave. Unknown is a
            // safe tie and falls back to known processing time.
            return ProviderAvailability.UNKNOWN;
        }
        return new ProviderAvailability(idle, total);
    }

    private record ProviderAvailability(int idle, int total) {
        private static final ProviderAvailability UNKNOWN = new ProviderAvailability(-1, -1);
    }

    private static CraftingPlan toAe2Plan(AEKey output, long amount, CraftPlan<AEKey> plan,
                                          boolean multiplePaths, boolean simulation,
                                          Map<AEKey, DurabilityChain<AEKey>> durability,
                                          Set<AEKey> emittable,
                                          Map<CraftPattern<AEKey>, List<CraftOutput<AEKey>>> secondaryRoutes) {
        // Several CraftPatterns may share one IPatternDetails (fuzzy combos / multi-output nodes), so
        // accumulate firing counts per real pattern.
        Map<IPatternDetails, Long> patternTimes = new HashMap<>();
        for (Map.Entry<CraftPattern<AEKey>, Long> e : plan.firings().entrySet()) {
            patternTimes.merge((IPatternDetails) e.getKey().source(), e.getValue(), Long::sum);
        }

        KeyCounter usedItems = new KeyCounter();
        for (Map.Entry<AEKey, Long> e : plan.usedStock().entrySet()) {
            DurabilityChain<AEKey> chain = durability.get(e.getKey());
            if (chain == null) {
                usedItems.add(e.getKey(), e.getValue());
            } else {
                // tokens drawn from stock -> real tools, most-degraded first
                chain.chargeFromStock(e.getValue(), usedItems::add);
            }
        }

        KeyCounter missingItems = new KeyCounter();
        KeyCounter emittedItems = new KeyCounter();
        for (Map.Entry<AEKey, Long> e : plan.missing().entrySet()) {
            if (emittable.contains(e.getKey())) {
                emittedItems.add(e.getKey(), e.getValue()); // emitter supplies the shortfall on demand
                continue;
            }
            DurabilityChain<AEKey> chain = durability.get(e.getKey());
            if (chain == null) {
                missingItems.add(e.getKey(), e.getValue());
            } else {
                // Missing uses become full tools to craft/supply: ceil(uses / n).
                missingItems.add(chain.carrier(), Sat.ceilDiv(e.getValue(), chain.n()));
            }
        }

        long bytes = computeBytes(plan, durability);

        CraftingPlan result = new CraftingPlan(
                new GenericStack(output, amount),
                bytes,
                simulation,
                multiplePaths,
                usedItems,
                emittedItems,
                missingItems,
                patternTimes);
        List<GenericStack> extraOutputs = collectSecondaryRouteOutputs(plan, secondaryRoutes);
        ByproductPlanWarnings.attach(result, extraOutputs);
        return result;
    }

    private static List<GenericStack> collectSecondaryRouteOutputs(
            CraftPlan<AEKey> plan,
            Map<CraftPattern<AEKey>, List<CraftOutput<AEKey>>> secondaryRoutes) {
        Map<AEKey, Long> totals = new HashMap<>();
        for (Map.Entry<CraftPattern<AEKey>, Long> firing : plan.firings().entrySet()) {
            List<CraftOutput<AEKey>> outputs = secondaryRoutes.get(firing.getKey());
            if (outputs == null || firing.getValue() <= 0) {
                continue;
            }
            for (CraftOutput<AEKey> output : outputs) {
                totals.merge(output.key(), Sat.mul(output.amount(), firing.getValue()), Sat::add);
            }
        }
        return totals.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(Comparator.comparing(entry ->
                        entry.getKey().getType().getId() + ":" + entry.getKey().getId()))
                .map(entry -> new GenericStack(entry.getKey(), entry.getValue()))
                .toList();
    }

    /**
     * Reproduces AE2's byte total: {@code addStackBytes} per requested node
     * ({@code items / amountPerByte * 8}), plus one byte per pattern firing, plus {@code 8 * nodeCount}.
     */
    private static long computeBytes(CraftPlan<AEKey> plan, Map<AEKey, DurabilityChain<AEKey>> durability) {
        double bytes = 0;
        for (Map.Entry<AEKey, Long> e : plan.grossDemand().entrySet()) {
            int amountPerByte = Math.max(1, e.getKey().getType().getAmountPerByte());
            DurabilityChain<AEKey> chain = durability.get(e.getKey());
            // Carrier demand is in uses; AE2 bytes count tools, so collapse uses -> tools (ceil/n).
            long amt = chain == null ? e.getValue() : Sat.ceilDiv(e.getValue(), chain.n());
            bytes += (double) amt / amountPerByte * 8.0;
        }
        for (long times : plan.firings().values()) {
            bytes += times;
        }
        bytes += 8.0 * plan.grossDemand().size();
        return (long) Math.ceil(bytes);
    }
}
