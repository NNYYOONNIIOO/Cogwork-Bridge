package com.cogwork.cogworkbridge.core;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ContraptionMouseOverTransformerTest {

    @Test
    void injectsAfterVanillaMouseOverCalculation() {
        byte[] input = entityRendererStub("func_78473_a");
        byte[] transformed = new ContraptionMouseOverTransformer().transform(
                "net.minecraft.client.renderer.EntityRenderer",
                "net.minecraft.client.renderer.EntityRenderer", input);
        boolean[] found = {false};
        new ClassReader(transformed).accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, String name,
                                             String descriptor, String signature,
                                             String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner,
                                                String methodName,
                                                String methodDescriptor,
                                                boolean isInterface) {
                        if (opcode == Opcodes.INVOKESTATIC
                                && owner.equals("com/cogwork/cogworkbridge/client/ContraptionInteractionClientEvents")
                                && methodName.equals("updateObjectMouseOver")
                                && methodDescriptor.equals("(F)V")) {
                            found[0] = true;
                        }
                    }
                };
            }
        }, 0);
        assertTrue(found[0]);
    }

    @Test
    void leavesOtherClassesUntouched() {
        byte[] input = entityRendererStub("func_78473_a");
        assertTrue(input == new ContraptionMouseOverTransformer().transform(
                "net.minecraft.client.renderer.EntityRenderer",
                "example.OtherClass", input));
    }

    private static byte[] entityRendererStub(String methodName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC,
                "net/minecraft/client/renderer/EntityRenderer", null,
                "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC,
                methodName, "(F)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 2);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
