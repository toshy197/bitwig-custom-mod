package sidechain;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import modloader.Log;

/**
 * Remembers recently selected sidechain / routing sources per project (and per
 * chooser mode: audio vs note) and injects a "Recent" section at the top of
 * Bitwig's routing chooser menu.
 */
public final class QuickSidechain {
    private static final int MAX_RECENT = Integer.parseInt(System.getProperty("sidechain.maxRecent", "6"));

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> saiClass;
    private static Method getDocument;   // bhp.tQg() -> jTJ
    private static Field chooserFlags;   // bhl.qKA -> EnumSet
    private static Method addHeader;     // bhj.v33(dKd, String)
    private static Method addItem;       // bhj.v33(dKd, SAI, boolean)

    // doc -> (modeKey -> recent list of weak refs to SAI sources)
    private static final Map<Object, Map<String, LinkedList<WeakReference<Object>>>> RECENT = new WeakHashMap<>();

    private QuickSidechain() {
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> bhl = cl.loadClass("bhl");
            Class<?> bhj = cl.loadClass("bhj");
            Class<?> dkd = cl.loadClass("dKd");
            saiClass = cl.loadClass("SAI");

            getDocument = findMethod(bhl, "tQg");
            getDocument.setAccessible(true);

            chooserFlags = bhl.getDeclaredField("qKA");
            chooserFlags.setAccessible(true);

            addHeader = bhj.getDeclaredMethod("v33", dkd, String.class);
            addHeader.setAccessible(true);

            addItem = bhj.getDeclaredMethod("v33", dkd, saiClass, boolean.class);
            addItem.setAccessible(true);

            initialized = true;
            Log.info("[quick-sidechain] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[quick-sidechain] Init failed", t);
        }
    }

    private static Method findMethod(Class<?> cls, String name) throws NoSuchMethodException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {
            }
        }
        throw new NoSuchMethodException(cls.getName() + "." + name + "()");
    }

    private static String modeKey(Object chooser) throws Exception {
        Object flags = chooserFlags.get(chooser);
        return flags != null ? flags.toString() : "default";
    }

    public static void onSourceSelected(Object chooser, Object source) {
        if (failed || chooser == null || source == null) return;
        if (!initialized) {
            init(chooser.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            if (!saiClass.isInstance(source)) return;
            Object doc = getDocument.invoke(chooser);
            if (doc == null) return;
            String key = modeKey(chooser);

            synchronized (RECENT) {
                Map<String, LinkedList<WeakReference<Object>>> byMode =
                        RECENT.computeIfAbsent(doc, k -> new java.util.HashMap<>());
                LinkedList<WeakReference<Object>> list =
                        byMode.computeIfAbsent(key, k -> new LinkedList<>());

                Iterator<WeakReference<Object>> it = list.iterator();
                while (it.hasNext()) {
                    Object existing = it.next().get();
                    if (existing == null || existing == source) {
                        it.remove();
                    }
                }
                list.addFirst(new WeakReference<>(source));
                while (list.size() > MAX_RECENT) {
                    list.removeLast();
                }
            }
        } catch (Throwable t) {
            Log.error("[quick-sidechain] onSourceSelected failed", t);
        }
    }

    public static void addRecentSection(Object builder, Object menu, Object chooser) {
        if (failed || builder == null || menu == null || chooser == null) return;
        if (!initialized) {
            init(chooser.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            Object doc = getDocument.invoke(chooser);
            if (doc == null) return;
            String key = modeKey(chooser);

            List<Object> live = new ArrayList<>();
            synchronized (RECENT) {
                Map<String, LinkedList<WeakReference<Object>>> byMode = RECENT.get(doc);
                if (byMode == null) return;
                LinkedList<WeakReference<Object>> list = byMode.get(key);
                if (list == null || list.isEmpty()) return;

                Iterator<WeakReference<Object>> it = list.iterator();
                while (it.hasNext()) {
                    Object obj = it.next().get();
                    if (obj == null) {
                        it.remove();
                    } else {
                        live.add(obj);
                    }
                }
            }

            if (live.isEmpty()) return;

            addHeader.invoke(builder, menu, "Recent");
            for (Object src : live) {
                addItem.invoke(builder, menu, src, Boolean.TRUE);
            }
        } catch (Throwable t) {
            Log.error("[quick-sidechain] addRecentSection failed", t);
        }
    }
}
