package io.github.langqi99.aeallpattern.mixin;

import io.github.langqi99.aeallpattern.compat.CompatReport;
import io.github.langqi99.aeallpattern.compat.InjectorTargetCheck;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class AeAllPatternMixinPlugin implements IMixinConfigPlugin {
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith("ClientJeiAggregateScannerMixin")) {
            return loaded("emi") && loaded("toomanyrecipeviewers");
        }
        String modId = requiredMod(mixin);
        if (modId == null) {
            return true;
        }
        boolean apply = loaded(modId);
        if (mixin.endsWith("ExtendedAePlusAdvAggregatePushMixin")) {
            apply = apply && loaded("advanced_ae");
        }
        if (apply && mixin.endsWith("ECOCraftingPatternBusBlockEntityMixin")) {
            apply = !ecoHasCatalog();
        } else if (apply && mixin.endsWith("ECOCraftingPatternBusCatalogMixin")) {
            apply = ecoHasCatalog();
        }
        if (apply) {
            CompatReport.markExpected(modId, mixin);
        }
        return apply;
    }

    /** Mod id an addon mixin depends on, or null for core mixins that always apply. */
    static String requiredMod(String mixin) {
        if (mixin.contains("Ae2cs")) {
            return "ae2cs";
        }
        if (mixin.endsWith("ECOCraftingPatternBusBlockEntityMixin")
                || mixin.endsWith("ECOCraftingPatternBusCatalogMixin")) {
            return "neoecoae";
        }
        if (mixin.endsWith("MePatternAssemblyBlockEntityMixin")) {
            return "useless_mod";
        }
        if (mixin.endsWith("MatrixPatternStorageBlockEntityMixin")) {
            return "ae2lt";
        }
        if (mixin.startsWith("io.github.langqi99.aeallpattern.mixin.ExtendedAePlus")) {
            return "extendedae_plus";
        }
        if (mixin.startsWith("io.github.langqi99.aeallpattern.mixin.ExtendedAe")) {
            return "extendedae";
        }
        if (mixin.endsWith("PigmeePatternProviderBlockEntityMixin")) {
            return "ae2lt";
        }
        if (mixin.endsWith("AdvPatternProviderLogicMixin")
                || mixin.endsWith("AdvPatternEncoderMenuMixin")
                || mixin.endsWith("AdvCraftingCpuLogicMixin")) {
            return "advanced_ae";
        }
        if (mixin.endsWith("StablePatternProviderLogicMixin")) {
            return "ae2ltpp";
        }
        if (mixin.endsWith("OverloadedProviderPatternCatalogMixin")) {
            return "ae2lt";
        }
        if (mixin.endsWith("MegaPatternProviderBlockMixin")) {
            return "megacells";
        }
        if (mixin.endsWith("AdvancedAlloyFurnaceAeManagerMixin")) {
            return "useless_mod";
        }
        if (mixin.endsWith("PackagedAutoPackagingProviderItemHandlerMixin")
                || mixin.endsWith("PackagedAutoPackagingProviderBlockEntityMixin")) {
            return "packagedauto";
        }
        return null;
    }
    private static boolean loaded(String modId) {
        return FMLLoader.getLoadingModList().getModFileById(modId) != null;
    }
    private static boolean ecoHasCatalog() {
        var mod = FMLLoader.getLoadingModList().getModFileById("neoecoae");
        return mod != null && java.nio.file.Files.exists(mod.getFile().findResource(
                "cn/dancingsnow/neoecoae/blocks/entity/crafting/ECOCraftingPatternBusCatalog.class"));
    }
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (requiredMod(mixin) == null) {
            return;
        }
        CompatReport.markTargetLoaded(mixin);
        try {
            List<String> missing = InjectorTargetCheck.missingTargets(info.getClassNode(0), node);
            if (!missing.isEmpty()) {
                CompatReport.markFailed(mixin, "injector target(s) not found in " + target + ": " + missing);
            }
        } catch (Throwable ignored) {
            // The check is best effort; never let it break class loading.
        }
    }
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (requiredMod(mixin) != null) {
            CompatReport.markApplied(mixin);
        }
    }
}
