package committyped;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Click away keeps typed value in Bitwig Studio 6.1.0:
 *
 * When a field typing popup closes without Enter/Escape, Bitwig checks
 * pointerState.cSc() (dmm.cSc() -> dqX) to see if a mouse press caused the close
 * and, if non-null, sets the cancelled flag (EwU = true) before calling SMZ().
 *
 * Replacing that check with null in both typing popup classes makes click-away
 * commit the typed value, while Escape (tQg()) still sets EwU = true directly.
 *
 * Targets (Bitwig 6.1.0):
 * 1) dKK.Bip()V -> replace dmm.cSc()LdqX; with null (number/standard typing popup)
 * 2) dKj.w2l()V -> replace dmm.cSc()LdqX; with null (secondary text typing popup)
 */
public final class CommitTypedValuesTransformer implements ModTransformer {
    @Override
    public byte[] transform(String className, byte[] bytes) {
        if ("dKK".equals(className)) {
            return patchPopup(className, "Bip", bytes);
        }
        if ("dKj".equals(className)) {
            return patchPopup(className, "w2l", bytes);
        }
        return null;
    }

    private byte[] patchPopup(String className, String targetMethod, byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if (targetMethod.equals(name) && "()V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && "dmm".equals(owner)
                                        && "cSc".equals(mName)
                                        && "()LdqX;".equals(mDesc)) {
                                    replaced = true;
                                    patched[0] = true;
                                    // Consume the dmm receiver and push null ("no mouse press")
                                    mv.visitInsn(Opcodes.POP);
                                    mv.visitInsn(Opcodes.ACONST_NULL);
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
                Log.info("[commit-typed-values] Patched " + className + "." + targetMethod + "()V");
                return cw.toByteArray();
            }
            Log.info("[commit-typed-values] WARNING: dmm.cSc()LdqX; not found in " + className + "." + targetMethod + "()V");
        } catch (Throwable t) {
            Log.error("[commit-typed-values] Failed patching " + className, t);
        }
        return null;
    }
}
