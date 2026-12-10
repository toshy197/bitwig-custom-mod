package snapgrid;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import modloader.Log;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Interactive beat grid label ("[1/16]") in timeline horizontal scroll bars (a1T):
 *  - Click: toggle Adaptive beat grid on/off.
 *  - Drag up/down: change grid size from 8/1 to 1/64 (turns Adaptive off).
 *  - Alt+Drag up/down: switch straight / triplet / quintole / septole (turns Adaptive off).
 *  - Hover info bar: shows CLICK (Adaptive beat grid), DRAG (Grid size), ALT+DRAG (Triplet, quintole, septole).
 *  - Works even when the scroll bar's zoom area handle is directly over the grid label.
 *
 * Uses a tiny ASM-generated subclass of dqX (snapgrid.GridDragHandler) loaded lazily at runtime
 * so the mod compiles cleanly on JDK 17 with zero compile-time stubs against Bitwig's Java 25 jar.
 */
public final class GridDrag {
    private static final double STEP = 40.0;
    private static final String DRAG_HINT = "Grid size";
    private static final String ALT_DRAG_HINT = "Triplet, quintole, septole";
    private static final int ALT_BIT = 8; // eoj bit 8 = Alt
    private static final int[] ORDERS = {-4, -3, -2, -1, 1, 2, 3, 4, 5, 6};

    private static final Map<Object, double[]> BOXES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Object> PAINTING = new ThreadLocal<>();
    private static final ThreadLocal<Object[]> INFO = new ThreadLocal<>();

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> a1tClass;
    private static Class<?> handlerClass;
    private static Constructor<?> handlerCtor; // GridDragHandler(Object state)

    private static Object actAdaptive;       // CVP.YLV (dme)

    private static Method rxjDrawRoundRect;  // com.bitwig.graphics.rxJ.jaQ(DDDDD)V
    private static Method dscChildAt;        // duh.cSc(DD)Lduh;
    private static Method dmeShortName;      // dmg.cSc() -> String
    private static Method dqiAddDrag;        // dqi.TUp(String, eok, eoj, int) -> void
    private static Method eojFromBits;       // eoj.TUp(int) -> eoj
    private static Method eojIsAlt;          // eoj.EwU() -> boolean

    private static Method divGetDeltaY;      // dIV.SRI() -> double
    private static Method divGetMods;        // dIV.zeN() -> eoj

    private static Method a1tGetGridModel;   // a1T.Bip() -> fa
    private static Method faGetSnap;         // fa.Fgm() -> tHA
    private static Method faGetShownOrder;   // fa.heu() -> BHV
    private static Method bhvGetInt;         // BHV.getIntegerValue() -> int

    private static Method snapGetAdaptive;   // izL.XOR() -> Tl3
    private static Method snapSetAdaptive;   // izL.v33(boolean) -> void
    private static Method snapGetOrderProp;  // izL.XQF() -> XxJ
    private static Method snapGetSub;        // izL.YEn() -> eO
    private static Method snapSetSub;        // izL.v33(eO) -> void

    private static Method tl3GetBool;        // Tl3.getBoolValue() -> boolean
    private static Method xxjGetInt;         // XxJ.getIntegerValue() -> int
    private static Method xxjSetInt;         // XxJ.setIntegerValue(int) -> void
    private static Method eoGetCount;        // eO.v33() -> int
    private static Method eoFromCount;       // eO.v33(int) -> eO

    private GridDrag() {
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> rxj = cl.loadClass("com.bitwig.graphics.rxJ");
            Class<?> dsc = cl.loadClass("dSC");
            Class<?> dme = cl.loadClass("dme");
            Class<?> cvp = cl.loadClass("com.bitwig.flt.widget.core.timeline.CVP");
            Class<?> dqi = cl.loadClass("dqi");
            Class<?> eok = cl.loadClass("eok");
            Class<?> eoj = cl.loadClass("eoj");
            Class<?> div = cl.loadClass("dIV");
            Class<?> fa = cl.loadClass("fa");
            Class<?> bhv = cl.loadClass("BHV");
            Class<?> tha = cl.loadClass("tHA");
            Class<?> tl3 = cl.loadClass("com.bitwig.ramona.core.Tl3");
            Class<?> xxj = cl.loadClass("com.bitwig.ramona.core.XxJ");
            Class<?> eo = cl.loadClass("eO");

            a1tClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.a1T");

            Field adaptField = cvp.getDeclaredField("YLV");
            adaptField.setAccessible(true);
            actAdaptive = adaptField.get(null);

            rxjDrawRoundRect = rxj.getMethod("jaQ", double.class, double.class, double.class, double.class, double.class);
            dscChildAt = findMethod(dsc, "cSc", double.class, double.class);
            dmeShortName = findMethod(dme, "cSc");
            dqiAddDrag = dqi.getMethod("TUp", String.class, eok, eoj, int.class);
            eojFromBits = eoj.getMethod("TUp", int.class);
            eojIsAlt = eoj.getMethod("EwU");

            divGetDeltaY = findMethod(div, "SRI");
            divGetMods = findMethod(div, "zeN");

            a1tGetGridModel = findMethod(a1tClass, "Bip");
            faGetSnap = findMethod(fa, "Fgm");
            faGetShownOrder = findMethod(fa, "heu");
            bhvGetInt = bhv.getMethod("getIntegerValue");

            snapGetAdaptive = tha.getMethod("XOR");
            snapSetAdaptive = tha.getMethod("v33", boolean.class);
            snapGetOrderProp = tha.getMethod("XQF");
            snapGetSub = tha.getMethod("YEn");
            snapSetSub = tha.getMethod("v33", eo);

            tl3GetBool = tl3.getMethod("getBoolValue");
            xxjGetInt = xxj.getMethod("getIntegerValue");
            xxjSetInt = xxj.getMethod("setIntegerValue", int.class);
            eoGetCount = eo.getMethod("v33");
            eoFromCount = eo.getMethod("v33", int.class);

            handlerClass = defineHandlerSubclass(cl);
            handlerCtor = handlerClass.getConstructor(Object.class);

            initialized = true;
            Log.info("[snap-grid-controls] GridDrag reflection & handler initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[snap-grid-controls] GridDrag init failed", t);
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) throws NoSuchMethodException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return cls.getMethod(name, params);
    }

    // ---- ASM hooks called from Bitwig ----

    public static void painting(Object bar) {
        PAINTING.set(bar);
    }

    public static void paintBox(Object rxj, double x, double y, double w, double h, double r) {
        Object bar = PAINTING.get();
        PAINTING.remove();
        if (!initialized && !failed && rxj != null) {
            init(rxj.getClass().getClassLoader());
        }
        try {
            if (rxjDrawRoundRect != null) {
                rxjDrawRoundRect.invoke(rxj, x, y, w, h, r);
            }
            if (bar != null) {
                BOXES.put(bar, new double[]{x, y, w, h});
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] paintBox failed", t);
        }
    }

    public static Object wrapHandler(Object bitwigHandler, Object bar, double x) {
        if (failed || bar == null || !SnapGridConfig.DRAG_GRID) {
            return bitwigHandler;
        }
        if (!initialized) {
            init(bar.getClass().getClassLoader());
            if (!initialized) return bitwigHandler;
        }
        try {
            if (onLabel(bar, x)) {
                return handlerCtor.newInstance(new State(bar));
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] wrapHandler failed", t);
        }
        return bitwigHandler;
    }

    public static Object childAt(Object bar, double x, double y) {
        if (!initialized && !failed && bar != null) {
            init(bar.getClass().getClassLoader());
        }
        Object child = null;
        try {
            if (dscChildAt != null) {
                child = dscChildAt.invoke(bar, x, y);
            }
            if (child != null
                    && initialized
                    && SnapGridConfig.LABEL_OVER_ZOOM
                    && a1tClass.isInstance(bar)
                    && onLabel(bar, x)) {
                return null;
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] childAt failed", t);
        }
        return child;
    }

    public static void infoBarStart(Object handler, Object button, Object mods, int clicks, Object infoBar) {
        if (handlerClass != null && handlerClass.isInstance(handler)) {
            INFO.set(new Object[]{button, mods, clicks, infoBar});
        } else {
            INFO.remove();
        }
    }

    private static boolean onLabel(Object bar, double x) {
        if (!SnapGridConfig.DRAG_GRID) return false;
        double[] b = BOXES.get(bar);
        return b != null && x >= b[0] - 2.0 && x <= b[0] + b[2] + 2.0;
    }

    // ---- Handler delegate methods invoked by generated snapgrid.GridDragHandler ----

    public static String onClickHint(Object stateObj) {
        try {
            return (String) dmeShortName.invoke(actAdaptive);
        } catch (Throwable ignored) {
            return "Adaptive beat grid";
        }
    }

    public static String onDragHint(Object stateObj) {
        Object[] info = INFO.get();
        INFO.remove();
        if (info == null) return DRAG_HINT;
        try {
            Object entries = info[3];
            Object altMods = eojFromBits.invoke(null, ALT_BIT);
            dqiAddDrag.invoke(entries, DRAG_HINT, info[0], info[1], info[2]);
            dqiAddDrag.invoke(entries, ALT_DRAG_HINT, info[0], altMods, info[2]);
            return null;
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] onDragHint failed", t);
            return DRAG_HINT;
        }
    }

    public static void onPress(Object stateObj) {
        State s = (State) stateObj;
        try {
            Object grid = gridOf(s.bar);
            if (grid != null) {
                Object adaptProp = snapGetAdaptive.invoke(grid);
                s.adaptiveAtPress = Boolean.TRUE.equals(tl3GetBool.invoke(adaptProp));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onRelease(Object stateObj) {
        State s = (State) stateObj;
        try {
            if (!s.changed && Math.abs(s.travel) < STEP / 2.0) {
                Object grid = gridOf(s.bar);
                if (grid != null) {
                    snapSetAdaptive.invoke(grid, !s.adaptiveAtPress);
                }
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] onRelease failed", t);
        }
    }

    public static void onDragMove(Object stateObj, Object dragEvent) {
        State s = (State) stateObj;
        try {
            double dy = ((Number) divGetDeltaY.invoke(dragEvent)).doubleValue();
            s.travel += dy;

            Object mods = divGetMods.invoke(dragEvent);
            boolean alt = mods != null && Boolean.TRUE.equals(eojIsAlt.invoke(mods));

            Object grid = gridOf(s.bar);
            if (grid == null) return;

            if (alt != s.altMode || s.startOrder == Integer.MIN_VALUE) {
                s.altMode = alt;
                s.travel = 0.0;
                s.startOrder = shownOrder(s.bar, grid);
                Object sub = snapGetSub.invoke(grid);
                s.startSub = sub != null ? ((Number) eoGetCount.invoke(sub)).intValue() : 1;
                s.lastSet = Integer.MIN_VALUE;
            }

            int steps = (int) (-s.travel / STEP); // drag up -> finer grid
            if (steps == 0 && !s.changed) return;

            if (alt) {
                int count = Math.max(1, Math.min(7, s.startSub + 2 * steps));
                if (count != s.lastSet) {
                    s.lastSet = count;
                    s.changed = true;
                    snapSetAdaptive.invoke(grid, Boolean.FALSE);
                    Object eoVal = eoFromCount.invoke(null, count);
                    if (eoVal != null) {
                        snapSetSub.invoke(grid, eoVal);
                    }
                }
            } else {
                int idx = Math.max(0, Math.min(ORDERS.length - 1, indexOfOrder(s.startOrder) + steps));
                int order = ORDERS[idx];
                if (order != s.lastSet) {
                    s.lastSet = order;
                    s.changed = true;
                    snapSetAdaptive.invoke(grid, Boolean.FALSE);
                    Object orderProp = snapGetOrderProp.invoke(grid);
                    xxjSetInt.invoke(orderProp, order);
                }
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] onDragMove failed", t);
        }
    }

    private static Object gridOf(Object bar) throws Exception {
        Object fa = a1tGetGridModel.invoke(bar);
        return fa != null ? faGetSnap.invoke(fa) : null;
    }

    private static int shownOrder(Object bar, Object grid) throws Exception {
        Object orderProp = snapGetOrderProp.invoke(grid);
        int fixed = ((Number) xxjGetInt.invoke(orderProp)).intValue();
        try {
            Object adaptProp = snapGetAdaptive.invoke(grid);
            if (Boolean.TRUE.equals(tl3GetBool.invoke(adaptProp))) {
                Object fa = a1tGetGridModel.invoke(bar);
                Object shown = fa != null ? faGetShownOrder.invoke(fa) : null;
                if (shown != null) {
                    return ((Number) bhvGetInt.invoke(shown)).intValue();
                }
            }
        } catch (Throwable ignored) {
        }
        return fixed;
    }

    private static int indexOfOrder(int order) {
        int best = 0;
        for (int i = 0; i < ORDERS.length; i++) {
            if (Math.abs(ORDERS[i] - order) < Math.abs(ORDERS[best] - order)) {
                best = i;
            }
        }
        return best;
    }

    private static final class State {
        final Object bar;
        double travel;
        boolean altMode;
        int startOrder = Integer.MIN_VALUE;
        int startSub = 1;
        int lastSet = Integer.MIN_VALUE;
        boolean changed;
        boolean adaptiveAtPress;

        State(Object bar) {
            this.bar = bar;
        }
    }

    /**
     * Generates a minimal subclass {@code snapgrid.GridDragHandler extends dqX} at runtime
     * and defines it in a child ClassLoader of Bitwig's ModClassLoader.
     */
    private static Class<?> defineHandlerSubclass(ClassLoader parent) {
        String internalName = "snapgrid/GridDragHandler";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, internalName, null, "dqX", null);

        cw.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "state", "Ljava/lang/Object;", null, null).visitEnd();

        // public GridDragHandler(Object state) { super(); this.state = state; }
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/lang/Object;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "dqX", "<init>", "()V", false);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitFieldInsn(Opcodes.PUTFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public String v33(double, double, eoj) -> GridDrag.onClickHint(this.state)
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "v33", "(DDLeoj;)Ljava/lang/String;", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "snapgrid/GridDrag", "onClickHint", "(Ljava/lang/Object;)Ljava/lang/String;", false);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public String YLV(double, double, eoj) -> GridDrag.onDragHint(this.state)
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "YLV", "(DDLeoj;)Ljava/lang/String;", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "snapgrid/GridDrag", "onDragHint", "(Ljava/lang/Object;)Ljava/lang/String;", false);
        mv.visitInsn(Opcodes.ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public boolean jB_() -> true (receive drag moves)
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "jB_", "()Z", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public void v33(dIP) -> no-op
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "v33", "(LdIP;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public void EwU() -> GridDrag.onPress(this.state); super.EwU();
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "EwU", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "snapgrid/GridDrag", "onPress", "(Ljava/lang/Object;)V", false);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "dqX", "EwU", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public void qKA() -> GridDrag.onRelease(this.state); super.qKA();
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "qKA", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "snapgrid/GridDrag", "onRelease", "(Ljava/lang/Object;)V", false);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "dqX", "qKA", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        // public void v33(dIV) -> GridDrag.onDragMove(this.state, event);
        mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "v33", "(LdIV;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, internalName, "state", "Ljava/lang/Object;");
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "snapgrid/GridDrag", "onDragMove", "(Ljava/lang/Object;Ljava/lang/Object;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();

        cw.visitEnd();
        byte[] bytes = cw.toByteArray();

        ClassLoader loader = new ClassLoader(parent) {
            Class<?> define() {
                return defineClass("snapgrid.GridDragHandler", bytes, 0, bytes.length);
            }
        };
        try {
            Method m = loader.getClass().getDeclaredMethod("define");
            m.setAccessible(true);
            return (Class<?>) m.invoke(loader);
        } catch (Throwable t) {
            throw new RuntimeException("Failed defining snapgrid.GridDragHandler", t);
        }
    }
}
