package io.github.langqi99.aeallpattern.aggregate;

import appeng.api.stacks.GenericStack;
import io.github.langqi99.aeallpattern.AeAllPattern;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

/**
 * Server-owned, paged backing store for aggregate patterns. Items only retain a UUID.
 * A page is deliberately small so large packs never create a monolithic SavedData file.
 */
public final class AggregatePatternLibrary extends SavedData {
    public static final int PAGE_SIZE = 128;
    private static final String INDEX_NAME = AeAllPattern.MOD_ID + "_aggregate_index";
    private static final Factory<AggregatePatternLibrary> FACTORY =
            new Factory<>(AggregatePatternLibrary::new, AggregatePatternLibrary::load);
    private static final Factory<Page> PAGE_FACTORY = new Factory<>(Page::new, Page::load);

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    private final Map<UUID, CatalogSelectionHistory> histories = new LinkedHashMap<>();

    /** Resolve aliases for this view only. Reading a partial catalog must never rewrite an item. */
    public AggregatePatternSelection selectionFor(MinecraftServer server, UUID id, List<AggregateRecipe> recipes,
            AggregatePatternSelection selection) {
        var history = histories.get(id);
        return history == null ? selection : history.resolve(server.registryAccess(), recipes, selection);
    }

    private void rememberChange(MinecraftServer server, Entry entry, String hash, List<AggregateRecipe> updated) {
        if (entry == null || entry.contentHash().equals(hash)) return;
        UUID id = entry.libraryId();
        recipes(server, id).ifPresent(before -> histories.computeIfAbsent(id, ignored -> new CatalogSelectionHistory())
                .replace(server.registryAccess(), before, updated));
    }

    public static AggregatePatternLibrary get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, INDEX_NAME);
    }

    public AggregatePatternRef put(
            MinecraftServer server,
            ResourceLocation catalystId,
            String machineTranslationKey,
            List<AggregateRecipe> recipes) {
        return put(server, catalystId, machineTranslationKey, "", recipes);
    }

    /**
     * Creates or updates the catalog for one machine variant.
     *
     * <p>A machine whose state picks between different recipe categories must not share a catalog
     * with its other states: the rotary condensentrator runs either condensentrating or
     * decondensentrating recipes, and a shared entry would silently overwrite the item generated
     * for the other direction.</p>
     */
    public AggregatePatternRef put(
            MinecraftServer server,
            ResourceLocation catalystId,
            String machineTranslationKey,
            String variant,
            List<AggregateRecipe> recipes) {
        if (recipes.isEmpty() || recipes.size() > AggregatePatternData.configuredRecipeLimit()) {
            throw new IllegalArgumentException("invalid aggregate library recipe count: " + recipes.size());
        }
        String hash = contentHash(recipes);
        Entry entry = entries.values().stream()
                .filter(candidate -> candidate.catalystId().equals(catalystId)
                        && candidate.variant().equals(variant)
                        && candidate.batchCount() == 1)
                .findFirst().orElse(null);
        UUID id = entry == null ? UUID.randomUUID() : entry.libraryId();
        rememberChange(server, entry, hash, recipes);
        int pageCount = Math.ceilDiv(recipes.size(), PAGE_SIZE);
        var storage = server.overworld().getDataStorage();
        for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
            int from = pageIndex * PAGE_SIZE;
            int to = Math.min(recipes.size(), from + PAGE_SIZE);
            storage.set(pageName(id, pageIndex), new Page(recipes.subList(from, to)));
        }
        Entry updated = new Entry(id, catalystId, machineTranslationKey, hash, recipes.size(), pageCount,
                hash, recipes.size(), 0, 1, recipes.size(), variant);
        entries.put(id, updated);
        setDirty();
        return updated.toRef();
    }

    /** Replaces one existing single-item catalog while keeping every item reference valid. */
    public AggregatePatternRef replace(
            MinecraftServer server,
            UUID libraryId,
            ResourceLocation catalystId,
            String machineTranslationKey,
            List<AggregateRecipe> recipes) {
        Entry existing = entries.get(libraryId);
        if (existing == null || existing.batchCount() != 1
                || !existing.catalystId().equals(catalystId)) {
            throw new IllegalArgumentException("aggregate library entry cannot be refreshed: " + libraryId);
        }
        if (recipes.size() > AggregatePatternData.configuredRecipeLimit()) {
            throw new IllegalArgumentException("invalid aggregate library recipe count: " + recipes.size());
        }
        String hash = contentHash(recipes);
        rememberChange(server, existing, hash, recipes);
        int pageCount = Math.ceilDiv(recipes.size(), PAGE_SIZE);
        var storage = server.overworld().getDataStorage();
        for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
            int from = pageIndex * PAGE_SIZE;
            int to = Math.min(recipes.size(), from + PAGE_SIZE);
            storage.set(pageName(libraryId, pageIndex), new Page(recipes.subList(from, to)));
        }
        Entry updated = new Entry(
                libraryId, catalystId, machineTranslationKey, hash, recipes.size(), pageCount,
                hash, Math.max(1, recipes.size()), 0, 1, recipes.size(), existing.variant());
        entries.put(libraryId, updated);
        setDirty();
        return updated.toRef();
    }

    public Optional<List<AggregateRecipe>> recipes(MinecraftServer server, UUID libraryId) {
        Entry entry = entries.get(libraryId);
        if (entry == null) {
            return Optional.empty();
        }
        List<AggregateRecipe> recipes = new ArrayList<>(entry.recipeCount());
        var storage = server.overworld().getDataStorage();
        for (int pageIndex = 0; pageIndex < entry.pageCount(); pageIndex++) {
            Page page = storage.get(PAGE_FACTORY, pageName(libraryId, pageIndex));
            if (page == null) {
                AeAllPattern.LOGGER.warn("Missing aggregate pattern page {} for {}", pageIndex, libraryId);
                return Optional.empty();
            }
            recipes.addAll(page.recipes());
        }
        if (recipes.size() != entry.recipeCount()) {
            return Optional.empty();
        }
        return Optional.of(List.copyOf(recipes));
    }

    public Optional<Entry> find(UUID libraryId) {
        return Optional.ofNullable(entries.get(libraryId));
    }

    public Collection<Entry> entries() {
        return List.copyOf(entries.values());
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        entries.values().stream().sorted(Comparator.comparing(Entry::libraryId)).forEach(entry -> {
            CompoundTag raw = new CompoundTag();
            raw.putUUID("LibraryId", entry.libraryId());
            raw.putString("CatalystId", entry.catalystId().toString());
            raw.putString("MachineTranslationKey", entry.machineTranslationKey());
            raw.putString("Variant", entry.variant());
            raw.putString("ContentHash", entry.contentHash());
            raw.putInt("RecipeCount", entry.recipeCount());
            raw.putInt("PageCount", entry.pageCount());
            raw.putString("SeriesHash", entry.seriesHash());
            raw.putInt("BatchSize", entry.batchSize());
            raw.putInt("BatchIndex", entry.batchIndex());
            raw.putInt("BatchCount", entry.batchCount());
            raw.putInt("TotalRecipeCount", entry.totalRecipeCount());
            var history = histories.get(entry.libraryId());
            if (history != null) history.save(raw);
            list.add(raw);
        });
        tag.put("Entries", list);
        return tag;
    }

    private static AggregatePatternLibrary load(CompoundTag tag, HolderLookup.Provider registries) {
        AggregatePatternLibrary library = new AggregatePatternLibrary();
        for (Tag rawTag : tag.getList("Entries", Tag.TAG_COMPOUND)) {
            CompoundTag raw = (CompoundTag) rawTag;
            try {
                ResourceLocation catalyst = ResourceLocation.parse(raw.getString("CatalystId"));
                String contentHash = raw.getString("ContentHash");
                int recipeCount = raw.getInt("RecipeCount");
                boolean numbered = raw.contains("BatchCount", Tag.TAG_INT);
                Entry entry = new Entry(
                        raw.getUUID("LibraryId"), catalyst,
                        raw.getString("MachineTranslationKey"), contentHash,
                        recipeCount, raw.getInt("PageCount"),
                        numbered ? raw.getString("SeriesHash") : contentHash,
                        numbered ? raw.getInt("BatchSize") : Math.max(1, recipeCount),
                        numbered ? raw.getInt("BatchIndex") : 0,
                        numbered ? raw.getInt("BatchCount") : 1,
                        numbered ? raw.getInt("TotalRecipeCount") : recipeCount,
                        // Older saves have no variant; they only ever held one catalog per machine.
                        raw.contains("Variant", Tag.TAG_STRING) ? raw.getString("Variant") : "");
                library.entries.put(entry.libraryId(), entry);
                if (raw.contains("SelectionHistory", Tag.TAG_COMPOUND)) {
                    library.histories.put(entry.libraryId(), CatalogSelectionHistory.load(raw));
                }
            } catch (RuntimeException error) {
                AeAllPattern.LOGGER.warn("Skipping unreadable aggregate library entry", error);
            }
        }
        return library;
    }

    public static String contentHash(List<AggregateRecipe> recipes) {
        // Evidence changes must invalidate expansion caches without changing recipe IDs,
        // which are also the player's persistent selection keys.
        return hashPatternIds(recipes.stream().map(recipe -> {
            if (recipe.inputSlots().stream().noneMatch(AggregateInputSlot::viewerCatalyst)) return recipe.patternId();
            String signature = recipe.inputSlots().stream().map(slot -> slot.viewerCatalyst() ? "1" : "0")
                    .reduce("", String::concat);
            return recipe.patternId() + ":viewer-catalysts:" + signature;
        }).sorted().toList());
    }

    private static String hashPatternIds(List<String> patternIds) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            patternIds.forEach(patternId -> {
                digest.update(patternId.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            });
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required", impossible);
        }
    }

    private static String pageName(UUID id, int page) {
        return AeAllPattern.MOD_ID + "_aggregate_" + id.toString().replace("-", "") + "_" + page;
    }

    public record Entry(
            UUID libraryId,
            ResourceLocation catalystId,
            String machineTranslationKey,
            String contentHash,
            int recipeCount,
            int pageCount,
            String seriesHash,
            int batchSize,
            int batchIndex,
            int batchCount,
            int totalRecipeCount,
            String variant) {
        /** Variant of a machine that only runs one recipe set. */
        public static final String DEFAULT_VARIANT = "";

        /** Convenience for the single-state machines, which are the vast majority. */
        public Entry(
                UUID libraryId,
                ResourceLocation catalystId,
                String machineTranslationKey,
                String contentHash,
                int recipeCount,
                int pageCount,
                String seriesHash,
                int batchSize,
                int batchIndex,
                int batchCount,
                int totalRecipeCount) {
            this(libraryId, catalystId, machineTranslationKey, contentHash, recipeCount, pageCount,
                    seriesHash, batchSize, batchIndex, batchCount, totalRecipeCount, DEFAULT_VARIANT);
        }

        public Entry {
            if (recipeCount < 0 || pageCount != Math.ceilDiv(recipeCount, PAGE_SIZE)) {
                throw new IllegalArgumentException("invalid aggregate library metadata");
            }
            if (variant == null) {
                throw new IllegalArgumentException("invalid aggregate library variant");
            }
            if (recipeCount == 0) {
                if (seriesHash == null || seriesHash.length() != 64 || batchSize != 1
                        || batchIndex != 0 || batchCount != 1 || totalRecipeCount != 0) {
                    throw new IllegalArgumentException("invalid empty aggregate library metadata");
                }
            } else {
                validateBatch(seriesHash, batchSize, batchIndex, batchCount, totalRecipeCount, recipeCount);
            }
        }

        public AggregatePatternRef toRef() {
            return new AggregatePatternRef(libraryId, catalystId);
        }
    }

    private static void validateBatch(
            String seriesHash,
            int batchSize,
            int batchIndex,
            int batchCount,
            int totalRecipeCount,
            int recipeCount) {
        boolean legacyOversizedSingle = batchCount == 1 && batchIndex == 0
                && totalRecipeCount == recipeCount && batchSize == recipeCount;
        if (seriesHash == null || seriesHash.length() != 64
                || batchSize < 1
                || (batchSize > AggregatePatternData.MAX_RECIPES && !legacyOversizedSingle)
                || batchIndex < 0 || batchCount < 1 || batchIndex >= batchCount
                || totalRecipeCount < 1 || batchCount != Math.ceilDiv(totalRecipeCount, batchSize)) {
            throw new IllegalArgumentException("invalid aggregate batch metadata");
        }
        long start = (long) batchIndex * batchSize;
        int expectedRecipeCount = (int) Math.min(batchSize, totalRecipeCount - start);
        if (expectedRecipeCount != recipeCount) {
            throw new IllegalArgumentException("invalid aggregate batch recipe count: " + recipeCount);
        }
    }

    private static final class Page extends SavedData {
        private final List<AggregateRecipe> recipes;

        private Page() {
            this.recipes = List.of();
        }

        private Page(List<AggregateRecipe> recipes) {
            this(recipes, true);
        }

        private Page(List<AggregateRecipe> recipes, boolean dirty) {
            this.recipes = List.copyOf(recipes);
            if (dirty) {
                setDirty();
            }
        }

        private List<AggregateRecipe> recipes() {
            return recipes;
        }

        @Override
        public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
            ListTag recipeTags = new ListTag();
            for (AggregateRecipe recipe : recipes) {
                CompoundTag raw = new CompoundTag();
                raw.putString("PatternId", recipe.patternId());
                raw.putString("RecipeId", recipe.recipeId().toString());
                raw.putString("Kind", recipe.kind().serializedName());
                raw.putInt("ProcessingTicks", recipe.processingTicks());
                raw.putInt("ProbabilisticOutputMask", recipe.probabilisticOutputMask());
                ListTag inputs = new ListTag();
                recipe.inputs().forEach(stack -> inputs.add(GenericStack.writeTag(registries, stack)));
                raw.put("GenericInputs", inputs);
                ListTag inputSlots = new ListTag();
                for (AggregateInputSlot slot : recipe.inputSlots()) {
                    CompoundTag slotTag = new CompoundTag();
                    ListTag alternatives = new ListTag();
                    slot.alternatives().forEach(stack ->
                            alternatives.add(GenericStack.writeTag(registries, stack)));
                    slotTag.put("Alternatives", alternatives);
                    slot.itemTag().ifPresent(tagId -> slotTag.putString("ItemTag", tagId.toString()));
                    slotTag.putBoolean("ViewerCatalyst", slot.viewerCatalyst());
                    inputSlots.add(slotTag);
                }
                raw.put("InputSlots", inputSlots);
                ListTag outputs = new ListTag();
                recipe.outputs().forEach(stack -> outputs.add(GenericStack.writeTag(registries, stack)));
                raw.put("GenericOutputs", outputs);
                recipeTags.add(raw);
            }
            tag.put("Recipes", recipeTags);
            return tag;
        }

        private static Page load(CompoundTag tag, HolderLookup.Provider registries) {
            List<AggregateRecipe> recipes = new ArrayList<>();
            for (Tag recipeTag : tag.getList("Recipes", Tag.TAG_COMPOUND)) {
                CompoundTag raw = (CompoundTag) recipeTag;
                try {
                    List<GenericStack> inputs = parseStacks(raw, "GenericInputs", "Inputs", registries);
                    List<AggregateInputSlot> inputSlots = parseInputSlots(raw, inputs, registries);
                    List<GenericStack> outputs = parseStacks(raw, "GenericOutputs", "Outputs", registries);
                    recipes.add(new AggregateRecipe(
                            raw.getString("PatternId"),
                            ResourceLocation.parse(raw.getString("RecipeId")),
                            AggregatePatternKind.fromName(raw.getString("Kind")),
                            inputs, inputSlots, outputs,
                            raw.getInt("ProbabilisticOutputMask"),
                            raw.getInt("ProcessingTicks")));
                } catch (RuntimeException error) {
                    AeAllPattern.LOGGER.warn("Skipping unreadable aggregate recipe page entry", error);
                }
            }
            return new Page(recipes, false);
        }

        private static List<GenericStack> parseStacks(
                CompoundTag recipe, String genericName, String legacyName, HolderLookup.Provider registries) {
            boolean generic = recipe.contains(genericName, Tag.TAG_LIST);
            ListTag tags = recipe.getList(generic ? genericName : legacyName, Tag.TAG_COMPOUND);
            List<GenericStack> stacks = new ArrayList<>(tags.size());
            for (Tag raw : tags) {
                GenericStack stack;
                if (generic) {
                    stack = GenericStack.readTag(registries, (CompoundTag) raw);
                } else {
                    ItemStack item = ItemStack.parse(registries, raw).orElse(ItemStack.EMPTY);
                    stack = item.isEmpty() ? null : GenericStack.fromItemStack(item);
                }
                if (stack == null || stack.what() == null || stack.amount() <= 0) {
                    throw new IllegalArgumentException("empty stack in aggregate page");
                }
                stacks.add(stack);
            }
            return stacks;
        }

        private static List<AggregateInputSlot> parseInputSlots(
                CompoundTag recipe,
                List<GenericStack> legacyInputs,
                HolderLookup.Provider registries) {
            if (!recipe.contains("InputSlots", Tag.TAG_LIST)) {
                return legacyInputs.stream().map(AggregateInputSlot::exact).toList();
            }
            List<AggregateInputSlot> slots = new ArrayList<>();
            for (Tag rawSlot : recipe.getList("InputSlots", Tag.TAG_COMPOUND)) {
                CompoundTag slotTag = (CompoundTag) rawSlot;
                List<GenericStack> alternatives = new ArrayList<>();
                for (Tag rawAlternative : slotTag.getList("Alternatives", Tag.TAG_COMPOUND)) {
                    GenericStack stack = GenericStack.readTag(registries, (CompoundTag) rawAlternative);
                    if (stack == null || stack.what() == null || stack.amount() <= 0) {
                        throw new IllegalArgumentException("empty alternative in aggregate input slot");
                    }
                    alternatives.add(stack);
                }
                Optional<ResourceLocation> itemTag = slotTag.contains("ItemTag", Tag.TAG_STRING)
                        ? Optional.of(ResourceLocation.parse(slotTag.getString("ItemTag")))
                        : Optional.empty();
                slots.add(AggregateInputSlot.fromSavedData(alternatives, itemTag)
                        .withViewerCatalyst(slotTag.getBoolean("ViewerCatalyst")));
            }
            return List.copyOf(slots);
        }
    }
}
