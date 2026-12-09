package dockmaster;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.WeakHashMap;
import modloader.Log;

/**
 * Pins Master and/or FX tracks to the bottom of Bitwig's Arranger (Ableton-style)
 * across all 3 synchronized columns (Track Headers, Clip Launcher, Timeline),
 * with horizontal scroll, playhead, and Cue Lines preserved, plus right-click toggles.
 */
public final class DockMasterFx {
    private static final class BamCapture {
        Object scrollBox;    // var9 (dVD inside bAM)
        Object fxWrapper;    // var18 (dWW wrapping bAM.FHv)
        Object masterWidget; // bAM.tGW
    }

    private static final class ColumnState {
        final WeakReference<Object> bamRef;
        final Object scrollBox;       // var9
        final Object dockBox;         // dVD inside var5 (below vertical scroll dTa)
        final Object dockOuter;       // dockBox (or 1px-padded dmM for Track Headers aFf)
        final Object fxWrapper;       // dWW (may be null)
        final Object masterWidget;    // duh (may be null)
        boolean fxDocked = false;
        boolean masterDocked = false;

        ColumnState(Object bam, Object scrollBox, Object dockBox, Object dockOuter,
                    Object fxWrapper, Object masterWidget) {
            this.bamRef = new WeakReference<>(bam);
            this.scrollBox = scrollBox;
            this.dockBox = dockBox;
            this.dockOuter = dockOuter;
            this.fxWrapper = fxWrapper;
            this.masterWidget = masterWidget;
        }
    }

    private static final Map<Object, BamCapture> CAPTURES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final List<ColumnState> COLUMNS = new ArrayList<>();

    private static volatile boolean dockMaster = true;
    private static volatile boolean dockFx = true;
    private static final File CONFIG_FILE;

    static {
        String base = System.getenv("LOCALAPPDATA");
        if (base == null) base = System.getProperty("java.io.tmpdir");
        File dir = new File(base, "BitwigMods");
        dir.mkdirs();
        CONFIG_FILE = new File(dir, "dock-master-fx.properties");
        loadConfig();
    }

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> bamClass;
    private static Class<?> affClass;
    private static Class<?> dvdClass;
    private static Class<?> kfeClass;

    private static Field bamFxField;        // bAM.FHv (dVD of FX tracks)
    private static Field bamMasterField;    // bAM.tGW (Master widget)
    private static Method bamIsRoot;        // bAM.bTk() -> boolean
    private static Method bamGetScroll;     // bAM.RJF() -> dTa (null in vertical Arranger!)
    private static Method bamGetGroup;      // bAM.int() -> RN

    private static Field aeyScrollField;    // aEY.FHv (dTa vertical scroll wrapping SRI())
    private static Method aeyGetBg;         // aEY.hBa() -> eiK
    private static Method enfFindChild;     // enf.v33(duh, Class) -> Object

    private static Method dvdVBox;          // dVD.qKA(int) -> dVD
    private static Method dvdSetBg;         // dVD.v33(eiK)
    private static Method dvdAdd;           // duY.ATl(duh)
    private static Method dvdRemove;        // duY.Zlo(duh)
    private static Method duhSetVisible;    // duY.t_(boolean)
    private static Method dmmPad;           // dmM.v33(duh, int, int, int, int)

    private static Method headerGetTrack;   // buB.w2l() -> jLF (kfE)
    private static Method kfeGetDoc;        // kfE.sob() -> jTJ
    private static Method docGetUi;         // jTJ.OOF() -> ZDB
    private static Method zdbGetRootGroup;  // ZDB.Fgm() -> RN
    private static Method rnGetMaster;      // RN.DQP() -> dmQ
    private static Method rnGetEffects;     // RN.NYl() -> Collection/XfD

    private static Method menuAddAction;    // dKd.v33(String, Runnable)
    private static Method menuAddSep;       // dKd.w2l()

    private DockMasterFx() {
    }

    private static void loadConfig() {
        if (!CONFIG_FILE.isFile()) return;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(CONFIG_FILE)) {
            p.load(in);
            dockMaster = Boolean.parseBoolean(p.getProperty("dockMaster", "true"));
            dockFx = Boolean.parseBoolean(p.getProperty("dockFx", "true"));
        } catch (Exception ignored) {
        }
    }

    private static void saveConfig() {
        Properties p = new Properties();
        p.setProperty("dockMaster", Boolean.toString(dockMaster));
        p.setProperty("dockFx", Boolean.toString(dockFx));
        try (FileOutputStream out = new FileOutputStream(CONFIG_FILE)) {
            p.store(out, "Dock Master & FX configuration");
        } catch (Exception ignored) {
        }
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            bamClass = cl.loadClass("bAM");
            affClass = cl.loadClass("aFf");
            dvdClass = cl.loadClass("dVD");
            kfeClass = cl.loadClass("com.bitwig.flt.document.core.iface.kfE");
            Class<?> aey = cl.loadClass("aEY");
            Class<?> duh = cl.loadClass("duh");
            Class<?> eik = cl.loadClass("eiK");
            Class<?> enf = cl.loadClass("enf");
            Class<?> dmm = cl.loadClass("dmM");
            Class<?> bub = cl.loadClass("buB");
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> zdb = cl.loadClass("ZDB");
            Class<?> rn = cl.loadClass("com.bitwig.flt.document.core.iface.RN");
            Class<?> dkd = cl.loadClass("dKd");

            bamFxField = bamClass.getDeclaredField("FHv");
            bamFxField.setAccessible(true);
            bamMasterField = bamClass.getDeclaredField("tGW");
            bamMasterField.setAccessible(true);
            bamIsRoot = findMethod(bamClass, "bTk");
            bamGetScroll = findMethod(bamClass, "RJF");
            bamGetGroup = findMethod(bamClass, "int");

            aeyScrollField = aey.getDeclaredField("FHv");
            aeyScrollField.setAccessible(true);
            aeyGetBg = findMethod(aey, "hBa");
            enfFindChild = enf.getMethod("v33", duh, Class.class);

            dvdVBox = dvdClass.getMethod("qKA", int.class);
            dvdSetBg = findMethod(dvdClass, "v33", eik);
            dvdAdd = findMethod(dvdClass, "ATl", duh);
            dvdRemove = findMethod(dvdClass, "Zlo", duh);
            duhSetVisible = findMethod(duh, "t_", boolean.class);
            dmmPad = dmm.getMethod("v33", duh, int.class, int.class, int.class, int.class);

            headerGetTrack = bub.getMethod("w2l");
            kfeGetDoc = kfeClass.getMethod("sob");
            docGetUi = jtj.getMethod("OOF");
            zdbGetRootGroup = zdb.getMethod("Fgm");
            rnGetMaster = rn.getMethod("DQP");
            rnGetEffects = rn.getMethod("NYl");

            menuAddAction = dkd.getMethod("v33", String.class, Runnable.class);
            menuAddSep = dkd.getMethod("w2l");

            initialized = true;
            Log.info("[dock-master-fx] Reflection bindings initialized (dockMaster=" + dockMaster + ", dockFx=" + dockFx + ")");
        } catch (Throwable t) {
            failed = true;
            Log.error("[dock-master-fx] Init failed", t);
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

    public static void onBamDww(Object bam, Object dww) {
        if (failed || bam == null || dww == null) return;
        if (!initialized) {
            init(bam.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            // bAM creates two dWW wrappers: 1st for EwU (when FHv is still null), 2nd for FHv (FX tracks).
            if (bamFxField.get(bam) != null) {
                CAPTURES.computeIfAbsent(bam, k -> new BamCapture()).fxWrapper = dww;
            }
        } catch (Throwable t) {
            Log.error("[dock-master-fx] onBamDww failed", t);
        }
    }

    public static void onBamLayout(Object bam, Object outerBox) {
        if (failed || bam == null || outerBox == null) return;
        if (!initialized) {
            init(bam.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            boolean isRoot = (Boolean) bamIsRoot.invoke(bam);
            Object horizScroll = bamGetScroll.invoke(bam);
            // Vertical Arranger root bAMs have isRoot=true and RJF()==null (outerBox is var9).
            if (!isRoot || horizScroll != null || !dvdClass.isInstance(outerBox)) return;

            BamCapture cap = CAPTURES.computeIfAbsent(bam, k -> new BamCapture());
            cap.scrollBox = outerBox;
            cap.masterWidget = bamMasterField.get(bam);
        } catch (Throwable t) {
            Log.error("[dock-master-fx] onBamLayout failed", t);
        }
    }

    public static void onAeyLayout(Object aey, Object var5) {
        if (failed || aey == null || var5 == null) return;
        if (!initialized) {
            init(aey.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            Object scrollWrap = aeyScrollField.get(aey);
            if (scrollWrap == null) return;
            Object bam = enfFindChild.invoke(null, scrollWrap, bamClass);
            if (bam == null) return;

            BamCapture cap = CAPTURES.remove(bam);
            if (cap == null || cap.scrollBox == null) return;
            if (cap.masterWidget == null && cap.fxWrapper == null) return;

            Object dockBox = dvdVBox.invoke(null, 1);
            Object bg = aeyGetBg.invoke(aey);
            if (bg != null) {
                dvdSetBg.invoke(dockBox, bg);
            }

            // Track Headers (aFf) pads btH with 1px on the left; match that exact 1px left padding.
            Object dockOuter = affClass.isInstance(aey)
                    ? dmmPad.invoke(null, dockBox, 1, 0, 0, 0)
                    : dockBox;

            dvdAdd.invoke(var5, dockOuter);

            ColumnState col = new ColumnState(bam, cap.scrollBox, dockBox, dockOuter,
                    cap.fxWrapper, cap.masterWidget);
            syncColumn(col);

            synchronized (COLUMNS) {
                COLUMNS.removeIf(c -> c.bamRef.get() == null);
                COLUMNS.add(col);
            }
        } catch (Throwable t) {
            Log.error("[dock-master-fx] onAeyLayout failed", t);
        }
    }

    private static void syncColumn(ColumnState col) throws Exception {
        boolean wantFx = dockFx && col.fxWrapper != null;
        boolean wantMaster = dockMaster && col.masterWidget != null;

        // Always keep FX above Master in whichever box they belong to.
        if (col.fxWrapper != null) {
            dvdRemove.invoke(col.fxDocked ? col.dockBox : col.scrollBox, col.fxWrapper);
        }
        if (col.masterWidget != null) {
            dvdRemove.invoke(col.masterDocked ? col.dockBox : col.scrollBox, col.masterWidget);
        }

        if (col.fxWrapper != null) {
            dvdAdd.invoke(wantFx ? col.dockBox : col.scrollBox, col.fxWrapper);
            col.fxDocked = wantFx;
        }
        if (col.masterWidget != null) {
            dvdAdd.invoke(wantMaster ? col.dockBox : col.scrollBox, col.masterWidget);
            col.masterDocked = wantMaster;
        }

        duhSetVisible.invoke(col.dockOuter, wantFx || wantMaster);
    }

    private static void applyAllColumns() {
        List<ColumnState> snapshot;
        synchronized (COLUMNS) {
            COLUMNS.removeIf(c -> c.bamRef.get() == null);
            snapshot = new ArrayList<>(COLUMNS);
        }
        for (ColumnState col : snapshot) {
            try {
                syncColumn(col);
            } catch (Throwable t) {
                Log.error("[dock-master-fx] syncColumn failed", t);
            }
        }
    }

    public static void appendTrackMenu(Object menu, Object headerWidget) {
        if (failed || menu == null || headerWidget == null) return;
        if (!initialized) {
            init(headerWidget.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            Object track = headerGetTrack.invoke(headerWidget);
            if (track == null || !kfeClass.isInstance(track)) return;
            Object doc = kfeGetDoc.invoke(track);
            if (doc == null) return;
            Object zdb = docGetUi.invoke(doc);
            if (zdb == null) return;
            Object rootGroup = zdbGetRootGroup.invoke(zdb);
            if (rootGroup == null) return;

            boolean isMaster = rnGetMaster.invoke(rootGroup) == track;
            boolean isFx = !isMaster && isInCollection(rnGetEffects.invoke(rootGroup), track);
            if (!isMaster && !isFx) return;

            String masterLabel = (dockMaster ? "\u2713 " : "   ") + "Dock Master at Bottom";
            String fxLabel = (dockFx ? "\u2713 " : "   ") + "Dock FX Tracks at Bottom";

            menuAddAction.invoke(menu, masterLabel, (Runnable) () -> {
                dockMaster = !dockMaster;
                saveConfig();
                applyAllColumns();
            });
            menuAddAction.invoke(menu, fxLabel, (Runnable) () -> {
                dockFx = !dockFx;
                saveConfig();
                applyAllColumns();
            });
            menuAddSep.invoke(menu);
        } catch (Throwable t) {
            Log.error("[dock-master-fx] appendTrackMenu failed", t);
        }
    }

    private static boolean isInCollection(Object col, Object target) {
        if (col instanceof Collection<?> c) {
            return c.contains(target);
        }
        if (col instanceof Iterable<?> it) {
            for (Object o : it) {
                if (o == target) return true;
            }
        }
        return false;
    }
}
