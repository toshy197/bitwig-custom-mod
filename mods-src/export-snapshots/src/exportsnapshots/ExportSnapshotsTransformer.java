package exportsnapshots;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Single bytecode hook for "Export: Snapshots" on Bitwig Studio 6.1.0:
 *   dsY.YLV(LdVD;)V (entry) -> ExportSnapshotsHook.onDialogBottomRow(this, row)
 */
public final class ExportSnapshotsTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (!"dsY".equals(className)) return null;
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
                                mv.visitVarInsn(Opcodes.ALOAD, 0);
                                mv.visitVarInsn(Opcodes.ALOAD, 1);
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "exportsnapshots/ExportSnapshotsHook",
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
                Log.info("[export-snapshots] Patched dsY.YLV(dVD)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[export-snapshots] Failed patching dsY", t);
        }
        return null;
    }
}
