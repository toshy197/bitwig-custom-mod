package snapgrid;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Bytecode hooks for "Interface: Snap & Grid Controls" on Bitwig Studio 6.1.0:
 *
 * 1) com.bitwig.flt.widget.core.timeline.iH.v33(LdVD;LbiV;)V:
 *    Appends Grid, Grid Offset, Events (and optional Adaptive) buttons under Snap and puts Follow Playback above Snap.
 * 2) dmm.jaQ(Ljava/lang/String;D)Lcom/bitwig/graphics/H3Y;:
 *    Captures the SVG path at entry and swaps snap_settings/snap.svg for Bitwig 5's classic Snap SVG.
 * 3) com.bitwig.flt.widget.core.timeline.a1T:
 *    - v33(Lcom/bitwig/graphics/rxJ;Lcom/bitwig/base/geom/ERB;DD)V: captures the painted grid label rectangle.
 *    - v33(DDI)LdqX;: wraps the returned drag handler with GridDragHandler when pointer is over the grid label.
 * 4) dSC.TUp(Leok;DDLeoj;I)LdqX;:
 *    Replaces the first cSc(DD)Lduh; child hit-test so the grid label stays clickable under the zoom area handle.
 * 5) dqX:
 *    - Widens <init>()V, EwU()V, and qKA()V to public so GridDragHandler can subclass dqX cleanly.
 *    - v33(DDLeok;Leoj;ILdqi;)V: records the info bar builder at entry for CLICK / DRAG / ALT+DRAG hints.
 */
public final class SnapGridTransformer implements ModTransformer {
    private static final String IH_CLASS = "com.bitwig.flt.widget.core.timeline.iH";
    private static final String A1T_CLASS = "com.bitwig.flt.widget.core.timeline.a1T";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (IH_CLASS.equals(className)) return patchIh(bytes);
        if ("dmm".equals(className)) return patchDmm(bytes);
        if (A1T_CLASS.equals(className)) return patchA1t(bytes);
        if ("dSC".equals(className)) return patchDsc(bytes);
        if ("dqX".equals(className)) return patchDqx(bytes);
        return null;
    }

    private byte[] patchIh(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && "(LdVD;LbiV;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == Opcodes.RETURN) {
                                    mv.visitVarInsn(Opcodes.ALOAD, 1); // dVD column
                                    mv.visitVarInsn(Opcodes.ALOAD, 2); // biV settings
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "snapgrid/SnapStrip",
                                        "add",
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
                Log.info("[snap-grid-controls] Patched iH.v33(dVD, biV)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] Failed patching iH", t);
        }
        return null;
    }

    private byte[] patchDmm(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("jaQ".equals(name) && "(Ljava/lang/String;D)Lcom/bitwig/graphics/H3Y;".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 1); // String path
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "snapgrid/SnapIcon",
                                    "loading",
                                    "(Ljava/lang/String;)V",
                                    false
                                );
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEINTERFACE
                                        && "com/bitwig/graphics/Uqy".equals(owner)
                                        && "v33".equals(mName)
                                        && "(Ljava/io/InputStream;Ljava/lang/String;D)Lcom/bitwig/graphics/H3Y;".equals(mDesc)) {
                                    replaced = true;
                                    patched[0] = true;
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "snapgrid/SnapIcon",
                                        "load",
                                        "(Ljava/lang/Object;Ljava/io/InputStream;Ljava/lang/String;D)Ljava/lang/Object;",
                                        false
                                    );
                                    mv.visitTypeInsn(Opcodes.CHECKCAST, "com/bitwig/graphics/H3Y");
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[snap-grid-controls] Patched dmm.jaQ(String, double) for v5 Snap SVG");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] Failed patching dmm", t);
        }
        return null;
    }

    private byte[] patchA1t(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patchedPaint = {false};
            final boolean[] patchedDrag = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && "(Lcom/bitwig/graphics/rxJ;Lcom/bitwig/base/geom/ERB;DD)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // a1T bar
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "snapgrid/GridDrag",
                                    "painting",
                                    "(Ljava/lang/Object;)V",
                                    false
                                );
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEINTERFACE
                                        && "com/bitwig/graphics/rxJ".equals(owner)
                                        && "jaQ".equals(mName)
                                        && "(DDDDD)V".equals(mDesc)) {
                                    replaced = true;
                                    patchedPaint[0] = true;
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "snapgrid/GridDrag",
                                        "paintBox",
                                        "(Ljava/lang/Object;DDDDD)V",
                                        false
                                    );
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    if ("v33".equals(name) && "(DDI)LdqX;".equals(desc)) {
                        patchedDrag[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == Opcodes.ARETURN) {
                                    mv.visitVarInsn(Opcodes.ALOAD, 0); // a1T bar
                                    mv.visitVarInsn(Opcodes.DLOAD, 1); // double x
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "snapgrid/GridDrag",
                                        "wrapHandler",
                                        "(Ljava/lang/Object;Ljava/lang/Object;D)Ljava/lang/Object;",
                                        false
                                    );
                                    mv.visitTypeInsn(Opcodes.CHECKCAST, "dqX");
                                }
                                super.visitInsn(opcode);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patchedPaint[0] || patchedDrag[0]) {
                Log.info("[snap-grid-controls] Patched a1T: paint=" + patchedPaint[0] + ", drag=" + patchedDrag[0]);
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] Failed patching a1T", t);
        }
        return null;
    }

    private byte[] patchDsc(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(Leok;DDLeoj;I)LdqX;".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && ("dSC".equals(owner) || "duh".equals(owner))
                                        && "cSc".equals(mName)
                                        && "(DD)Lduh;".equals(mDesc)) {
                                    replaced = true;
                                    patched[0] = true;
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "snapgrid/GridDrag",
                                        "childAt",
                                        "(Ljava/lang/Object;DD)Ljava/lang/Object;",
                                        false
                                    );
                                    mv.visitTypeInsn(Opcodes.CHECKCAST, "duh");
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[snap-grid-controls] Patched dSC.TUp(eok, double, double, eoj, int)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] Failed patching dSC", t);
        }
        return null;
    }

    private byte[] patchDqx(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patchedInfo = {false};
            final int[] widened = {0};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    int newAccess = access;
                    if (("<init>".equals(name) && "()V".equals(desc))
                            || ("EwU".equals(name) && "()V".equals(desc))
                            || ("qKA".equals(name) && "()V".equals(desc))) {
                        newAccess = (access & ~(Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE)) | Opcodes.ACC_PUBLIC;
                        widened[0]++;
                    }
                    MethodVisitor mv = super.visitMethod(newAccess, name, desc, sig, ex);
                    if ("v33".equals(name) && "(DDLeok;Leoj;ILdqi;)V".equals(desc)) {
                        patchedInfo[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // this (dqX)
                                mv.visitVarInsn(Opcodes.ALOAD, 5); // eok button
                                mv.visitVarInsn(Opcodes.ALOAD, 6); // eoj mods
                                mv.visitVarInsn(Opcodes.ILOAD, 7); // int clicks
                                mv.visitVarInsn(Opcodes.ALOAD, 8); // dqi info bar
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "snapgrid/GridDrag",
                                    "infoBarStart",
                                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;ILjava/lang/Object;)V",
                                    false
                                );
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patchedInfo[0] || widened[0] > 0) {
                Log.info("[snap-grid-controls] Patched dqX: infoBar=" + patchedInfo[0] + ", widened=" + widened[0]);
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] Failed patching dqX", t);
        }
        return null;
    }
}
