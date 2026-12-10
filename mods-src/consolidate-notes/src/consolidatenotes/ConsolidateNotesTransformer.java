package consolidatenotes;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks for "Piano Roll: Consolidate Notes" on Bitwig Studio 6.1.0:
 *
 * 1) doS.TUp(Ldme;)V -> registers "Consolidate Selected Notes" in Settings -> Shortcuts -> Detail Editor (aBI.qKA)
 *                       when Bitwig registers dtj.EwU ("Full screen") at startup.
 * 2) com.bitwig.flt.widget.core.timeline.VsV.v33(LBOt;LbiV;Lmfy;Lfa;ZZ)V ->
 *                       binds the action only on Note Editor widgets (jTJ, tZ, aMH, aMX), so an assigned
 *                       shortcut only runs while a note editor has focus.
 * 3) bhU.v33(LdKd;Lduh;)V ->
 *                       right after blP.v33(dKd, duh, bhU, cUf) finishes populating the selection menu,
 *                       appends "Consolidate" (with Bitwig's join.svg icon) for arranger note selections.
 */
public final class ConsolidateNotesTransformer implements ModTransformer {
    private static final String VSV_CLASS = "com.bitwig.flt.widget.core.timeline.VsV";
    private static final String VSV_INIT_DESC = "(LBOt;LbiV;Lmfy;Lfa;ZZ)V";
    private static final String BHU_MENU_DESC = "(LdKd;Lduh;)V";
    private static final String BLP_MENU_DESC = "(LdKd;Lduh;LbhU;LcUf;)V";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("doS".equals(className)) return patchDoS(bytes);
        if (VSV_CLASS.equals(className)) return patchVsV(bytes);
        if ("bhU".equals(className)) return patchBhu(bytes);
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
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitVarInsn(Opcodes.ALOAD, 1);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "consolidatenotes/ConsolidateNotes",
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
                Log.info("[consolidate-notes] Patched doS.TUp(dme)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[consolidate-notes] Failed patching doS", t);
        }
        return null;
    }

    private byte[] patchVsV(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && VSV_INIT_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == Opcodes.RETURN) {
                                    mv.visitVarInsn(Opcodes.ALOAD, 0); // VsV widget
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "consolidatenotes/ConsolidateNotes",
                                        "bindIfNoteEditor",
                                        "(Ljava/lang/Object;)V",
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
                Log.info("[consolidate-notes] Patched VsV.v33(BOt, biV, mfy, fa, boolean, boolean)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[consolidate-notes] Failed patching VsV", t);
        }
        return null;
    }

    private byte[] patchBhu(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && BHU_MENU_DESC.equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean inserted = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                if (!inserted
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && "blP".equals(owner)
                                        && "v33".equals(mName)
                                        && BLP_MENU_DESC.equals(mDesc)) {
                                    inserted = true;
                                    patched[0] = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 3); // blP selection kind
                                    mv.visitVarInsn(Opcodes.ALOAD, 1); // dKd menu
                                    mv.visitVarInsn(Opcodes.ALOAD, 2); // duh widget
                                    mv.visitVarInsn(Opcodes.ALOAD, 0); // bhU selection
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "consolidatenotes/ConsolidateNotes",
                                        "onSelectionMenu",
                                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",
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
                Log.info("[consolidate-notes] Patched bhU.v33(dKd, duh)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[consolidate-notes] Failed patching bhU", t);
        }
        return null;
    }
}
