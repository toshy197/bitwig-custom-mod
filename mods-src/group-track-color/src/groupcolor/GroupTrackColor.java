package groupcolor;

import java.lang.reflect.Method;
import modloader.Log;

/**
 * When a new track is created inside a Group track (stI with non-null parent JOT()),
 * copies the parent Group's color (hBa()) onto the newly created track (v33(Ieo)).
 */
public final class GroupTrackColor {
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Method getParentGroup; // stI.JOT() -> stI (null if root project)
    private static Method getColor;       // Ca.hBa() -> Ieo
    private static Method setColor;       // Ca.v33(Ieo)

    private GroupTrackColor() {
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> sti = cl.loadClass("com.bitwig.flt.document.core.master.stI");
            Class<?> ca = cl.loadClass("com.bitwig.flt.document.core.master.Ca");
            Class<?> ieo = cl.loadClass("Ieo");

            getParentGroup = findMethod(sti, "JOT");
            getColor = ca.getMethod("hBa");
            setColor = ca.getMethod("v33", ieo);

            initialized = true;
            Log.info("[group-track-color] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[group-track-color] Init failed", t);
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

    public static void applyParentColor(Object newTrack, Object parentGroup) {
        if (failed || newTrack == null || parentGroup == null) return;
        if (!initialized) {
            init(parentGroup.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            // Only inherit when parentGroup is an actual Group Track (not the root project track list).
            Object grandParent = getParentGroup.invoke(parentGroup);
            if (grandParent == null) return;

            Object color = getColor.invoke(parentGroup);
            if (color != null) {
                setColor.invoke(newTrack, color);
            }
        } catch (Throwable t) {
            Log.error("[group-track-color] applyParentColor failed", t);
        }
    }
}
