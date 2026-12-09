package cue;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Patches Bitwig's arranger playhead overlay (QmE.TUp) to draw vertical cue marker lines. */
public final class CueLinesTransformer implements ModTransformer {
    private static final String TARGET_CLASS = "com.bitwig.flt.widget.core.timeline.QmE";
    private static final String TARGET_INTERNAL = "com/bitwig/flt/widget/core/timeline/QmE";
    private static final String PAINT_NAME = "TUp";
    private static final String PAINT_DESC = "(Lcom/bitwig/graphics/rxJ;)V";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (!TARGET_CLASS.equals(className)) {
            return null;
        }
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if (PAINT_NAME.equals(name) && PAINT_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean injected = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                                if (!injected && opcode == Opcodes.INVOKESPECIAL
                                        && PAINT_NAME.equals(mName) && PAINT_DESC.equals(mDesc)) {
                                    injected = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitVarInsn(Opcodes.ALOAD, 1);
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitFieldInsn(Opcodes.GETFIELD, TARGET_INTERNAL, "tGW", "Lmfy;");
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "cue/CueLines",
                                        "drawOverlay",
                                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",
                                        false
                                    );
                                }
                            }
                        };
                    }
                    return mv;
                }
            };

            cr.accept(cv, 0);
            if (patched[0]) {
                Log.info("[cue-lines] Patched " + TARGET_CLASS + "." + PAINT_NAME + PAINT_DESC);
                return cw.toByteArray();
            }
            return null;
        } catch (Throwable t) {
            Log.error("[cue-lines] Failed patching " + TARGET_CLASS, t);
            return null;
        }
    }
}
