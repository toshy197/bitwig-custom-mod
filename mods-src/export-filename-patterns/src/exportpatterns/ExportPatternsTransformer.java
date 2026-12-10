package exportpatterns;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Bytecode hooks for "Export: Filename Patterns" on Bitwig Studio 6.1.0:
 *
 * 1) dsY.YLV(LdVD;)V (entry):
 *    Adds the "Filename..." button to Export Audio's (cIL) bottom dialog row.
 * 2) cIL.v33(I)V:
 *    - Entry: records the active Export Audio dialog instance.
 *    - Replaces the single call to com/bitwig/windowing_system/cqp.TUp(Ljava/io/File;)V
 *      to pre-fill the Save dialog with the rendered filename pattern.
 * 3) cIL.v33(Ljava/io/File;Ljava/util/List;Ljava/util/List;)V:
 *    - Entry: records the active Export Audio dialog and ticked track list.
 *    - Replaces the single call to cIL.v33(Ljava/io/File;LdmQ;Z)Ljava/lang/String;
 *      to name each exported file in a multi-track batch using the pattern.
 */
public final class ExportPatternsTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("dsY".equals(className)) return patchDsy(bytes);
        if ("cIL".equals(className)) return patchCil(bytes);
        return null;
    }

    private byte[] patchDsy(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("YLV".equals(name) && "(LdVD;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // dsY dialog
                                mv.visitVarInsn(Opcodes.ALOAD, 1); // dVD bottom row
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "exportpatterns/ExportPatternsHook",
                                    "onDialogBottomRow",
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
                Log.info("[export-filename-patterns] Patched dsY.YLV(dVD)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed patching dsY", t);
        }
        return null;
    }

    private byte[] patchCil(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patchedSave = {false};
            final boolean[] patchedBatch = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);

                    // Single-track Save dialog pre-fill
                    if ("v33".equals(name) && "(I)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // cIL dialog
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "exportpatterns/ExportPatternsHook",
                                    "noteExportClick",
                                    "(Ljava/lang/Object;)V",
                                    false
                                );
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && "com/bitwig/windowing_system/cqp".equals(owner)
                                        && "TUp".equals(mName)
                                        && "(Ljava/io/File;)V".equals(mDesc)) {
                                    replaced = true;
                                    patchedSave[0] = true;
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "exportpatterns/ExportPatternsHook",
                                        "saveDialogName",
                                        "(Ljava/lang/Object;Ljava/io/File;)V",
                                        false
                                    );
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }

                    // Multi-track batch per-file naming
                    if ("v33".equals(name) && "(Ljava/io/File;Ljava/util/List;Ljava/util/List;)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // cIL dialog
                                mv.visitVarInsn(Opcodes.ALOAD, 2); // List tracks
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "exportpatterns/ExportPatternsHook",
                                    "noteBatch",
                                    "(Ljava/lang/Object;Ljava/util/List;)V",
                                    false
                                );
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKESTATIC
                                        && "cIL".equals(owner)
                                        && "v33".equals(mName)
                                        && "(Ljava/io/File;LdmQ;Z)Ljava/lang/String;".equals(mDesc)) {
                                    replaced = true;
                                    patchedBatch[0] = true;
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "exportpatterns/ExportPatternsHook",
                                        "trackFileName",
                                        "(Ljava/io/File;Ljava/lang/Object;Z)Ljava/lang/String;",
                                        false
                                    );
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }

                    return mv;
                }
            }, 0);

            if (patchedSave[0] && patchedBatch[0]) {
                Log.info("[export-filename-patterns] Patched cIL (saveDialog=" + patchedSave[0] + ", batch=" + patchedBatch[0] + ")");
                return cw.toByteArray();
            } else {
                Log.error("[export-filename-patterns] Incomplete cIL patch: save=" + patchedSave[0] + ", batch=" + patchedBatch[0], null);
            }
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed patching cIL", t);
        }
        return null;
    }
}
