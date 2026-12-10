package snapgrid;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import modloader.Log;

/**
 * Restores Bitwig 5's one-click snap mode buttons in the editor's bottom-right column:
 *   Follow Playback (moved above Snap)
 *   Snap            (toggle_snapping, with Bitwig 5's icon via SnapIcon)
 *   Grid            (toggle_absolute_grid_snapping)
 *   Grid Offset     (toggle_relative_grid_snapping)
 *   Events          (toggle_object_snapping)
 *   Adaptive        (toggle_adaptive_grid; optional, off by default)
 *   ...remaining editor buttons (Auto-Fades, Settings)
 */
public final class SnapStrip {
    private static final String FOLLOW_ICON = "follow_playback.svg";
    private static final String BUTTON_STYLE = "Borderless Hover (subtle)";

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> dzkClass;

    private static Object actSnap;        // CVP.qKA (toggle_snapping)
    private static Object actGrid;        // CVP.tGW (toggle_absolute_grid_snapping)
    private static Object actGridOffset;  // CVP.Iz2 (toggle_relative_grid_snapping)
    private static Object actEvents;      // CVP.FHv (toggle_object_snapping)
    private static Object actAdaptive;    // CVP.YLV (toggle_adaptive_grid)
    private static Object sizePref;       // wGZ.v33 (CVP implements tsb)

    private static Method bivGetEditor;   // bhW.mN_() -> Y1Y
    private static Method y1yGetSnap;     // Y1Y.fU_() -> tHA
    private static Method snapGetGrid;    // izL.FHv() -> Tl3
    private static Method snapGetOffset;  // izL.Iz2() -> Tl3
    private static Method snapGetEvents;  // izL.EwU() -> Tl3
    private static Method snapGetAdapt;   // izL.XOR() -> Tl3

    private static Method dzkCreate;      // dzk.TUp(dme) -> dzk
    private static Method dzkGetBoolProp; // dzk.fvB() -> Tl3
    private static Method dzkSetStyle;    // dzk.XOR(String) -> void
    private static Method dzkSetWidth;    // duh.a_(tsb) -> void
    private static Method dzkSetHeight;   // duh.TUp(tsb) -> void
    private static Method dzkSetAlignX;   // duh.Iz2(float) -> void
    private static Method dzkGetIcon;     // dyz.peG() -> String
    private static Field dzkActionField;  // dzk.TUp (dme)

    private static Method dmzBind;        // dmz.v33(fwq, XoB) -> void
    private static Method dvdChildren;    // duY.jl_() -> List
    private static Method dvdRemove;      // duY.Zlo(duh) -> void
    private static Method dvdInsert;      // duY.EwU(duh, int) -> void

    private static Method dosInstance;    // doS.RzK() -> doS
    private static Method dosRunLater;    // doS.v33(Runnable) -> void

    private SnapStrip() {
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> cvp = cl.loadClass("com.bitwig.flt.widget.core.timeline.CVP");
            Class<?> wgz = cl.loadClass("wGZ");
            Class<?> dme = cl.loadClass("dme");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> duh = cl.loadClass("duh");
            Class<?> dvd = cl.loadClass("dVD");
            Class<?> dmz = cl.loadClass("dmz");
            Class<?> fwq = cl.loadClass("com.bitwig.ramona.core.fwq");
            Class<?> xob = cl.loadClass("XoB");
            Class<?> biv = cl.loadClass("biV");
            Class<?> y1y = cl.loadClass("Y1Y");
            Class<?> tha = cl.loadClass("tHA");
            Class<?> dos = cl.loadClass("doS");

            dzkClass = cl.loadClass("dzk");

            actSnap = getStatic(cvp, "qKA");
            actGrid = getStatic(cvp, "tGW");
            actGridOffset = getStatic(cvp, "Iz2");
            actEvents = getStatic(cvp, "FHv");
            actAdaptive = getStatic(cvp, "YLV");
            sizePref = getStatic(wgz, "v33");

            bivGetEditor = findMethod(biv, "mN_");
            y1yGetSnap = y1y.getMethod("fU_");
            snapGetGrid = tha.getMethod("FHv");
            snapGetOffset = tha.getMethod("Iz2");
            snapGetEvents = tha.getMethod("EwU");
            snapGetAdapt = tha.getMethod("XOR");

            dzkCreate = dzkClass.getMethod("TUp", dme);
            dzkGetBoolProp = findMethod(dzkClass, "fvB");
            dzkSetStyle = findMethod(dzkClass, "XOR", String.class);
            dzkSetWidth = findMethod(dzkClass, "a_", tsb);
            dzkSetHeight = findMethod(dzkClass, "TUp", tsb);
            dzkSetAlignX = findMethod(dzkClass, "Iz2", float.class);
            dzkGetIcon = findMethod(dzkClass, "peG");
            dzkActionField = dzkClass.getDeclaredField("TUp");
            dzkActionField.setAccessible(true);

            dmzBind = findMethod(dmz, "v33", fwq, xob);
            dvdChildren = findMethod(dvd, "jl_");
            dvdRemove = findMethod(dvd, "Zlo", duh);
            dvdInsert = findMethod(dvd, "EwU", duh, int.class);

            dosInstance = dos.getMethod("RzK");
            dosRunLater = findMethod(dos, "v33", Runnable.class);

            initialized = true;
            Log.info("[snap-grid-controls] SnapStrip reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[snap-grid-controls] SnapStrip init failed", t);
        }
    }

    private static Object getStatic(Class<?> cls, String fieldName) throws Exception {
        Field f = cls.getDeclaredField(fieldName);
        f.setAccessible(true);
        return f.get(null);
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

    public static void add(Object column, Object settings) {
        if (failed || column == null || settings == null) return;
        if (!SnapGridConfig.SHOW_MODES && !SnapGridConfig.SHOW_ADAPTIVE) return;

        if (!initialized) {
            init(column.getClass().getClassLoader());
            if (!initialized) return;
        }

        try {
            Object editor = bivGetEditor.invoke(settings);
            if (editor == null) return;
            Object snap = y1yGetSnap.invoke(editor);
            if (snap == null) return;

            List<Object> modes = new ArrayList<>();
            if (SnapGridConfig.SHOW_MODES) {
                modes.add(buildModeButton(actGrid, snapGetGrid.invoke(snap)));
                modes.add(buildModeButton(actGridOffset, snapGetOffset.invoke(snap)));
                modes.add(buildModeButton(actEvents, snapGetEvents.invoke(snap)));
            }
            if (SnapGridConfig.SHOW_ADAPTIVE) {
                modes.add(buildModeButton(actAdaptive, snapGetAdapt.invoke(snap)));
            }
            if (modes.isEmpty()) return;

            arrange(column, modes);

            // Subclasses (e.g. audio editors adding Auto-Fades) may append more buttons after iH.v33 returns.
            try {
                Object app = dosInstance.invoke(null);
                if (app != null) {
                    dosRunLater.invoke(app, (Runnable) () -> arrange(column, modes));
                }
            } catch (Throwable t) {
                Log.error("[snap-grid-controls] Failed scheduling snap column reorder", t);
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] SnapStrip.add failed", t);
        }
    }

    private static Object buildModeButton(Object action, Object observableBool) throws Exception {
        Object btn = dzkCreate.invoke(null, action);
        dmzBind.invoke(null, dzkGetBoolProp.invoke(btn), observableBool);
        dzkSetStyle.invoke(btn, BUTTON_STYLE);
        dzkSetWidth.invoke(btn, sizePref);
        dzkSetHeight.invoke(btn, sizePref);
        dzkSetAlignX.invoke(btn, 0.5f);
        return btn;
    }

    private static void arrange(Object column, List<Object> modes) {
        try {
            List<?> kids = (List<?>) dvdChildren.invoke(column);
            if (kids == null || kids.isEmpty()) return;

            Object snap = null;
            Object follow = null;
            for (Object k : kids) {
                if (!dzkClass.isInstance(k)) continue;
                if (snap == null && isSnapButton(k)) {
                    snap = k;
                } else if (follow == null && FOLLOW_ICON.equals(getIcon(k))) {
                    follow = k;
                }
            }
            if (snap == null) {
                for (Object k : kids) {
                    if (dzkClass.isInstance(k) && !modes.contains(k) && !FOLLOW_ICON.equals(getIcon(k))) {
                        snap = k;
                        break;
                    }
                }
            }
            if (snap == null) return;

            if (follow != null) {
                dvdRemove.invoke(column, follow);
            }
            for (Object m : modes) {
                List<?> cur = (List<?>) dvdChildren.invoke(column);
                if (cur != null && cur.contains(m)) {
                    dvdRemove.invoke(column, m);
                }
            }

            List<?> updated = (List<?>) dvdChildren.invoke(column);
            int at = updated != null ? updated.indexOf(snap) : -1;
            if (at < 0) return;

            if (follow != null) {
                dvdInsert.invoke(column, follow, at);
                at++;
            }
            for (Object m : modes) {
                dvdInsert.invoke(column, m, ++at);
            }
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] SnapStrip.arrange failed", t);
        }
    }

    private static boolean isSnapButton(Object btn) {
        try {
            return dzkActionField.get(btn) == actSnap;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String getIcon(Object btn) {
        try {
            return (String) dzkGetIcon.invoke(btn);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
