package sessiontimer;

import modloader.Log;
import modloader.ModTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * ASM bytecode transformer for "Project & Session Time Counter" on Bitwig Studio 6.1.0.
 *
 * Patches 5 classes with zero StackMapTable frame changes:
 * 1. aCe.TUp(LdVD;)V        -> registers main window (aCe) for active-project (QS) & focus tracking.
 * 2. aBI.KUf()Lduh;         -> appends collapsible bottom status bar pill right after Lua (Info Bar).
 * 3. aYi.TUp(LaBI;LajR;)V   -> wraps Device Panel content (EwU) with collapsible Master Timer card.
 *    aYi.v33(LjLF;)V        -> updates Master Timer card visibility whenever selected track changes.
 * 4. dmm.v33(LdqX;Leok;Leoj;)V & dmm.v33(LdqX;DDLeoj;)V -> pings SessionTimerEngine.markActivity().
 * 5. drg.v33(Leof;)Lduh;    -> pings SessionTimerEngine.markActivity().
 */
public final class SessionTimerTransformer implements ModTransformer {
    private static final String HOOK_CLASS = "sessiontimer/SessionTimerHook";
    private static final String ENGINE_CLASS = "sessiontimer/SessionTimerEngine";

    @Override
    public byte[] transform(String className, byte[] classBytes) {
        if ("aCe".equals(className)) return transformMainWindow(classBytes);
        if ("aBI".equals(className)) return transformProjectViewBottomBar(classBytes);
        if ("aYi".equals(className)) return transformDevicePanel(classBytes);
        if ("dmm".equals(className)) return transformDisplayMouse(classBytes);
        if ("drg".equals(className)) return transformKeyDispatch(classBytes);
        return null;
    }

    private byte[] transformMainWindow(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(cr, 0);
        boolean[] patched = {false};

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("TUp".equals(name) && "(LdVD;)V".equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                HOOK_CLASS,
                                "registerMainWindow",
                                "(Ljava/lang/Object;)V",
                                false
                            );
                            patched[0] = true;
                        }

                        @Override
                        public void visitMaxs(int maxStack, int maxLocals) {
                            super.visitMaxs(Math.max(maxStack, 2), maxLocals);
                        }
                    };
                }
                return mv;
            }
        };

        cr.accept(cv, 0);
        if (patched[0]) {
            Log.info("[project-session-timer] Patched aCe.TUp(dVD) (window/project registration)");
            return cw.toByteArray();
        }
        Log.info("[project-session-timer] WARN: Could not find aCe.TUp(dVD)");
        return null;
    }

    private byte[] transformProjectViewBottomBar(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(cr, 0);
        boolean[] patched = {false};

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("KUf".equals(name) && "()Lduh;".equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        private boolean sawGetLua = false;

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            super.visitFieldInsn(opcode, owner, fName, fDesc);
                            if (opcode == Opcodes.GETFIELD
                                && "aBI".equals(owner)
                                && "Lua".equals(fName)
                                && "LdVG;".equals(fDesc)) {
                                sawGetLua = true;
                            }
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                            if (sawGetLua
                                && !patched[0]
                                && opcode == Opcodes.INVOKEVIRTUAL
                                && "dVD".equals(owner)
                                && "ATl".equals(mName)
                                && "(Lduh;)V".equals(mDesc)) {
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitVarInsn(Opcodes.ALOAD, 1);
                                super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    HOOK_CLASS,
                                    "attachBottomBar",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                    false
                                );
                                patched[0] = true;
                                sawGetLua = false;
                            }
                        }

                        @Override
                        public void visitMaxs(int maxStack, int maxLocals) {
                            super.visitMaxs(Math.max(maxStack, 3), maxLocals);
                        }
                    };
                }
                return mv;
            }
        };

        cr.accept(cv, 0);
        if (patched[0]) {
            Log.info("[project-session-timer] Patched aBI.KUf() (bottom status bar pill)");
            return cw.toByteArray();
        }
        Log.info("[project-session-timer] WARN: Could not find Lua/ATl hook site in aBI.KUf()");
        return null;
    }

    private byte[] transformDevicePanel(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(cr, 0);
        boolean[] patchedWrap = {false};
        boolean[] patchedTrack = {false};

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("TUp".equals(name) && "(LaBI;LajR;)V".equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if (!patchedWrap[0]
                                && opcode == Opcodes.INVOKEVIRTUAL
                                && ("aYi".equals(owner) || "aYm".equals(owner) || "aYq".equals(owner))
                                && "YLV".equals(mName)
                                && "(Lduh;)V".equals(mDesc)) {
                                super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    HOOK_CLASS,
                                    "wrapDevicePanelContent",
                                    "(Ljava/lang/Object;Ljava/lang/Object;)V",
                                    false
                                );
                                patchedWrap[0] = true;
                                return;
                            }
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf);
                        }
                    };
                }
                if ("v33".equals(name) && "(Lcom/bitwig/flt/document/core/iface/jLF;)V".equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.RETURN) {
                                super.visitVarInsn(Opcodes.ALOAD, 0);
                                super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    HOOK_CLASS,
                                    "onDevicePanelTrackChanged",
                                    "(Ljava/lang/Object;)V",
                                    false
                                );
                                patchedTrack[0] = true;
                            }
                            super.visitInsn(opcode);
                        }

                        @Override
                        public void visitMaxs(int maxStack, int maxLocals) {
                            super.visitMaxs(Math.max(maxStack, 2), maxLocals);
                        }
                    };
                }
                return mv;
            }
        };

        cr.accept(cv, 0);
        if (patchedWrap[0] || patchedTrack[0]) {
            Log.info("[project-session-timer] Patched aYi (wrap=" + patchedWrap[0] + ", track=" + patchedTrack[0] + ")");
            return cw.toByteArray();
        }
        Log.info("[project-session-timer] WARN: Could not find hook sites in aYi");
        return null;
    }

    private byte[] transformDisplayMouse(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(cr, 0);
        int[] patchedCount = {0};

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("v33".equals(name)
                    && ("(LdqX;Leok;Leoj;)V".equals(desc) || "(LdqX;DDLeoj;)V".equals(desc))) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            super.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                ENGINE_CLASS,
                                "markActivity",
                                "()V",
                                false
                            );
                            patchedCount[0]++;
                        }
                    };
                }
                return mv;
            }
        };

        cr.accept(cv, 0);
        if (patchedCount[0] > 0) {
            Log.info("[project-session-timer] Patched dmm mouse activity hooks (" + patchedCount[0] + ")");
            return cw.toByteArray();
        }
        Log.info("[project-session-timer] WARN: Could not find mouse activity hook sites in dmm");
        return null;
    }

    private byte[] transformKeyDispatch(byte[] bytes) {
        ClassReader cr = new ClassReader(bytes);
        ClassWriter cw = new ClassWriter(cr, 0);
        boolean[] patched = {false};

        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if ("v33".equals(name) && "(Leof;)Lduh;".equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM9, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            super.visitMethodInsn(
                                Opcodes.INVOKESTATIC,
                                ENGINE_CLASS,
                                "markActivity",
                                "()V",
                                false
                            );
                            patched[0] = true;
                        }
                    };
                }
                return mv;
            }
        };

        cr.accept(cv, 0);
        if (patched[0]) {
            Log.info("[project-session-timer] Patched drg.v33(eof) key activity hook");
            return cw.toByteArray();
        }
        Log.info("[project-session-timer] WARN: Could not find key activity hook site in drg");
        return null;
    }
}
