package exportpatterns;

import modloader.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Persists user filename patterns (Tracks and Master) to:
 *   %LOCALAPPDATA%\BitwigMods\export-filename-patterns.properties
 */
final class ExportPatternsConfig {
    private static final String KEY_TRACKS = "pattern";
    private static final String KEY_MASTER = "pattern_master";

    private static final Path CONFIG_FILE = resolveConfigPath();
    private static final Properties PROPS = new Properties();
    private static volatile boolean loaded = false;

    private ExportPatternsConfig() {
    }

    private static Path resolveConfigPath() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Paths.get(localAppData, "BitwigMods", "export-filename-patterns.properties");
        }
        return Paths.get(System.getProperty("user.home", "."), ".bitwig-mods", "export-filename-patterns.properties");
    }

    private static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        if (Files.isRegularFile(CONFIG_FILE)) {
            try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
                PROPS.load(in);
            } catch (IOException e) {
                Log.error("[export-filename-patterns] Failed reading config " + CONFIG_FILE, e);
            }
        }
    }

    static synchronized String getRaw(boolean master, String fallback) {
        ensureLoaded();
        String key = master ? KEY_MASTER : KEY_TRACKS;
        String val = PROPS.getProperty(key);
        return val != null ? val : fallback;
    }

    static synchronized void saveRaw(boolean master, String value) {
        ensureLoaded();
        String key = master ? KEY_MASTER : KEY_TRACKS;
        PROPS.setProperty(key, value == null ? "" : value);
        try {
            Path parent = CONFIG_FILE.getParent();
            if (parent != null) Files.createDirectories(parent);
            try (OutputStream out = Files.newOutputStream(CONFIG_FILE)) {
                PROPS.store(out, "Bitwig Export: Filename Patterns configuration");
            }
        } catch (IOException e) {
            Log.error("[export-filename-patterns] Failed writing config " + CONFIG_FILE, e);
        }
    }
}
