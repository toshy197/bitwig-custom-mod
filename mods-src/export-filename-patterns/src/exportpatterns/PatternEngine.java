package exportpatterns;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure pattern parser, tag catalog, modifier processor, and filename renderer.
 * Has zero Bitwig dependencies so it is deterministic and trivial to test.
 */
final class PatternEngine {
    static final String CUE_CATEGORY = "Cue Sections";
    static final String FX_CATEGORY = "Bus FX";
    static final String DATE_TIME_CATEGORY = "Date & Time";
    static final String FX_TAG = "Stem Version";

    static final String CUE_TOKEN = "__cue__";
    static final String CUE_NO_TOKEN = "__cueno__";
    static final String FX_TOKEN = "__fx__";

    static final String DEFAULT_TRACKS = "[Track Name]";
    static final String DEFAULT_MASTER = "[Project Name] [Year]-[Month]-[Day] [Hour][Minute]";
    static final String DEFAULT_MASTER_LEGACY = "[Project Name] [yyyy-MM-dd] [HHmm]";
    static final String CUE_SUFFIX = " - [Cue Name]";
    static final String FX_SUFFIX = " ([" + FX_TAG + "])";

    static final String[][] LEGACY_DATE_FORMATS = {
        {"Dashes", "yyyy-MM-dd", "dd-MM-yyyy", "MM-dd-yyyy", "yy-MM-dd", "dd-MM-yy", "HH-mm", "HH-mm-ss"},
        {"Dots", "yyyy.MM.dd", "dd.MM.yyyy", "MM.dd.yyyy", "yy.MM.dd", "dd.MM.yy", "HH.mm", "HH.mm.ss"},
        {"Underscores", "yyyy_MM_dd", "dd_MM_yyyy", "MM_dd_yyyy", "yy_MM_dd", "dd_MM_yy", "HH_mm", "HH_mm_ss"},
        {"None", "yyyyMMdd", "ddMMyyyy", "MMddyyyy", "yyMMdd", "ddMMyy", "HHmm", "HHmmss"},
    };

    static final Map<String, String> TAG_DESCRIPTIONS = new LinkedHashMap<>();
    static {
        // Project
        TAG_DESCRIPTIONS.put("Project Name", "The project's filename (without .bwproject).");
        TAG_DESCRIPTIONS.put("BPM", "Tempo over the export range (e.g. 128 BPM, or 120-128 BPM if automated).");
        TAG_DESCRIPTIONS.put("Key", "Project key over the export range (start-end if key changes).");
        TAG_DESCRIPTIONS.put("Camelot", "Camelot wheel key code (e.g. 8B, 5A).");
        TAG_DESCRIPTIONS.put("Time Signature", "Time signature at the start of the export range (e.g. 4-4).");
        TAG_DESCRIPTIONS.put("Length (s)", "Export range duration in seconds/minutes (e.g. 32s, 3m05s).");
        TAG_DESCRIPTIONS.put("Length (Bars)", "Export range length in bars at the starting time signature.");
        TAG_DESCRIPTIONS.put("Total Tracks #", "Total number of tracks in the project (groups included, master excluded).");

        // Project Info
        TAG_DESCRIPTIONS.put("Artist", "Artist from Project Info.");
        TAG_DESCRIPTIONS.put("Title", "Title from Project Info.");
        TAG_DESCRIPTIONS.put("Album", "Album from Project Info.");
        TAG_DESCRIPTIONS.put("Genre", "Genre from Project Info.");
        TAG_DESCRIPTIONS.put("Producer", "Producer from Project Info.");
        TAG_DESCRIPTIONS.put("Writer", "Writer from Project Info.");

        // Track
        TAG_DESCRIPTIONS.put("Track Name", "Exported track's name.");
        TAG_DESCRIPTIONS.put("Track #", "Track's 1-based index inside its parent group (01, 02...).");
        TAG_DESCRIPTIONS.put("Track Position", "Track's 1-based position across the full track list.");
        TAG_DESCRIPTIONS.put("Track Type", "Track type: Audio, Instrument, Hybrid, Group, FX, or Master.");
        TAG_DESCRIPTIONS.put("Comment", "Track comment from the Inspector.");
        TAG_DESCRIPTIONS.put("Group Name", "Immediate parent group name (empty outside a group).");
        TAG_DESCRIPTIONS.put("Group Path", "All ancestor groups from outermost to innermost (e.g. Drums - Kicks).");
        TAG_DESCRIPTIONS.put("Top Group Name", "Outermost group name (empty outside a group).");

        // Export
        TAG_DESCRIPTIONS.put("File #", "1-based index of this file in the current export batch.");
        TAG_DESCRIPTIONS.put("Exported Tracks #", "Number of tracks selected for export.");
        TAG_DESCRIPTIONS.put("File Version #", "Auto-incrementing v1, v2, v3... avoiding existing files in the target folder.");
        TAG_DESCRIPTIONS.put("Sample Rate", "Selected export sample rate (44.1 kHz / 48 kHz; empty for Project rate).");
        TAG_DESCRIPTIONS.put("Bit Depth", "WAV bit depth (16-bit, 24-bit, 32-bit).");

        // Date & Time
        TAG_DESCRIPTIONS.put("Year", "4-digit year.");
        TAG_DESCRIPTIONS.put("Month", "2-digit month (01-12).");
        TAG_DESCRIPTIONS.put("Month Name", "Full English month name.");
        TAG_DESCRIPTIONS.put("Day", "2-digit day of month (01-31).");
        TAG_DESCRIPTIONS.put("Weekday", "Full English weekday name.");
        TAG_DESCRIPTIONS.put("Hour", "2-digit hour (24h).");
        TAG_DESCRIPTIONS.put("Minute", "2-digit minute.");
        TAG_DESCRIPTIONS.put("Second", "2-digit second.");

        for (String[] row : LEGACY_DATE_FORMATS) {
            for (int i = 1; i < row.length; i++) {
                String fmt = row[i];
                TAG_DESCRIPTIONS.put(fmt, fmt.startsWith("HH") ? "Formatted time (" + fmt + ")." : "Formatted date (" + fmt + ").");
            }
        }

        // Optional sibling mod tags
        TAG_DESCRIPTIONS.put("Cue Name", "Cue marker section name (filled by Export: Cue Sections).");
        TAG_DESCRIPTIONS.put("Cue #", "Cue section index (filled by Export: Cue Sections).");
        TAG_DESCRIPTIONS.put(FX_TAG, "Stem FX version: Dry, Group FX, Return FX, or Master FX (Export: Stem FX).");
    }

    static final Map<String, String> ALIASES = new LinkedHashMap<>();
    static {
        ALIASES.put("Project", "Project Name");
        ALIASES.put("Track", "Track Name");
        ALIASES.put("Group", "Group Name");
        ALIASES.put("Top Group", "Top Group Name");
        ALIASES.put("#", "File #");
        ALIASES.put("Version", "File Version #");
        ALIASES.put("File Version", "File Version #");
        ALIASES.put("Total", "Exported Tracks #");
        ALIASES.put("Exported Tracks", "Exported Tracks #");
        ALIASES.put("Total Tracks", "Total Tracks #");
        ALIASES.put("Length", "Length (s)");
        ALIASES.put("Bars", "Length (Bars)");
        ALIASES.put("Cue", "Cue Name");
        ALIASES.put("Date", "yyyy-MM-dd");
        ALIASES.put("Time", "HHmm");
    }

    static final String[][] CATEGORIES = {
        {"Project", "Project Name", "BPM", "Key", "Camelot", "Time Signature", "Length (s)", "Length (Bars)", "Total Tracks #"},
        {"Project Info", "Artist", "Title", "Album", "Genre", "Producer", "Writer"},
        {"Track", "Track Name", "Track Type", "Comment", "Track #", "Track Position", "Group Name", "Group Path", "Top Group Name"},
        {"Export", "File #", "Exported Tracks #", "File Version #", "Sample Rate", "Bit Depth"},
        {DATE_TIME_CATEGORY, "Year", "Month", "Month Name", "Day", "Weekday", "Hour", "Minute", "Second"},
        {CUE_CATEGORY, "Cue Name", "Cue #"},
        {FX_CATEGORY, FX_TAG},
    };

    static final Map<String, int[]> CATEGORY_RGB = new LinkedHashMap<>();
    static {
        CATEGORY_RGB.put("Project", new int[]{0x33, 0xBA, 0xFF});
        CATEGORY_RGB.put("Project Info", new int[]{161, 139, 205});
        CATEGORY_RGB.put("Track", new int[]{96, 181, 190});
        CATEGORY_RGB.put("Export", new int[]{150, 190, 102});
        CATEGORY_RGB.put(DATE_TIME_CATEGORY, new int[]{211, 186, 114});
        CATEGORY_RGB.put(CUE_CATEGORY, new int[]{208, 122, 139});
        CATEGORY_RGB.put(FX_CATEGORY, new int[]{196, 146, 104});
    }

    static final Set<String> TRACKS_ONLY = Set.of(
        "Track Name", "Track Type", "Comment", "Track #", "Track Position",
        "Group Name", "Group Path", "Top Group Name", "File #", "Exported Tracks #", FX_TAG
    );

    private static final Pattern TAG_REGEX = Pattern.compile("\\[([^\\[\\]\\n]{1,60})\\]");
    private static final String[] NOTE_NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
    private static final int[] CAMELOT_MAJOR = {8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1};
    private static final int[] CAMELOT_MINOR = {5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10};

    private PatternEngine() {
    }

    static final class Part {
        final String text;
        final boolean isTag;
        final String mods;

        Part(String text, boolean isTag, String mods) {
            this.text = text;
            this.isTag = isTag;
            this.mods = mods == null ? "" : mods;
        }
    }

    static String canonicalTag(String raw) {
        if (raw == null) return null;
        String name = raw.trim();
        int colon = name.indexOf(':');
        if (colon > 0) name = name.substring(0, colon).trim();
        for (String key : TAG_DESCRIPTIONS.keySet()) {
            if (key.equalsIgnoreCase(name)) return key;
        }
        for (Map.Entry<String, String> entry : ALIASES.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
        }
        return null;
    }

    static String parseModifiers(String spec) {
        if (spec == null || spec.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String token : spec.split(":")) {
            String k = token.trim().toLowerCase(Locale.ROOT);
            if (k.isEmpty()) continue;
            if (!(k.equals("upper") || k.equals("lower") || k.equals("title")
                    || k.equals("nospace") || k.equals("_") || k.equals("-")
                    || k.matches("\\d{1,3}"))) {
                return null;
            }
            sb.append(':').append(k);
        }
        return sb.toString();
    }

    static String applyModifiers(String value, String mods) {
        if (value == null || value.isEmpty() || mods == null || mods.isEmpty()) {
            return value == null ? "" : value;
        }
        String v = value;
        for (String k : mods.substring(1).split(":")) {
            if ("upper".equals(k)) {
                v = v.toUpperCase(Locale.ROOT);
            } else if ("lower".equals(k)) {
                v = v.toLowerCase(Locale.ROOT);
            } else if ("title".equals(k)) {
                StringBuilder b = new StringBuilder(v.length());
                boolean start = true;
                for (int i = 0; i < v.length(); i++) {
                    char c = v.charAt(i);
                    b.append(start ? Character.toUpperCase(c) : Character.toLowerCase(c));
                    start = !Character.isLetterOrDigit(c);
                }
                v = b.toString();
            } else if ("nospace".equals(k)) {
                v = v.replace(" ", "");
            } else if ("_".equals(k)) {
                v = v.replace(' ', '_');
            } else if ("-".equals(k)) {
                v = v.replace(' ', '-');
            } else {
                int maxLen = Integer.parseInt(k);
                if (maxLen > 0 && v.length() > maxLen) {
                    v = v.substring(0, maxLen).trim();
                }
            }
        }
        return v;
    }

    static List<Part> parse(String pattern) {
        if (pattern == null || pattern.isEmpty()) return Collections.emptyList();
        List<Part> parts = new ArrayList<>();
        Matcher m = TAG_REGEX.matcher(pattern);
        int cursor = 0;
        while (m.find()) {
            String inner = m.group(1);
            int colon = inner.indexOf(':');
            String tag = canonicalTag(colon > 0 ? inner.substring(0, colon) : inner);
            String mods = colon > 0 ? parseModifiers(inner.substring(colon + 1)) : "";
            if (tag == null || mods == null) continue;
            if (m.start() > cursor) {
                parts.add(new Part(pattern.substring(cursor, m.start()), false, ""));
            }
            parts.add(new Part(tag, true, mods));
            cursor = m.end();
        }
        if (cursor < pattern.length()) {
            parts.add(new Part(pattern.substring(cursor), false, ""));
        }
        return parts;
    }

    static String normalize(String pattern) {
        if (pattern == null) return "";
        StringBuilder sb = new StringBuilder(pattern.length());
        for (Part p : parse(pattern)) {
            if (p.isTag) {
                sb.append('[').append(p.text).append(p.mods).append(']');
            } else {
                sb.append(p.text);
            }
        }
        return sb.toString();
    }

    static boolean isBitwigDefault(String pattern, String defaultPattern) {
        if (pattern == null || pattern.isBlank()) return true;
        String n = normalize(pattern.trim());
        if (n.endsWith(FX_SUFFIX)) n = n.substring(0, n.length() - FX_SUFFIX.length()).trim();
        if (n.endsWith(CUE_SUFFIX)) n = n.substring(0, n.length() - CUE_SUFFIX.length()).trim();
        return n.equalsIgnoreCase(defaultPattern)
            || (DEFAULT_MASTER.equals(defaultPattern) && n.equalsIgnoreCase(DEFAULT_MASTER_LEGACY));
    }

    static boolean usesTag(String pattern, String tagName) {
        for (Part p : parse(pattern)) {
            if (p.isTag && tagName.equals(p.text)) return true;
        }
        return false;
    }

    static String render(String pattern, Map<String, String> values, UnaryOperator<String> cleaner) {
        List<Part> parts = parse(pattern);
        int n = parts.size();
        if (n == 0) return "";

        String[] out = new String[n];
        boolean[] empty = new boolean[n];
        for (int i = 0; i < n; i++) {
            Part p = parts.get(i);
            if (p.isTag) {
                String raw = values.get(p.text);
                String val = raw == null ? "" : applyModifiers(cleaner.apply(raw.replace('\n', ' ').trim()), p.mods);
                out[i] = val;
                empty[i] = val.isEmpty();
            } else {
                out[i] = p.text.replace('\n', ' ');
            }
        }

        // Preserve [Stem Version] placeholder together with its surrounding separator for Export: Stem FX
        int fxIdx = -1;
        for (int i = 0; i < n; i++) {
            if (parts.get(i).isTag && FX_TAG.equals(parts.get(i).text) && !out[i].isEmpty()) {
                if (fxIdx < 0) fxIdx = i;
                out[i] = "";
                empty[i] = true;
            }
        }
        String fxBefore = "";
        String fxAfter = "";

        for (int i = 0; i < n; i++) {
            if (!parts.get(i).isTag || !empty[i]) continue;
            int prev = i - 1;
            int next = i + 1;

            if (prev >= 0 && next < n
                    && !parts.get(prev).isTag && !parts.get(next).isTag
                    && !hasAlphaNum(out[prev]) && !hasAlphaNum(out[next])
                    && isBracketPair(out[prev], out[next])) {
                if (i == fxIdx) {
                    fxBefore = out[prev];
                    fxAfter = out[next];
                }
                out[prev] = "";
                out[next] = "";
                continue;
            }

            boolean contentBefore = false;
            for (int j = i - 1; j >= 0; j--) {
                if (!out[j].isEmpty() && (parts.get(j).isTag || hasAlphaNum(out[j]))) {
                    contentBefore = true;
                    break;
                }
            }
            if (contentBefore && prev >= 0 && !parts.get(prev).isTag && !hasAlphaNum(out[prev])) {
                if (i == fxIdx) fxBefore = out[prev];
                out[prev] = "";
            } else if (next < n && !parts.get(next).isTag && !hasAlphaNum(out[next])) {
                if (i == fxIdx) fxAfter = out[next];
                out[next] = "";
            }
        }

        if (fxIdx >= 0) out[fxIdx] = "\uE002";

        StringBuilder sb = new StringBuilder();
        for (String s : out) sb.append(s);
        String name = cleaner.apply(sb.toString());

        // Protect cue placeholders while trimming dangling punctuation
        name = name.replace(CUE_TOKEN, "\uE000").replace(CUE_NO_TOKEN, "\uE001");
        name = name.replaceAll("\\s{2,}", " ").trim();
        name = name.replaceAll("^[\\s\\-_.,;:\u2013\u2014]+", "")
                   .replaceAll("[\\s\\-_,;:\u2013\u2014]+$", "");
        if (fxIdx >= 0) {
            String safeBefore = fxBefore.replace("|", "").replace("}", "");
            String safeAfter = fxAfter.replace("}", "");
            name = name.replace("\uE002", "__fx{" + safeBefore + "|" + safeAfter + "}__");
        }
        return name.replace("\uE000", CUE_TOKEN).replace("\uE001", CUE_NO_TOKEN);
    }

    private static boolean isBracketPair(String before, String after) {
        String b = before.stripTrailing();
        String a = after.stripLeading();
        if (b.isEmpty() || a.isEmpty()) return false;
        int openIdx = "([{".indexOf(b.charAt(b.length() - 1));
        return openIdx >= 0 && a.charAt(0) == ")]}".charAt(openIdx);
    }

    private static boolean hasAlphaNum(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) return true;
        }
        return false;
    }

    static String basicClean(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append("/\\:*?\"<>|".indexOf(c) >= 0 || c < 32 ? '_' : c);
        }
        return sb.toString();
    }

    static String paddedNumber(int n, int total) {
        int width = Math.max(2, String.valueOf(Math.max(total, n)).length());
        return String.format(Locale.ROOT, "%0" + width + "d", n);
    }

    static String formatDecimal(double value) {
        double rounded = Math.round(value * 100.0) / 100.0;
        if (Math.abs(rounded - Math.rint(rounded)) < 0.005) {
            return String.valueOf((long) Math.rint(rounded));
        }
        String s = String.format(Locale.ROOT, "%.2f", rounded);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    static String formatLengthSeconds(double seconds) {
        if (!(seconds > 0)) return "0s";
        long s = Math.round(seconds);
        if (s < 60) return s + "s";
        if (s < 3600) return String.format(Locale.ROOT, "%dm%02ds", s / 60, s % 60);
        return String.format(Locale.ROOT, "%dh%02dm%02ds", s / 3600, (s % 3600) / 60, s % 60);
    }

    static String formatSampleRate(int hz) {
        if (hz <= 0) return "";
        if (hz % 1000 == 0) return (hz / 1000) + " kHz";
        String s = String.format(Locale.ROOT, "%.1f", hz / 1000.0);
        return s.replaceAll("\\.0$", "") + " kHz";
    }

    static String formatBitDepth(String id) {
        if (id == null) return "";
        String k = id.toLowerCase(Locale.ROOT);
        if ("int16".equals(k)) return "16-bit";
        if ("int24".equals(k)) return "24-bit";
        if ("float32".equals(k)) return "32-bit";
        return id;
    }

    static String formatTrackType(String id) {
        if (id == null) return "";
        String k = id.trim().toLowerCase(Locale.ROOT)
            .replace("_track", "")
            .replace("track", "")
            .replace('_', ' ')
            .trim();
        switch (k) {
            case "audio": return "Audio";
            case "instrument":
            case "note":
            case "midi": return "Instrument";
            case "hybrid": return "Hybrid";
            case "group": return "Group";
            case "effect":
            case "fx":
            case "return": return "FX";
            case "master": return "Master";
            default: return k.isEmpty() ? "" : Character.toUpperCase(k.charAt(0)) + k.substring(1);
        }
    }

    static String formatDateTime(String fmt, LocalDateTime now) {
        try {
            return DateTimeFormatter.ofPattern(fmt, Locale.ROOT).format(now);
        } catch (Throwable ignored) {
            return "";
        }
    }

    static String formatKeyShort(int root, String shortScale) {
        if (root < 0) return "";
        String scale = shortScale == null ? "" : shortScale.replace(" ", "").toLowerCase(Locale.ROOT);
        return NOTE_NAMES[root % 12] + scale;
    }

    static String formatCamelot(int root, String longScale) {
        if (root < 0 || longScale == null) return "";
        String s = longScale.trim().toLowerCase(Locale.ROOT);
        int down;
        boolean minor;
        if (s.equals("major") || s.equals("ionian") || s.startsWith("major ") || s.equals("blues major")
                || s.equals("harmonic major") || s.equals("double harmonic major") || s.equals("dh major")) {
            down = 0; minor = false;
        } else if (s.equals("minor") || s.equals("natural minor") || s.equals("aeolian") || s.startsWith("minor ")
                || s.equals("blues minor") || s.equals("harmonic minor") || s.equals("jazz minor")
                || s.equals("melodic minor") || s.equals("double harmonic minor") || s.equals("dh minor")) {
            down = 9; minor = true;
        } else if (s.equals("dorian")) {
            down = 2; minor = true;
        } else if (s.equals("phrygian")) {
            down = 4; minor = true;
        } else if (s.equals("lydian")) {
            down = 5; minor = false;
        } else if (s.equals("mixolydian") || s.equals("overtone") || s.equals("overtone scale")) {
            down = 7; minor = false;
        } else if (s.equals("locrian") || s.equals("half-diminished") || s.equals("half diminished")) {
            down = 11; minor = true;
        } else {
            return "";
        }
        int major = (((root % 12) - down) % 12 + 12) % 12;
        return minor ? CAMELOT_MINOR[(major + 9) % 12] + "A" : CAMELOT_MAJOR[major] + "B";
    }

    static String wrapTooltip(String text) {
        if (text == null || text.isEmpty()) return "";
        String t = text.trim().replaceAll("\\s+", " ");
        if (t.length() <= 48) return t;
        int lines = (t.length() + 47) / 48;
        int target = Math.min(48, (t.length() + lines - 1) / lines + 4);
        StringBuilder out = new StringBuilder();
        int lineLen = 0;
        for (String word : t.split(" ")) {
            if (lineLen > 0 && lineLen + 1 + word.length() > target) {
                out.append('\n');
                lineLen = 0;
            } else if (lineLen > 0) {
                out.append(' ');
                lineLen++;
            }
            out.append(word);
            lineLen += word.length();
        }
        return out.toString();
    }
}
