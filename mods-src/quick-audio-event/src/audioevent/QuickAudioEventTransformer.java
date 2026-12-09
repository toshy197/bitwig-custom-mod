package audioevent;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Hooks:
 * 1) aay.v33(KIT, DXq, boolean, exV) -> registers each project's arranger_clip_properties (aay).
 * 2) com.bitwig.flt.widget.core.timeline.VsV.v33(dKd, double, double, eoj) ->
 *      - On Ctrl+Right-Click on an audio clip in the Arranger: shows a compact Audio Event (Mode & Tempo) popup directly.
 *      - On regular Right-Click on an audio clip in the Arranger: appends an "Audio Event (Mode & Tempo)" submenu.
 */
public final class QuickAudioEventTransformer implements ModTransformer {
    private static final String AAY_CLASS = "aay";
    private static final String AAY_INIT_DESC = "(LKIT;Lcom/bitwig/flt/document/core/master/DXq;ZLexV;)V";

    private static final String VSV_CLASS = "com.bitwig.flt.widget.core.timeline.VsV";
    private static final String VSV_MENU_DESC = "(LdKd;DDLeoj;)V";

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (AAY_CLASS.equals(className)) {
            return patchAay(bytes);
        }
        if (VSV_CLASS.equals(className)) {
            return patchVsV(bytes);
        }
        return null;
    }

    private byte[] patchAay(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("v33".equals(name) && AAY_INIT_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // aay
                                mv.visitVarInsn(Opcodes.ALOAD, 2); // DXq (document)
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "audioevent/QuickAudioEvent",
                                    "registerClipProps",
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
                Log.info("[quick-audio-event] Patched aay.v33");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[quick-audio-event] Failed patching aay", t);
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
                    if ("v33".equals(name) && VSV_MENU_DESC.equals(desc)) {
                        patched[0] = true;
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean appended = false;

                            @Override
                            public void visitCode() {
                                super.visitCode();
                                // If Ctrl+Right-Click on an audio clip lane, build compact popup and return early.
                                mv.visitVarInsn(Opcodes.ALOAD, 0); // this (VsV / kid)
                                mv.visitVarInsn(Opcodes.ALOAD, 1); // dKd menu
                                mv.visitVarInsn(Opcodes.DLOAD, 2); // x
                                mv.visitVarInsn(Opcodes.DLOAD, 4); // y
                                mv.visitVarInsn(Opcodes.ALOAD, 6); // eoj modifiers
                                mv.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "audioevent/QuickAudioEvent",
                                    "handleCtrlRightClick",
                                    "(Ljava/lang/Object;Ljava/lang/Object;DDLjava/lang/Object;)Z",
                                    false
                                );
                                Label cont = new Label();
                                mv.visitJumpInsn(Opcodes.IFEQ, cont);
                                mv.visitInsn(Opcodes.RETURN);
                                mv.visitLabel(cont);
                                mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                // Right before super.v33(var1, var2, var4, var6), append our submenu for normal right-click
                                if (!appended && opcode == Opcodes.INVOKESPECIAL
                                        && "v33".equals(mName) && VSV_MENU_DESC.equals(mDesc)) {
                                    appended = true;
                                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                                    mv.visitVarInsn(Opcodes.ALOAD, 1);
                                    mv.visitVarInsn(Opcodes.DLOAD, 2);
                                    mv.visitVarInsn(Opcodes.DLOAD, 4);
                                    mv.visitVarInsn(Opcodes.ALOAD, 6);
                                    mv.visitMethodInsn(
                                        Opcodes.INVOKESTATIC,
                                        "audioevent/QuickAudioEvent",
                                        "appendSubmenu",
                                        "(Ljava/lang/Object;Ljava/lang/Object;DDLjava/lang/Object;)V",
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
                Log.info("[quick-audio-event] Patched VsV.v33(dKd, double, double, eoj)");
                return cw.toByteArray();
            }
        } catch (Throwable t) {
            Log.error("[quick-audio-event] Failed patching VsV", t);
        }
        return null;
    }
}
