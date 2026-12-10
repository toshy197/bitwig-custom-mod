package exportsnapshots;

import modloader.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/**
 * Native Bitwig 6.1.0 "Save Snapshot" modal dialog built on dsY.RqV(),
 * with Enter-to-save and second-click overwrite confirmation via dnI.
 */
final class SaveSnapshotDialog {
    private static final long DIALOG_WIDTH = 300L;

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> umsClass;
    private static Class<?> ecpClass;
    private static Class<?> dniClass;
    private static Class<?> dvrClass;

    private static Method dsyCreate;
    private static Method dsySetTitle;
    private static Method dsyShowOk;
    private static Method dsyShowCancel;
    private static Method dsyDisposeOnClose;
    private static Method dsySetContent;
    private static Method dsySetCloseGuard;
    private static Method dsyAddCloseListener;
    private static Method dsyOpenOn;
    private static Method dsyTriggerOk;
    private static Method dvrExitCode;
    private static int okExitCode;

    private static Method dvdCol;
    private static Method dvdAdd;
    private static Method dvdSpacer;

    private static Constructor<?> ebkCtor;
    private static Method ebkGetText;
    private static Method ebkSetText;
    private static Method ebkAddListener;
    private static Method ectCreate;
    private static Method ectGetEditor;

    private static Method dmmWrapPad;
    private static Method dmmSetBg;
    private static Method dmmSetBorder;

    private static Method dttPlain;
    private static Method dttQuiet;
    private static Method dttSetText;

    private static Method duhSetWidth;
    private static Method duhSetHeight;
    private static Method duhAlignX;
    private static Method duhFocus;
    private static Method duhParent;
    private static Method duhThemeColors;
    private static Method duhBorders;
    private static Method eeiDarkBg;
    private static Method borderContainer;
    private static Method borderFrame;

    private static Constructor<?> bbbCtor;
    private static Constructor<?> cvpCtor;
    private static Method dosInstance;
    private static Method dosAsyncExec;

    private SaveSnapshotDialog() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            Class<?> dsy = cl.loadClass("dsY");
            Class<?> dsz = cl.loadClass("dsZ");
            dvrClass = cl.loadClass("dvr");
            umsClass = cl.loadClass("ums");
            ecpClass = cl.loadClass("ecp");
            dniClass = cl.loadClass("dnI");

            Class<?> duh = cl.loadClass("duh");
            Class<?> dvd = cl.loadClass("dVD");
            Class<?> dmm = cl.loadClass("dmM");
            Class<?> dtt = cl.loadClass("dtt");
            Class<?> ebk = cl.loadClass("ebK");
            Class<?> eco = cl.loadClass("eco");
            Class<?> ect = cl.loadClass("ect");
            Class<?> eik = cl.loadClass("eiK");
            Class<?> eei = cl.loadClass("eeI");
            Class<?> dxq = cl.loadClass("dxQ");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> bbb = cl.loadClass("Bbb");
            Class<?> cvp = cl.loadClass("CVP");
            Class<?> dos = cl.loadClass("doS");

            dsyCreate = dsy.getMethod("RqV");
            dsySetTitle = dsy.getMethod("Zlo", String.class);
            dsyShowOk = dsy.getMethod("yWt", boolean.class);
            dsyShowCancel = dsy.getMethod("vyF", boolean.class);
            dsyDisposeOnClose = dsy.getMethod("d3J", boolean.class);
            dsySetContent = dsy.getMethod("EwU", duh);
            dsySetCloseGuard = dsy.getMethod("v33", dniClass);
            dsyAddCloseListener = dsy.getMethod("GTj", umsClass);
            dsyOpenOn = dsy.getMethod("jaQ", duh);
            dsyTriggerOk = dsy.getMethod("kd_");
            dvrExitCode = dvrClass.getMethod("YLV");

            Field okField = dsz.getField("v33");
            okExitCode = ((Enum<?>) okField.get(null)).ordinal();

            dvdCol = dvd.getMethod("qKA", int.class);
            dvdAdd = dvd.getMethod("ATl", duh);
            dvdSpacer = dvd.getMethod("YLV", long.class);

            ebkCtor = ebk.getConstructor(String.class);
            ebkGetText = ebk.getMethod("qKA");
            ebkSetText = ebk.getMethod("v33", String.class);
            ebkAddListener = ebk.getMethod("v33", ecpClass);
            ectCreate = ect.getMethod("v33", eco);
            ectGetEditor = ect.getMethod("tlX");

            dmmWrapPad = dmm.getMethod("v33", duh, int.class, int.class, int.class, int.class);
            dmmSetBg = dmm.getMethod("qKA", eik);
            dmmSetBorder = dmm.getMethod("v33", dxq);

            dttPlain = dtt.getMethod("tGW", String.class);
            dttQuiet = dtt.getMethod("ncc", String.class);
            dttSetText = dtt.getMethod("d3J", String.class);

            duhSetWidth = duh.getMethod("a_", tsb);
            duhSetHeight = duh.getMethod("TUp", tsb);
            duhAlignX = duh.getMethod("Iz2", float.class);
            duhFocus = duh.getMethod("jt_");
            duhParent = duh.getMethod("xxo");
            duhThemeColors = duh.getMethod("puN");
            duhBorders = duh.getMethod("pLL");
            eeiDarkBg = eei.getMethod("CDr");

            Class<?> bordersCls = duhBorders.getReturnType();
            borderContainer = bordersCls.getMethod("XOR");
            borderFrame = borderContainer.getReturnType().getMethod("EwU");

            bbbCtor = bbb.getConstructor(long.class, long.class, long.class);
            cvpCtor = cvp.getConstructor(long.class);
            dosInstance = dos.getMethod("RzK");
            dosAsyncExec = dos.getMethod("asyncExec", Runnable.class);

            initialized = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-snapshots] SaveSnapshotDialog init failed", t);
            return false;
        }
    }

    static void open(Object exportDialog, Object anchor, SnapshotStore store, Consumer<String> onSave) throws Throwable {
        if (!ensureInit(exportDialog.getClass().getClassLoader())) return;

        Object popup = dsyCreate.invoke(null);
        dsySetTitle.invoke(popup, "Save Snapshot");
        dsyShowOk.invoke(popup, Boolean.TRUE);
        dsyShowCancel.invoke(popup, Boolean.TRUE);
        dsyDisposeOnClose.invoke(popup, Boolean.TRUE);
        duhSetWidth.invoke(popup, bbbCtor.newInstance(DIALOG_WIDTH, DIALOG_WIDTH, 600L));

        Object col = dvdCol.invoke(null, 5);

        Object lblName = dttPlain.invoke(null, "Name");
        duhAlignX.invoke(lblName, 0.0f);
        dvdAdd.invoke(col, lblName);

        final String[] confirmReplace = {null};
        final boolean[] suppress = {false};
        final boolean[] saved = {false};
        final Object[] noteRef = {null};

        Object textDoc = ebkCtor.newInstance(store.nextAvailableName());
        Object textField = ectCreate.invoke(null, textDoc);
        Object textEditor = ectGetEditor.invoke(textField);
        Object flexW = bbbCtor.newInstance(120L, 260L, 2000L);
        duhSetWidth.invoke(textField, flexW);
        duhSetHeight.invoke(textField, cvpCtor.newInstance(21L));

        Object tile = dmmWrapPad.invoke(null, textField, 3, 3, 3, 3);
        try {
            Object darkBg = eeiDarkBg.invoke(duhThemeColors.invoke(exportDialog));
            dmmSetBg.invoke(tile, darkBg);
            Object frame = borderFrame.invoke(borderContainer.invoke(duhBorders.invoke(exportDialog)));
            dmmSetBorder.invoke(tile, frame);
        } catch (Throwable ignored) {
        }
        duhSetWidth.invoke(tile, flexW);
        dvdAdd.invoke(col, tile);

        dvdSpacer.invoke(col, 4L);
        Object hint = dttQuiet.invoke(null, "Saved with this project (export-snapshots folder).");
        duhAlignX.invoke(hint, 0.0f);
        dvdAdd.invoke(col, hint);

        Object note = dttQuiet.invoke(null, "");
        duhAlignX.invoke(note, 0.0f);
        noteRef[0] = note;
        dvdAdd.invoke(col, note);

        Object docListener = Proxy.newProxyInstance(
            ecpClass.getClassLoader(),
            new Class<?>[]{ecpClass},
            (proxy, method, args) -> {
                String mn = method.getName();
                if (("v33".equals(mn) || "YLV".equals(mn)) && !suppress[0]) {
                    try {
                        String cur = String.valueOf(ebkGetText.invoke(textDoc));
                        if (cur.indexOf('\n') >= 0 || cur.indexOf('\r') >= 0) {
                            String one = cur.replace("\r", "").replace("\n", "");
                            runAsync(() -> {
                                suppress[0] = true;
                                try {
                                    ebkSetText.invoke(textDoc, one);
                                } catch (Throwable ignored) {
                                } finally {
                                    suppress[0] = false;
                                }
                                try {
                                    dsyTriggerOk.invoke(popup);
                                } catch (Throwable ignored) {
                                }
                            });
                            return null;
                        }
                        confirmReplace[0] = null;
                        setNote(noteRef[0], "");
                    } catch (Throwable ignored) {
                    }
                }
                return null;
            }
        );
        ebkAddListener.invoke(textDoc, docListener);

        // Close guard: validate non-empty name + second click to overwrite existing snapshot
        Object closeGuard = Proxy.newProxyInstance(
            dniClass.getClassLoader(),
            new Class<?>[]{dniClass},
            (proxy, method, args) -> {
                if ("shouldAllowDialogClose".equals(method.getName()) && args != null && args.length >= 2) {
                    int exitCode = ((Number) args[1]).intValue();
                    if (exitCode != okExitCode) return Boolean.TRUE;
                    try {
                        String cleaned = SnapshotStore.cleanName(String.valueOf(ebkGetText.invoke(textDoc)));
                        if (cleaned.isEmpty()) {
                            setNote(noteRef[0], "Type a snapshot name first.");
                            return Boolean.FALSE;
                        }
                        if (store.exists(cleaned) && !cleaned.equalsIgnoreCase(confirmReplace[0])) {
                            confirmReplace[0] = cleaned;
                            setNote(noteRef[0], "\"" + cleaned + "\" exists: click OK again to replace.");
                            return Boolean.FALSE;
                        }
                        return Boolean.TRUE;
                    } catch (Throwable t) {
                        Log.error("[export-snapshots] Close guard error", t);
                        return Boolean.TRUE;
                    }
                }
                return Boolean.TRUE;
            }
        );
        dsySetCloseGuard.invoke(popup, closeGuard);

        Object closeListener = Proxy.newProxyInstance(
            umsClass.getClassLoader(),
            new Class<?>[]{umsClass},
            (proxy, method, args) -> {
                if ("eventOccurred".equals(method.getName()) && args != null && args.length > 0) {
                    Object ev = args[0];
                    if (ev != null && dvrClass.isInstance(ev)) {
                        try {
                            int exitCode = (Integer) dvrExitCode.invoke(ev);
                            if (exitCode == okExitCode && !saved[0]) {
                                saved[0] = true;
                                String cleaned = SnapshotStore.cleanName(String.valueOf(ebkGetText.invoke(textDoc)));
                                if (!cleaned.isEmpty()) {
                                    onSave.accept(cleaned);
                                }
                            }
                        } catch (Throwable t) {
                            Log.error("[export-snapshots] Save listener error", t);
                        }
                    }
                }
                return null;
            }
        );
        dsyAddCloseListener.invoke(popup, closeListener);

        dsySetContent.invoke(popup, col);

        Object root = findRootWidget(anchor != null ? anchor : exportDialog);
        dsyOpenOn.invoke(popup, root);
        runAsync(() -> {
            try {
                if (textEditor != null) duhFocus.invoke(textEditor);
            } catch (Throwable ignored) {
            }
        });
    }

    private static void setNote(Object label, String text) {
        try {
            if (label != null) dttSetText.invoke(label, text);
        } catch (Throwable ignored) {
        }
    }

    private static Object findRootWidget(Object w) {
        Object cur = w;
        for (int i = 0; cur != null && i < 200; i++) {
            try {
                Object up = duhParent.invoke(cur);
                if (up == null) break;
                cur = up;
            } catch (Throwable ignored) {
                break;
            }
        }
        return cur;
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
