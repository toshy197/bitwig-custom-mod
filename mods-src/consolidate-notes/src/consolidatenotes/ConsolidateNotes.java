package consolidatenotes;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import modloader.Log;

/**
 * Runtime logic for "Piano Roll: Consolidate Notes" on Bitwig Studio 6.1.0.
 *
 * Behavior:
 *  - Right-click selected notes in Detail Editor (Tracks view) -> "Consolidate".
 *  - Or assign a shortcut under Settings -> Shortcuts -> Detail Editor -> "Consolidate Selected Notes".
 *  - Computes [minStart, maxEnd] across all selected arranger notes/events and consolidates
 *    each involved track's arranger lane across that range via Bitwig's native fen.v33(...) in one Undo step.
 */
public final class ConsolidateNotes {
    private static final String ACTION_NAME = "Consolidate Selected Notes";
    private static final String MENU_LABEL = "Consolidate";
    private static final String ACTION_ICON = "join.svg";
    private static final String TRIGGER_ACTION_ID = "Full screen"; // dtj.EwU

    private static volatile Object action; // dme
    private static volatile boolean registeredInApp = false;
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> vsvClass;      // com.bitwig.flt.widget.core.timeline.VsV
    private static Class<?> jtjWidgetClass;// com.bitwig.flt.widget.core.timeline.jTJ
    private static Class<?> tzWidgetClass; // com.bitwig.flt.widget.core.timeline.tZ
    private static Class<?> amhWidgetClass;// aMH
    private static Class<?> amxWidgetClass;// aMX
    private static Class<?> bhuClass;      // bhU
    private static Class<?> fodClass;      // fOD (selected note/event wrapper)

    private static Method dmeGetId;        // dmg.tGW() -> String
    private static Method dosRegister;     // doS.TUp(dme) -> void
    private static Method dlyCreateNamed;  // dlY.v33(dme, String) -> dlY
    private static Method dlySetRunnable;  // dlY.v33(Runnable) -> void
    private static Method duhBindAction;   // duh.v33(dme, Runnable) -> dlY
    private static Method dkdSeparator;    // dKd.w2l() -> void
    private static Method dkdAddAction;    // dKd.TUp(dlY) -> dJN
    private static Method blpKindId;       // blP.Iz2() -> String

    private static Method vsvGetModel;     // VsV.my_() -> bhW
    private static Method bhwGetSelection; // bhW.EwU() -> bhU
    private static Method bhuGetItemsVal;  // bhU.XpF() -> XfD
    private static Method xfdGetValue;     // XfD.getValue() -> Object (List)

    private static Method fodGetClip;      // qLS.YXc() -> bT (gnS)
    private static Method fodGetStart;     // sOR.QmM() -> double (arrangement start)
    private static Method fodGetEnd;       // fOD.NRV() -> double (arrangement end)
    private static Method fodGetEditor;    // HPt.uYK() -> exV

    private static Method gnsGetLauncher;  // gnS.dy_() -> ntl (non-null for Clip Launcher clips)
    private static Method gnsGetTrack;     // gnS.XyG() -> kkr
    private static Method kkrArrangerLane; // kkr.bU_() -> GSp

    private static Method fenInstance;     // fen.cfn() -> fen
    private static Method fenCanConsolidate;// fen.YLV(List, double, double) -> boolean
    private static Method fenConsolidate;  // fen.v33(List, double, double, exV) -> void

    private ConsolidateNotes() {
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
                Log.info("[consolidate-notes] Registered in doS Shortcuts (Detail Editor): " + ACTION_NAME);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[consolidate-notes] onActionRegistered failed", t);
        }
    }

    private static synchronized Object ensureAction(ClassLoader cl) {
        if (action != null || failed) return action;
        try {
            Class<?> abi = cl.loadClass("aBI");
            Class<?> dme = cl.loadClass("dme");
            Class<?> dma = cl.loadClass("dma");

            Field catField = abi.getDeclaredField("qKA"); // new dma("detail_editor")
            catField.setAccessible(true);
            Object detailEditorCategory = catField.get(null);

            Constructor<?> ctor = dme.getConstructor(String.class, dma, String.class, boolean.class);
            action = ctor.newInstance(ACTION_NAME, detailEditorCategory, ACTION_ICON, Boolean.FALSE);
        } catch (Throwable t) {
            failed = true;
            Log.error("[consolidate-notes] ensureAction failed", t);
        }
        return action;
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> dme = cl.loadClass("dme");
            Class<?> dly = cl.loadClass("dlY");
            Class<?> duh = cl.loadClass("duh");
            Class<?> dkd = cl.loadClass("dKd");
            Class<?> blp = cl.loadClass("blP");
            Class<?> bhw = cl.loadClass("bhW");
            Class<?> xfd = cl.loadClass("XfD");
            Class<?> gns = cl.loadClass("gnS");
            Class<?> kkr = cl.loadClass("com.bitwig.flt.document.core.master.kkr");
            Class<?> exv = cl.loadClass("exV");
            Class<?> fen = cl.loadClass("fen");

            vsvClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.VsV");
            jtjWidgetClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.jTJ");
            tzWidgetClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.tZ");
            amhWidgetClass = cl.loadClass("aMH");
            amxWidgetClass = cl.loadClass("aMX");
            bhuClass = cl.loadClass("bhU");
            fodClass = cl.loadClass("fOD");

            dlyCreateNamed = dly.getMethod("v33", dme, String.class);
            dlySetRunnable = findMethod(dly, "v33", Runnable.class);
            duhBindAction = findMethod(duh, "v33", dme, Runnable.class);
            dkdSeparator = findMethod(dkd, "w2l");
            dkdAddAction = findMethod(dkd, "TUp", dly);
            blpKindId = findMethod(blp, "Iz2");

            vsvGetModel = findMethod(vsvClass, "my_");
            bhwGetSelection = findMethod(bhw, "EwU");
            bhuGetItemsVal = findMethod(bhuClass, "XpF");
            xfdGetValue = xfd.getMethod("getValue");

            fodGetClip = findMethod(fodClass, "YXc");
            fodGetStart = findMethod(fodClass, "QmM");
            fodGetEnd = findMethod(fodClass, "NRV");
            fodGetEditor = findMethod(fodClass, "uYK");

            gnsGetLauncher = findMethod(gns, "dy_");
            gnsGetTrack = findMethod(gns, "XyG");
            kkrArrangerLane = findMethod(kkr, "bU_");

            fenInstance = fen.getMethod("cfn");
            fenCanConsolidate = fen.getMethod("YLV", List.class, double.class, double.class);
            fenConsolidate = fen.getMethod("v33", List.class, double.class, double.class, exv);

            initialized = true;
            Log.info("[consolidate-notes] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[consolidate-notes] Init failed", t);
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

    private static boolean isNoteEditor(Object widget) {
        return jtjWidgetClass.isInstance(widget)
                || tzWidgetClass.isInstance(widget)
                || amhWidgetClass.isInstance(widget)
                || amxWidgetClass.isInstance(widget);
    }

    public static void bindIfNoteEditor(Object vsv) {
        if (failed || vsv == null) return;
        ClassLoader cl = vsv.getClass().getClassLoader();
        Object act = ensureAction(cl);
        if (act == null) return;
        if (!initialized) {
            init(cl);
            if (!initialized) return;
        }
        if (!isNoteEditor(vsv)) return;
        try {
            duhBindAction.invoke(vsv, act, (Runnable) () -> consolidate(vsv, null));
        } catch (Throwable t) {
            Log.error("[consolidate-notes] bindIfNoteEditor failed", t);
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
            Object kindId = blpKindId.invoke(blp);
            if (!"arranger_instrument_note".equals(kindId)
                    && !"arranger_instrument_and_audio_note".equals(kindId)) {
                return;
            }
            if (!hasSelectedNotes(widget, selection)) {
                return;
            }

            dkdSeparator.invoke(menu);
            Object dly = dlyCreateNamed.invoke(null, act, MENU_LABEL);
            dlySetRunnable.invoke(dly, (Runnable) () -> consolidate(widget, selection));
            dkdAddAction.invoke(menu, dly);
        } catch (Throwable t) {
            Log.error("[consolidate-notes] onSelectionMenu failed", t);
        }
    }

    private static boolean hasSelectedNotes(Object widget, Object selection) {
        try {
            Object sel = resolveSelection(widget, selection);
            if (sel == null) return false;
            List<?> items = getSelectedItems(sel);
            return items != null && !items.isEmpty();
        } catch (Throwable t) {
            return true;
        }
    }

    private static void consolidate(Object widget, Object selection) {
        try {
            Object sel = resolveSelection(widget, selection);
            if (sel == null) {
                Log.info("[consolidate-notes] No note selection found");
                return;
            }

            List<?> rawItems = getSelectedItems(sel);
            if (rawItems == null || rawItems.isEmpty()) {
                Log.info("[consolidate-notes] No selected items");
                return;
            }

            double start = Double.POSITIVE_INFINITY;
            double end = Double.NEGATIVE_INFINITY;
            Object editor = null;
            Map<Object, Object> lanes = new LinkedHashMap<>();

            for (Object item : rawItems) {
                if (item == null || !fodClass.isInstance(item)) continue;
                Object clip = fodGetClip.invoke(item);
                if (clip == null) continue;

                // Skip notes belonging to Clip Launcher clips (Consolidate is for Arranger Tracks view)
                Object launcher = null;
                try {
                    launcher = gnsGetLauncher.invoke(clip);
                } catch (Throwable ignored) {
                }
                if (launcher != null) continue;

                double s = ((Number) fodGetStart.invoke(item)).doubleValue();
                double e = ((Number) fodGetEnd.invoke(item)).doubleValue();
                Object track = gnsGetTrack.invoke(clip);
                if (!(e > s) || track == null) continue;

                if (s < start) start = s;
                if (e > end) end = e;
                if (editor == null) {
                    editor = fodGetEditor.invoke(item);
                }
                if (!lanes.containsKey(track)) {
                    Object lane = kkrArrangerLane.invoke(track);
                    if (lane != null) {
                        lanes.put(track, lane);
                    }
                }
            }

            if (lanes.isEmpty() || !(end > start)) {
                Log.info("[consolidate-notes] Nothing to consolidate (" + rawItems.size() + " selected)");
                return;
            }

            List<Object> laneList = new ArrayList<>(lanes.values());
            Object ops = fenInstance.invoke(null);
            boolean can = Boolean.TRUE.equals(fenCanConsolidate.invoke(ops, laneList, start, end));
            if (!can) {
                Log.info("[consolidate-notes] Bitwig declined consolidate for " + start + " .. " + end);
                return;
            }

            fenConsolidate.invoke(ops, laneList, start, end, editor);
            Log.info("[consolidate-notes] Consolidated " + start + " .. " + end + " across " + laneList.size() + " track(s)");
        } catch (Throwable t) {
            Log.error("[consolidate-notes] consolidate failed", t);
        }
    }

    private static Object resolveSelection(Object widget, Object selection) throws Exception {
        if (selection != null && bhuClass.isInstance(selection)) {
            return selection;
        }
        if (widget != null && vsvClass.isInstance(widget)) {
            Object model = vsvGetModel.invoke(widget);
            if (model != null) {
                return bhwGetSelection.invoke(model);
            }
        }
        return null;
    }

    private static List<?> getSelectedItems(Object selection) throws Exception {
        Object itemsVal = bhuGetItemsVal.invoke(selection);
        if (itemsVal == null) return null;
        Object val = xfdGetValue.invoke(itemsVal);
        return (val instanceof List<?> list) ? list : null;
    }
}
