package exportpatterns;

import modloader.Log;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runtime hooks and tag-value resolver for "Export: Filename Patterns" on Bitwig Studio 6.1.0.
 *
 * Preserves full System.getProperties() bridges for optional sibling mods:
 *  - Export: Cue Sections ("io.github.badwor7h.export-cue-sections.cue-tokens" / "state.get")
 *  - Export: Stem FX      ("io.github.badwor7h.export-stem-fx.fx-token" / "active")
 */
public final class ExportPatternsHook {
    private static final String PROP_CUE_TOKENS = "io.github.badwor7h.export-cue-sections.cue-tokens";
    private static final String PROP_CUE_STATE_GET = "io.github.badwor7h.export-cue-sections.state.get";
    private static final String PROP_STEM_FX_TOKEN = "io.github.badwor7h.export-stem-fx.fx-token";
    private static final String PROP_STEM_FX_ACTIVE = "io.github.badwor7h.export-stem-fx.active";

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> cilClass;
    private static Class<?> dmqClass;
    private static Class<?> rnClass;
    private static Class<?> dxqClass;
    private static Class<?> czlClass;
    private static Class<?> jnuClass;
    private static Class<?> tfaClass;

    private static Method dsyCreateButton;
    private static Method dzhSetAction;
    private static Method duhSetTooltip;
    private static Method dvdAdd;

    private static Method cilGetProject;
    private static Method cilGetTickedTracks;
    private static Method cilGetPrefs;
    private static Method cilDefaultTrackPath;
    private static Field cilFromField;
    private static Field cilToField;
    private static Field cilBitDepthField;

    private static Method cqpSetFile;
    private static Method bfgGetBeat;
    private static Method bfgGetTimeSigWrapper;
    private static Method bfjGetTimeSig;
    private static Method bfuGetNum;
    private static Method bfuGetDen;

    private static Method xmeGetFormats;
    private static Method xmeGetSampleRate;
    private static Method lvkGetHz;
    private static Method czlGetExt;
    private static Method mzwGetValue;
    private static Method jnuGetId;

    private static Method dmqName;
    private static Method dmqIsMaster;
    private static Method dmqParent;
    private static Method rnParent;
    private static Method rnChildren;
    private static Method rnGroupTrack;
    private static Method rnIndexOf;

    private static Method jtjFolderName;
    private static Method jtjTitle;
    private static Method jtjTransport;
    private static Method mfyCues;
    private static Method oaoCount;
    private static Method oaoGet;

    private static Method dxqProjectDirObj;
    private static Method creGetFile;
    private static Method dxqTitle;
    private static Method dxqArtist;
    private static Method dxqAlbum;
    private static Method dxqWriter;
    private static Method dxqProducer;
    private static Method dxqGenre;

    private static Constructor<?> ctCtor;
    private static Method ctBeatToSeconds;
    private static Method eluCleanName;

    static volatile Object activeDialog;
    private static volatile List<?> activeBatch;

    private static Object cachedRangeDialog;
    private static double cachedFrom = Double.NaN;
    private static double cachedTo = Double.NaN;
    private static long cachedRangeAt;
    private static Map<String, String> cachedRangeValues = Collections.emptyMap();

    private static String cachedProjectDir;
    private static long cachedProjectAt;
    private static String cachedProjectFile;

    private ExportPatternsHook() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            cilClass = cl.loadClass("cIL");
            Class<?> dsyClass = cl.loadClass("dsY");
            Class<?> dzhClass = cl.loadClass("dzh");
            Class<?> duhClass = cl.loadClass("duh");
            Class<?> dvdClass = cl.loadClass("dVD");
            Class<?> cqpClass = cl.loadClass("com.bitwig.windowing_system.cqp");
            dmqClass = cl.loadClass("dmQ");
            rnClass = cl.loadClass("com.bitwig.flt.document.core.iface.RN");
            Class<?> kfeClass = cl.loadClass("com.bitwig.flt.document.core.iface.kfE");
            Class<?> jtjClass = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            dxqClass = cl.loadClass("com.bitwig.flt.document.core.master.DXq");
            Class<?> creClass = cl.loadClass("com.bitwig.flt.document.file.CRe");
            Class<?> xmeClass = cl.loadClass("com.bitwig.flt.prefs.XME");
            Class<?> lvkClass = cl.loadClass("com.bitwig.flt.prefs.lvk");
            czlClass = cl.loadClass("cZl");
            jnuClass = cl.loadClass("jnu");
            Class<?> mzwClass = cl.loadClass("Mzw");
            Class<?> bfgClass = cl.loadClass("bfg");
            Class<?> bfjClass = cl.loadClass("bfj");
            Class<?> bfuClass = cl.loadClass("bfu");
            Class<?> mfyClass = cl.loadClass("mfy");
            Class<?> oaoClass = cl.loadClass("oAO");
            tfaClass = cl.loadClass("tFa");
            Class<?> ctClass = cl.loadClass("ct");
            Class<?> eluClass = cl.loadClass("com.bitwig.base.io.ELu");

            dsyCreateButton = dsyClass.getDeclaredMethod("UMc", String.class);
            dsyCreateButton.setAccessible(true);
            dzhSetAction = dzhClass.getMethod("YLV", Runnable.class);
            duhSetTooltip = duhClass.getMethod("bRk", String.class);
            dvdAdd = dvdClass.getMethod("ATl", duhClass);

            cilGetProject = cilClass.getMethod("tQg");
            cilGetTickedTracks = cilClass.getDeclaredMethod("w2l");
            cilGetTickedTracks.setAccessible(true);
            cilGetPrefs = cilClass.getDeclaredMethod("bTk");
            cilGetPrefs.setAccessible(true);
            cilDefaultTrackPath = cilClass.getDeclaredMethod("v33", File.class, dmqClass, boolean.class);
            cilDefaultTrackPath.setAccessible(true);

            cilFromField = cilClass.getDeclaredField("cSc");
            cilFromField.setAccessible(true);
            cilToField = cilClass.getDeclaredField("ncc");
            cilToField.setAccessible(true);
            cilBitDepthField = cilClass.getDeclaredField("zeN");
            cilBitDepthField.setAccessible(true);

            cqpSetFile = cqpClass.getMethod("TUp", File.class);
            bfgGetBeat = bfgClass.getMethod("NMp");
            bfgGetTimeSigWrapper = bfgClass.getDeclaredMethod("Fxw");
            bfgGetTimeSigWrapper.setAccessible(true);
            bfjGetTimeSig = bfjClass.getMethod("v33");
            bfuGetNum = bfuClass.getMethod("v33", double.class);
            bfuGetDen = bfuClass.getMethod("TUp", double.class);

            xmeGetFormats = xmeClass.getMethod("tGW");
            xmeGetSampleRate = xmeClass.getMethod("SRI");
            lvkGetHz = lvkClass.getMethod("v33");
            czlGetExt = czlClass.getMethod("jaQ");
            mzwGetValue = mzwClass.getMethod("getValue");
            jnuGetId = jnuClass.getMethod("TUp");

            dmqName = dmqClass.getMethod("cb_");
            dmqIsMaster = dmqClass.getMethod("RJF");
            dmqParent = dmqClass.getMethod("xNb");
            rnParent = rnClass.getMethod("xNb");
            rnChildren = rnClass.getMethod("jDA");
            rnGroupTrack = rnClass.getMethod("DQP");
            rnIndexOf = rnClass.getMethod("TUp", kfeClass);

            jtjFolderName = jtjClass.getMethod("Jbj");
            jtjTitle = jtjClass.getMethod("vyF");
            jtjTransport = jtjClass.getMethod("Nh");
            mfyCues = mfyClass.getMethod("NYl");
            oaoCount = oaoClass.getMethod("UAA");
            oaoGet = oaoClass.getMethod("v33", int.class);

            dxqProjectDirObj = dxqClass.getMethod("XOR");
            creGetFile = creClass.getMethod("v33");
            dxqTitle = dxqClass.getMethod("sMY");
            dxqArtist = dxqClass.getMethod("SCN");
            dxqAlbum = dxqClass.getMethod("mNs");
            dxqWriter = dxqClass.getMethod("nsr");
            dxqProducer = dxqClass.getMethod("MvC");
            dxqGenre = dxqClass.getMethod("lfX");

            ctCtor = ctClass.getConstructor(jtjClass);
            ctBeatToSeconds = ctClass.getMethod("v33", double.class);
            eluCleanName = eluClass.getMethod("cPL", String.class);

            KeyResolver.init(cl);
            PatternDialog.ensureInit(cl);

            initialized = true;
            Log.info("[export-filename-patterns] Reflection bindings initialized");
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-filename-patterns] Reflection init failed", t);
            return false;
        }
    }

    // ---------- ASM Hook 1: dsY.YLV(dVD) ----------

    public static void onDialogBottomRow(Object dialog, Object row) {
        if (dialog == null || row == null) return;
        if (!ensureInit(dialog.getClass().getClassLoader())) return;
        if (!cilClass.isInstance(dialog)) return;
        try {
            Object btn = dsyCreateButton.invoke(dialog, "Filename\u2026");
            Runnable onClick = () -> {
                try {
                    PatternDialog.open(dialog, btn);
                } catch (Throwable t) {
                    Log.error("[export-filename-patterns] Failed opening Filename Patterns dialog", t);
                }
            };
            dzhSetAction.invoke(btn, onClick);
            try {
                duhSetTooltip.invoke(btn, "Choose how exported audio files are named.");
            } catch (Throwable ignored) {
            }
            dvdAdd.invoke(row, btn);
            Log.info("[export-filename-patterns] Added Filename... button to Export Audio");
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed adding Filename... button", t);
        }
    }

    // ---------- ASM Hook 2: cIL.v33(int) + cqp.TUp(File) ----------

    public static void noteExportClick(Object dialog) {
        activeDialog = dialog;
    }

    public static void saveDialogName(Object chooser, File suggested) {
        if (chooser == null) return;
        File use = suggested;
        try {
            if (ensureInit(chooser.getClass().getClassLoader())) {
                Object dialog = activeDialog;
                List<?> tracks = getTickedTracks(dialog);
                if (suggested != null && tracks != null && tracks.size() == 1 && dmqClass.isInstance(tracks.get(0))) {
                    Object track = tracks.get(0);
                    boolean master = isTopMaster(track);
                    String p = getPattern(master);
                    Object project = getProject(dialog);
                    String folderName = safeStr(() -> (String) jtjFolderName.invoke(project));
                    boolean useBitwigDefault = PatternEngine.isBitwigDefault(p, bitwigDefault(master))
                        && (!master || projectName(project).equals(folderName));
                    if (!useBitwigDefault) {
                        String old = suggested.getName();
                        int dot = old.lastIndexOf('.');
                        String rendered = renderFileName(p, dialog, track, 1, 1, suggested.getParentFile());
                        if (!rendered.isEmpty()) {
                            use = new File(suggested.getParentFile(), rendered + (dot > 0 ? old.substring(dot) : ""));
                        }
                    }
                    Log.info("[export-filename-patterns] Save dialog (" + (master ? "master" : "track")
                        + "): \"" + suggested.getName() + "\" -> \"" + use.getName() + "\"");
                }
            }
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed naming Save dialog file", t);
            use = suggested;
        }
        try {
            cqpSetFile.invoke(chooser, use);
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed invoking cqp.TUp(File)", t);
        }
    }

    // ---------- ASM Hook 3: cIL.v33(File, List, List) + cIL.v33(File, dmQ, boolean) ----------

    public static void noteBatch(Object dialog, List<?> tracks) {
        activeDialog = dialog;
        activeBatch = tracks;
    }

    public static String trackFileName(File chosenFolder, Object track, boolean several) {
        String bitwigPath;
        try {
            ClassLoader cl = track != null ? track.getClass().getClassLoader() : ExportPatternsHook.class.getClassLoader();
            ensureInit(cl);
            bitwigPath = (String) cilDefaultTrackPath.invoke(null, chosenFolder, track, several);
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed calling Bitwig default trackFileName", t);
            return chosenFolder != null ? chosenFolder.getPath() : "";
        }
        if (!several) return bitwigPath;
        try {
            String p = getPattern(false);
            if (PatternEngine.isBitwigDefault(p, PatternEngine.DEFAULT_TRACKS)) return bitwigPath;
            List<?> all = activeBatch;
            int index = all == null ? 1 : Math.max(1, all.indexOf(track) + 1);
            int total = all == null ? 1 : all.size();
            String rendered = renderFileName(p, activeDialog, track, index, total, chosenFolder);
            if (rendered.isEmpty()) return bitwigPath;
            String out = new File(chosenFolder, rendered).getPath();
            Log.info("[export-filename-patterns] Batch " + index + "/" + total + ": " + new File(bitwigPath).getName() + " -> " + rendered);
            return out;
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed naming batch track; using Bitwig default", t);
            return bitwigPath;
        }
    }

    // ---------- Pattern storage & defaults ----------

    static String bitwigDefault(boolean master) {
        return master ? PatternEngine.DEFAULT_MASTER : PatternEngine.DEFAULT_TRACKS;
    }

    static String shownDefault(boolean master) {
        String def = bitwigDefault(master);
        try {
            Object d = activeDialog;
            if (cueSectionsOn() && d != null && cueCount(getProject(d)) > 0) {
                def += PatternEngine.CUE_SUFFIX;
            }
        } catch (Throwable ignored) {
        }
        if (!master && stemFxOn() != null) {
            def += PatternEngine.FX_SUFFIX;
        }
        return def;
    }

    static String getPattern(boolean master) {
        String def = shownDefault(master);
        try {
            String saved = ExportPatternsConfig.getRaw(master, def);
            if (saved == null || saved.isBlank() || PatternEngine.isBitwigDefault(saved, def)) {
                return def;
            }
            return PatternEngine.normalize(saved);
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed reading pattern", t);
            return def;
        }
    }

    static void setPattern(boolean master, String pattern) {
        String baseDef = bitwigDefault(master);
        boolean isDef = pattern == null || pattern.isBlank() || PatternEngine.isBitwigDefault(pattern, baseDef);
        ExportPatternsConfig.saveRaw(master, isDef ? baseDef : PatternEngine.normalize(pattern.trim()));
        Log.info("[export-filename-patterns] Saved " + (master ? "master" : "tracks") + " pattern: " + getPattern(master));
    }

    // ---------- System.getProperties() bridges for sibling mods ----------

    static boolean cueSectionsInstalled() {
        try {
            return System.getProperties().get(PROP_CUE_TOKENS) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean stemFxInstalled() {
        try {
            return System.getProperties().get(PROP_STEM_FX_TOKEN) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static String stemFxOn() {
        try {
            Object s = System.getProperties().get(PROP_STEM_FX_ACTIVE);
            if (s instanceof Supplier<?>) {
                Object v = ((Supplier<?>) s).get();
                if (v instanceof String) return (String) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static Map<String, String> cueState() {
        try {
            Object s = System.getProperties().get(PROP_CUE_STATE_GET);
            if (s instanceof Supplier<?>) {
                Object v = ((Supplier<?>) s).get();
                if (v instanceof Map<?, ?>) return (Map<String, String>) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static boolean cueSectionsOn() {
        if (!cueSectionsInstalled()) return false;
        Map<String, String> m = cueState();
        return m != null && "true".equalsIgnoreCase(m.get("enabled"));
    }

    static String expandPreviewPlaceholders(String name) {
        String kind = stemFxOn();
        Matcher m = Pattern.compile("__fx\\{([^|}]*)\\|([^}]*)\\}__").matcher(name);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String rep = kind == null ? "" : m.group(1) + kind + m.group(2);
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        name = sb.toString();

        if (!name.contains(PatternEngine.CUE_TOKEN) && !name.contains(PatternEngine.CUE_NO_TOKEN)) {
            return name;
        }
        String cue = "Cue";
        Map<String, String> state = cueState();
        if (state != null) {
            for (Map.Entry<String, String> e : state.entrySet()) {
                if (e.getKey().startsWith("tick:") && "true".equalsIgnoreCase(e.getValue())) {
                    cue = e.getKey().substring(5);
                    break;
                }
            }
        }
        return name.replace(PatternEngine.CUE_NO_TOKEN, "01").replace(PatternEngine.CUE_TOKEN, cue);
    }

    // ---------- Tag value collection ----------

    static String renderFileName(String pattern, Object dialog, Object track, int index, int total, File folder) {
        Map<String, String> vals = collectValues(dialog, track, index, total);
        String name = PatternEngine.render(pattern, vals, ExportPatternsHook::cleanName);
        if (!PatternEngine.usesTag(pattern, "File Version #") || folder == null) {
            return name;
        }
        List<String> exts = getExtensions(dialog);
        for (int ver = 1; ver < 1000; ver++) {
            vals.put("File Version #", "v" + ver);
            name = PatternEngine.render(pattern, vals, ExportPatternsHook::cleanName);
            String plainFile = name.replaceAll("__fx\\{[^}]*\\}__", "");
            boolean exists = false;
            for (String ext : exts) {
                if (new File(folder, plainFile + ext).exists()) {
                    exists = true;
                    break;
                }
            }
            if (!exists) return name;
        }
        return name;
    }

    static Map<String, String> collectValues(Object dialog, Object track, int index, int total) {
        Map<String, String> v = new HashMap<>();
        LocalDateTime now = LocalDateTime.now();
        for (String[] row : PatternEngine.LEGACY_DATE_FORMATS) {
            for (int i = 1; i < row.length; i++) {
                v.put(row[i], PatternEngine.formatDateTime(row[i], now));
            }
        }
        putTimeValues(v, now);
        v.put("File #", PatternEngine.paddedNumber(index, total));
        v.put("Exported Tracks #", String.valueOf(total));
        v.put("File Version #", "v1");

        if (track != null) {
            v.put("Track Name", safeStr(() -> (String) dmqName.invoke(track)));
            v.put("Track Type", isTopMaster(track) ? "Master" : readTrackMember(track, "track_type"));
            v.put("Comment", readTrackMember(track, "comment"));
            try {
                Object parent = dmqParent.invoke(track);
                if (parent != null) {
                    int idxInGroup = (Integer) rnIndexOf.invoke(parent, track);
                    if (idxInGroup >= 0) {
                        v.put("Track #", PatternEngine.paddedNumber(idxInGroup + 1, 1));
                    }
                    List<String> groups = new ArrayList<>();
                    Object top = parent;
                    for (Object g = parent; g != null && groups.size() < 32; g = rnParent.invoke(g)) {
                        top = g;
                        if (rnParent.invoke(g) == null) break;
                        Object groupTrack = rnGroupTrack.invoke(g);
                        if (groupTrack != null) {
                            groups.add(safeStr(() -> (String) dmqName.invoke(groupTrack)));
                        }
                    }
                    if (!groups.isEmpty()) {
                        v.put("Group Name", groups.get(0));
                        v.put("Top Group Name", groups.get(groups.size() - 1));
                        Collections.reverse(groups);
                        v.put("Group Path", String.join(" - ", groups));
                    }
                    List<Object> flat = new ArrayList<>();
                    flattenGroup(top, flat, 0);
                    v.put("Total Tracks #", String.valueOf(flat.size()));
                    int pos = indexOfRef(flat, track);
                    if (pos >= 0) {
                        v.put("Track Position", PatternEngine.paddedNumber(pos + 1, flat.size()));
                    }
                    if (isGroupTrack(top, track, 0)) {
                        v.put("Track Type", "Group");
                    }
                }
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed reading track hierarchy", t);
            }
        }

        if (dialog != null) {
            Object project = getProject(dialog);
            v.put("Project Name", projectName(project));
            v.putAll(collectRangeValues(dialog, project));
            v.put("Length (s)", computeLengthSeconds(dialog, project));

            // Time Signature & Length (Bars)
            try {
                double from = getBeat(dialog, cilFromField);
                double to = getBeat(dialog, cilToField);
                Object fromWidget = cilFromField.get(dialog);
                Object bfj = fromWidget != null ? bfgGetTimeSigWrapper.invoke(fromWidget) : null;
                Object bfu = bfj != null ? bfjGetTimeSig.invoke(bfj) : null;
                int num = 4;
                int den = 4;
                if (bfu != null) {
                    int n = (Integer) bfuGetNum.invoke(bfu, from);
                    int d = (Integer) bfuGetDen.invoke(bfu, from);
                    if (n > 0 && d > 0) {
                        num = n;
                        den = d;
                        v.put("Time Signature", num + "-" + den);
                    }
                }
                double bars = Math.max(0.0, (to - from) / (num * 4.0 / den));
                v.put("Length (Bars)", PatternEngine.formatDecimal(bars));
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed reading time signature / bars", t);
            }

            // Project Info metadata
            try {
                if (project != null && dxqClass.isInstance(project)) {
                    putNonBlank(v, "Title", dxqTitle.invoke(project));
                    putNonBlank(v, "Artist", dxqArtist.invoke(project));
                    putNonBlank(v, "Album", dxqAlbum.invoke(project));
                    putNonBlank(v, "Writer", dxqWriter.invoke(project));
                    putNonBlank(v, "Producer", dxqProducer.invoke(project));
                    putNonBlank(v, "Genre", dxqGenre.invoke(project));
                }
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed reading project metadata", t);
            }

            // Sample Rate
            try {
                Object prefs = cilGetPrefs.invoke(dialog);
                Object srEnum = prefs != null ? xmeGetSampleRate.invoke(prefs) : null;
                if (srEnum != null) {
                    int hz = (Integer) lvkGetHz.invoke(srEnum);
                    v.put("Sample Rate", PatternEngine.formatSampleRate(hz));
                }
            } catch (Throwable ignored) {
            }

            // Bit Depth
            try {
                Object bdModel = cilBitDepthField.get(dialog);
                Object bdEnum = bdModel != null ? mzwGetValue.invoke(bdModel) : null;
                if (bdEnum != null && jnuClass.isInstance(bdEnum)) {
                    v.put("Bit Depth", PatternEngine.formatBitDepth((String) jnuGetId.invoke(bdEnum)));
                }
            } catch (Throwable ignored) {
            }

            if (cueSectionsOn() && cueCount(project) > 0) {
                v.put("Cue Name", PatternEngine.CUE_TOKEN);
                v.put("Cue #", PatternEngine.CUE_NO_TOKEN);
            }
        }

        if (stemFxInstalled()) {
            v.put(PatternEngine.FX_TAG, PatternEngine.FX_TOKEN);
        }
        return v;
    }

    static void putTimeValues(Map<String, String> v, LocalDateTime now) {
        v.put("Year", String.valueOf(now.getYear()));
        v.put("Month", String.format(Locale.ROOT, "%02d", now.getMonthValue()));
        v.put("Month Name", now.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        v.put("Day", String.format(Locale.ROOT, "%02d", now.getDayOfMonth()));
        v.put("Weekday", now.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        v.put("Hour", String.format(Locale.ROOT, "%02d", now.getHour()));
        v.put("Minute", String.format(Locale.ROOT, "%02d", now.getMinute()));
        v.put("Second", String.format(Locale.ROOT, "%02d", now.getSecond()));
    }

    private static synchronized Map<String, String> collectRangeValues(Object dialog, Object project) {
        double from = getBeat(dialog, cilFromField);
        double to = getBeat(dialog, cilToField);
        long now = System.currentTimeMillis();
        if (dialog == cachedRangeDialog && from == cachedFrom && to == cachedTo && (now - cachedRangeAt) < 2000L) {
            return cachedRangeValues;
        }
        Map<String, String> v = new HashMap<>();
        v.put("BPM", computeBpm(project, from, to));
        try {
            if (project != null) {
                double end = Math.max(from, to - 1e-3);
                Object[] ka = KeyResolver.keyAt(project, from);
                Object[] kz = KeyResolver.keyAt(project, end);
                if (ka != null) {
                    String kStart = PatternEngine.formatKeyShort((Integer) ka[0], (String) ka[1]);
                    String cStart = PatternEngine.formatCamelot((Integer) ka[0], (String) ka[2]);
                    String kEnd = kz == null ? kStart : PatternEngine.formatKeyShort((Integer) kz[0], (String) kz[1]);
                    String cEnd = kz == null ? cStart : PatternEngine.formatCamelot((Integer) kz[0], (String) kz[2]);
                    v.put("Key", kStart.equals(kEnd) ? kStart : kStart + "-" + kEnd);
                    if (cStart.equals(cEnd) || cEnd.isEmpty()) {
                        v.put("Camelot", cStart);
                    } else if (cStart.isEmpty()) {
                        v.put("Camelot", cEnd);
                    } else {
                        v.put("Camelot", cStart + "-" + cEnd);
                    }
                }
            }
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed reading Key/Camelot", t);
        }
        cachedRangeDialog = dialog;
        cachedFrom = from;
        cachedTo = to;
        cachedRangeAt = now;
        cachedRangeValues = v;
        return v;
    }

    private static String computeBpm(Object project, double from, double to) {
        if (project == null) return "";
        try {
            Object tempoMap = ctCtor.newInstance(project);
            double step = Math.max(0.25, (to - from) / 20000.0);
            double d = 1.0 / 64.0;
            double lo = Double.MAX_VALUE;
            double hi = 0.0;
            double loAt = 0.0;
            double hiAt = 0.0;
            int count = 0;
            for (double b = from; b <= to || count == 0; b += step, count++) {
                double t0 = ((Number) ctBeatToSeconds.invoke(tempoMap, b)).doubleValue();
                double t1 = ((Number) ctBeatToSeconds.invoke(tempoMap, b + d)).doubleValue();
                double spb = (t1 - t0) / d;
                if (spb <= 0.0) continue;
                double bpm = Math.round((60.0 / spb) * 10.0) / 10.0;
                if (bpm < lo) { lo = bpm; loAt = b; }
                if (bpm > hi) { hi = bpm; hiAt = b; }
                if (b > to) break;
            }
            if (hi <= 0.0) return "";
            String sLo = PatternEngine.formatDecimal(lo);
            String sHi = PatternEngine.formatDecimal(hi);
            return (sLo.equals(sHi) ? sLo : (hiAt < loAt ? sHi + "-" + sLo : sLo + "-" + sHi)) + " BPM";
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] Failed computing BPM", t);
            return "";
        }
    }

    private static String computeLengthSeconds(Object dialog, Object project) {
        if (dialog == null || project == null) return "";
        try {
            double from = getBeat(dialog, cilFromField);
            double to = getBeat(dialog, cilToField);
            Object tempoMap = ctCtor.newInstance(project);
            double t0 = ((Number) ctBeatToSeconds.invoke(tempoMap, from)).doubleValue();
            double t1 = ((Number) ctBeatToSeconds.invoke(tempoMap, to)).doubleValue();
            return PatternEngine.formatLengthSeconds(t1 - t0);
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ---------- Helpers ----------

    static Object getProject(Object dialog) {
        if (dialog == null) return null;
        try {
            return cilGetProject.invoke(dialog);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static List<?> getTickedTracks(Object dialog) {
        if (dialog == null) return Collections.emptyList();
        try {
            Object res = cilGetTickedTracks.invoke(dialog);
            return res instanceof List<?> ? (List<?>) res : Collections.emptyList();
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    static List<String> getExtensions(Object dialog) {
        List<String> out = new ArrayList<>();
        if (dialog == null) return out;
        try {
            Object prefs = cilGetPrefs.invoke(dialog);
            Object list = prefs != null ? xmeGetFormats.invoke(prefs) : null;
            if (list instanceof List<?>) {
                for (Object f : (List<?>) list) {
                    if (czlClass.isInstance(f)) {
                        out.add("." + czlGetExt.invoke(f));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    static boolean isTopMaster(Object track) {
        if (track == null || !dmqClass.isInstance(track)) return false;
        try {
            boolean isMaster = (Boolean) dmqIsMaster.invoke(track);
            if (!isMaster) return false;
            Object parent = dmqParent.invoke(track);
            return parent != null && rnParent.invoke(parent) == null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static int cueCount(Object project) {
        if (project == null) return 0;
        try {
            Object transport = jtjTransport.invoke(project);
            Object cueList = transport != null ? mfyCues.invoke(transport) : null;
            if (cueList == null) return 0;
            int total = (Integer) oaoCount.invoke(cueList);
            int cues = 0;
            for (int i = 0; i < total; i++) {
                Object item = oaoGet.invoke(cueList, i);
                if (item != null && tfaClass.isInstance(item)) cues++;
            }
            return cues;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    static String projectName(Object project) {
        if (project == null) return "Project";
        String fallback = safeStr(() -> (String) jtjFolderName.invoke(project));
        if (fallback.isEmpty()) fallback = safeStr(() -> (String) jtjTitle.invoke(project));

        String fromFile = null;
        try {
            if (dxqClass.isInstance(project)) {
                Object dirObj = dxqProjectDirObj.invoke(project);
                File folder = dirObj != null ? (File) creGetFile.invoke(dirObj) : null;
                if (folder != null) {
                    String key = folder.getAbsolutePath();
                    long now = System.currentTimeMillis();
                    synchronized (ExportPatternsHook.class) {
                        if (key.equals(cachedProjectDir) && (now - cachedProjectAt) < 2000L) {
                            fromFile = cachedProjectFile;
                        } else {
                            File[] files = folder.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".bwproject"));
                            File newest = null;
                            if (files != null) {
                                for (File f : files) {
                                    if (newest == null || f.lastModified() > newest.lastModified()) newest = f;
                                }
                            }
                            if (newest != null) {
                                String fn = newest.getName();
                                fromFile = fn.substring(0, fn.length() - ".bwproject".length());
                            }
                            cachedProjectDir = key;
                            cachedProjectAt = now;
                            cachedProjectFile = fromFile;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (fromFile != null && !fromFile.isBlank()) return fromFile;
        return fallback.isEmpty() ? "Project" : fallback;
    }

    static String cleanName(String s) {
        String out = s;
        try {
            if (eluCleanName != null && s != null) {
                out = (String) eluCleanName.invoke(null, s);
            }
        } catch (Throwable ignored) {
        }
        return PatternEngine.basicClean(out);
    }

    private static double getBeat(Object dialog, Field f) {
        try {
            Object widget = f.get(dialog);
            if (widget != null) {
                return ((Number) bfgGetBeat.invoke(widget)).doubleValue();
            }
        } catch (Throwable ignored) {
        }
        return 0.0;
    }

    private static void flattenGroup(Object group, List<Object> out, int depth) throws Throwable {
        if (group == null || depth > 32) return;
        Object children = rnChildren.invoke(group);
        if (!(children instanceof List<?>)) return;
        for (Object child : (List<?>) children) {
            if (rnClass.isInstance(child)) {
                out.add(rnGroupTrack.invoke(child));
                flattenGroup(child, out, depth + 1);
            } else {
                out.add(child);
            }
        }
    }

    private static boolean isGroupTrack(Object group, Object track, int depth) throws Throwable {
        if (group == null || depth > 32) return false;
        Object children = rnChildren.invoke(group);
        if (!(children instanceof List<?>)) return false;
        for (Object child : (List<?>) children) {
            if (rnClass.isInstance(child)) {
                if (rnGroupTrack.invoke(child) == track || isGroupTrack(child, track, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int indexOfRef(List<Object> list, Object ref) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == ref) return i;
        }
        return -1;
    }

    private static String readTrackMember(Object track, String wantedMember) {
        try {
            for (Method m : track.getClass().getMethods()) {
                if (m.getParameterCount() != 0) continue;
                if (!m.getReturnType().getName().startsWith("com.bitwig.ramona.core.")) continue;
                Object handle;
                try {
                    handle = m.invoke(track);
                } catch (Throwable ignored) {
                    continue;
                }
                if (handle == null) continue;
                String s = String.valueOf(handle);
                int at = s.indexOf("member_name=");
                if (at < 0) continue;
                int comma = s.indexOf(',', at);
                String name = s.substring(at + 12, comma < 0 ? s.length() : comma);
                if (!wantedMember.equals(name)) continue;
                int valIdx = s.indexOf(",value=");
                if (valIdx < 0) return "";
                String val = s.substring(valIdx + 7, s.endsWith("]") ? s.length() - 1 : s.length()).trim();
                return "track_type".equals(wantedMember) ? PatternEngine.formatTrackType(val) : val;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static void putNonBlank(Map<String, String> v, String key, Object val) {
        if (val != null) {
            String s = val.toString().trim();
            if (!s.isEmpty()) v.put(key, s);
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Throwable;
    }

    private static String safeStr(ThrowingSupplier<String> s) {
        try {
            String v = s.get();
            return v == null ? "" : v;
        } catch (Throwable ignored) {
            return "";
        }
    }
}
