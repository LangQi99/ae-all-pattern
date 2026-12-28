package io.github.langqi99.aeallpattern.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class InjectorTargetCheckTest {
    private static ClassNode target(String... methodNames) {
        ClassNode node = new ClassNode();
        node.name = "addon/Target";
        for (String name : methodNames) {
            node.methods.add(new MethodNode(Opcodes.ACC_PUBLIC, name, "()V", null, null));
        }
        return node;
    }

    private static MethodNode injector(String annotationDesc, boolean visible, Object... methods) {
        MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE, "handler", "()V", null, null);
        AnnotationNode annotation = new AnnotationNode(annotationDesc);
        annotation.visit("method", List.of(methods));
        if (visible) {
            method.visibleAnnotations = new java.util.ArrayList<>(List.of(annotation));
        } else {
            method.invisibleAnnotations = new java.util.ArrayList<>(List.of(annotation));
        }
        return method;
    }

    @Test
    void checkerReportsMissingInjectorMethod() {
        ClassNode mixin = new ClassNode();
        mixin.methods.add(injector("Lorg/spongepowered/asm/mixin/injection/Inject;", false, "renamedMethod", "present"));
        mixin.methods.add(injector("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", true,
                "alsoGone(Lfoo/Bar;)V"));

        List<String> missing = InjectorTargetCheck.missingTargets(mixin, target("present", "other"));

        assertEquals(List.of("alsoGone", "renamedMethod"), missing);
    }

    @Test
    void checkerAcceptsExistingAndConstructorTargets() {
        ClassNode mixin = new ClassNode();
        mixin.methods.add(injector("Lorg/spongepowered/asm/mixin/injection/Inject;", false, "<init>"));
        mixin.methods.add(injector("Lorg/spongepowered/asm/mixin/injection/Redirect;", true,
                "present(Ljava/lang/String;)V", "other"));
        // Not an injector annotation: must be ignored.
        mixin.methods.add(injector("Lorg/spongepowered/asm/mixin/Shadow;", true, "nonsense"));

        assertTrue(InjectorTargetCheck.missingTargets(mixin, target("<init>", "present", "other")).isEmpty());
    }

    @Test
    void checkerFlagsConstructorWhenTargetHasNone() {
        ClassNode mixin = new ClassNode();
        mixin.methods.add(injector("Lorg/spongepowered/asm/mixin/injection/Inject;", false, "<init>"));

        assertEquals(List.of("<init>"), InjectorTargetCheck.missingTargets(mixin, target("present")));
    }
}
