package savever;

import java.io.File;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import modloader.Log;

/**
 * Adds FL Studio-style "Save as New Version" directly inside Bitwig's FILE popup menu
 * (right below "Save as...") and also registers it in Settings -> Shortcuts -> File.
 *
 * Behavior:
 *  - Saved project: computes the next numbered .bwproject inside the SAME project folder
 *    (MySong.bwproject -> MySong_2.bwproject -> MySong_3.bwproject, skipping any existing
 *    files so older versions are never overwritten) and saves directly via Wfd.v33(aBq, File, ...).
 *    Bitwig automatically updates the tab title, active path (future Ctrl+S saves to the new version),
 *    clears the unsaved dot, and updates Recent Projects.
 *  - Unsaved project ("New 1") or file opened from auto-backups: falls back to Bitwig's
 *    standard "Save as..." dialog.
 */
public final class SaveNewVersion {
    private static final String ACTION_NAME = "Save as New Version";
    private static final String SAVE_AS_ID = "Save as";
    private static final String SAVE_ICON = "action/save_as.svg";
    private static final String PROJECT_EXT = ".bwproject";
    private static final Pattern VERSION_SUFFIX = Pattern.compile("^(.*)_(\\d+)$");

    private static volatile Object action; // dme
    private static volatile boolean registeredInApp = false;
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Method dmeGetId;         // dmg.tGW() -> String
    private static Method dosRegister;      // doS.TUp(dme) -> void
    private static Method drgGetAction;     // drg.v33(dme) -> dlY
    private static Method drgCreateDelegate;// drg.TUp(dme) -> doG

    private static Method abiGetHolder;     // aBQ.kD() -> aBq
    private static Method abiAddAction;     // duh.a_(dlY) -> void
    private static Method abqGetDoc;        // aBq.FHv() -> jTJ
    private static Method docGetPath;       // jTJ.jDA() -> String
    private static Method docIsUnsaved;     // jTJ.GaO() -> boolean
    private static Method docGetCanSave;    // jTJ.RpF() -> iqS
    private static Method canSaveGetProp;   // iqS.v33() -> ab
    private static Method dlyCreate;        // dlY.v33(dme, Runnable, ab) -> dlY

    private static Method iofGetInstance;   // iOF.d3J() -> iOF (runtime: Wfd)
    private static Method iofSaveAsDialog;  // iOF.TUp(aBq, boolean, boolean, duh, Tl3) -> void
    private static Method wfdSaveToFile;    // Wfd.v33(aBq, File, boolean, boolean, Tl3) -> void
    private static Method creIsAutoBackup;  // CRe.TUp(File) -> boolean

    private SaveNewVersion() {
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
            if (!SAVE_AS_ID.equals(id)) return;

            registeredInApp = true;
            Object act = ensureAction(cl);
            if (act != null) {
                dosRegister.invoke(app, act);
                Log.info("[save-new-version] Registered in doS Shortcuts (File): " + ACTION_NAME);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[save-new-version] onActionRegistered failed", t);
        }
    }

    public static Object[] patchMenuActions(String groupName, Object actionContext, Object[] actions) {
        if (failed || !"Project".equals(groupName) || actions == null || actionContext == null) {
            return actions;
        }
        try {
            ClassLoader cl = actionContext.getClass().getClassLoader();
            if (dmeGetId == null) {
                Class<?> dme = cl.loadClass("dme");
                dmeGetId = findMethod(dme, "tGW");
            }
            int saveAsIdx = -1;
            for (int i = 0; i < actions.length; i++) {
                if (actions[i] == null) continue;
                Object id = dmeGetId.invoke(actions[i]);
                if (ACTION_NAME.equals(id)) {
                    return actions; // already inserted
                }
                if (SAVE_AS_ID.equals(id)) {
                    saveAsIdx = i;
                }
            }
            if (saveAsIdx < 0) return actions;

            Object act = ensureAction(cl);
            if (act == null) return actions;

            if (drgGetAction == null || drgCreateDelegate == null) {
                Class<?> drg = cl.loadClass("drg");
                Class<?> dme = cl.loadClass("dme");
                drgGetAction = findMethod(drg, "v33", dme);
                drgCreateDelegate = findMethod(drg, "TUp", dme);
            }

            if (drgGetAction.invoke(actionContext, act) == null) {
                drgCreateDelegate.invoke(actionContext, act);
            }

            Object[] out = (Object[]) Array.newInstance(actions.getClass().getComponentType(), actions.length + 1);
            System.arraycopy(actions, 0, out, 0, saveAsIdx + 1);
            out[saveAsIdx + 1] = act;
            System.arraycopy(actions, saveAsIdx + 1, out, saveAsIdx + 2, actions.length - saveAsIdx - 1);

            Log.info("[save-new-version] Injected '" + ACTION_NAME + "' into FILE menu after Save as...");
            return out;
        } catch (Throwable t) {
            Log.error("[save-new-version] patchMenuActions failed", t);
            return actions;
        }
    }

    private static synchronized Object ensureAction(ClassLoader cl) {
        if (action != null || failed) return action;
        try {
            Class<?> dtd = cl.loadClass("dtd");
            Class<?> dme = cl.loadClass("dme");
            Class<?> dma = cl.loadClass("dma");

            Field fileCatField = dtd.getDeclaredField("v33");
            fileCatField.setAccessible(true);
            Object fileCategory = fileCatField.get(null);

            Constructor<?> ctor = dme.getConstructor(String.class, dma, String.class, boolean.class);
            action = ctor.newInstance(ACTION_NAME, fileCategory, SAVE_ICON, Boolean.FALSE);
        } catch (Throwable t) {
            failed = true;
            Log.error("[save-new-version] ensureAction failed", t);
        }
        return action;
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> abi = cl.loadClass("aBI");
            Class<?> abq = cl.loadClass("aBq");
            Class<?> dme = cl.loadClass("dme");
            Class<?> dly = cl.loadClass("dlY");
            Class<?> duh = cl.loadClass("duh");
            Class<?> ab = cl.loadClass("ab");
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> iqs = cl.loadClass("com.bitwig.flt.document.core.iface.iqS");
            Class<?> iof = cl.loadClass("com.bitwig.flt.app.iOF");
            Class<?> wfd = cl.loadClass("com.bitwig.flt.app.Wfd");
            Class<?> tl3 = cl.loadClass("com.bitwig.base.async.Tl3");
            Class<?> cre = cl.loadClass("com.bitwig.flt.document.file.CRe");

            abiGetHolder = findMethod(abi, "kD");
            abiAddAction = findMethod(abi, "a_", dly);
            abqGetDoc = findMethod(abq, "FHv");

            docGetPath = jtj.getMethod("jDA");
            docIsUnsaved = jtj.getMethod("GaO");
            docGetCanSave = jtj.getMethod("RpF");
            canSaveGetProp = iqs.getMethod("v33");

            dlyCreate = dly.getMethod("v33", dme, Runnable.class, ab);

            iofGetInstance = iof.getMethod("d3J");
            iofSaveAsDialog = findMethod(iof, "TUp", abq, boolean.class, boolean.class, duh, tl3);
            wfdSaveToFile = findMethod(wfd, "v33", abq, File.class, boolean.class, boolean.class, tl3);
            creIsAutoBackup = cre.getMethod("TUp", File.class);

            initialized = true;
            Log.info("[save-new-version] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[save-new-version] Init failed", t);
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
            Object docHolder = abiGetHolder.invoke(abi);
            if (docHolder == null) return;
            Object doc = abqGetDoc.invoke(docHolder);
            if (doc == null) return;
            Object canSaveHolder = docGetCanSave.invoke(doc);
            Object canSaveProp = canSaveGetProp.invoke(canSaveHolder);

            Object actionInst = dlyCreate.invoke(null, act, (Runnable) () -> saveNewVersion(abi), canSaveProp);
            abiAddAction.invoke(abi, actionInst);
        } catch (Throwable t) {
            Log.error("[save-new-version] bindToWindow failed", t);
        }
    }

    private static void saveNewVersion(Object abi) {
        try {
            Object docHolder = abiGetHolder.invoke(abi);
            if (docHolder == null) return;
            Object doc = abqGetDoc.invoke(docHolder);
            if (doc == null) return;
            Object app = iofGetInstance.invoke(null);
            if (app == null) return;

            String currentPath = (String) docGetPath.invoke(doc);
            boolean unsaved = Boolean.TRUE.equals(docIsUnsaved.invoke(doc));

            if (unsaved || currentPath == null || currentPath.isEmpty()) {
                Log.info("[save-new-version] Unsaved project -> opening Save as... dialog");
                iofSaveAsDialog.invoke(app, docHolder, Boolean.FALSE, Boolean.FALSE, abi, null);
                return;
            }

            File currentFile = new File(currentPath);
            boolean isAutoBackup = Boolean.TRUE.equals(creIsAutoBackup.invoke(null, currentFile));
            File parentDir = currentFile.getParentFile();
            if (isAutoBackup || parentDir == null || !parentDir.isDirectory()) {
                Log.info("[save-new-version] Auto-backup or missing folder -> opening Save as... dialog");
                iofSaveAsDialog.invoke(app, docHolder, Boolean.FALSE, Boolean.FALSE, abi, null);
                return;
            }

            File nextFile = computeNextVersionFile(parentDir, currentFile.getName());
            Log.info("[save-new-version] Saving new version: " + nextFile.getAbsolutePath());
            wfdSaveToFile.invoke(app, docHolder, nextFile, Boolean.FALSE, Boolean.FALSE, null);
        } catch (Throwable t) {
            Log.error("[save-new-version] saveNewVersion failed", t);
        }
    }

    static File computeNextVersionFile(File parentDir, String fileName) {
        String stem = fileName;
        String lower = fileName.toLowerCase();
        if (lower.endsWith(PROJECT_EXT)) {
            stem = fileName.substring(0, fileName.length() - PROJECT_EXT.length());
        }

        String base = stem;
        long nextNum = 2;
        Matcher m = VERSION_SUFFIX.matcher(stem);
        if (m.matches()) {
            try {
                long parsed = Long.parseLong(m.group(2));
                base = m.group(1);
                nextNum = parsed + 1;
            } catch (NumberFormatException ignored) {
            }
        }

        File candidate;
        do {
            candidate = new File(parentDir, base + "_" + nextNum + PROJECT_EXT);
            nextNum++;
        } while (candidate.exists());

        return candidate;
    }
}
