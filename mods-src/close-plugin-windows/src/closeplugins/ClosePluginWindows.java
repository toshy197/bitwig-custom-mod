package closeplugins;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import modloader.Log;

/**
 * Registers one native Bitwig shortcut action:
 *   "Close / Reopen All Plug-in Windows" under Settings -> Shortcuts -> Window Management.
 *
 * Behavior (front active project only; projects in other tabs are untouched; no menu item):
 *  - Pressed while plug-in or Bitwig device windows (Grid, EQ+, etc.) are open:
 *    closes all of them and remembers them for this project.
 *  - Pressed again while none are open:
 *    reopens the exact windows it closed (ignoring any devices deleted since then).
 */
public final class ClosePluginWindows {
    private static final String ACTION_NAME = "Close / Reopen All Plug-in Windows";
    private static final String TRIGGER_ACTION_ID = "Full screen"; // dtj.EwU

    private static volatile Object action; // dme
    private static volatile boolean registeredInApp = false;
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> dxqClass;
    private static Class<?> ysxClass;

    private static Method dmeGetId;         // dmg.tGW() -> String
    private static Method dosRegister;      // doS.TUp(dme) -> void
    private static Method aceBindAction;    // duh.v33(dme, Runnable)
    private static Method aceGetActive;     // aCe.QS() -> aBq
    private static Method abqGetDoc;        // aBq.FHv() -> jTJ (runtime: DXq)
    private static Method dxqGetWindowMgr;  // DXq.jZK() -> device.Zq

    private static Field zqOpenList;        // Zq.YLV -> List<ysX>
    private static Field zqPendingList;     // Zq.jaQ -> List<ysX>

    private static Method ojnIsDisposed;    // oJn.L_() -> boolean
    private static Method j1xIsInDoc;       // j1x.XQF(Zj3) -> boolean
    private static Method ysxIsOpen;        // ysX.jqF() -> boolean
    private static Method ysxClose;         // ysX.cBX() -> void
    private static Method ysxOpen;          // ysX.NRV(boolean) -> void

    // DXq (doc) -> remembered closed device windows (weak refs so deleted devices/docs GC cleanly)
    private static final Map<Object, List<WeakReference<Object>>> REMEMBERED = new WeakHashMap<>();

    private ClosePluginWindows() {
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
                Log.info("[close-plugin-windows] Registered in doS Shortcuts (Window Management): " + ACTION_NAME);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[close-plugin-windows] onActionRegistered failed", t);
        }
    }

    private static synchronized Object ensureAction(ClassLoader cl) {
        if (action != null || failed) return action;
        try {
            Class<?> dtj = cl.loadClass("dtj");
            Class<?> dme = cl.loadClass("dme");
            Class<?> dma = cl.loadClass("dma");

            Field catField = dtj.getDeclaredField("v33"); // new dma("window") -> Window Management
            catField.setAccessible(true);
            Object windowCategory = catField.get(null);

            Constructor<?> ctor = dme.getConstructor(String.class, dma, boolean.class);
            action = ctor.newInstance(ACTION_NAME, windowCategory, Boolean.FALSE);
        } catch (Throwable t) {
            failed = true;
            Log.error("[close-plugin-windows] ensureAction failed", t);
        }
        return action;
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> ace = cl.loadClass("aCe");
            Class<?> abq = cl.loadClass("aBq");
            Class<?> dme = cl.loadClass("dme");
            dxqClass = cl.loadClass("com.bitwig.flt.document.core.master.DXq");
            ysxClass = cl.loadClass("com.bitwig.flt.document.core.master.device.ysX");
            Class<?> zq = cl.loadClass("com.bitwig.flt.document.core.master.device.Zq");
            Class<?> ojn = cl.loadClass("com.bitwig.ramona.core.oJn");
            Class<?> j1x = cl.loadClass("com.bitwig.ramona.core.j1x");
            Class<?> zj3 = cl.loadClass("com.bitwig.ramona.core.Zj3");

            aceBindAction = findMethod(ace, "v33", dme, Runnable.class);
            aceGetActive = findMethod(ace, "QS");
            abqGetDoc = findMethod(abq, "FHv");
            dxqGetWindowMgr = findMethod(dxqClass, "jZK");

            zqOpenList = zq.getDeclaredField("YLV");
            zqOpenList.setAccessible(true);
            zqPendingList = zq.getDeclaredField("jaQ");
            zqPendingList.setAccessible(true);

            ojnIsDisposed = ojn.getMethod("L_");
            j1xIsInDoc = j1x.getMethod("XQF", zj3);
            ysxIsOpen = findMethod(ysxClass, "jqF");
            ysxClose = findMethod(ysxClass, "cBX");
            ysxOpen = findMethod(ysxClass, "NRV", boolean.class);

            initialized = true;
            Log.info("[close-plugin-windows] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[close-plugin-windows] Init failed", t);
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

    public static void bindToMainWindow(Object ace) {
        if (failed || ace == null) return;
        ClassLoader cl = ace.getClass().getClassLoader();
        Object act = ensureAction(cl);
        if (act == null) return;
        if (!initialized) {
            init(cl);
            if (!initialized) return;
        }
        try {
            aceBindAction.invoke(ace, act, (Runnable) () -> togglePluginWindows(ace));
        } catch (Throwable t) {
            Log.error("[close-plugin-windows] bindToMainWindow failed", t);
        }
    }

    private static void togglePluginWindows(Object ace) {
        try {
            Object holder = aceGetActive.invoke(ace);
            if (holder == null) return;
            Object doc = abqGetDoc.invoke(holder);
            if (doc == null || !dxqClass.isInstance(doc)) return;
            Object zq = dxqGetWindowMgr.invoke(doc);
            if (zq == null) return;

            Set<Object> openDevices = new LinkedHashSet<>();
            collectLive(zqOpenList.get(zq), doc, openDevices);
            collectLive(zqPendingList.get(zq), doc, openDevices);

            if (!openDevices.isEmpty()) {
                List<WeakReference<Object>> refs = new ArrayList<>(openDevices.size());
                for (Object dev : openDevices) {
                    refs.add(new WeakReference<>(dev));
                }
                REMEMBERED.put(doc, refs);

                int closed = 0;
                for (Object dev : openDevices) {
                    try {
                        ysxClose.invoke(dev);
                        closed++;
                    } catch (Throwable t) {
                        Log.error("[close-plugin-windows] Failed closing device window", t);
                    }
                }
                Log.info("[close-plugin-windows] Closed " + closed + " window(s)");
            } else {
                List<WeakReference<Object>> saved = REMEMBERED.remove(doc);
                if (saved == null || saved.isEmpty()) return;

                int reopened = 0;
                for (WeakReference<Object> ref : saved) {
                    Object dev = ref.get();
                    if (dev == null || !ysxClass.isInstance(dev)) continue;
                    if (isDisposed(dev) || !isInDoc(dev, doc)) continue;
                    if (Boolean.TRUE.equals(ysxIsOpen.invoke(dev))) continue;
                    try {
                        ysxOpen.invoke(dev, Boolean.TRUE);
                        reopened++;
                    } catch (Throwable t) {
                        Log.error("[close-plugin-windows] Failed reopening device window", t);
                    }
                }
                Log.info("[close-plugin-windows] Reopened " + reopened + " window(s)");
            }
        } catch (Throwable t) {
            Log.error("[close-plugin-windows] togglePluginWindows failed", t);
        }
    }

    private static void collectLive(Object maybeList, Object doc, Set<Object> out) throws Exception {
        if (!(maybeList instanceof List<?> list) || list.isEmpty()) return;
        for (Object item : new ArrayList<>(list)) {
            if (item == null || !ysxClass.isInstance(item)) continue;
            if (isDisposed(item) || !isInDoc(item, doc)) continue;
            out.add(item);
        }
    }

    private static boolean isDisposed(Object obj) {
        try {
            return Boolean.TRUE.equals(ojnIsDisposed.invoke(obj));
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean isInDoc(Object dev, Object doc) {
        try {
            return Boolean.TRUE.equals(j1xIsInDoc.invoke(dev, doc));
        } catch (Throwable ignored) {
            return false;
        }
    }
}
