package audioevent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import modloader.Log;

/**
 * Provides fast access to Audio Event Stretch Mode & Tempo from the Arranger:
 *  - Ctrl + Right-Click on a track clip lane: opens a compact Mode & native Tempo popup directly.
 *  - Normal Right-Click on a track clip lane: adds an "Audio Event (Mode & Tempo)" submenu.
 *
 * Uses Bitwig's exact GRANULAR / SPECTRAL / UNSTRETCHED grouping + descriptions with native
 * toggle buttons (dzk) so clicking a Mode keeps the popup open for immediate Tempo entry.
 */
public final class QuickAudioEvent {
    private record ModeSpec(String key, String label, String desc) {}
    private record ModeGroup(String header, ModeSpec[] modes) {}

    private static final ModeGroup[] MODE_GROUPS = {
        new ModeGroup("GRANULAR", new ModeSpec[] {
            new ModeSpec("stretch",          "Stretch",        "Granular stretching, neutral at original pitch/tempo"),
            new ModeSpec("stretch_subbands", "Stretch HD",     "Multiband granular stretching"),
            new ModeSpec("slice",            "Slice",          "Slices audio in chunks (Formant = grain length)"),
            new ModeSpec("cyclic",           "Cyclic",         "Retro sampler stretching (Formant = grain length)"),
            new ModeSpec("elastique_solo",   "Elastique Solo", "Formant-preserving, ideal for monophonic audio"),
        }),
        new ModeGroup("SPECTRAL", new ModeSpec[] {
            new ModeSpec("elastique",        "Elastique",      "Transient-preserving spectral stretching"),
            new ModeSpec("elastique_eco",    "Elastique Eco",  "Smooth spectral stretching"),
            new ModeSpec("elastique_pro",    "Elastique Pro",  "Transient-preserving spectral with Formant control"),
        }),
        new ModeGroup("UNSTRETCHED", new ModeSpec[] {
            new ModeSpec("raw",              "Raw",            "Untouched audio, no beat/time synchronization"),
            new ModeSpec("repitch",          "Repitch",        "Alters pitch and time together (like a tape player)"),
        }),
    };

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> kidClass;
    private static Class<?> aBIClass;
    private static Method widgetFindAncestor; // duh.tGW(Class)
    private static Method widgetGetTheme;     // duh.jk_() -> Qcn
    private static Method kidGetSelection;    // VsV.YLV() -> bhS
    private static Method selGetClips;        // bhS.mQv() -> List<fza>
    private static Method aBIGetDoc;          // aBI.QSj()
    private static Method modIsCtrl;          // eoj.YLV()

    private static Method oJnIsDisposed;      // oJn.L_() -> boolean
    private static Method propsGetItems;      // oT.bJ_() -> List
    private static Method propsGetNoteProps;  // H23.gJp() -> FWk
    private static Method fwkGetWarpMode;     // FWk.hiO() -> jGY
    private static Method fwkGetTempo;        // FWk.HON() -> bPa
    private static Method fwkResetTempo;      // FWk.AFm()

    private static Method propItems;          // wwt.ff_() -> Collection
    private static Method warpModes;          // jGY.v33() -> XB3[]
    private static Method warpSet;            // epa.YLV(Object)
    private static Method warpValueProp;      // epa.EwU() -> bgM (XoB)
    private static Method xb3Key;             // XB3.TUp() -> String

    // Native toggle button (dzk) + reactive equality binding (THC)
    private static Method dzkCreateText;      // dzk.NKN(String)
    private static Method dzkOnClick;         // dzk.YLV(Runnable)
    private static Method dzkSelectedProp;    // dzk.fvB() -> fwq
    private static Constructor<?> thcCtor;    // new THC(XoB, Object)

    // Native Tempo box (dMN) + layout helpers
    private static Method dmnCreate;          // dMN.yRw()
    private static Method dmnSetMin;          // dMN.dDz(double)
    private static Method dmnSetMax;          // dMN.ATl(double)
    private static Method dmnSetStyle;        // dMN.v33(efS)
    private static Method dmnValueProp;       // dMN.eel() -> CRe (fwq)
    private static Method dmnEnabledProp;     // dMN.lWr() -> Tl3 (fwq)
    private static Method duhBind;            // duh.TUp(fwq, XoB)
    private static Method bpaValue;           // bPa.EwU() -> CRe (XoB)
    private static Method bpaEnabled;         // bPa.XQF() -> XoB
    private static Method themeMzh;           // Qcn.MZH() -> efV
    private static Method efvFsq;             // efV.FSQ() -> efS

    private static Method dvdHBox;            // dVD.EwU(int)
    private static Method dvdVBox;            // dVD.qKA(int)
    private static Method dvdAdd;             // dVD.ATl(duh)
    private static Method ebpLabel;           // ebP.TUp(String)
    private static Method dmmPad;             // dmM.v33(duh, int, int, int, int)
    private static Method duhSetWidth;        // duh.a_(tsb)
    private static Constructor<?> cvpCtor;    // new CVP(long)

    private static Method menuCreateSub;      // dKd.jaQ(duh) -> dKd
    private static Method menuAddSectionHdr;  // dKd.TUp(String) (orange section header like GRANULAR)
    private static Method menuAddAction;      // dKd.v33(String, Runnable)
    private static Method menuAddSub;         // dKd.v33(String, dKd)
    private static Method menuAddWidget;      // dKd.FHv(duh)
    private static Method menuAddSep;         // dKd.w2l()

    // DXq (doc) -> list of WeakReferences to aay (arranger_clip_properties)
    private static final Map<Object, List<WeakReference<Object>>> CLIP_PROPS = new WeakHashMap<>();

    private QuickAudioEvent() {
    }

    public static void registerClipProps(Object aay, Object doc) {
        if (aay == null || doc == null) return;
        synchronized (CLIP_PROPS) {
            List<WeakReference<Object>> list = CLIP_PROPS.computeIfAbsent(doc, k -> new ArrayList<>());
            list.removeIf(r -> {
                Object o = r.get();
                return o == null || o == aay || isDisposed(o);
            });
            // Newest first so the most recently created live aay is checked first.
            list.add(0, new WeakReference<>(aay));
        }
    }

    private static boolean isDisposed(Object obj) {
        if (oJnIsDisposed == null || obj == null) return false;
        try {
            return Boolean.TRUE.equals(oJnIsDisposed.invoke(obj));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            kidClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.kid");
            aBIClass = cl.loadClass("aBI");
            Class<?> duh = cl.loadClass("duh");
            Class<?> bhs = cl.loadClass("bhS");
            Class<?> ojn = cl.loadClass("com.bitwig.ramona.core.oJn");
            Class<?> eoj = cl.loadClass("eoj");
            Class<?> h23 = cl.loadClass("H23");
            Class<?> fwk = cl.loadClass("FWk");
            Class<?> jgy = cl.loadClass("jGY");
            Class<?> bpa = cl.loadClass("bPa");
            Class<?> xb3 = cl.loadClass("com.bitwig.ramona.core.XB3");
            Class<?> dkd = cl.loadClass("dKd");

            Class<?> dzk = cl.loadClass("dzk");
            Class<?> thc = cl.loadClass("THC");
            Class<?> dmn = cl.loadClass("dMN");
            Class<?> fwq = cl.loadClass("com.bitwig.ramona.core.fwq");
            Class<?> xob = cl.loadClass("XoB");
            Class<?> qcn = cl.loadClass("com.bitwig.flt.widget.theme.Qcn");
            Class<?> efv = cl.loadClass("efV");
            Class<?> efs = cl.loadClass("efS");
            Class<?> dvd = cl.loadClass("dVD");
            Class<?> ebp = cl.loadClass("ebP");
            Class<?> dmm = cl.loadClass("dmM");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> cvp = cl.loadClass("CVP");

            widgetFindAncestor = findMethod(duh, "tGW", Class.class);
            widgetGetTheme = findMethod(kidClass, "jk_");
            kidGetSelection = findMethod(kidClass, "YLV");
            selGetClips = bhs.getMethod("mQv");
            aBIGetDoc = findMethod(aBIClass, "QSj");
            modIsCtrl = eoj.getMethod("YLV");

            oJnIsDisposed = ojn.getMethod("L_");
            propsGetItems = findMethod(h23, "bJ_");
            propsGetNoteProps = findMethod(h23, "gJp");
            fwkGetWarpMode = findMethod(fwk, "hiO");
            fwkGetTempo = findMethod(fwk, "HON");
            fwkResetTempo = findMethod(fwk, "AFm");

            propItems = findMethod(jgy, "ff_");
            warpModes = jgy.getMethod("v33");
            warpSet = findMethod(jgy, "YLV", Object.class);
            warpValueProp = findMethod(jgy, "EwU");
            xb3Key = xb3.getMethod("TUp");

            dzkCreateText = dzk.getMethod("NKN", String.class);
            dzkOnClick = findMethod(dzk, "YLV", Runnable.class);
            dzkSelectedProp = findMethod(dzk, "fvB");
            thcCtor = thc.getConstructor(xob, Object.class);

            dmnCreate = dmn.getMethod("yRw");
            dmnSetMin = findMethod(dmn, "dDz", double.class);
            dmnSetMax = findMethod(dmn, "ATl", double.class);
            dmnSetStyle = findMethod(dmn, "v33", efs);
            dmnValueProp = findMethod(dmn, "eel");
            dmnEnabledProp = findMethod(dmn, "lWr");
            duhBind = findMethod(dmn, "TUp", fwq, xob);
            bpaValue = findMethod(bpa, "EwU");
            bpaEnabled = findMethod(bpa, "XQF");
            themeMzh = findMethod(qcn, "MZH");
            efvFsq = findMethod(efv, "FSQ");

            dvdHBox = dvd.getMethod("EwU", int.class);
            dvdVBox = dvd.getMethod("qKA", int.class);
            dvdAdd = findMethod(dvd, "ATl", duh);
            ebpLabel = ebp.getMethod("TUp", String.class);
            dmmPad = dmm.getMethod("v33", duh, int.class, int.class, int.class, int.class);
            duhSetWidth = findMethod(duh, "a_", tsb);
            cvpCtor = cvp.getConstructor(long.class);

            menuCreateSub = dkd.getMethod("jaQ", duh);
            menuAddSectionHdr = findHeaderMethod(dkd);
            menuAddAction = dkd.getMethod("v33", String.class, Runnable.class);
            menuAddSub = dkd.getMethod("v33", String.class, dkd);
            menuAddWidget = dkd.getMethod("FHv", duh);
            menuAddSep = dkd.getMethod("w2l");

            initialized = true;
            Log.info("[quick-audio-event] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[quick-audio-event] Init failed", t);
        }
    }

    private static Method findHeaderMethod(Class<?> dkd) throws NoSuchMethodException {
        try {
            return dkd.getMethod("TUp", String.class);
        } catch (NoSuchMethodException e) {
            return dkd.getMethod("v33", String.class);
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

    private static Object findActiveFwk(Object widget, double x, double y) throws Exception {
        if (!kidClass.isInstance(widget)) return null;

        Object abi = widgetFindAncestor.invoke(widget, aBIClass);
        if (abi == null) return null;
        Object doc = aBIGetDoc.invoke(abi);
        if (doc == null) return null;

        List<Object> candidates = new ArrayList<>();
        synchronized (CLIP_PROPS) {
            List<WeakReference<Object>> list = CLIP_PROPS.get(doc);
            if (list == null) return null;
            Iterator<WeakReference<Object>> it = list.iterator();
            while (it.hasNext()) {
                Object o = it.next().get();
                if (o == null || isDisposed(o)) it.remove();
                else candidates.add(o);
            }
        }

        // Read the Arranger's live selected clips so we always match the currently selected sample(s).
        List<?> selectedClips = null;
        try {
            Object sel = kidGetSelection.invoke(widget);
            if (sel != null) {
                Object clips = selGetClips.invoke(sel);
                if (clips instanceof List<?> l && !l.isEmpty()) {
                    selectedClips = l;
                }
            }
        } catch (Throwable ignored) {
        }

        Object newestValidFwk = null;
        for (Object aay : candidates) {
            if (isDisposed(aay)) continue;
            Object fwk = propsGetNoteProps.invoke(aay);
            if (fwk == null) continue;
            Object warp = fwkGetWarpMode.invoke(fwk);
            if (warp == null) continue;
            Object items = propItems.invoke(warp);
            if (!(items instanceof Collection<?> col) || col.isEmpty()) continue;

            if (newestValidFwk == null) {
                newestValidFwk = fwk;
            }

            if (selectedClips != null) {
                try {
                    Object propClips = propsGetItems.invoke(aay);
                    if (propClips instanceof Collection<?> pc && !pc.isEmpty()) {
                        for (Object sc : selectedClips) {
                            if (pc.contains(sc)) {
                                return fwk; // Exact match for the currently selected clip(s)
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            } else {
                return fwk;
            }
        }
        return newestValidFwk;
    }

    public static boolean handleCtrlRightClick(Object widget, Object menu, double x, double y, Object modifiers) {
        if (failed || widget == null || menu == null || modifiers == null) return false;
        if (!initialized) {
            init(widget.getClass().getClassLoader());
            if (!initialized) return false;
        }
        try {
            if (!(Boolean) modIsCtrl.invoke(modifiers)) return false;
            Object fwk = findActiveFwk(widget, x, y);
            if (fwk == null) return false;

            populateMenu(widget, menu, fwk);
            return true;
        } catch (Throwable t) {
            Log.error("[quick-audio-event] handleCtrlRightClick failed", t);
            return false;
        }
    }

    public static void appendSubmenu(Object widget, Object menu, double x, double y, Object modifiers) {
        if (failed || widget == null || menu == null || modifiers == null) return;
        if (!initialized) {
            init(widget.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            if ((Boolean) modIsCtrl.invoke(modifiers)) return;
            Object fwk = findActiveFwk(widget, x, y);
            if (fwk == null) return;

            Object sub = menuCreateSub.invoke(null, widget);
            populateMenu(widget, sub, fwk);
            menuAddSep.invoke(menu);
            menuAddSub.invoke(menu, "Audio Event (Mode & Tempo)", sub);
        } catch (Throwable t) {
            Log.error("[quick-audio-event] appendSubmenu failed", t);
        }
    }

    private static void populateMenu(Object ownerWidget, Object menu, Object fwk) throws Exception {
        Object warp = fwkGetWarpMode.invoke(fwk);
        Object tempo = fwkGetTempo.invoke(fwk);

        // Build key -> WHi enum instance lookup
        Map<String, Object> byKey = new HashMap<>();
        Object[] modes = (Object[]) warpModes.invoke(warp);
        if (modes != null) {
            for (Object m : modes) {
                if (m != null) {
                    String k = (String) xb3Key.invoke(m);
                    if (k != null) byKey.put(k, m);
                }
            }
        }

        Object warpObs = warpValueProp.invoke(warp);
        Object btnWidth = cvpCtor.newInstance(104L);

        // --- Grouped Stretch Modes (GRANULAR / SPECTRAL / UNSTRETCHED) with descriptions ---
        for (ModeGroup group : MODE_GROUPS) {
            menuAddSectionHdr.invoke(menu, group.header());
            Object col = dvdVBox.invoke(null, 3);
            for (ModeSpec spec : group.modes()) {
                Object modeObj = byKey.get(spec.key());
                if (modeObj == null) continue;

                Object btn = dzkCreateText.invoke(null, spec.label());
                duhSetWidth.invoke(btn, btnWidth);
                Object selectedExpr = thcCtor.newInstance(warpObs, modeObj);
                duhBind.invoke(btn, dzkSelectedProp.invoke(btn), selectedExpr);
                dzkOnClick.invoke(btn, (Runnable) () -> {
                    try {
                        warpSet.invoke(warp, modeObj);
                    } catch (Throwable t) {
                        Log.error("[quick-audio-event] Failed setting warp mode " + spec.key(), t);
                    }
                });

                Object descLbl = ebpLabel.invoke(null, spec.desc());

                Object row = dvdHBox.invoke(null, 8);
                dvdAdd.invoke(row, btn);
                dvdAdd.invoke(row, descLbl);
                dvdAdd.invoke(col, row);
            }
            Object padded = dmmPad.invoke(null, col, 8, 10, 2, 4);
            menuAddWidget.invoke(menu, padded);
        }

        // --- Native Bitwig Tempo Input Box (click to type BPM + Enter, or drag up/down) ---
        if (tempo != null) {
            menuAddSep.invoke(menu);
            try {
                Object tempoBox = dmnCreate.invoke(null);
                dmnSetMin.invoke(tempoBox, 20.0);
                dmnSetMax.invoke(tempoBox, 9999.0);

                Object theme = widgetGetTheme.invoke(ownerWidget);
                if (theme != null) {
                    Object mzh = themeMzh.invoke(theme);
                    if (mzh != null) {
                        Object style = efvFsq.invoke(mzh);
                        if (style != null) {
                            dmnSetStyle.invoke(tempoBox, style);
                        }
                    }
                }

                duhBind.invoke(tempoBox, dmnValueProp.invoke(tempoBox), bpaValue.invoke(tempo));
                duhBind.invoke(tempoBox, dmnEnabledProp.invoke(tempoBox), bpaEnabled.invoke(tempo));
                duhSetWidth.invoke(tempoBox, cvpCtor.newInstance(104L));

                Object row = dvdHBox.invoke(null, 8);
                Object lbl = ebpLabel.invoke(null, "Tempo");
                dvdAdd.invoke(row, lbl);
                dvdAdd.invoke(row, tempoBox);

                Object padded = dmmPad.invoke(null, row, 10, 10, 4, 4);
                menuAddWidget.invoke(menu, padded);
            } catch (Throwable t) {
                Log.error("[quick-audio-event] Failed building native Tempo box", t);
            }

            menuAddAction.invoke(menu, "Match Project Tempo", (Runnable) () -> {
                try {
                    fwkResetTempo.invoke(fwk);
                } catch (Throwable t) {
                    Log.error("[quick-audio-event] Failed resetting tempo", t);
                }
            });
        }
    }
}
