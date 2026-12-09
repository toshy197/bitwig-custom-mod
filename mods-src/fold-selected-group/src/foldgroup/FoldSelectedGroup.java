package foldgroup;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import modloader.Log;

/**
 * Registers a native Bitwig shortcut action: "Fold/Unfold Selected Group Track"
 * directly into doS (Settings -> Shortcuts -> Project) right alongside
 * "Fold/unfold All Group Tracks".
 *
 * Behavior (Ableton Live 'U' key style):
 *  - If one or more Group Tracks are selected: folds them if any is expanded, otherwise unfolds them.
 *  - If child track(s) inside a Group are selected: folds their parent Group Track(s) and selects
 *    the parent Group so pressing the shortcut again immediately unfolds it.
 */
public final class FoldSelectedGroup {
    private static final String ACTION_NAME = "Fold/Unfold Selected Group Track";
    private static final String TRIGGER_ACTION_ID = "toggle_all_track_groups_expanded";

    private static volatile Object action; // dme
    private static volatile boolean registeredInApp = false;
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> stiClass;
    private static Class<?> kkrClass;

    private static Method dmeGetId;       // dmg.tGW() -> String
    private static Method dosRegister;    // doS.TUp(dme) -> void
    private static Method abiBindAction;  // duh.v33(dme, Runnable)
    private static Method abiGetDoc;      // aBI.QSj() -> jTJ
    private static Method docGetUi;       // jTJ.OOF() -> ZDB
    private static Method zdbGetSel;      // ZDB.zeN() -> HUw (oyg/TXP)
    private static Method selGetAll;      // oyg.jaQ() -> List<kfE>
    private static Method selGetPrimary;  // oyg.Vdp() -> kfE
    private static Method selSelectTrack; // oyg.qKA(kkr) -> void

    private static Method trackGetParent; // kkr.JOT() -> stI
    private static Method groupExpanded;  // stI.MOG() -> bool prop
    private static Method propGetBool;    // MOG.v33() -> boolean
    private static Method propSetBool;    // MOG.TUp(boolean) -> void

    private FoldSelectedGroup() {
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
                Log.info("[fold-selected-group] Registered in doS Shortcuts list: " + ACTION_NAME);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[fold-selected-group] onActionRegistered failed", t);
        }
    }

    private static synchronized Object ensureAction(ClassLoader cl) {
        if (action != null || failed) return action;
        try {
            Class<?> abi = cl.loadClass("aBI");
            Class<?> dme = cl.loadClass("dme");

            Field catField = abi.getDeclaredField("TUp");
            catField.setAccessible(true);
            Object category = catField.get(null);

            Constructor<?> ctor = dme.getConstructor(String.class, category.getClass(), boolean.class);
            action = ctor.newInstance(ACTION_NAME, category, Boolean.FALSE);
        } catch (Throwable t) {
            failed = true;
            Log.error("[fold-selected-group] ensureAction failed", t);
        }
        return action;
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> abi = cl.loadClass("aBI");
            Class<?> dme = cl.loadClass("dme");
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> zdb = cl.loadClass("ZDB");
            Class<?> oyg = cl.loadClass("oyg");
            stiClass = cl.loadClass("com.bitwig.flt.document.core.master.stI");
            kkrClass = cl.loadClass("com.bitwig.flt.document.core.master.kkr");

            abiBindAction = findMethod(abi, "v33", dme, Runnable.class);
            abiGetDoc = findMethod(abi, "QSj");
            docGetUi = jtj.getMethod("OOF");
            zdbGetSel = zdb.getMethod("zeN");
            selGetAll = findMethod(oyg, "jaQ");
            selGetPrimary = findMethod(oyg, "Vdp");
            selSelectTrack = findMethod(oyg, "qKA", kkrClass);

            trackGetParent = findMethod(kkrClass, "JOT");
            groupExpanded = findMethod(stiClass, "MOG");

            initialized = true;
            Log.info("[fold-selected-group] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[fold-selected-group] Init failed", t);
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
        throw new NoSuchMethodException(cls.getName() + "." + name);
    }

    public static void bindToWindow(Object abi) {
        if (failed || abi == null) return;
        ClassLoader cl = abi.getClass().getClassLoader();
        Object act = ensureAction(cl);
        if (act == null) return;
        if (!initialized) {
            init(cl);
            if (!initialized) return;
        }
        try {
            abiBindAction.invoke(abi, act, (Runnable) () -> toggleSelectedGroups(abi));
        } catch (Throwable t) {
            Log.error("[fold-selected-group] bindToWindow failed", t);
        }
    }

    private static void toggleSelectedGroups(Object abi) {
        try {
            Object doc = abiGetDoc.invoke(abi);
            if (doc == null) return;
            Object zdb = docGetUi.invoke(doc);
            if (zdb == null) return;
            Object sel = zdbGetSel.invoke(zdb);
            if (sel == null) return;

            List<Object> selected = new ArrayList<>();
            Object all = selGetAll.invoke(sel);
            if (all instanceof List<?> l && !l.isEmpty()) {
                selected.addAll(l);
            } else {
                Object primary = selGetPrimary.invoke(sel);
                if (primary != null) selected.add(primary);
            }
            if (selected.isEmpty()) return;

            Set<Object> targetGroups = new LinkedHashSet<>();
            boolean foldedFromChild = false;
            Object firstParentFromChild = null;

            for (Object track : selected) {
                if (stiClass.isInstance(track)) {
                    if (trackGetParent.invoke(track) != null) {
                        targetGroups.add(track);
                    }
                } else if (kkrClass.isInstance(track)) {
                    Object parent = trackGetParent.invoke(track);
                    if (parent != null && stiClass.isInstance(parent) && trackGetParent.invoke(parent) != null) {
                        targetGroups.add(parent);
                        foldedFromChild = true;
                        if (firstParentFromChild == null) firstParentFromChild = parent;
                    }
                }
            }

            if (targetGroups.isEmpty()) return;

            if (propGetBool == null || propSetBool == null) {
                Object sampleProp = groupExpanded.invoke(targetGroups.iterator().next());
                propGetBool = findMethod(sampleProp.getClass(), "v33");
                propSetBool = findMethod(sampleProp.getClass(), "TUp", boolean.class);
            }

            boolean anyExpanded = false;
            for (Object grp : targetGroups) {
                Object prop = groupExpanded.invoke(grp);
                if (Boolean.TRUE.equals(propGetBool.invoke(prop))) {
                    anyExpanded = true;
                    break;
                }
            }

            boolean newState = !anyExpanded;
            for (Object grp : targetGroups) {
                Object prop = groupExpanded.invoke(grp);
                propSetBool.invoke(prop, newState);
            }

            if (!newState && foldedFromChild && firstParentFromChild != null) {
                try {
                    selSelectTrack.invoke(sel, firstParentFromChild);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Log.error("[fold-selected-group] toggleSelectedGroups failed", t);
        }
    }
}
