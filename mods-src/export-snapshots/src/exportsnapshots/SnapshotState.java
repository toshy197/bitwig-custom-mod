package exportsnapshots;

import modloader.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Captures and restores the full Export Audio dialog (cIL) state on Bitwig Studio 6.1.0,
 * including optional System.getProperties() bridges for Cue Sections and Bus FX.
 */
final class SnapshotState {
    static final int FORMAT_VERSION = 1;
    static final String CUE_GET = "io.github.badwor7h.export-cue-sections.state.get";
    static final String CUE_SET = "io.github.badwor7h.export-cue-sections.state.set";
    static final String FX_GET = "io.github.badwor7h.export-stem-fx.state.get";
    static final String FX_SET = "io.github.badwor7h.export-stem-fx.state.set";

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> emeClass;
    private static Class<?> kfeClass;
    private static Class<?> rnClass;
    private static Class<?> cqClass;
    private static Class<?> jnuClass;

    private static Method cilGetProject;
    private static Method cilGetRange;
    private static Method cilGetPrefs;
    private static Field cilBitDepthField;
    private static Field cilTreeField;

    private static Method emkGetModel;
    private static Method emfGetSelection;
    private static Method xobGetValue;
    private static Method xobSetValue;
    private static Method abGetBool;
    private static Method abSetBool;

    private static Method xmeWav;
    private static Method xmeFlac;
    private static Method xmeOpus;
    private static Method xmeVorbis;
    private static Method xmeMp3;
    private static Method xmeWavFlac;
    private static Method xmeOpusChoice;
    private static Method xmeMp3Choice;
    private static Method xmeVorbisChoice;
    private static Method xmeSampleRate;
    private static Method xmeOpt1;
    private static Method xmeOpt2;
    private static Method xmeOpt3;
    private static Method xmeOpt4;
    private static Method xmeGetFolder;
    private static Method xmeSetFolder;

    private static Method volGetFrom;
    private static Method volGetTo;
    private static Method volSetFrom;
    private static Method volSetTo;

    private static Constructor<?> emeRootCtor;
    private static Constructor<?> emeChildCtor;
    private static Method emeParent;
    private static Method emeItem;

    private static Method jtjRootGroup;
    private static Method rnChildren;
    private static Method kfeAsTrack;
    private static Method dmqName;
    private static Method cqUuid;
    private static Method jnuValueOf;

    private SnapshotState() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            Class<?> cil = cl.loadClass("cIL");
            Class<?> emk = cl.loadClass("emk");
            Class<?> emf = cl.loadClass("emf");
            Class<?> xob = cl.loadClass("XoB");
            Class<?> ab = cl.loadClass("ab");
            Class<?> xme = cl.loadClass("com.bitwig.flt.prefs.XME");
            Class<?> vol = cl.loadClass("vOl");
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> dmq = cl.loadClass("dmQ");

            emeClass = cl.loadClass("eme");
            kfeClass = cl.loadClass("com.bitwig.flt.document.core.iface.kfE");
            rnClass = cl.loadClass("com.bitwig.flt.document.core.iface.RN");
            cqClass = cl.loadClass("com.bitwig.flt.document.core.master.CQ");
            jnuClass = cl.loadClass("jnu");

            cilGetProject = cil.getMethod("tQg");
            cilGetRange = cil.getMethod("oza");
            cilGetPrefs = cil.getDeclaredMethod("bTk");
            cilGetPrefs.setAccessible(true);
            cilBitDepthField = cil.getDeclaredField("zeN");
            cilBitDepthField.setAccessible(true);
            cilTreeField = cil.getDeclaredField("cPL");
            cilTreeField.setAccessible(true);

            emkGetModel = emk.getMethod("tQg");
            emfGetSelection = emf.getMethod("XpF");
            xobGetValue = xob.getMethod("getValue");
            xobSetValue = xob.getMethod("setValue", Object.class);
            abGetBool = ab.getMethod("getBoolValue");
            abSetBool = ab.getMethod("setBoolValue", boolean.class);

            xmeWav = xme.getMethod("Zlo");
            xmeFlac = xme.getMethod("yhG");
            xmeOpus = xme.getMethod("YXc");
            xmeVorbis = xme.getMethod("GTj");
            xmeMp3 = xme.getMethod("NAf");

            xmeWavFlac = xme.getMethod("qpF");
            xmeOpusChoice = xme.getMethod("yWt");
            xmeMp3Choice = xme.getMethod("bRk");
            xmeVorbisChoice = xme.getMethod("uYK");
            xmeSampleRate = xme.getMethod("Ouu");

            xmeOpt1 = xme.getMethod("UAA");
            xmeOpt2 = xme.getMethod("XOR");
            xmeOpt3 = xme.getMethod("mQv");
            xmeOpt4 = xme.getMethod("HUL");

            xmeGetFolder = xme.getMethod("iDx");
            xmeSetFolder = xme.getMethod("v33", String.class);

            volGetFrom = vol.getMethod("v33");
            volGetTo = vol.getMethod("EwU");
            volSetFrom = vol.getMethod("v33", double.class);
            volSetTo = vol.getMethod("TUp", double.class);

            emeRootCtor = emeClass.getConstructor(Object.class);
            emeChildCtor = emeClass.getConstructor(emeClass, Object.class);
            emeParent = emeClass.getMethod("v33");
            emeItem = emeClass.getMethod("TUp");

            jtjRootGroup = jtj.getMethod("peG");
            rnChildren = rnClass.getMethod("jDA");
            kfeAsTrack = kfeClass.getMethod("mQv");
            dmqName = dmq.getMethod("cb_");
            cqUuid = cqClass.getMethod("ZLY");
            jnuValueOf = jnuClass.getMethod("valueOf", String.class);

            initialized = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-snapshots] SnapshotState init failed", t);
            return false;
        }
    }

    private static Map<String, Object> formatHandles(Object prefs) throws Throwable {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("wav", xmeWav.invoke(prefs));
        m.put("flac", xmeFlac.invoke(prefs));
        m.put("opus", xmeOpus.invoke(prefs));
        m.put("vorbis", xmeVorbis.invoke(prefs));
        m.put("mp3", xmeMp3.invoke(prefs));
        return m;
    }

    private static Map<String, Object> choiceHandles(Object prefs) throws Throwable {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("wav_flac", xmeWavFlac.invoke(prefs));
        m.put("opus", xmeOpusChoice.invoke(prefs));
        m.put("mp3", xmeMp3Choice.invoke(prefs));
        m.put("vorbis", xmeVorbisChoice.invoke(prefs));
        m.put("sample_rate", xmeSampleRate.invoke(prefs));
        return m;
    }

    private static Map<String, Object> optionHandles(Object prefs) throws Throwable {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("option_1", xmeOpt1.invoke(prefs));
        m.put("option_2", xmeOpt2.invoke(prefs));
        m.put("option_3", xmeOpt3.invoke(prefs));
        m.put("option_4", xmeOpt4.invoke(prefs));
        return m;
    }

    // ---------- Capture ----------

    static Map<String, Object> capture(Object dialog) throws Throwable {
        ensureInit(dialog.getClass().getClassLoader());
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("export_states_format", FORMAT_VERSION);
        state.put("saved_with", "Export: Snapshots 1.0");
        state.put("saved_at", LocalDateTime.now().withNano(0).toString());

        Object prefs = cilGetPrefs.invoke(dialog);

        Map<String, Object> formats = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : formatHandles(prefs).entrySet()) {
            try {
                formats.put(e.getKey(), abGetBool.invoke(e.getValue()));
            } catch (Throwable ignored) {
            }
        }
        state.put("formats", formats);

        Map<String, Object> settings = new LinkedHashMap<>();
        try {
            Object bdModel = cilBitDepthField.get(dialog);
            Object bd = bdModel != null ? xobGetValue.invoke(bdModel) : null;
            if (bd instanceof Enum<?>) {
                settings.put("wav_bit_depth", ((Enum<?>) bd).name());
            }
        } catch (Throwable ignored) {
        }
        for (Map.Entry<String, Object> e : choiceHandles(prefs).entrySet()) {
            try {
                Object v = xobGetValue.invoke(e.getValue());
                settings.put(e.getKey(), v instanceof Enum<?> ? ((Enum<?>) v).name() : String.valueOf(v));
            } catch (Throwable ignored) {
            }
        }
        state.put("settings", settings);

        Map<String, Object> options = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : optionHandles(prefs).entrySet()) {
            try {
                options.put(e.getKey(), abGetBool.invoke(e.getValue()));
            } catch (Throwable ignored) {
            }
        }
        state.put("options", options);

        try {
            Object rangeObj = cilGetRange.invoke(dialog);
            if (rangeObj != null) {
                Map<String, Object> range = new LinkedHashMap<>();
                range.put("from_beats", ((Number) volGetFrom.invoke(rangeObj)).doubleValue());
                range.put("to_beats", ((Number) volGetTo.invoke(rangeObj)).doubleValue());
                state.put("range", range);
            }
        } catch (Throwable ignored) {
        }

        try {
            Object folder = xmeGetFolder.invoke(prefs);
            if (folder instanceof String) {
                state.put("destination_folder", folder);
            }
        } catch (Throwable ignored) {
        }

        state.put("tracks", captureTracks(dialog));

        // Optional bridges for sibling Export mods
        try {
            Object g = System.getProperties().get(CUE_GET);
            if (g instanceof Supplier<?>) {
                Object m = ((Supplier<?>) g).get();
                if (m instanceof Map<?, ?>) {
                    state.put("cue_sections", new LinkedHashMap<>((Map<?, ?>) m));
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Object g = System.getProperties().get(FX_GET);
            if (g instanceof Supplier<?>) {
                Object m = ((Supplier<?>) g).get();
                if (m instanceof Map<?, ?>) {
                    state.put("stem_fx", new LinkedHashMap<>((Map<?, ?>) m));
                }
            }
        } catch (Throwable ignored) {
        }

        return state;
    }

    private static List<Object> captureTracks(Object dialog) {
        List<Object> out = new ArrayList<>();
        try {
            Object sel = getTreeSelection(dialog);
            Object val = sel != null ? xobGetValue.invoke(sel) : null;
            if (!(val instanceof List<?>)) return out;
            for (Object row : (List<?>) val) {
                if (row == null || !emeClass.isInstance(row)) continue;
                Object item = emeItem.invoke(row);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("name", trackName(item));
                entry.put("path", trackPath(row));
                String id = trackUuid(item);
                if (id != null) entry.put("id", id);
                out.add(entry);
            }
        } catch (Throwable t) {
            Log.error("[export-snapshots] Failed capturing tracks", t);
        }
        return out;
    }

    // ---------- Apply ----------

    @SuppressWarnings("unchecked")
    static String apply(Object dialog, Map<String, Object> state, String snapshotName) throws Throwable {
        ensureInit(dialog.getClass().getClassLoader());
        List<String> notes = new ArrayList<>();
        Object prefs = cilGetPrefs.invoke(dialog);

        Object fmtObj = state.get("formats");
        if (fmtObj instanceof Map<?, ?>) {
            Map<?, ?> fMap = (Map<?, ?>) fmtObj;
            // Turn enabled formats ON before turning disabled formats OFF so Bitwig never rejects disabling the last format!
            Map<String, Object> handles = formatHandles(prefs);
            for (Map.Entry<String, Object> e : handles.entrySet()) {
                Object b = fMap.get(e.getKey());
                if (Boolean.TRUE.equals(b)) setBool(e.getValue(), true);
            }
            for (Map.Entry<String, Object> e : handles.entrySet()) {
                Object b = fMap.get(e.getKey());
                if (Boolean.FALSE.equals(b)) setBool(e.getValue(), false);
            }
        }

        Object setObj = state.get("settings");
        if (setObj instanceof Map<?, ?>) {
            Map<?, ?> sMap = (Map<?, ?>) setObj;
            // Apply WAV bit depth first (changing it refreshes the FLAC bit-depth dropdown)
            Object bdName = sMap.get("wav_bit_depth");
            if (bdName instanceof String) {
                try {
                    Object bdEnum = jnuValueOf.invoke(null, bdName);
                    Object bdModel = cilBitDepthField.get(dialog);
                    if (bdEnum != null && bdModel != null) {
                        xobSetValue.invoke(bdModel, bdEnum);
                    }
                } catch (Throwable ignored) {
                }
            }
            for (Map.Entry<String, Object> e : choiceHandles(prefs).entrySet()) {
                Object saved = sMap.get(e.getKey());
                if (saved instanceof String) {
                    setChoice(e.getValue(), (String) saved);
                }
            }
        }

        Object optObj = state.get("options");
        if (optObj instanceof Map<?, ?>) {
            Map<?, ?> oMap = (Map<?, ?>) optObj;
            for (Map.Entry<String, Object> e : optionHandles(prefs).entrySet()) {
                Object b = oMap.get(e.getKey());
                if (b instanceof Boolean) {
                    setBool(e.getValue(), (Boolean) b);
                }
            }
        }

        Object rangeObj = state.get("range");
        if (rangeObj instanceof Map<?, ?>) {
            Map<?, ?> rMap = (Map<?, ?>) rangeObj;
            Object from = rMap.get("from_beats");
            Object to = rMap.get("to_beats");
            if (from instanceof Number && to instanceof Number) {
                try {
                    Object vol = cilGetRange.invoke(dialog);
                    if (vol != null) {
                        volSetFrom.invoke(vol, ((Number) from).doubleValue());
                        volSetTo.invoke(vol, ((Number) to).doubleValue());
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        Object folderObj = state.get("destination_folder");
        if (folderObj instanceof String && !((String) folderObj).isEmpty()) {
            try {
                xmeSetFolder.invoke(prefs, folderObj);
            } catch (Throwable ignored) {
            }
        }

        Object tracksObj = state.get("tracks");
        if (tracksObj instanceof List<?>) {
            int missing = applyTracks(dialog, (List<?>) tracksObj);
            if (missing > 0) {
                notes.add(missing + (missing == 1 ? " track" : " tracks") + " not found");
            }
        }

        Object cueObj = state.get("cue_sections");
        if (cueObj instanceof Map<?, ?>) {
            Object setter = System.getProperties().get(CUE_SET);
            if (setter instanceof Consumer<?>) {
                Map<String, String> m = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : ((Map<?, ?>) cueObj).entrySet()) {
                    m.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                }
                try {
                    ((Consumer<Map<String, String>>) setter).accept(m);
                } catch (Throwable t) {
                    notes.add("Cue Sections not set");
                }
            } else {
                notes.add("Cue Sections not loaded");
            }
        }

        Object fxSetter = System.getProperties().get(FX_SET);
        if (fxSetter instanceof Consumer<?>) {
            Map<String, String> m = new LinkedHashMap<>();
            Object fxObj = state.get("stem_fx");
            if (fxObj instanceof Map<?, ?>) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) fxObj).entrySet()) {
                    m.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                }
            }
            try {
                ((Consumer<Map<String, String>>) fxSetter).accept(m);
            } catch (Throwable t) {
                notes.add("Bus FX not set");
            }
        } else if (state.get("stem_fx") instanceof Map<?, ?> && !((Map<?, ?>) state.get("stem_fx")).isEmpty()) {
            notes.add("Export: Stem FX not loaded");
        }

        String summary = "Loaded snapshot \"" + snapshotName + "\""
            + (notes.isEmpty() ? "" : " (" + String.join(", ", notes) + ")");
        Log.info("[export-snapshots] " + summary);
        return summary;
    }

    private static int applyTracks(Object dialog, List<?> savedTracks) {
        try {
            Object project = cilGetProject.invoke(dialog);
            Object rootGroup = project != null ? jtjRootGroup.invoke(project) : null;
            if (rootGroup == null) return 0;

            List<Object> allRows = new ArrayList<>();
            Object rootRow = emeRootCtor.newInstance(rootGroup);
            walkGroup(rootGroup, rootRow, allRows);

            Set<String> presentIds = new HashSet<>();
            for (Object row : allRows) {
                String id = trackUuid(emeItem.invoke(row));
                if (id != null) presentIds.add(id);
            }

            List<Object> picked = new ArrayList<>();
            int missing = 0;
            for (Object o : savedTracks) {
                if (!(o instanceof Map<?, ?>)) continue;
                Map<?, ?> t = (Map<?, ?>) o;
                String id = t.get("id") instanceof String ? (String) t.get("id") : null;
                String path = t.get("path") instanceof String ? (String) t.get("path") : null;
                Object match = null;
                for (Object row : allRows) {
                    Object item = emeItem.invoke(row);
                    boolean hit = (id != null && presentIds.contains(id))
                        ? id.equals(trackUuid(item))
                        : (path != null && path.equals(trackPath(row)));
                    if (hit) {
                        match = row;
                        break;
                    }
                }
                if (match == null) {
                    missing++;
                } else if (!picked.contains(match)) {
                    picked.add(match);
                }
            }
            if (!picked.isEmpty()) {
                Object sel = getTreeSelection(dialog);
                if (sel != null) {
                    xobSetValue.invoke(sel, picked);
                }
            }
            return missing;
        } catch (Throwable t) {
            Log.error("[export-snapshots] Failed applying track ticks", t);
            return 0;
        }
    }

    private static void walkGroup(Object group, Object parentRow, List<Object> out) throws Throwable {
        Object children = rnChildren.invoke(group);
        if (!(children instanceof List<?>)) return;
        for (Object child : (List<?>) children) {
            if (child == null || !kfeClass.isInstance(child)) continue;
            Object row = emeChildCtor.newInstance(parentRow, child);
            out.add(row);
            if (rnClass.isInstance(child)) {
                walkGroup(child, row, out);
            }
        }
    }

    private static Object getTreeSelection(Object dialog) throws Throwable {
        Object tree = cilTreeField.get(dialog);
        Object model = tree != null ? emkGetModel.invoke(tree) : null;
        return model != null ? emfGetSelection.invoke(model) : null;
    }

    private static void setBool(Object abHandle, boolean val) {
        try {
            if (((Boolean) abGetBool.invoke(abHandle)) != val) {
                abSetBool.invoke(abHandle, val);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setChoice(Object xobHandle, String savedName) {
        try {
            Object cur = xobGetValue.invoke(xobHandle);
            if (cur instanceof Enum<?>) {
                Class<?> enumCls = ((Enum<?>) cur).getDeclaringClass();
                for (Object c : enumCls.getEnumConstants()) {
                    if (((Enum<?>) c).name().equals(savedName)) {
                        if (c != cur) xobSetValue.invoke(xobHandle, c);
                        return;
                    }
                }
            } else if (cur instanceof String) {
                xobSetValue.invoke(xobHandle, savedName);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String trackName(Object item) {
        try {
            if (item != null && kfeClass.isInstance(item)) {
                Object track = kfeAsTrack.invoke(item);
                if (track != null) return String.valueOf(dmqName.invoke(track));
            }
        } catch (Throwable ignored) {
        }
        return String.valueOf(item);
    }

    private static String trackUuid(Object item) {
        try {
            if (item != null && cqClass.isInstance(item)) {
                Object u = cqUuid.invoke(item);
                return u instanceof UUID ? u.toString() : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String trackPath(Object row) {
        List<String> parts = new ArrayList<>();
        try {
            for (Object r = row; r != null; r = emeParent.invoke(r)) {
                if (emeParent.invoke(r) == null) break; // stop before root group
                parts.add(0, trackName(emeItem.invoke(r)));
            }
        } catch (Throwable ignored) {
        }
        return String.join("/", parts);
    }
}
