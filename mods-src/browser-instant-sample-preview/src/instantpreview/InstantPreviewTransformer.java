package instantpreview;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Speeds up Browser sample preview in Bitwig Studio 6.1.0 via three lightweight
 * bytecode tweaks (no background threads, no UI, no reflection):
 *
 * 1) In.TUp(LBW;)V (browser selection change):
 *    Changes the selection throttle passed to Es.v33(int) -> rZG from 300ms to 0ms.
 *    rZG has a built-in fast path for 0ms that executes immediately without scheduling a TimerTask.
 *
 * 2) com.bitwig.flt.document.core.master.file_preview.bgM.TUp(Ljava/lang/String;Z)V:
 *    Changes the preview player follow-up throttle passed to Msg.v33(long) -> rZG
 *    from 100ms to 20ms so rapid arrowing still coalesces bursts while feeling immediate.
 *
 * 3) com.bitwig.flt.document.core.master.file_preview.bgM.v33(Ljava/lang/String;ZLIxq;Z)V:
 *    Replaces the this.YeF() check ("can reload file for accurate tempo?") with false so
 *    loops in Sync-to-project mode play immediately after the first load instead of reloading twice.
 */
public final class InstantPreviewTransformer implements ModTransformer {
    private static final String BROWSER_SESSION_CLASS = "In";
    private static final String FILE_PREVIEW_CLASS = "com.bitwig.flt.document.core.master.file_preview.bgM";
    private static final String FILE_PREVIEW_INTERNAL = "com/bitwig/flt/document/core/master/file_preview/bgM";
    private static final String FILE_PREVIEW_SUPER_INTERNAL = "com/bitwig/flt/document/core/master/file_preview/XFF";

    private static final long PREVIEW_THROTTLE_MS = 20L;

    @Override
    public byte[] transform(String className, byte[] bytes) {
        if (BROWSER_SESSION_CLASS.equals(className)) {
            return patchBrowserSession(bytes);
        }
        if (FILE_PREVIEW_CLASS.equals(className)) {
            return patchFilePreviewPlayer(bytes);
        }
        return null;
    }

    private byte[] patchBrowserSession(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patched = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(LBW;)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKESTATIC
                                        && "Es".equals(owner)
                                        && "v33".equals(mName)
                                        && "(I)LrZG;".equals(mDesc)) {
                                    replaced = true;
                                    patched[0] = true;
                                    // Replace the 300ms int argument on the stack with 0ms
                                    mv.visitInsn(Opcodes.POP);
                                    mv.visitInsn(Opcodes.ICONST_0);
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patched[0]) {
                Log.info("[browser-instant-sample-preview] Patched In.TUp(BW): browser throttle 300ms -> 0ms");
                return cw.toByteArray();
            }
            Log.info("[browser-instant-sample-preview] WARNING: Es.v33(I)LrZG; not found in In.TUp(BW)");
        } catch (Throwable t) {
            Log.error("[browser-instant-sample-preview] Failed patching In", t);
        }
        return null;
    }

    private byte[] patchFilePreviewPlayer(byte[] bytes) {
        try {
            ClassReader cr = new ClassReader(bytes);
            ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
            final boolean[] patchedThrottle = {false};
            final boolean[] patchedReload = {false};

            cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                    if ("TUp".equals(name) && "(Ljava/lang/String;Z)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && "com/bitwig/ramona/core/Msg".equals(owner)
                                        && "v33".equals(mName)
                                        && "(J)LrZG;".equals(mDesc)) {
                                    replaced = true;
                                    patchedThrottle[0] = true;
                                    // Replace the 100L ms long argument on the stack with 20L ms
                                    mv.visitInsn(Opcodes.POP2);
                                    mv.visitLdcInsn(PREVIEW_THROTTLE_MS);
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    if ("v33".equals(name) && "(Ljava/lang/String;ZLIxq;Z)V".equals(desc)) {
                        return new MethodVisitor(Opcodes.ASM9, mv) {
                            private boolean replaced = false;

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (!replaced
                                        && opcode == Opcodes.INVOKEVIRTUAL
                                        && (FILE_PREVIEW_INTERNAL.equals(owner) || FILE_PREVIEW_SUPER_INTERNAL.equals(owner))
                                        && "YeF".equals(mName)
                                        && "()Z".equals(mDesc)) {
                                    replaced = true;
                                    patchedReload[0] = true;
                                    // Consume 'this' receiver and push false to skip the second sync-to-project reload
                                    mv.visitInsn(Opcodes.POP);
                                    mv.visitInsn(Opcodes.ICONST_0);
                                    return;
                                }
                                super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            }
                        };
                    }
                    return mv;
                }
            }, 0);

            if (patchedThrottle[0] || patchedReload[0]) {
                Log.info("[browser-instant-sample-preview] Patched file_preview/bgM: throttle20ms="
                        + patchedThrottle[0] + ", skipTempoReload=" + patchedReload[0]);
                return cw.toByteArray();
            }
            Log.info("[browser-instant-sample-preview] WARNING: no hooks matched in file_preview/bgM");
        } catch (Throwable t) {
            Log.error("[browser-instant-sample-preview] Failed patching file_preview/bgM", t);
        }
        return null;
    }
}
