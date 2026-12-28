package io.github.langqi99.aeallpattern.compat;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds injector {@code method} names that do not exist in the target class. Mixin's
 * {@code defaultRequire = 0} silently accepts them, so this is how a renamed addon method is noticed.
 */
public final class InjectorTargetCheck {
    private static final Set<String> INJECTORS = Set.of(
            "Lorg/spongepowered/asm/mixin/injection/Inject;",
            "Lorg/spongepowered/asm/mixin/injection/Redirect;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
            "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
            "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
            "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;");

    private InjectorTargetCheck() {}

    /** Sorted, distinct injector method names of {@code mixin} that {@code target} does not declare. */
    public static List<String> missingTargets(ClassNode mixin, ClassNode target) {
        Set<String> targetNames = new TreeSet<>();
        for (MethodNode method : target.methods) {
            targetNames.add(method.name);
        }
        Set<String> missing = new TreeSet<>();
        for (MethodNode method : mixin.methods) {
            collect(method.visibleAnnotations, targetNames, missing);
            collect(method.invisibleAnnotations, targetNames, missing);
        }
        return List.copyOf(missing);
    }

    private static void collect(List<AnnotationNode> annotations, Set<String> targetNames, Set<String> missing) {
        if (annotations == null) {
            return;
        }
        for (AnnotationNode annotation : annotations) {
            if (!INJECTORS.contains(annotation.desc) || annotation.values == null) {
                continue;
            }
            for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
                if (!"method".equals(annotation.values.get(i))) {
                    continue;
                }
                Object value = annotation.values.get(i + 1);
                if (value instanceof List<?> list) {
                    list.forEach(entry -> check(entry, targetNames, missing));
                } else {
                    check(value, targetNames, missing);
                }
            }
        }
    }

    private static void check(Object entry, Set<String> targetNames, Set<String> missing) {
        if (!(entry instanceof String selector)) {
            return;
        }
        int paren = selector.indexOf('(');
        String name = paren >= 0 ? selector.substring(0, paren) : selector;
        if (!targetNames.contains(name)) {
            missing.add(name);
        }
    }
}
