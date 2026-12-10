package exportsnapshots;

import modloader.Log;

import java.io.File;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runtime hook for "Export: Snapshots" on Bitwig Studio 6.1.0.
 * Adds a "Snapshots..." button to Export Audio (cIL) with an upwards popup menu
 * (list of saved snapshots with delete 'x' buttons, plus "+ Save Snapshot...").
 */
public final class ExportSnapshotsHook {
    private static final String ICON_PLAY = "play.svg";
    private static final String ICON_PLUS = "plus.svg";
    private static final String ICON_CLOSE = "close.svg";

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> cilClass;
    private static Class<?> dxqClass;
    private static Class<?> duhClass;

    private static Method dsyCreateButton;
    private static Method dzhSetAction;
    private static Method duhSetTooltip;
    private static Method duhSetVisible;
    private static Method duhSetWidth;
    private static Method dvdAdd;
    private static Method dvdRowOf;

    private static Method cilGetProject;
    private static Method dxqProjectDirObj;
    private static Method creGetFile;

    private static Method dkdCreate;
    private static Method dkdAddTitle;
    private static Method dkdAddWidget;
    private static Method dkdAddAction;
    private static Method dkdShow;

    private static Method dttQuiet;
    private static Method dmmWrapPad;

    private static Method djiCreateText;
    private static Method djiCreateKind;
    private static Method djiSetAction;
    private static Method djiSetIcon;
    private static Object djhIconOnly;
    private static Object wgzCloseWidth;

    private static Constructor<?> dozCtor;
    private static Object donLeft;
    private static Object donAbove;

    private static Method dosInstance;
    private static Method dosAsyncExec;
    private static Method iofInstance;
    private static Method iofNotifier;
    private static Method xl3ToastNormal;

    private ExportSnapshotsHook() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            cilClass = cl.loadClass("cIL");
            dxqClass = cl.loadClass("com.bitwig.flt.document.core.master.DXq");
            duhClass = cl.loadClass("duh");

            Class<?> dsy = cl.loadClass("dsY");
            Class<?> dzh = cl.loadClass("dzh");
            Class<?> dvd = cl.loadClass("dVD");
            Class<?> cre = cl.loadClass("com.bitwig.flt.document.file.CRe");
            Class<?> dkd = cl.loadClass("dKd");
            Class<?> dtt = cl.loadClass("dtt");
            Class<?> dmm = cl.loadClass("dmM");
            Class<?> dji = cl.loadClass("dJi");
            Class<?> djh = cl.loadClass("dJH");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> wgz = cl.loadClass("wGZ");
            Class<?> dro = cl.loadClass("drO");
            Class<?> doz = cl.loadClass("dOz");
            Class<?> don = cl.loadClass("dOn");
            Class<?> dos = cl.loadClass("doS");
            Class<?> iof = cl.loadClass("com.bitwig.flt.app.iOF");
            Class<?> xl3 = cl.loadClass("XL3");

            dsyCreateButton = dsy.getDeclaredMethod("UMc", String.class);
            dsyCreateButton.setAccessible(true);
            dzhSetAction = dzh.getMethod("YLV", Runnable.class);
            duhSetTooltip = duhClass.getMethod("bRk", String.class);
            duhSetVisible = duhClass.getMethod("t_", boolean.class);
            duhSetWidth = duhClass.getMethod("a_", tsb);
            dvdAdd = dvd.getMethod("ATl", duhClass);
            dvdRowOf = dvd.getMethod("v33", int.class, Array.newInstance(duhClass, 0).getClass());

            cilGetProject = cilClass.getMethod("tQg");
            dxqProjectDirObj = dxqClass.getMethod("XOR");
            creGetFile = cre.getMethod("v33");

            dkdCreate = dkd.getMethod("jaQ", duhClass);
            dkdAddTitle = dkd.getMethod("TUp", String.class);
            dkdAddWidget = dkd.getMethod("FHv", duhClass);
            dkdAddAction = dkd.getMethod("v33", String.class, Runnable.class);
            dkdShow = dkd.getMethod("v33", dro, boolean.class);

            dttQuiet = dtt.getMethod("ncc", String.class);
            dmmWrapPad = dmm.getMethod("v33", duhClass, int.class, int.class, int.class, int.class);

            djiCreateText = dji.getMethod("v33", String.class);
            djiCreateKind = dji.getMethod("v33", djh);
            djiSetAction = dji.getMethod("v33", Runnable.class);
            djiSetIcon = dji.getMethod("cSc", String.class);
            djhIconOnly = djh.getField("YLV").get(null);
            wgzCloseWidth = wgz.getField("AxB").get(null);

            dozCtor = doz.getConstructor(duhClass, don, don);
            donLeft = don.getField("TUp").get(null);
            donAbove = don.getField("v33").get(null);

            dosInstance = dos.getMethod("RzK");
            dosAsyncExec = dos.getMethod("asyncExec", Runnable.class);
            iofInstance = iof.getMethod("d3J");
            iofNotifier = iof.getMethod("bTk");
            xl3ToastNormal = xl3.getMethod("TUp", String.class, String.class);

            SnapshotState.ensureInit(cl);
            SaveSnapshotDialog.ensureInit(cl);

            initialized = true;
            Log.info("[export-snapshots] Reflection bindings initialized");
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-snapshots] Reflection init failed", t);
            return false;
        }
    }

    public static void onDialogBottomRow(Object dialog, Object row) {
        if (dialog == null || row == null) return;
        if (!ensureInit(dialog.getClass().getClassLoader())) return;
        if (!cilClass.isInstance(dialog)) return;
        try {
            Object btn = dsyCreateButton.invoke(dialog, "Snapshots\u2026");
            dzhSetAction.invoke(btn, (Runnable) () -> openMenu(dialog, btn));
            try {
                duhSetTooltip.invoke(btn, "Save these export settings as a snapshot,\nor recall a saved snapshot for this project.");
            } catch (Throwable ignored) {
            }
            dvdAdd.invoke(row, btn);
            Log.info("[export-snapshots] Added Snapshots... button to Export Audio");
        } catch (Throwable t) {
            Log.error("[export-snapshots] Failed adding Snapshots... button", t);
        }
    }

    private static SnapshotStore resolveStore(Object dialog) {
        try {
            Object project = cilGetProject.invoke(dialog);
            if (project == null || !dxqClass.isInstance(project)) {
                toast("Export snapshots require an open project.");
                return null;
            }
            Object dirObj = dxqProjectDirObj.invoke(project);
            File folder = dirObj != null ? (File) creGetFile.invoke(dirObj) : null;
            File[] bwProjects = folder == null ? null
                : folder.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".bwproject"));
            if (bwProjects == null || bwProjects.length == 0) {
                toast("Save the project first to store export snapshots with it.");
                return null;
            }
            return new SnapshotStore(folder);
        } catch (Throwable t) {
            Log.error("[export-snapshots] Failed resolving project folder", t);
            toast("Could not locate project folder.");
            return null;
        }
    }

    private static void openMenu(Object dialog, Object button) {
        try {
            Object menu = dkdCreate.invoke(null, button);
            try {
                dkdAddTitle.invoke(menu, "Snapshots");
            } catch (Throwable ignored) {
            }

            SnapshotStore store = resolveStore(dialog);
            if (store == null) {
                Object msg = dttQuiet.invoke(null, "Save the project first (Ctrl+S) to use Export Snapshots.");
                Object padded = dmmWrapPad.invoke(null, msg, 10, 10, 6, 6);
                dkdAddWidget.invoke(menu, padded);
                Object anchor = dozCtor.newInstance(button, donLeft, donAbove);
                dkdShow.invoke(menu, anchor, Boolean.TRUE);
                return;
            }

            List<String> names = store.names();
            for (String name : names) {
                addSnapshotRow(menu, dialog, store, name);
            }

            Object saveItem = dkdAddAction.invoke(menu, "Save Snapshot\u2026", (Runnable) () -> runAsync(() -> {
                try {
                    SaveSnapshotDialog.open(dialog, button, store, chosenName -> {
                        try {
                            Map<String, Object> captured = SnapshotState.capture(dialog);
                            File f = store.write(chosenName, captured);
                            Log.info("[export-snapshots] Saved " + f);
                            toast("Saved snapshot \"" + SnapshotStore.cleanName(chosenName) + "\"");
                        } catch (Throwable t) {
                            Log.error("[export-snapshots] Failed saving snapshot " + chosenName, t);
                            toast("Could not save snapshot \"" + chosenName + "\"");
                        }
                    });
                } catch (Throwable t) {
                    Log.error("[export-snapshots] Failed opening Save Snapshot dialog", t);
                    toast("Save Snapshot dialog failed.");
                }
            }));
            try {
                djiSetIcon.invoke(saveItem, ICON_PLUS);
            } catch (Throwable ignored) {
            }

            Object anchor = dozCtor.newInstance(button, donLeft, donAbove);
            dkdShow.invoke(menu, anchor, Boolean.TRUE);
        } catch (Throwable t) {
            Log.error("[export-snapshots] Snapshots menu failed", t);
            toast("Snapshots menu failed.");
        }
    }

    private static void addSnapshotRow(Object menu, Object dialog, SnapshotStore store, String name) throws Throwable {
        Object item = djiCreateText.invoke(null, name);
        djiSetAction.invoke(item, (Runnable) () -> {
            try {
                Map<String, Object> data = store.read(name);
                toast(SnapshotState.apply(dialog, data, name));
            } catch (Throwable t) {
                Log.error("[export-snapshots] Failed loading snapshot " + name, t);
                toast("Could not load snapshot \"" + name + "\"");
            }
        });
        try {
            djiSetIcon.invoke(item, ICON_PLAY);
        } catch (Throwable ignored) {
        }

        Object closeBtn = djiCreateKind.invoke(null, djhIconOnly);
        djiSetIcon.invoke(closeBtn, ICON_CLOSE);
        duhSetWidth.invoke(closeBtn, wgzCloseWidth);

        final Object[] rowHolder = new Object[1];
        djiSetAction.invoke(closeBtn, (Runnable) () -> {
            boolean ok = store.delete(name);
            if (!ok) {
                toast("Could not delete snapshot \"" + name + "\"");
                return;
            }
            toast("Deleted snapshot \"" + name + "\"");
            try {
                if (rowHolder[0] != null) duhSetVisible.invoke(rowHolder[0], Boolean.FALSE);
            } catch (Throwable ignored) {
            }
        });

        Object arr = Array.newInstance(duhClass, 2);
        Array.set(arr, 0, item);
        Array.set(arr, 1, closeBtn);
        Object rowWidget = dvdRowOf.invoke(null, 0, arr);
        rowHolder[0] = rowWidget;
        dkdAddWidget.invoke(menu, rowWidget);
    }

    private static void toast(String message) {
        Log.info("[export-snapshots] " + message);
        try {
            Object app = iofInstance.invoke(null);
            Object notifier = app != null ? iofNotifier.invoke(app) : null;
            if (notifier != null) {
                xl3ToastNormal.invoke(notifier, null, message);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void runAsync(Runnable r) {
        try {
            Object app = dosInstance.invoke(null);
            dosAsyncExec.invoke(app, (Runnable) () -> {
                try {
                    r.run();
                } catch (Throwable t) {
                    Log.error("[export-snapshots] Async UI task error", t);
                }
            });
        } catch (Throwable t) {
            Log.error("[export-snapshots] asyncExec failed", t);
        }
    }
}
