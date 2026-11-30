package io.github.langqi99.aeallpattern.machine;

import appeng.api.networking.IManagedGridNode;
import io.github.langqi99.aeallpattern.AeAllPattern;
import io.github.langqi99.aeallpattern.aggregate.AggregateProviderRefreshService;
import io.github.langqi99.aeallpattern.registry.ModDataComponents;
import io.github.langqi99.aeallpattern.registry.ModItems;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Dependency-free bridge for aggregate patterns in PackagedAuto's ME packaging provider. */
public final class PackagedAutoAggregateCompat {
    /** Handlers restored from NBT before their block entity was attached to a level. */
    private static final Set<Object> AWAITING_LEVEL = Collections.newSetFromMap(new WeakHashMap<>());

    private PackagedAutoAggregateCompat() {
    }

    public static boolean isAggregatePattern(ItemStack stack) {
        return stack.is(ModItems.AGGREGATE_PATTERN.get())
                && ModDataComponents.hasAggregatePattern(stack);
    }

    public static boolean hasAggregatePattern(Object provider) {
        try {
            Object handler = provider.getClass().getMethod("getItemHandler").invoke(provider);
            ItemStack stack = (ItemStack) handler.getClass()
                    .getMethod("getStackInSlot", int.class).invoke(handler, 0);
            return isAggregatePattern(stack);
        } catch (ReflectiveOperationException | RuntimeException error) {
            AeAllPattern.LOGGER.debug("Failed to inspect ME packaging provider pattern", error);
            return false;
        }
    }

    public static void refreshRecipeList(Object handler) {
        try {
            ItemStack stack = (ItemStack) handler.getClass()
                    .getMethod("getStackInSlot", int.class).invoke(handler, 0);
            if (!isAggregatePattern(stack)) {
                return;
            }
            Object provider = blockEntityOf(handler);
            if (!(provider instanceof BlockEntity blockEntity)) {
                return;
            }
            if (blockEntity.getLevel() == null) {
                // World and chunk loading read the inventory before the level is set, so
                // the recipes cannot be expanded yet. Retry on a later server tick.
                synchronized (AWAITING_LEVEL) {
                    AWAITING_LEVEL.add(handler);
                }
                return;
            }
            if (!(blockEntity.getLevel() instanceof ServerLevel level) || blockEntity.isRemoved()) {
                return;
            }
            // Datapack reloads and replaced library entries must reach this provider too.
            AggregateProviderRefreshService.track(
                    level.getServer(), handler, PackagedAutoAggregateCompat::refreshRecipeList);
            @SuppressWarnings("unchecked")
            List<Object> recipeList = (List<Object>) provider.getClass().getField("recipeList").get(provider);
            recipeList.clear();
            recipeList.addAll(PackagedCraftingAdapter.packageRecipeInfos(level, stack));
            provider.getClass().getMethod("postPatternChange").invoke(provider);
        } catch (ReflectiveOperationException | RuntimeException error) {
            AeAllPattern.LOGGER.debug("Failed to refresh aggregate recipes in ME packaging provider", error);
        }
    }

    /** Expands the recipes of providers whose level was attached after their inventory loaded. */
    public static void tickServer() {
        List<Object> ready = new ArrayList<>();
        synchronized (AWAITING_LEVEL) {
            for (Iterator<Object> iterator = AWAITING_LEVEL.iterator(); iterator.hasNext();) {
                Object handler = iterator.next();
                try {
                    if (blockEntityOf(handler) instanceof BlockEntity blockEntity
                            && blockEntity.getLevel() != null) {
                        ready.add(handler);
                        iterator.remove();
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    AeAllPattern.LOGGER.debug("Failed to inspect a pending ME packaging provider", error);
                    iterator.remove();
                }
            }
        }
        ready.forEach(PackagedAutoAggregateCompat::refreshRecipeList);
    }

    private static Object blockEntityOf(Object handler) throws ReflectiveOperationException {
        Field blockEntityField = handler.getClass().getField("blockEntity");
        return blockEntityField.get(handler);
    }

    public static List<?> usePackageWorkflow(Object provider, List<?> originalPatterns) {
        if (!hasAggregatePattern(provider)) {
            return originalPatterns;
        }
        try {
            Object nodeObject = provider.getClass().getMethod("getMainNode").invoke(provider);
            if (!(nodeObject instanceof IManagedGridNode node) || !node.isActive()
                    || !(provider instanceof BlockEntity blockEntity)
                    || !(blockEntity.getLevel() instanceof ServerLevel level)) {
                return List.of();
            }

            ClassLoader loader = provider.getClass().getClassLoader();
            Class<?> recipeInfoType = Class.forName("thelm.packagedauto.api.IPackageRecipeInfo", false, loader);
            Class<?> packageDetails = Class.forName(
                    "thelm.packagedauto.integration.appeng.recipe.PackageCraftingPatternDetails", false, loader);
            Class<?> recipeDetails = Class.forName(
                    "thelm.packagedauto.integration.appeng.recipe.RecipeCraftingPatternDetails", false, loader);
            Method isCraftable = recipeInfoType.getMethod("isCraftable");
            Method isPackageable = recipeInfoType.getMethod("isPackageable");
            Method getPatterns = recipeInfoType.getMethod("getPatterns");
            Method getExtraPatterns = recipeInfoType.getMethod("getExtraPatterns");

            List<?> recipes = (List<?>) provider.getClass().getField("recipeList").get(provider);
            List<Object> result = new ArrayList<>();
            for (Object recipe : recipes) {
                if ((boolean) isPackageable.invoke(recipe)) {
                    addPackagePatterns(result, (List<?>) getPatterns.invoke(recipe), packageDetails,
                            level.registryAccess());
                    addPackagePatterns(result, (List<?>) getExtraPatterns.invoke(recipe), packageDetails,
                            level.registryAccess());
                }
                if ((boolean) isCraftable.invoke(recipe)) {
                    result.add(newPatternDetails(recipeDetails, recipe, level.registryAccess()));
                }
            }
            return result;
        } catch (ReflectiveOperationException | RuntimeException error) {
            AeAllPattern.LOGGER.debug("Failed to publish aggregate package workflow", error);
            return originalPatterns;
        }
    }

    private static void addPackagePatterns(
            List<Object> result,
            List<?> patterns,
            Class<?> packageDetails,
            HolderLookup.Provider registries) throws ReflectiveOperationException {
        for (Object pattern : patterns) {
            result.add(newPatternDetails(packageDetails, pattern, registries));
        }
    }

    private static Object newPatternDetails(
            Class<?> detailsType,
            Object recipeOrPattern,
            HolderLookup.Provider registries) throws ReflectiveOperationException {
        for (Constructor<?> constructor : detailsType.getConstructors()) {
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            if (parameterTypes.length == 2
                    && parameterTypes[0].isInstance(recipeOrPattern)
                    && parameterTypes[1].isInstance(registries)) {
                return constructor.newInstance(recipeOrPattern, registries);
            }
        }
        for (Constructor<?> constructor : detailsType.getConstructors()) {
            Class<?>[] parameterTypes = constructor.getParameterTypes();
            if (parameterTypes.length == 1 && parameterTypes[0].isInstance(recipeOrPattern)) {
                return constructor.newInstance(recipeOrPattern);
            }
        }
        StringBuilder signatures = new StringBuilder();
        for (Constructor<?> constructor : detailsType.getConstructors()) {
            if (!signatures.isEmpty()) {
                signatures.append(", ");
            }
            signatures.append(constructor);
        }
        throw new NoSuchMethodException("No compatible constructor found for " + detailsType.getName()
                + " with " + recipeOrPattern.getClass().getName() + " and " + registries.getClass().getName()
                + "; available: " + signatures);
    }
}
