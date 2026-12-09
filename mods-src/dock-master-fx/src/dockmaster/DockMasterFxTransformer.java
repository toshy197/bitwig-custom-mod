package dockmaster;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Minimal, stack-only bytecode hooks (zero local-slot / StackMapTable risks):
 * 1) bAM.TUp(RN, aXS):
 *      - after dWW.v33(duh, TwT) -> captures the FX wrapper (dWW) once bAM.FHv is created.
 *      - before bAM.v33(dxH)     -> captures (bAM, var9) for root vertical Arranger bAMs.
 * 2) aEY.jaQ(RN, aXY):
 *      - before aEY.TUp(duh)     -> appends dockBox to var5 (outside vertical scroll dTa,
 *                                   inside horizontal scroll XWp + playhead overlay QmE + kid).
 * 3) aFf.v33(dKd, double, double, eoj):
 *      - after dKd.w2l()         -> adds Master & FX dock toggles to Master/FX Track Header menu.
 */
public final class DockMasterFxTransformer implements ModTransformer {
    private static final String BAM_INIT_DESC = "(Lcom/bitwig/flt/document/core/iface/RN;LaXS;)V";
    private static final String DWW_CREATE_DESC = "(Lduh;Lcom/bitwig/base/geom/TwT;)LdWW;";
    private static final String AEY_INIT_DESC = "(Lcom/bitwig/flt/document/core/iface/RN;LaXY;)V";
    private static final String AFF_MENU_DESC = "(LdKd;DDLeoj;)V";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("bAM".equals(className)) return patchBam(bytes);
        if ("aEY".equals(className)) return patchAey(bytes);
        if ("aFf".equals(className)) return patchAff(bytes);
        return null;
    }

    private byte[] patchBam(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && BAM_INIT_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean hookedOuter = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!hookedOuter && opcode == Opcodes.INVOKEVIRTUAL
                                        && "v33".equals(mName) && "(LdxH;)V".equals(mDesc)) {
                                    hookedOuter = true;
                                    // Stack has [this (bAM), var10 (dVD)]
                                    mv.visitInsn(Opcodes.DUP2);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "dockmaster/DockMasterFx",
                                        "onBamLayout",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                if (opcode == Opcodes.INVOKESTATIC && "dWW".equals(owner)
                                        && "v33".equals(mName) && DWW_CREATE_DESC.equals(mDesc)) {
                                    // Stack top is newly created dWW
                                    mv.visitInsn(Opcodes.DUP);
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitInsn(Opcodes.SWAP);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "dockmaster/DockMasterFx",
                                        "onBamDww",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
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
                Log.info("[dock-master-fx] Patched bAM.TUp(RN, aXS)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[dock-master-fx] Failed patching bAM", t);
        }
        return null;
    }

    private byte[] patchAey(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("jaQ".equals(name) && AEY_INIT_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean hooked = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!hooked && opcode == Opcodes.INVOKEVIRTUAL
                                        && "TUp".equals(mName) && "(Lduh;)Lduh;".equals(mDesc)) {
                                    hooked = true;
                                    // Stack has [this (aEY), this (aEY), var5 (dVD)]
                                    mv.visitInsn(Opcodes.DUP2);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "dockmaster/DockMasterFx",
                                        "onAeyLayout",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[dock-master-fx] Patched aEY.jaQ(RN, aXY)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[dock-master-fx] Failed patching aEY", t);
        }
        return null;
    }

    private byte[] patchAff(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && AFF_MENU_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean hooked = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                if (!hooked && opcode == Opcodes.INVOKEVIRTUAL
                                        && "dKd".equals(owner) && "w2l".equals(mName) && "()V".equals(mDesc)) {
                                    hooked = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 1); // dKd menu
                                    mv.visitVarInsn(Opcodes.ALOAD, 7); // bBY track header widget
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "dockmaster/DockMasterFx",
                                        "appendTrackMenu",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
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
                Log.info("[dock-master-fx] Patched aFf.v33(dKd, double, double, eoj)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[dock-master-fx] Failed patching aFf", t);
        }
        return null;
    }
}
