package snapgrid;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import modloader.Log;

/**
 * Serves Bitwig 5's classic Snap SVG icon (two arrows meeting at a vertical line)
 * whenever Bitwig 6 loads "snap_settings/snap.svg".
 */
public final class SnapIcon {
    private static final String SNAP_PATH = "snap_settings/snap.svg";
    private static final byte[] V5_SVG = (
            "<svg version=\"1.1\" xmlns=\"http://www.w3.org/2000/svg\" width=\"17px\" height=\"17px\" viewBox=\"0 0 17 17\">"
            + "<rect x=\"8\" y=\"3\" width=\"1\" height=\"11\"/>"
            + "<polygon points=\"10,8.501 14,5.5 14,11.5 \"/>"
            + "<polygon points=\"7,8.501 3,11.5 3,5.5 \"/>"
            + "</svg>"
    ).getBytes(StandardCharsets.UTF_8);

    private static final ThreadLocal<String> LOADING_PATH = new ThreadLocal<>();
    private static volatile Method uqyLoadSvg; // com.bitwig.graphics.Uqy.v33(InputStream, String, double) -> H3Y

    private SnapIcon() {
    }

    public static void loading(String path) {
        LOADING_PATH.set(path);
    }

    public static Object load(Object uqy, InputStream in, String name, double scale) {
        String path = LOADING_PATH.get();
        LOADING_PATH.remove();
        try {
            Method m = uqyLoadSvg;
            if (m == null) {
                Class<?> uqyClass = uqy.getClass().getClassLoader().loadClass("com.bitwig.graphics.Uqy");
                m = uqyClass.getMethod("v33", InputStream.class, String.class, double.class);
                m.setAccessible(true);
                uqyLoadSvg = m;
            }
            if (SnapGridConfig.V5_SNAP_ICON
                    && path != null
                    && (path.equals(SNAP_PATH) || path.endsWith("/" + SNAP_PATH))) {
                try {
                    Object v5 = m.invoke(uqy, new ByteArrayInputStream(V5_SVG), name, scale);
                    if (v5 != null) {
                        return v5;
                    }
                } catch (Throwable t) {
                    Log.error("[snap-grid-controls] Failed loading v5 Snap SVG, keeping Bitwig 6 icon", t);
                }
            }
            return m.invoke(uqy, in, name, scale);
        } catch (Throwable t) {
            Log.error("[snap-grid-controls] SnapIcon.load failed", t);
            return null;
        }
    }
}
