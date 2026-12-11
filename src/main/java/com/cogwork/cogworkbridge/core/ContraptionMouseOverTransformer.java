package com.cogwork.cogworkbridge.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Publishes carried-block hits through Minecraft's normal objectMouseOver field. */
public final class ContraptionMouseOverTransformer implements IClassTransformer {
    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !"net.minecraft.client.renderer.EntityRenderer"
                .equals(transformedName)) {
            return bytes;
        }

        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        boolean[] found = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName,
                                             String descriptor, String signature,
                                             String[] exceptions) {
                MethodVisitor method = super.visitMethod(
                        access, methodName, descriptor, signature, exceptions);
                boolean mouseOver = descriptor.equals("(F)V")
                        && (methodName.equals("getMouseOver")
                        || methodName.equals("func_78473_a")
                        || methodName.equals("a"));
                if (!mouseOver) {
                    return method;
                }
                found[0] = true;
                return new MethodVisitor(Opcodes.ASM5, method) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            super.visitVarInsn(Opcodes.FLOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC,
                                    "com/cogwork/cogworkbridge/client/ContraptionInteractionClientEvents",
                                    "updateObjectMouseOver", "(F)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        if (!found[0]) {
            throw new IllegalStateException(
                    "Could not locate EntityRenderer.getMouseOver(float)");
        }
        return writer.toByteArray();
    }
}
