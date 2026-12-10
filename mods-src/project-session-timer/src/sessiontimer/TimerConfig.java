package sessiontimer;

import modloader.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Persistent settings and per-project cumulative time storage for Project & Session Time Counter.
 *
 * Settings live in: %LOCALAPPDATA%\BitwigMods\project-session-timer.properties
 * Totals live in:   %LOCALAPPDATA%\BitwigMods\project-session-times.properties
 *
 * Totals are keyed by Bitwig's persistent project UUID (jTJ.dxO()), so Save as New Version
 * and project renames automatically accumulate into one shared project total.
 */
public final class TimerConfig {
    private static final String KEY_SHOW_MASTER = "showInMaster";
    private static final String KEY_SHOW_STATUS = "showInStatusBar";
    private static final String KEY_MASTER_COLLAPSED = "masterCollapsed";
    private static final String KEY_STATUS_COLLAPSED = "statusCollapsed";
    private static final String KEY_NUMBERS_HIDDEN = "numbersHidden";
    private static final String KEY_AFK_MINUTES = "afkMinutes";

    private static final Object LOCK = new Object();

    private static boolean loaded = false;
    private static boolean showInMaster = true;
    private static boolean showInStatusBar = true;
    private static boolean masterCollapsed = false;
    private static boolean statusCollapsed = false;
    private static boolean numbersHidden = false;
    private static int afkMinutes = 5;

    private static final Map<String, Long> projectTotals = new HashMap<>();
    private static final Map<String, String> projectNames = new HashMap<>();
    private static final Map<String, Long> projectUpdated = new HashMap<>();

    private TimerConfig() {
    }

    public static Path configDir() {
        String local = System.getenv("LOCALAPPDATA");
        if (local == null || local.isBlank()) {
            local = System.getProperty("user.home", ".");
        }
        return Paths.get(local, "BitwigMods");
    }

    public static Path settingsPath() {
        return configDir().resolve("project-session-timer.properties");
    }

    public static Path timesPath() {
        return configDir().resolve("project-session-times.properties");
    }

    public static void ensureLoaded() {
        synchronized (LOCK) {
            if (loaded) return;
            loaded = true;
            loadSettingsLocked();
            loadTimesLocked();
        }
    }

    private static void loadSettingsLocked() {
        Path p = settingsPath();
        if (!Files.isRegularFile(p)) return;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(p)) {
            props.load(in);
            showInMaster = parseBool(props.getProperty(KEY_SHOW_MASTER), true);
            showInStatusBar = parseBool(props.getProperty(KEY_SHOW_STATUS), true);
            if (!showInMaster && !showInStatusBar) {
                showInStatusBar = true;
            }
            masterCollapsed = parseBool(props.getProperty(KEY_MASTER_COLLAPSED), false);
            statusCollapsed = parseBool(props.getProperty(KEY_STATUS_COLLAPSED), false);
            numbersHidden = parseBool(props.getProperty(KEY_NUMBERS_HIDDEN), false);
            afkMinutes = parseInt(props.getProperty(KEY_AFK_MINUTES), 5);
            if (afkMinutes < 0) afkMinutes = 0;
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to load settings", t);
        }
    }

    private static void loadTimesLocked() {
        Path p = timesPath();
        if (!Files.isRegularFile(p)) return;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(p)) {
            props.load(in);
            for (String key : props.stringPropertyNames()) {
                if (!key.startsWith("project.")) continue;
                int lastDot = key.lastIndexOf('.');
                if (lastDot <= 8) continue;
                String uuid = key.substring(8, lastDot);
                String field = key.substring(lastDot + 1);
                String val = props.getProperty(key);
                if ("seconds".equals(field)) {
                    long sec = parseLong(val, 0L);
                    if (sec >= 0L) projectTotals.put(uuid, sec);
                } else if ("name".equals(field)) {
                    if (val != null) projectNames.put(uuid, val);
                } else if ("updated".equals(field)) {
                    long ts = parseLong(val, 0L);
                    if (ts > 0L) projectUpdated.put(uuid, ts);
                }
            }
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to load project totals", t);
        }
    }

    private static void saveSettingsLocked() {
        Properties props = new Properties();
        props.setProperty(KEY_SHOW_MASTER, Boolean.toString(showInMaster));
        props.setProperty(KEY_SHOW_STATUS, Boolean.toString(showInStatusBar));
        props.setProperty(KEY_MASTER_COLLAPSED, Boolean.toString(masterCollapsed));
        props.setProperty(KEY_STATUS_COLLAPSED, Boolean.toString(statusCollapsed));
        props.setProperty(KEY_NUMBERS_HIDDEN, Boolean.toString(numbersHidden));
        props.setProperty(KEY_AFK_MINUTES, Integer.toString(afkMinutes));
        writePropertiesAtomic(settingsPath(), props, "Project & Session Time Counter settings");
    }

    public static void saveTimes() {
        synchronized (LOCK) {
            if (!loaded) return;
            Properties props = new Properties();
            for (Map.Entry<String, Long> e : projectTotals.entrySet()) {
                String uuid = e.getKey();
                props.setProperty("project." + uuid + ".seconds", Long.toString(Math.max(0L, e.getValue())));
                String name = projectNames.get(uuid);
                if (name != null && !name.isEmpty()) {
                    props.setProperty("project." + uuid + ".name", name);
                }
                Long upd = projectUpdated.get(uuid);
                if (upd != null && upd > 0L) {
                    props.setProperty("project." + uuid + ".updated", Long.toString(upd));
                }
            }
            writePropertiesAtomic(timesPath(), props, "Cumulative project time totals (seconds, keyed by Bitwig project UUID)");
        }
    }

    private static void writePropertiesAtomic(Path target, Properties props, String comment) {
        try {
            Path dir = target.getParent();
            if (dir != null) Files.createDirectories(dir);
            Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                props.store(out, comment);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException t) {
            Log.error("[project-session-timer] Failed to write " + target.getFileName(), t);
        }
    }

    public static boolean isShowInMaster() {
        ensureLoaded();
        synchronized (LOCK) {
            return showInMaster;
        }
    }

    public static boolean isShowInStatusBar() {
        ensureLoaded();
        synchronized (LOCK) {
            return showInStatusBar;
        }
    }

    public static void toggleShowInMaster() {
        ensureLoaded();
        synchronized (LOCK) {
            showInMaster = !showInMaster;
            // Never leave both surfaces hidden so the options menu remains reachable.
            if (!showInMaster && !showInStatusBar) {
                showInStatusBar = true;
            }
            saveSettingsLocked();
        }
    }

    public static void toggleShowInStatusBar() {
        ensureLoaded();
        synchronized (LOCK) {
            showInStatusBar = !showInStatusBar;
            if (!showInMaster && !showInStatusBar) {
                showInMaster = true;
            }
            saveSettingsLocked();
        }
    }

    public static boolean isMasterCollapsed() {
        ensureLoaded();
        synchronized (LOCK) {
            return masterCollapsed;
        }
    }

    public static void setMasterCollapsed(boolean collapsed) {
        ensureLoaded();
        synchronized (LOCK) {
            if (masterCollapsed == collapsed) return;
            masterCollapsed = collapsed;
            saveSettingsLocked();
        }
    }

    public static boolean isStatusCollapsed() {
        ensureLoaded();
        synchronized (LOCK) {
            return statusCollapsed;
        }
    }

    public static void toggleStatusCollapsed() {
        ensureLoaded();
        synchronized (LOCK) {
            statusCollapsed = !statusCollapsed;
            saveSettingsLocked();
        }
    }

    public static boolean isNumbersHidden() {
        ensureLoaded();
        synchronized (LOCK) {
            return numbersHidden;
        }
    }

    public static void toggleNumbersHidden() {
        ensureLoaded();
        synchronized (LOCK) {
            numbersHidden = !numbersHidden;
            saveSettingsLocked();
        }
    }

    public static int getAfkMinutes() {
        ensureLoaded();
        synchronized (LOCK) {
            return afkMinutes;
        }
    }

    public static void setAfkMinutes(int minutes) {
        ensureLoaded();
        synchronized (LOCK) {
            int clamped = Math.max(0, minutes);
            if (afkMinutes == clamped) return;
            afkMinutes = clamped;
            saveSettingsLocked();
        }
    }

    public static long getProjectTotalSeconds(String projectKey) {
        ensureLoaded();
        if (projectKey == null) return 0L;
        synchronized (LOCK) {
            Long v = projectTotals.get(projectKey);
            return v != null ? v : 0L;
        }
    }

    public static void setProjectTotalSeconds(String projectKey, long seconds, String projectName) {
        ensureLoaded();
        if (projectKey == null) return;
        synchronized (LOCK) {
            projectTotals.put(projectKey, Math.max(0L, seconds));
            if (projectName != null && !projectName.isEmpty()) {
                projectNames.put(projectKey, projectName);
            }
            projectUpdated.put(projectKey, System.currentTimeMillis());
        }
    }

    private static boolean parseBool(String s, boolean def) {
        if (s == null) return def;
        s = s.trim().toLowerCase();
        if ("true".equals(s) || "1".equals(s) || "yes".equals(s)) return true;
        if ("false".equals(s) || "0".equals(s) || "no".equals(s)) return false;
        return def;
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long parseLong(String s, long def) {
        if (s == null) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
