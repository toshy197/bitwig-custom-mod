package sidechain;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks:
 * 1) bhl.ncc(Object) -> records the chosen routing/sidechain source.
 * 2) bho.v33(dKd)    -> injects a "Recent" section right after "No input" at the top of the menu.
 */
public final class QuickSidechainTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("bhl".equals(className)) {
            return patchBhl(bytes);
        }
        if ("bho".equals(className)) {
            return patchBho(bytes);
        }
        return null;
    }

    private byte[] patchBhl(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("ncc".equals(name) && "(Ljava/lang/Object;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0);
                                mv.visitVarInsn(Opcodes.ALOAD, 1);
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "sidechain/QuickSidechain",
                                    "onSourceSelected",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                    false
                                );
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[quick-sidechain] Patched bhl.ncc(Object)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[quick-sidechain] Failed patching bhl", t);
        }
        return null;
    }

    private byte[] patchBho(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && "(LdKd;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean injected = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                // Right after the first `this.v33(var1, null, true)` ("No input")
                                if (!injected && opcode == Opcodes.INVOKEVIRTUAL
                                        && "v33".equals(mName) && "(LdKd;LSAI;Z)V".equals(mDesc)) {
                                    injected = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitVarInsn(Opcodes.ALOAD, 1);
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitFieldInsn(Opcodes.GETFIELD, "bho", "TUp", "Lbhl;");
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "sidechain/QuickSidechain",
                                        "addRecentSection",
                                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[quick-sidechain] Patched bho.v33(dKd)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[quick-sidechain] Failed patching bho", t);
        }
        return null;
    }
}
