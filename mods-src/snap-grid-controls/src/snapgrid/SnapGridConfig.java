package snapgrid;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;
import modloader.Log;

/**
 * Loads optional feature toggles from %LOCALAPPDATA%\BitwigMods\snap-grid-controls.properties.
 * Defaults match the original Snap & Grid Controls mod:
 *   showModes=true       (Grid, Grid Offset, Events buttons under Snap)
 *   showAdaptive=false   (Adaptive Grid button; off by default because clicking the grid label toggles it)
 *   dragGrid=true        (Grid label in scrollbar: click for Adaptive, drag for size, Alt+drag for subdivision)
 *   labelOverZoom=true   (Grid label stays clickable/draggable under the scrollbar's zoom area)
 *   v5SnapIcon=true      (Bitwig 5 classic Snap SVG icon)
 */
public final class SnapGridConfig {
    public static final boolean SHOW_MODES;
    public static final boolean SHOW_ADAPTIVE;
    public static final boolean DRAG_GRID;
    public static final boolean LABEL_OVER_ZOOM;
    public static final boolean V5_SNAP_ICON;

    static {
        Properties props = new Properties();
        props.setProperty("showModes", "true");
        props.setProperty("showAdaptive", "false");
        props.setProperty("dragGrid", "true");
        props.setProperty("labelOverZoom", "true");
        props.setProperty("v5SnapIcon", "true");

        File cfg = configFile();
        if (cfg != null) {
            if (cfg.isFile()) {
                try (FileInputStream in = new FileInputStream(cfg)) {
                    props.load(in);
                } catch (Throwable t) {
                    Log.error("[snap-grid-controls] Failed reading " + cfg, t);
                }
            } else {
                try {
                    File parent = cfg.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (FileOutputStream out = new FileOutputStream(cfg)) {
                        props.store(out, "Snap & Grid Controls configuration (requires Bitwig restart)");
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        SHOW_MODES = Boolean.parseBoolean(props.getProperty("showModes", "true"));
        SHOW_ADAPTIVE = Boolean.parseBoolean(props.getProperty("showAdaptive", "false"));
        DRAG_GRID = Boolean.parseBoolean(props.getProperty("dragGrid", "true"));
        LABEL_OVER_ZOOM = Boolean.parseBoolean(props.getProperty("labelOverZoom", "true"));
        V5_SNAP_ICON = Boolean.parseBoolean(props.getProperty("v5SnapIcon", "true"));
    }

    private SnapGridConfig() {
    }

    private static File configFile() {
        String local = System.getenv("LOCALAPPDATA");
        if (local == null || local.isEmpty()) {
            local = System.getProperty("user.home");
        }
        if (local == null || local.isEmpty()) return null;
        return new File(new File(local, "BitwigMods"), "snap-grid-controls.properties");
    }
}
