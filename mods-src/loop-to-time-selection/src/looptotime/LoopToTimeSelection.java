package looptotime;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import modloader.Log;

/**
 * Runtime logic for "Arranger: Convert Loop to Time Selection" on Bitwig Studio 6.1.0.
 *
 * Behavior:
 *  - Right-click the Arranger loop region -> "Convert Loop to Time Selection".
 *  - Or bind a custom shortcut under Settings -> Shortcuts -> Arranger -> "Convert Loop to Time Selection".
 *  - Copies the editor's loop start/end into its time selection (preserving currently selected lanes;
 *    if none are selected in the Arranger, selects all tracks) and switches the editor to time selection.
 */
public final class LoopToTimeSelection {
    private static final String ACTION_NAME = "Convert Loop to Time Selection";
    private static final String ACTION_ICON = "action/convert_to_time_selection.svg";
    private static final String TRIGGER_ACTION_ID = "Full screen"; // dtj.EwU

    private static volatile Object action; // dme
    private static volatile boolean registeredInApp = false;
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> bjpClass;      // bjP (arranger_loop_region_selection)
    private static Class<?> vsvClass;      // com.bitwig.flt.widget.core.timeline.VsV
    private static Class<?> duhClass;      // duh
    private static Class<?> bhuClass;      // bhU
    private static Class<?> exvClass;      // exV (editor base)
    private static Class<?> ew1Class;      // eW1 (arranger editor)
    private static Class<?> jtjClass;      // com.bitwig.flt.document.core.iface.jTJ
    private static Class<?> rnClass;       // com.bitwig.flt.document.core.iface.RN
    private static Class<?> kkrClass;      // com.bitwig.flt.document.core.master.kkr

    private static Method dmeGetId;        // dmg.tGW() -> String
    private static Method dosRegister;     // doS.TUp(dme) -> void
    private static Method dlyCreate;       // dlY.v33(dme, Runnable) -> dlY
    private static Method duhBindAction;   // duh.v33(dme, Runnable) -> dlY
    private static Method duhParent;       // duh.xxo() -> duh
    private static Method dkdSeparator;    // dKd.w2l() -> void
    private static Method dkdAddAction;    // dKd.TUp(dlY) -> dJN
    private static Method blpKindId;       // blP.Iz2() -> String

    private static Method bhuGetModel;     // bhU.lU_() -> bhW
    private static Method vsvGetModel;     // VsV.my_() -> bhW
    private static Method bhwGetEditor;    // bhW.mN_() -> Y1Y (runtime: exV)

    private static Method exvGetLoop;      // exV.fP_() -> UpC
    private static Method exvGetTimeSel;   // exV.dDz() -> pxE
    private static Method exvSetTimeMode;  // exV.Iz2(boolean) -> void
    private static Method exvGetProject;   // exV.fW1() -> DXq

    private static Method upcGetStart;     // NNd/Sbg.T1L() -> double
    private static Method upcGetEnd;       // NNd.IVb() -> double

    private static Method pxeGetLanes;     // kVK.jaQ() -> List
    private static Method pxeSetLanes;     // KIT.v33(Collection) -> void
    private static Method pxeSetRange;     // xaW.v33(double, double) -> void

    private static Method jtjRootGroup;    // jTJ.hBa() -> RN
    private static Method rnChildren;      // S1I.jDA() -> List
    private static Method kkrArrangerLane; // kkr.bU_() -> GSp

    private LoopToTimeSelection() {
    }

    public static void onActionRegistered(Object app, Object registeredDme) {
        if (registeredInApp || failed || app == null || registeredDme == null) return;
        try {
            ClassLoader cl = app.getClass().getClassLoader();
            if (dmeGetId == null) {
                Class<?> dme = cl.loadClass("dme");
                dmeGetId = findMethod(dme, "tGW");
                Class<?> dos = cl.loadClass("doS");
                dosRegister = findMethod(dos, "TUp", dme);
            }
            Object id = dmeGetId.invoke(registeredDme);
            if (!TRIGGER_ACTION_ID.equals(id)) return;

            registeredInApp = true;
            Object act = ensureAction(cl);
            if (act != null) {
                dosRegister.invoke(app, act);
                Log.info("[loop-to-time-selection] Registered in doS Shortcuts (Arranger): " + ACTION_NAME);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[loop-to-time-selection] onActionRegistered failed", t);
        }
    }

    private static synchronized Object ensureAction(ClassLoader cl) {
        if (action != null || failed) return action;
        try {
            Class<?> abi = cl.loadClass("aBI");
            Class<?> dme = cl.loadClass("dme");
            Class<?> dma = cl.loadClass("dma");

            Field catField = abi.getDeclaredField("jaQ"); // new dma("arranger")
            catField.setAccessible(true);
            Object arrangerCategory = catField.get(null);

            Constructor<?> ctor = dme.getConstructor(String.class, dma, String.class, boolean.class);
            action = ctor.newInstance(ACTION_NAME, arrangerCategory, ACTION_ICON, Boolean.FALSE);
        } catch (Throwable t) {
            failed = true;
            Log.error("[loop-to-time-selection] ensureAction failed", t);
        }
        return action;
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> dme = cl.loadClass("dme");
            Class<?> dly = cl.loadClass("dlY");
            Class<?> dkd = cl.loadClass("dKd");
            Class<?> blp = cl.loadClass("blP");
            Class<?> bhw = cl.loadClass("bhW");
            Class<?> upc = cl.loadClass("UpC");
            Class<?> pxe = cl.loadClass("pxE");

            bjpClass = cl.loadClass("bjP");
            vsvClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.VsV");
            duhClass = cl.loadClass("duh");
            bhuClass = cl.loadClass("bhU");
            exvClass = cl.loadClass("exV");
            ew1Class = cl.loadClass("eW1");
            jtjClass = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            rnClass = cl.loadClass("com.bitwig.flt.document.core.iface.RN");
            kkrClass = cl.loadClass("com.bitwig.flt.document.core.master.kkr");

            dlyCreate = dly.getMethod("v33", dme, Runnable.class);
            duhBindAction = findMethod(duhClass, "v33", dme, Runnable.class);
            duhParent = findMethod(duhClass, "xxo");
            dkdSeparator = findMethod(dkd, "w2l");
            dkdAddAction = findMethod(dkd, "TUp", dly);
            blpKindId = findMethod(blp, "Iz2");

            bhuGetModel = findMethod(bhuClass, "lU_");
            vsvGetModel = findMethod(vsvClass, "my_");
            bhwGetEditor = findMethod(bhw, "mN_");

            exvGetLoop = findMethod(exvClass, "fP_");
            exvGetTimeSel = findMethod(exvClass, "dDz");
            exvSetTimeMode = findMethod(exvClass, "Iz2", boolean.class);
            exvGetProject = findMethod(exvClass, "fW1");

            upcGetStart = findMethod(upc, "T1L");
            upcGetEnd = findMethod(upc, "IVb");

            pxeGetLanes = findMethod(pxe, "jaQ");
            pxeSetLanes = findMethod(pxe, "v33", Collection.class);
            pxeSetRange = findMethod(pxe, "v33", double.class, double.class);

            jtjRootGroup = jtjClass.getMethod("hBa");
            rnChildren = rnClass.getMethod("jDA");
            kkrArrangerLane = findMethod(kkrClass, "bU_");

            initialized = true;
            Log.info("[loop-to-time-selection] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[loop-to-time-selection] Init failed", t);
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

    public static void bindToTimeline(Object vsv) {
        if (failed || vsv == null) return;
        ClassLoader cl = vsv.getClass().getClassLoader();
        Object act = ensureAction(cl);
        if (act == null) return;
        if (!initialized) {
            init(cl);
            if (!initialized) return;
        }
        try {
            duhBindAction.invoke(vsv, act, (Runnable) () -> convertLoop(vsv, null));
        } catch (Throwable t) {
            Log.error("[loop-to-time-selection] bindToTimeline failed", t);
        }
    }

    public static void onSelectionMenu(Object blp, Object menu, Object widget, Object selection) {
        if (failed || blp == null || menu == null) return;
        ClassLoader cl = blp.getClass().getClassLoader();
        Object act = ensureAction(cl);
        if (act == null) return;
        if (!initialized) {
            init(cl);
            if (!initialized) return;
        }
        try {
            boolean isLoopMenu = bjpClass.isInstance(blp);
            if (!isLoopMenu) {
                Object kindId = blpKindId.invoke(blp);
                isLoopMenu = "loop_region".equals(kindId);
            }
            if (!isLoopMenu) return;

            dkdSeparator.invoke(menu);
            Object dly = dlyCreate.invoke(null, act, (Runnable) () -> convertLoop(widget, selection));
            dkdAddAction.invoke(menu, dly);
        } catch (Throwable t) {
            Log.error("[loop-to-time-selection] onSelectionMenu failed", t);
        }
    }

    private static void convertLoop(Object widget, Object selection) {
        try {
            Object editor = resolveEditor(widget, selection);
            if (editor == null) {
                Log.info("[loop-to-time-selection] No timeline editor found");
                return;
            }

            Object loop = exvGetLoop.invoke(editor);
            if (loop == null) {
                Log.info("[loop-to-time-selection] Editor has no loop range");
                return;
            }

            double start = ((Number) upcGetStart.invoke(loop)).doubleValue();
            double end = ((Number) upcGetEnd.invoke(loop)).doubleValue();
            if (!(end > start)) {
                Log.info("[loop-to-time-selection] Empty loop (" + start + " .. " + end + ")");
                return;
            }

            Object timeSel = exvGetTimeSel.invoke(editor);
            if (timeSel == null) return;

            List<?> current = (List<?>) pxeGetLanes.invoke(timeSel);
            List<Object> lanes = new ArrayList<>();
            if (current != null) {
                lanes.addAll(current);
            }

            if (lanes.isEmpty() && ew1Class.isInstance(editor)) {
                Object project = exvGetProject.invoke(editor);
                if (project != null && jtjClass.isInstance(project)) {
                    Object rootGroup = jtjRootGroup.invoke(project);
                    collectAllTrackLanes(rootGroup, lanes);
                }
            }

            if (lanes.isEmpty()) {
                Log.info("[loop-to-time-selection] No lanes available to select");
                return;
            }

            pxeSetLanes.invoke(timeSel, lanes);
            pxeSetRange.invoke(timeSel, start, end);
            exvSetTimeMode.invoke(editor, Boolean.TRUE);
            Log.info("[loop-to-time-selection] Converted loop " + start + " .. " + end + " on " + lanes.size() + " lane(s)");
        } catch (Throwable t) {
            Log.error("[loop-to-time-selection] convertLoop failed", t);
        }
    }

    private static Object resolveEditor(Object widget, Object selection) throws Exception {
        Object model = null;
        if (selection != null && bhuClass.isInstance(selection)) {
            model = bhuGetModel.invoke(selection);
        }
        if (model == null && widget != null) {
            Object timeline = findTimelineWidget(widget);
            if (timeline != null) {
                model = vsvGetModel.invoke(timeline);
            }
        }
        if (model == null) return null;
        Object editor = bhwGetEditor.invoke(model);
        return (editor != null && exvClass.isInstance(editor)) ? editor : null;
    }

    private static Object findTimelineWidget(Object widget) throws Exception {
        Object cur = widget;
        for (int i = 0; cur != null && i < 64; i++) {
            if (vsvClass.isInstance(cur)) {
                return cur;
            }
            cur = duhClass.isInstance(cur) ? duhParent.invoke(cur) : null;
        }
        return null;
    }

    private static void collectAllTrackLanes(Object group, List<Object> out) throws Exception {
        if (group == null || !rnClass.isInstance(group)) return;
        List<?> children = (List<?>) rnChildren.invoke(group);
        if (children == null) return;
        for (Object child : children) {
            if (child == null) continue;
            if (kkrClass.isInstance(child)) {
                Object lane = kkrArrangerLane.invoke(child);
                if (lane != null) {
                    out.add(lane);
                }
            }
            if (rnClass.isInstance(child)) {
                collectAllTrackLanes(child, out);
            }
        }
    }
}
