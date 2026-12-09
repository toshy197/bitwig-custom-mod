package groupcolor;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks track factory methods on com.bitwig.flt.document.core.master.stI:
 *  - TUp(fn)  -> new Audio / Instrument / Hybrid track
 *  - YLV(fn)  -> new Effect track
 *  - AtZ()    -> new Group track
 *  - niE()    -> new Group track
 *
 * Right before ARETURN, copies the parent Group track's color onto the newly created track.
 */
public final class GroupTrackColorTransformer implements ModTransformer {
    private static final String STI_CLASS = "com.bitwig.flt.document.core.master.stI";
    private static final String TXP_CLASS = "TXP";
    private static final String INSERTION_POINT = "com/bitwig/flt/document/core/iface/clipboard/track/TrackHeaderInsertionPoint";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (STI_CLASS.equals(className)) {
            return patchStI(bytes);
        }
        if (TXP_CLASS.equals(className)) {
            return patchTxp(bytes);
        }
        return null;
    }

    private byte[] patchTxp(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(Lfn;)V".equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean injected = false;

                            @Override
                            public void visitTypeInsn(int opcode, String type) {
                                if (!injected && opcode == Opcodes.NEW && INSERTION_POINT.equals(type)) {
                                    injected = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 3); // yyk var3 (new track)
                                    mv.visitVarInsn(Opcodes.ALOAD, 6); // stI var6 (target parent group)
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "groupcolor/GroupTrackColor",
                                        "applyParentColor",
                                        "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                                super.visitTypeInsn(opcode, type);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[group-track-color] Patched TXP.TUp(fn)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[group-track-color] Failed patching TXP", t);
        }
        return null;
    }

    private byte[] patchStI(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final int[] count = {0};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if (isTarget(name, desc)) {
                        count[0]++;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == Opcodes.ARETURN) {
                                    mv.visitInsn(Opcodes.DUP);
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "groupcolor/GroupTrackColor",
                                        "applyParentColor",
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

            if (count[0] > 0) {
                Log.info("[group-track-color] Patched " + count[0] + " track factory method(s) in " + STI_CLASS);
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[group-track-color] Failed patching " + STI_CLASS, t);
        }
        return null;
    }

    private static boolean isTarget(String name, String desc) {
        return ("TUp".equals(name) && "(Lfn;)Lyyk;".equals(desc))
            || ("YLV".equals(name) && "(Lfn;)Lyyk;".equals(desc))
            || ("AtZ".equals(name) && "()Lcom/bitwig/flt/document/core/master/stI;".equals(desc))
            || ("niE".equals(name) && "()Lcom/bitwig/flt/document/core/iface/RN;".equals(desc));
    }
}
