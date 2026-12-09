package savever;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks:
 * 1) doS.TUp(dme)                      -> registers "Save as New Version" in doS right after "Save as"
 *                                         (shows up in Settings -> Shortcuts -> File).
 * 2) drp.TUp(String, drg, dme[])       -> injects "Save as New Version" right below "Save as..."
 *                                         in the FILE -> Project popup menu (with native icon + pin button).
 * 3) aBI.H_()                          -> binds the save-new-version action to each open project window.
 */
public final class SaveNewVersionTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("doS".equals(className)) return patchDoS(bytes);
        if ("drp".equals(className)) return patchDrp(bytes);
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
                                        "savever/SaveNewVersion",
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
                Log.info("[save-new-version] Patched doS.TUp(dme)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[save-new-version] Failed patching doS", t);
        }
        return null;
    }

    private byte[] patchDrp(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(Ljava/lang/String;Ldrg;[Ldme;)Ldrm;".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 1); // String groupName
                                mv.visitVarInsn(Opcodes.ALOAD, 2); // drg actionContext (aCe)
                                mv.visitVarInsn(Opcodes.ALOAD, 3); // dme[] actions
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "savever/SaveNewVersion",
                                    "patchMenuActions",
                                    "(Ljava/lang/String;Ljava/lang/Object;[Ljava/lang/Object;)[Ljava/lang/Object;",
                                    false
                                );
                                mv.visitTypeInsn(Opcodes.CHECKCAST, "[Ldme;");
                                mv.visitVarInsn(Opcodes.ASTORE, 3);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[save-new-version] Patched drp.TUp(String, drg, dme[])");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[save-new-version] Failed patching drp", t);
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
                                        "savever/SaveNewVersion",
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
                Log.info("[save-new-version] Patched aBI.H_()");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[save-new-version] Failed patching aBI", t);
        }
        return null;
    }
}
