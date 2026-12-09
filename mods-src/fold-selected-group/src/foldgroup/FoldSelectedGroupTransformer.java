package foldgroup;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks:
 * 1) doS.TUp(dme) -> when Bitwig registers aBI.oWc ("Fold/unfold All Group Tracks") at startup,
 *                    also registers our "Fold/Unfold Selected Group Track" action into doS.mNs().
 * 2) aBI.H_()     -> binds our action to each project window right after super.H_().
 */
public final class FoldSelectedGroupTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("doS".equals(className)) return patchDoS(bytes);
        if ("aBI".equals(className)) return patchAbi(bytes);
        return null;
    }

    private byte[] patchDoS(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(Ldme;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == Opcodes.RETURN) {
                                    mv.visitVarInsn(Opcodes.ALOAD, 0); // doS app
                                    mv.visitVarInsn(Opcodes.ALOAD, 1); // dme just registered
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "foldgroup/FoldSelectedGroup",
                                        "onActionRegistered",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                                super.visitInsn(opcode);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[fold-selected-group] Patched doS.TUp(dme)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[fold-selected-group] Failed patching doS", t);
        }
        return null;
    }

    private byte[] patchAbi(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("H_".equals(name) && "()V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean bound = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                if (!bound && opcode == Opcodes.INVOKESPECIAL
                                        && "H_".equals(mName) && "()V".equals(mDesc)) {
                                    bound = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "foldgroup/FoldSelectedGroup",
                                        "bindToWindow",
                                        "(Ljava/lang/Object;)V",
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
                Log.info("[fold-selected-group] Patched aBI.H_()");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[fold-selected-group] Failed patching aBI", t);
        }
        return null;
    }
}
