package io.github.langqi99.aeallpattern.linker;

import appeng.api.config.Actionable;
import io.github.langqi99.aeallpattern.binding.BindingRecord;
import io.github.langqi99.aeallpattern.binding.BindingSavedData;
import io.github.langqi99.aeallpattern.binding.BlockEntityFingerprint;
import io.github.langqi99.aeallpattern.diagnostics.PerformanceMetrics;
import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import io.github.langqi99.aeallpattern.recipe.RecipeFingerprint;
import io.github.langqi99.aeallpattern.recipe.RecipeSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Persistent ownership boundary between AE and an external machine. */
@SuppressWarnings("deprecation")
public final class IncomingBuffer {
    /** Queued plus in-flight crafts per bound machine; each machine has its own room. */
    static final int MAX_CRAFTS_PER_MACHINE = 64;
    private static final int MAX_RECOVERED_STACKS = 64;
    private static final String QUEUE_TAG = "IncomingQueue";
    private static final String PENDING_TAG = "PendingCrafts";
    private static final String RECOVERED_TAG = "RecoveredOutputs";

    private final List<BufferedInput> queue = new ArrayList<>();
    private final List<PendingCraft> pending = new ArrayList<>();
    private final List<RecoveredOutput> recoveredOutputs = new ArrayList<>();
    /** O(1) outstanding-work counter per binding, kept in sync with queue and pending. */
    private final java.util.Map<UUID, Integer> workCount = new java.util.HashMap<>();
    /** Outstanding work per binding and recipe, for O(1) "other recipe in flight?" checks. */
    private final java.util.Map<UUID, java.util.Map<String, Integer>> workByPattern = new java.util.HashMap<>();
    private final java.util.Map<UUID, AdaptiveDispatchBudget> dispatchBudgets = new java.util.HashMap<>();
    /** In-flight crafts per binding, kept in sync with {@link #pending}: the blocking-mode busy set. */
    private final java.util.Map<UUID, Integer> pendingByBinding = new java.util.HashMap<>();
    /** Bumped on every change to the state {@link #canAccept} reads, so callers can cache its answers. */
    private int workVersion;
    private int idleCheckCursor;

    public void resetDispatchBudgets() { dispatchBudgets.clear(); }

    /** Changes whenever any {@link #canAccept} answer may have changed. */
    public int workVersion() {
        return workVersion;
    }

    /**
     * Whether {@link #canAccept(UUID, String, boolean)} holds for at least one of {@code patternKeys},
     * in O(1) instead of one check per key.
     */
    public boolean canAcceptAny(UUID bindingId, java.util.Set<String> patternKeys, boolean parallel) {
        if (patternKeys.isEmpty()) return false;
        int work = workCount.getOrDefault(bindingId, 0);
        if (work >= MAX_CRAFTS_PER_MACHINE) return false;
        if (!parallel) return work == 0;
        var patterns = workByPattern.get(bindingId);
        if (patterns == null || patterns.isEmpty()) return true;
        return patterns.size() == 1 && patternKeys.contains(patterns.keySet().iterator().next());
    }

    public boolean canAccept(UUID bindingId, String patternKey, boolean parallel) {
        int work = workCount.getOrDefault(bindingId, 0);
        if (work >= MAX_CRAFTS_PER_MACHINE) return false;
        if (!parallel) return work == 0;
        var patterns = workByPattern.get(bindingId);
        return patterns == null || patterns.isEmpty() || patterns.size() == 1 && patterns.containsKey(patternKey);
    }

    /** Queued plus in-flight crafts of a machine; the load balancer prefers the lowest. */
    public int load(UUID bindingId) {
        return workCount.getOrDefault(bindingId, 0);
    }

    public boolean canAccept(UUID bindingId) {
        return canAccept(bindingId, "", false);
    }

    public boolean hasWork(UUID bindingId) {
        return workCount.getOrDefault(bindingId, 0) > 0;
    }

    private void incrementWork(UUID bindingId, String patternKey) {
        workVersion++;
        workCount.merge(bindingId, 1, Integer::sum);
        workByPattern.computeIfAbsent(bindingId, ignored -> new java.util.HashMap<>()).merge(patternKey, 1, Integer::sum);
    }

    private void decrementWork(UUID bindingId, String patternKey) {
        workVersion++;
        Integer count = workCount.get(bindingId);
        if (count == null || count <= 1) {
            workCount.remove(bindingId);
        } else {
            workCount.put(bindingId, count - 1);
        }
        var patterns = workByPattern.get(bindingId);
        if (patterns != null) {
            patterns.computeIfPresent(patternKey, (key, value) -> value <= 1 ? null : value - 1);
            if (patterns.isEmpty()) {
                workByPattern.remove(bindingId);
            }
        }
    }

    public void enqueue(BindingRecord binding, String patternKey, ItemStack input, ItemStack output, int processingTicks) {
        RecipeFingerprint fingerprint = new RecipeFingerprint(
                binding.adapterId(), patternKey, input.toString(), output.toString(), binding.adapterSchema());
        enqueue(binding, patternKey,
                new RecipeSnapshot(ResourceLocation.parse("aeallpattern:legacy_buffer"), input, output, fingerprint, processingTicks),
                List.of(input), output, processingTicks);
    }

    public void enqueue(
            BindingRecord binding,
            String patternKey,
            RecipeSnapshot recipe,
            List<ItemStack> inputs,
            ItemStack output,
            int processingTicks) {
        enqueue(binding, patternKey, recipe, inputs, output, processingTicks, false);
    }

    public void enqueue(
            BindingRecord binding, String patternKey, RecipeSnapshot recipe, List<ItemStack> inputs,
            ItemStack output, int processingTicks, boolean parallel) {
        if (!canAccept(binding.bindingId(), patternKey, parallel)) {
            throw new IllegalStateException("buffer cannot accept another craft for " + binding.bindingId());
        }
        queue.add(new BufferedInput(
                binding.bindingId(), patternKey, recipe.recipeId(),
                inputs.stream().map(ItemStack::copy).toList(), output.copy(), Math.max(1, processingTicks)));
        incrementWork(binding.bindingId(), patternKey);
    }

    public boolean tick(ServerLevel linkerLevel, PatternLinkerBlockEntity linker) {
        // Unbounded while the server keeps up; the governor shrinks it under sustained low TPS.
        int budget = LinkerThroughputGovernor.server().budget();
        boolean changed = flushRecoveredOutputs(linker);
        if (linker.getOperationOptions().autoReturn()) changed |= drainBoundMachineOutput(linkerLevel, linker, budget);
        changed |= releaseFinishedCrafts(linkerLevel, budget);
        var settings = linker.getDispatchSettings();
        // Only handing crafts to machines is paced; returns and releases above run every tick.
        if (queue.isEmpty() || !settings.dispatchesOn(linkerLevel.getGameTime())) {
            return changed;
        }
        // Dispatched entries are dropped in one pass afterwards, and their pending crafts appended
        // in dispatch order, so the busy check below still sees the pending set of the tick start.
        java.util.BitSet dispatched = new java.util.BitSet();
        List<PendingCraft> started = new ArrayList<>();
        try {
            changed |= dispatchQueue(linkerLevel, linker, settings, budget, dispatched, started);
        } finally {
            removeMarked(queue, dispatched);
            started.forEach(this::addPending);
        }
        return changed;
    }

    private boolean dispatchQueue(ServerLevel linkerLevel, PatternLinkerBlockEntity linker,
            LinkerDispatchSettings settings, int budget, java.util.BitSet dispatched, List<PendingCraft> started) {
        boolean changed = false;
        var options = linker.getOperationOptions();
        // Counted per machine and recipe: each recipe ramps on its own (see AdaptiveDispatchBudget).
        java.util.Map<RampKey, Integer> accepted = new java.util.HashMap<>();
        java.util.Set<UUID> blocked = new java.util.HashSet<>();
        java.util.Set<RampKey> blockedRamps = new java.util.HashSet<>();
        boolean serial = !options.allowsParallelQueue();
        int attempts = 0;
        for (int index = 0; index < queue.size() && attempts < budget; index++) {
            BufferedInput buffered = queue.get(index);
            AdaptiveDispatchBudget ramp = dispatchBudgets.computeIfAbsent(buffered.bindingId, ignored -> new AdaptiveDispatchBudget());
            int limit = ramp.limit(buffered.patternKey, options.smartBatching(), settings.batchLimit());
            RampKey rampKey = new RampKey(buffered.bindingId, buffered.patternKey);
            if (blocked.contains(buffered.bindingId)
                    || accepted.getOrDefault(rampKey, 0) >= limit) continue;
            if (serial && pendingByBinding.containsKey(buffered.bindingId)) continue;
            Optional<BindingRecord> binding =
                    BindingSavedData.get(linkerLevel.getServer()).find(buffered.bindingId);
            if (binding.isEmpty()) {
                continue;
            }

            BindingRecord record = binding.get();
            ServerLevel targetLevel = linkerLevel.getServer().getLevel(record.target().dimension());
            if (targetLevel == null || !targetLevel.hasChunkAt(record.target().pos())) {
                continue;
            }
            var target = targetLevel.getBlockEntity(record.target().pos());
            ResourceLocation adapterId = ResourceLocation.tryParse(record.adapterId());
            if (target == null || adapterId == null
                    || !record.targetFingerprint().equals(BlockEntityFingerprint.of(target))) {
                continue;
            }
            var adapter = MachineAdapterRegistry.byId(adapterId)
                    .filter(candidate -> candidate.supports(targetLevel, target));
            RecipeSnapshot recipe = new RecipeSnapshot(
                    buffered.recipeId, buffered.inputs, buffered.output,
                    new RecipeFingerprint(record.adapterId(), buffered.patternKey,
                            buffered.inputs.toString(), buffered.output.toString(), record.adapterSchema()),
                    buffered.processingTicks);
            attempts++;
            if (adapter.isEmpty()
                    || (options.blocking() && adapter.get().isInputBlocked(targetLevel, record))
                    || !adapter.get().insertRecipe(targetLevel, record, recipe, buffered.inputs)) {
                blocked.add(buffered.bindingId);
                blockedRamps.add(rampKey);
                continue;
            }

            dispatched.set(index);
            started.add(new PendingCraft(
                    record.bindingId(),
                    buffered.patternKey,
                    buffered.output,
                    targetLevel.getGameTime() + buffered.processingTicks + 40L));
            // Work counter stays unchanged: the queue entry moved into pending.
            PerformanceMetrics.machineInputInserted(buffered.inputs.stream().mapToInt(ItemStack::getCount).sum());
            accepted.merge(rampKey, 1, Integer::sum);
            changed = true;
        }
        java.util.Set<RampKey> attempted = new java.util.HashSet<>(accepted.keySet());
        attempted.addAll(blockedRamps);
        for (RampKey key : attempted) dispatchBudgets.get(key.bindingId()).completed(key.patternKey(),
                accepted.getOrDefault(key, 0), blockedRamps.contains(key), options.smartBatching(),
                settings.batchLimit());
        return changed;
    }

    private record RampKey(UUID bindingId, String patternKey) {
    }

    /**
     * Removes the entries at the marked indices in one pass, keeping the others in order; same
     * result as {@code remove(index--)} for each marked entry during an in-order scan.
     */
    static <T> void removeMarked(List<T> list, java.util.BitSet marked) {
        int first = marked.nextSetBit(0);
        if (first < 0 || first >= list.size()) {
            return;
        }
        int write = first;
        for (int read = first + 1; read < list.size(); read++) {
            if (!marked.get(read)) {
                list.set(write++, list.get(read));
            }
        }
        list.subList(write, list.size()).clear();
    }

    private void addPending(PendingCraft craft) {
        pending.add(craft);
        pendingByBinding.merge(craft.bindingId, 1, Integer::sum);
    }

    private void forgetPending(UUID bindingId) {
        pendingByBinding.computeIfPresent(bindingId, (key, value) -> value <= 1 ? null : value - 1);
    }

    public List<ItemStack> recoverableDrops() {
        List<ItemStack> drops = new ArrayList<>();
        queue.forEach(input -> input.inputs.forEach(stack -> drops.add(stack.copy())));
        recoveredOutputs.forEach(output -> drops.add(output.stack.copy()));
        return List.copyOf(drops);
    }

    public List<ItemStack> removeBinding(UUID bindingId) {
        List<ItemStack> recovered = queue.stream()
                .filter(input -> input.bindingId.equals(bindingId))
                .flatMap(input -> input.inputs.stream().map(ItemStack::copy))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        recoveredOutputs.stream()
                .filter(output -> output.bindingId.equals(bindingId))
                .map(output -> output.stack.copy())
                .forEach(recovered::add);
        queue.removeIf(input -> input.bindingId.equals(bindingId));
        pending.removeIf(craft -> craft.bindingId.equals(bindingId));
        pendingByBinding.remove(bindingId);
        recoveredOutputs.removeIf(output -> output.bindingId.equals(bindingId));
        workCount.remove(bindingId);
        workByPattern.remove(bindingId);
        workVersion++;
        dispatchBudgets.remove(bindingId);
        return List.copyOf(recovered);
    }

    public void clear() {
        queue.clear();
        pending.clear();
        pendingByBinding.clear();
        recoveredOutputs.clear();
        workCount.clear();
        workByPattern.clear();
        workVersion++;
        dispatchBudgets.clear();
    }

    public void save(CompoundTag parent, HolderLookup.Provider registries) {
        ListTag queueTag = new ListTag();
        for (BufferedInput input : queue) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("BindingId", input.bindingId);
            tag.putString("PatternKey", input.patternKey);
            tag.putString("RecipeId", input.recipeId.toString());
            ListTag inputsTag = new ListTag();
            input.inputs.forEach(stack -> inputsTag.add(stack.save(registries)));
            tag.put("Inputs", inputsTag);
            tag.put("Output", input.output.save(registries));
            tag.putInt("ProcessingTicks", input.processingTicks);
            queueTag.add(tag);
        }
        parent.put(QUEUE_TAG, queueTag);

        ListTag pendingTag = new ListTag();
        for (PendingCraft craft : pending) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("BindingId", craft.bindingId);
            tag.putString("PatternKey", craft.patternKey);
            tag.put("Output", craft.output.save(registries));
            tag.putLong("ReleaseAt", craft.releaseAt);
            pendingTag.add(tag);
        }
        parent.put(PENDING_TAG, pendingTag);

        ListTag recoveredTag = new ListTag();
        for (RecoveredOutput output : recoveredOutputs) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("BindingId", output.bindingId);
            tag.put("Stack", output.stack.save(registries));
            recoveredTag.add(tag);
        }
        parent.put(RECOVERED_TAG, recoveredTag);
    }

    public void load(CompoundTag parent, HolderLookup.Provider registries) {
        clear();
        ListTag queueTag = parent.getList(QUEUE_TAG, Tag.TAG_COMPOUND);
        for (Tag raw : queueTag) {
            CompoundTag tag = (CompoundTag) raw;
            List<ItemStack> inputs = new ArrayList<>();
            for (Tag inputTag : tag.getList("Inputs", Tag.TAG_COMPOUND)) {
                ItemStack input = parseStack(registries, inputTag);
                if (!input.isEmpty()) {
                    inputs.add(input);
                }
            }
            if (inputs.isEmpty()) {
                ItemStack legacyInput = parseStack(registries, tag.get("Input"));
                if (!legacyInput.isEmpty()) {
                    inputs.add(legacyInput);
                }
            }
            ItemStack output = parseStack(registries, tag.get("Output"));
            ResourceLocation recipeId = ResourceLocation.tryParse(tag.getString("RecipeId"));
            if (recipeId == null) {
                recipeId = ResourceLocation.parse("aeallpattern:legacy_buffer");
            }
            if (!inputs.isEmpty() && !output.isEmpty() && tag.hasUUID("BindingId")) {
                UUID bindingId = tag.getUUID("BindingId");
                queue.add(new BufferedInput(
                        bindingId,
                        tag.getString("PatternKey"),
                        recipeId,
                        List.copyOf(inputs),
                        output,
                        Math.max(1, tag.getInt("ProcessingTicks"))));
                incrementWork(bindingId, tag.getString("PatternKey"));
            }
        }
        ListTag pendingTag = parent.getList(PENDING_TAG, Tag.TAG_COMPOUND);
        for (Tag raw : pendingTag) {
            CompoundTag tag = (CompoundTag) raw;
            ItemStack output = parseStack(registries, tag.get("Output"));
            if (!output.isEmpty() && tag.hasUUID("BindingId")) {
                UUID bindingId = tag.getUUID("BindingId");
                addPending(new PendingCraft(
                        bindingId,
                        tag.getString("PatternKey"),
                        output,
                        tag.getLong("ReleaseAt")));
                incrementWork(bindingId, tag.getString("PatternKey"));
                ItemStack legacyRecovered = parseStack(registries, tag.get("RecoveredOutput"));
                if (!legacyRecovered.isEmpty()) {
                    recoveredOutputs.add(new RecoveredOutput(bindingId, legacyRecovered));
                }
            }
        }
        ListTag recoveredTag = parent.getList(RECOVERED_TAG, Tag.TAG_COMPOUND);
        for (Tag raw : recoveredTag) {
            CompoundTag tag = (CompoundTag) raw;
            ItemStack stack = parseStack(registries, tag.get("Stack"));
            if (!stack.isEmpty() && tag.hasUUID("BindingId")) {
                recoveredOutputs.add(new RecoveredOutput(tag.getUUID("BindingId"), stack));
            }
        }
    }

    private static ItemStack parseStack(HolderLookup.Provider registries, Tag tag) {
        if (tag == null) {
            return ItemStack.EMPTY;
        }
        try {
            return ItemStack.parse(registries, tag).orElse(ItemStack.EMPTY);
        } catch (RuntimeException ignored) {
            return ItemStack.EMPTY;
        }
    }

    /**
     * Moves finished outputs into ME storage, several stacks per tick: the next crafting step can
     * only start once the previous step's output is in the network.
     */
    private boolean drainBoundMachineOutput(
            ServerLevel linkerLevel, PatternLinkerBlockEntity linker, int budget) {
        BindingSavedData savedData = BindingSavedData.get(linkerLevel.getServer());
        int returned = 0;
        for (BindingRecord record : savedData.byAnchor(
                net.minecraft.core.GlobalPos.of(linkerLevel.dimension(), linker.getBlockPos()))) {
            BoundMachine machine = boundMachine(linkerLevel, record);
            if (machine == null) {
                continue;
            }
            while (returned < budget && recoveredOutputs.size() < MAX_RECOVERED_STACKS) {
                ItemStack available = machine.adapter().extractAnyOutput(machine.level(), record, true);
                if (available.isEmpty()
                        || linker.insertIntoNetwork(available, Actionable.SIMULATE) != available.getCount()) {
                    break;
                }
                ItemStack extracted = machine.adapter().extractAnyOutput(machine.level(), record, false);
                if (extracted.isEmpty()) {
                    break;
                }
                returned++;
                ItemStack remainder = insertIntoNetwork(linker, extracted);
                int recovered = extracted.getCount() - remainder.getCount();
                if (recovered > 0) {
                    PerformanceMetrics.machineOutputRecovered(recovered);
                }
                if (!remainder.isEmpty()) {
                    recoveredOutputs.add(new RecoveredOutput(record.bindingId(), remainder));
                    break;
                }
            }
            if (returned >= budget || recoveredOutputs.size() >= MAX_RECOVERED_STACKS) {
                break;
            }
        }
        return returned > 0;
    }

    private boolean flushRecoveredOutputs(PatternLinkerBlockEntity linker) {
        for (int index = 0; index < recoveredOutputs.size(); index++) {
            RecoveredOutput output = recoveredOutputs.get(index);
            ItemStack remainder = insertIntoNetwork(linker, output.stack);
            int recovered = output.stack.getCount() - remainder.getCount();
            if (recovered <= 0) {
                continue;
            }
            PerformanceMetrics.machineOutputRecovered(recovered);
            if (remainder.isEmpty()) {
                recoveredOutputs.remove(index);
            } else {
                recoveredOutputs.set(index, new RecoveredOutput(output.bindingId, remainder));
            }
            return true;
        }
        return false;
    }

    /**
     * Frees dispatched crafts so the machine can take its next recipe. A craft is released when
     * its machine is provably done (no recipe input left, no output waiting) or, as an upper
     * bound for machines that cannot report that, when its processing-time timer runs out.
     * Waiting for the timer alone held every machine for processing time + 2 s even when it had
     * long finished, which stalled the next step of a crafting chain.
     */
    private boolean releaseFinishedCrafts(ServerLevel linkerLevel, int budget) {
        BindingSavedData savedData = BindingSavedData.get(linkerLevel.getServer());
        int before = pending.size();
        pending.removeIf(craft -> {
            boolean release = savedData.find(craft.bindingId)
                    .map(binding -> linkerLevel.getServer().getLevel(binding.target().dimension()))
                    .map(level -> level.getGameTime() >= craft.releaseAt)
                    .orElse(true);
            if (release) {
                decrementWork(craft.bindingId, craft.patternKey);
                forgetPending(craft.bindingId);
            }
            return release;
        });
        java.util.Set<UUID> idle = idleMachines(linkerLevel, savedData, budget);
        if (!idle.isEmpty()) {
            pending.removeIf(craft -> {
                if (!idle.contains(craft.bindingId)) {
                    return false;
                }
                decrementWork(craft.bindingId, craft.patternKey);
                forgetPending(craft.bindingId);
                return true;
            });
        }
        return before != pending.size();
    }

    /** Machines with pending crafts that are done, checking a bounded, rotating subset per tick. */
    private java.util.Set<UUID> idleMachines(ServerLevel linkerLevel, BindingSavedData savedData, int budget) {
        if (pending.isEmpty()) {
            return java.util.Set.of();
        }
        List<UUID> candidates = pending.stream().map(PendingCraft::bindingId).distinct().toList();
        int checks = Math.min(budget, candidates.size());
        int start = Math.floorMod(idleCheckCursor, candidates.size());
        idleCheckCursor = start + checks;
        java.util.Set<UUID> idle = new java.util.HashSet<>();
        for (int offset = 0; offset < checks; offset++) {
            UUID bindingId = candidates.get((start + offset) % candidates.size());
            BindingRecord record = savedData.find(bindingId).orElse(null);
            BoundMachine machine = record == null ? null : boundMachine(linkerLevel, record);
            // Cheap input check first; the output probe only runs for machines without input.
            if (machine != null
                    && !machine.adapter().isInputBlocked(machine.level(), record)
                    && machine.adapter().extractAnyOutput(machine.level(), record, true).isEmpty()) {
                idle.add(bindingId);
            }
        }
        return idle;
    }

    private record BoundMachine(ServerLevel level, io.github.langqi99.aeallpattern.machine.MachineAdapter adapter) {
    }

    /** The loaded, unchanged machine of a binding and its adapter, or null. */
    private static BoundMachine boundMachine(ServerLevel linkerLevel, BindingRecord record) {
        ServerLevel targetLevel = linkerLevel.getServer().getLevel(record.target().dimension());
        if (targetLevel == null || !targetLevel.hasChunkAt(record.target().pos())) {
            return null;
        }
        var target = targetLevel.getBlockEntity(record.target().pos());
        ResourceLocation adapterId = ResourceLocation.tryParse(record.adapterId());
        if (target == null || adapterId == null
                || !record.targetFingerprint().equals(BlockEntityFingerprint.of(target))) {
            return null;
        }
        return MachineAdapterRegistry.byId(adapterId)
                .filter(candidate -> candidate.supports(targetLevel, target))
                .map(adapter -> new BoundMachine(targetLevel, adapter))
                .orElse(null);
    }

    private static ItemStack insertIntoNetwork(PatternLinkerBlockEntity linker, ItemStack stack) {
        int inserted = linker.insertIntoNetwork(stack, Actionable.MODULATE);
        if (inserted >= stack.getCount()) {
            return ItemStack.EMPTY;
        }
        ItemStack remainder = stack.copy();
        remainder.shrink(inserted);
        return remainder;
    }

    private record BufferedInput(
            UUID bindingId,
            String patternKey,
            ResourceLocation recipeId,
            List<ItemStack> inputs,
            ItemStack output,
            int processingTicks) {
        private BufferedInput {
            inputs = inputs.stream().map(ItemStack::copy).toList();
        }
    }

    private record PendingCraft(
            UUID bindingId,
            String patternKey,
            ItemStack output,
            long releaseAt) {
    }

    private record RecoveredOutput(UUID bindingId, ItemStack stack) {
        private RecoveredOutput {
            stack = stack.copy();
        }
    }
}
