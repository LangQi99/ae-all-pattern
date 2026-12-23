package io.github.langqi99.aeallpattern.network;

import io.github.langqi99.aeallpattern.aggregate.AggregatePatternData;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternLibrary;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderRefreshService;
import io.github.langqi99.aeallpattern.aggregate.AggregateRecipe;
import io.github.langqi99.aeallpattern.compat.mekanism.RotaryCondensentratorSupport;
import io.github.langqi99.aeallpattern.machine.MachineAdapterRegistry;
import io.github.langqi99.aeallpattern.machine.MachineTargetResolver;
import io.github.langqi99.aeallpattern.recipe.RecipeIndexService;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** Validates and assembles bounded JEI scan pages before updating the server library. */
@SuppressWarnings("deprecation")
public final class AggregateGenerationService {
    private static final long UPLOAD_TIMEOUT_TICKS = 20L * 120L;
    private static final Map<UploadKey, Upload> UPLOADS = new HashMap<>();

    private AggregateGenerationService() {
    }

    public static void handle(GenerateAggregatePayload payload, ServerPlayer player) {
        long now = player.level().getGameTime();
        UPLOADS.entrySet().removeIf(entry -> now - entry.getValue().lastUpdateTick > UPLOAD_TIMEOUT_TICKS);
        if (payload.generation() != RecipeIndexService.generation()) {
            UPLOADS.remove(new UploadKey(player.getUUID(), payload.uploadId()));
            if (payload.pageIndex() == 0) AggregateMetadataSyncService.send(player);
            return;
        }
        if (!validTarget(payload, player)) {
            return;
        }
        if (payload.totalRecipeCount() > AggregatePatternData.configuredRecipeLimit()) {
            return;
        }

        UploadKey key = new UploadKey(player.getUUID(), payload.uploadId());
        Upload upload = UPLOADS.computeIfAbsent(key, ignored -> new Upload(payload, now));
        if (!upload.matches(payload) || !upload.add(payload, now)) {
            UPLOADS.remove(key);
            return;
        }
        if (!upload.complete()) {
            return;
        }
        UPLOADS.remove(key);
        List<AggregateRecipe> recipes = upload.flatten();
        if (recipes.size() != payload.totalRecipeCount()) {
            return;
        }
        var library = AggregatePatternLibrary.get(Objects.requireNonNull(player.getServer()));
        boolean refresh = payload.replacementLibraryId() != null;
        // Two viewers can finish scanning the same catalog out of order on login.
        if (refresh && !AggregateStartupRefreshState.isRequired(player.getServer(), payload.replacementLibraryId())) {
            AggregateMetadataSyncService.send(player);
            return;
        }
        var ref = refresh
                ? library.replace(player.getServer(), payload.replacementLibraryId(),
                        payload.catalystId(), payload.machineTranslationKey(), recipes)
                : library.put(player.getServer(), payload.catalystId(),
                        payload.machineTranslationKey(), machineVariant(player.serverLevel(), payload), recipes);
        AggregateStartupRefreshState.markComplete(player.getServer(), ref.libraryId());
        AggregatePatternExpander.clearCaches();
        AggregateProviderRefreshService.requestRefresh(player.getServer());
        AggregateMetadataSyncService.sendToOnlinePlayers(player.getServer());

        if (refresh) {
            return;
        }

        ItemStack aggregate = new ItemStack(ModItems.AGGREGATE_PATTERN.get());
        aggregate.set(ModDataComponents.AGGREGATE_PATTERN.get(), ref);
        if (!player.addItem(aggregate)) {
            player.drop(aggregate, false);
        }
        player.level().playSound(
                null, payload.machinePos(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.6F, 1.25F);
        player.displayClientMessage(Component.translatable(
                "message.aeallpattern.generator.created",
                Component.translatable(payload.machineTranslationKey()), recipes.size()), true);
    }

    /**
     * The machine state that decides which recipe set a catalog holds.
     *
     * <p>Only state-dependent machines have one: the rotary condensentrator runs either
     * condensentrating or decondensentrating recipes, and both catalogs must survive side by side
     * instead of overwriting each other. Read from the server, which owns the rotary mode.</p>
     */
    private static String machineVariant(ServerLevel level, GenerateAggregatePayload payload) {
        if (!RotaryCondensentratorSupport.isRotaryCondensentrator(payload.catalystId())) {
            return AggregatePatternLibrary.Entry.DEFAULT_VARIANT;
        }
        BlockPos pos = MachineTargetResolver.resolvePosition(level, payload.machinePos());
        Boolean direction = RotaryCondensentratorSupport.condensentrating(level, pos);
        if (direction == null) {
            return "unknown";
        }
        return direction
                ? RotaryCondensentratorSupport.CONDENSENTRATING
                : RotaryCondensentratorSupport.DECONDENSENTRATING;
    }

    private static boolean validTarget(GenerateAggregatePayload payload, ServerPlayer player) {
        if (payload.replacementLibraryId() != null) {
            return AggregatePatternLibrary.get(Objects.requireNonNull(player.getServer()))
                    .find(payload.replacementLibraryId())
                    .filter(entry -> entry.batchCount() == 1 && entry.variant().isEmpty())
                    .filter(entry -> !RotaryCondensentratorSupport.isRotaryCondensentrator(entry.catalystId()))
                    .filter(entry -> entry.catalystId().equals(payload.catalystId()))
                    .filter(entry -> entry.machineTranslationKey().equals(payload.machineTranslationKey()))
                    .isPresent();
        }
        // The client scan runs across many ticks, so the player legitimately walks away from
        // the machine while it completes. Enforce the machine identity instead of proximity:
        // the clicked block must still be the same block, and the player must still hold the
        // generator item.
        if (!holdsGenerator(player)
                || !player.level().hasChunkAt(payload.machinePos())) {
            return false;
        }
        var block = player.level().getBlockState(payload.machinePos()).getBlock();
        if (!BuiltInRegistries.BLOCK.getKey(block).equals(payload.catalystId())
                || !block.getDescriptionId().equals(payload.machineTranslationKey())) {
            return false;
        }
        // Exact server-side adapters own their recipe catalog. Do not let a client
        // JEI scan create a second, category-wide aggregate for the same machine.
        var target = player.level().getBlockEntity(payload.machinePos());
        // Blocks without block entities (currently the crafting table) use native AE
        // crafting patterns and have no server-side machine adapter to validate.
        return target == null || MachineAdapterRegistry.find(player.serverLevel(), target).isEmpty();
    }

    private static boolean holdsGenerator(ServerPlayer player) {
        return player.getMainHandItem().is(ModItems.ALL_PATTERN_GENERATOR.get())
                || player.getOffhandItem().is(ModItems.ALL_PATTERN_GENERATOR.get());
    }

    private record UploadKey(UUID playerId, UUID uploadId) {
    }

    private static final class Upload {
        private final BlockPos machinePos;
        private final ResourceLocation catalystId;
        private final String machineKey;
        private final UUID replacementLibraryId;
        private final long generation;
        private final int pageCount;
        private final int totalRecipeCount;
        private final Map<Integer, List<AggregateRecipe>> pages = new HashMap<>();
        private long lastUpdateTick;

        private Upload(GenerateAggregatePayload first, long now) {
            generation = first.generation();
            machinePos = first.machinePos();
            catalystId = first.catalystId();
            machineKey = first.machineTranslationKey();
            replacementLibraryId = first.replacementLibraryId();
            pageCount = first.pageCount();
            totalRecipeCount = first.totalRecipeCount();
            lastUpdateTick = now;
        }

        private boolean matches(GenerateAggregatePayload page) {
            return generation == page.generation() && machinePos.equals(page.machinePos())
                    && catalystId.equals(page.catalystId())
                    && machineKey.equals(page.machineTranslationKey())
                    && Objects.equals(replacementLibraryId, page.replacementLibraryId())
                    && pageCount == page.pageCount()
                    && totalRecipeCount == page.totalRecipeCount();
        }

        private boolean add(GenerateAggregatePayload page, long now) {
            List<AggregateRecipe> previous = pages.get(page.pageIndex());
            if (previous != null && !previous.equals(page.recipes())) {
                return false;
            }
            pages.put(page.pageIndex(), page.recipes());
            lastUpdateTick = now;
            return true;
        }

        private boolean complete() {
            return pages.size() == pageCount;
        }

        private List<AggregateRecipe> flatten() {
            List<AggregateRecipe> recipes = new ArrayList<>(totalRecipeCount);
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                recipes.addAll(pages.get(pageIndex));
            }
            return List.copyOf(recipes);
        }
    }
}
