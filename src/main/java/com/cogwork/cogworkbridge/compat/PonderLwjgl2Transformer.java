package com.cogwork.cogworkbridge.compat;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** LWJGL 2 needs room for 16 elements even when glGet returns only four. Registered only on the client. */
public final class PonderLwjgl2Transformer implements IClassTransformer {
    private static final String GUARD = "net.createmod.catnip.render.GlStateGuard";
    // This is the class entry from the full MCMGGF v1.3.0-alpha.1 release, not a general GL patch.
    private static final String PINNED_GUARD_SHA256 =
            "9292eb54901ce1ad166dd1095ab7c5ac848141de19ec4f12d9c0cb90e471e636";
    private static final String GL11 = "org/lwjgl/opengl/GL11";
    private static final String BUFFERS = "org/lwjgl/BufferUtils";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !GUARD.equals(transformedName)) return bytes;
        if (!PINNED_GUARD_SHA256.equals(sha256(bytes))) {
            LogManager.getLogger("CogworkBridgeCore").warn(
                    "Skipping the LWJGL 2 workaround for an unrecognized Ponder GlStateGuard class.");
            return bytes;
        }

        ClassReader reader = new ClassReader(bytes);
        ClassNode guard = new ClassNode(Opcodes.ASM5);
        reader.accept(guard, 0);
        for (Object node : guard.methods) {
            MethodNode constructor = (MethodNode) node;
            if (!constructor.name.equals("<init>") || !constructor.desc.equals("()V")) continue;
            AbstractInsnNode current = findAllocation(constructor, 0x0B00, "Float", "Float"); // GL_CURRENT_COLOR
            AbstractInsnNode mask = findAllocation(constructor, 0x0C23, "Byte", "Boolean");   // GL_COLOR_WRITEMASK
            AbstractInsnNode clear = findAllocation(constructor, 0x0C22, "Float", "Float");   // GL_COLOR_CLEAR_VALUE
            if (current == null || mask == null || clear == null) break;
            for (AbstractInsnNode size : new AbstractInsnNode[]{current, mask, clear}) {
                constructor.instructions.set(size, new IntInsnNode(Opcodes.BIPUSH, 16));
            }
            // The replacement is int -> int; no stack types change and no frame recomputation is needed.
            ClassWriter writer = new ClassWriter(reader, 0);
            guard.accept(writer);
            LogManager.getLogger("CogworkBridgeCore").info(
                    "Adjusted three Ponder GlStateGuard query buffer sizes for LWJGL 2.");
            return writer.toByteArray();
        }
        LogManager.getLogger("CogworkBridgeCore").warn(
                "Could not identify all three Ponder LWJGL 2 buffer allocations; leaving GlStateGuard unchanged.");
        return bytes;
    }

    private static AbstractInsnNode findAllocation(MethodNode constructor, int parameter, String buffer, String query) {
        String type = "Ljava/nio/" + buffer + "Buffer;";
        AbstractInsnNode match = null;
        for (AbstractInsnNode insn : constructor.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.SIPUSH || ((IntInsnNode) insn).operand != parameter) continue;
            AbstractInsnNode store = adjacent(insn, false);
            AbstractInsnNode load = adjacent(insn, true);
            if (store == null || store.getOpcode() != Opcodes.ASTORE || load == null || load.getOpcode() != Opcodes.ALOAD
                    || ((VarInsnNode) store).var != ((VarInsnNode) load).var) continue;
            if (!isStaticCall(adjacent(load, true), GL11, "glGet" + query, "(I" + type + ")V")) continue;
            AbstractInsnNode allocation = adjacent(store, false);
            if (!isStaticCall(allocation, BUFFERS, "create" + buffer + "Buffer", "(I)" + type)) continue;
            AbstractInsnNode size = adjacent(allocation, false);
            if (size == null || size.getOpcode() != Opcodes.ICONST_4) continue;
            if (match != null) return null;
            match = size;
        }
        return match;
    }

    private static boolean isStaticCall(AbstractInsnNode node, String owner, String name, String descriptor) {
        if (node == null || node.getOpcode() != Opcodes.INVOKESTATIC) return false;
        MethodInsnNode call = (MethodInsnNode) node;
        return call.owner.equals(owner) && call.name.equals(name) && call.desc.equals(descriptor);
    }

    private static AbstractInsnNode adjacent(AbstractInsnNode node, boolean forward) {
        do {
            node = forward ? node.getNext() : node.getPrevious();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }

    private static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(Character.forDigit((value >>> 4) & 15, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError("Java 8 is required to support SHA-256", impossible);
        }
    }
}
