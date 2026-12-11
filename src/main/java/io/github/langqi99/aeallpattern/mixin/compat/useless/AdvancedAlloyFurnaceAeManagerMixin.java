package io.github.langqi99.aeallpattern.mixin.compat.useless;

import appeng.api.crafting.IPatternDetails;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternExpander;
import io.github.langqi99.aeallpattern.aggregate.AggregatePatternMarkerDetails;
import io.github.langqi99.aeallpattern.compat.CompatLog;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes one aggregate pattern slot publish every child pattern in an alloy furnace. */
@Pseudo
@Mixin(targets = "com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.AdvancedAlloyFurnaceAeManager", remap = false)
public abstract class AdvancedAlloyFurnaceAeManagerMixin {
    @Inject(method = "rebuildPatterns", at = @At("TAIL"), remap = false)
    private void aeallpattern$expandAggregatePatterns(CallbackInfo callback) {
        try {
            Object owner = aeallpattern$field(this, "owner");
            Level level = owner instanceof BlockEntity entity ? entity.getLevel() : null;
            if (level == null || level.isClientSide || !Boolean.TRUE.equals(aeallpattern$invoke(owner, "canPublishPatterns"))) {
                return;
            }
            @SuppressWarnings("unchecked")
            List<IPatternDetails> patterns = (List<IPatternDetails>) aeallpattern$field(this, "patterns");
            patterns.removeIf(AggregatePatternMarkerDetails.class::isInstance);

            Object stacks = aeallpattern$invoke(owner, "getPatternStacks");
            if (!(stacks instanceof Iterable<?> iterable)) {
                return;
            }
            for (Object value : iterable) {
                if (value instanceof ItemStack stack) {
                    for (IPatternDetails pattern : AggregatePatternExpander.expand(stack, level)) {
                        if (aeallpattern$accepts(owner, pattern)) {
                            patterns.add(pattern);
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            CompatLog.warnOnce(getClass(), "Could not expand aggregate patterns for an advanced alloy furnace", error);
        }
    }

    @Unique
    private static Object aeallpattern$field(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    @Unique
    private static Object aeallpattern$invoke(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        return method.invoke(target);
    }

    @Unique
    private static boolean aeallpattern$accepts(Object owner, IPatternDetails pattern) throws ReflectiveOperationException {
        Method method = owner.getClass().getMethod("acceptsPattern", IPatternDetails.class);
        return Boolean.TRUE.equals(method.invoke(owner, pattern));
    }
}
