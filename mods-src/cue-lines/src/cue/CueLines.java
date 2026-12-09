package cue;

import modloader.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Draws full-height vertical lines across the Bitwig arranger at every
 * arranger cue marker position (similar to Ableton Live locator lines).
 */
public final class CueLines {
    private static final float ALPHA = Float.parseFloat(System.getProperty("cue.alpha", "0.45"));
    private static final double WIDTH = Double.parseDouble(System.getProperty("cue.width", "1.0"));
    private static final boolean USE_MARKER_COLOR = Boolean.parseBoolean(System.getProperty("cue.markerColor", "true"));

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;
    private static boolean loggedOnce = false;

    private static Class<?> kidClass;
    private static Class<?> tFaClass;
    private static Method overlayChild;
    private static Method overlayBeatToX;
    private static Method transportCues;
    private static Method cuesCount;
    private static Method cuesGet;
    private static Method markerBeat;
    private static Method markerColor;
    private static Method colorWithAlpha;
    private static Object fallbackColor;

    private static Method gClip;
    private static Method gScale;
    private static Method gSave;
    private static Method gRestore;
    private static Method gSetColor;
    private static Method gRect;
    private static Method gFill;

    private static Method erbLeft;
    private static Method erbTop;
    private static Method erbRight;
    private static Method erbHeight;

    private CueLines() {
    }

    private static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> qme = cl.loadClass("com.bitwig.flt.widget.core.timeline.QmE");
            kidClass = cl.loadClass("com.bitwig.flt.widget.core.timeline.kid");
            Class<?> mfy = cl.loadClass("mfy");
            Class<?> oao = cl.loadClass("oAO");
            Class<?> sgb = cl.loadClass("SGB");
            tFaClass = cl.loadClass("tFa");
            Class<?> ieo = cl.loadClass("Ieo");
            Class<?> rxj = cl.loadClass("com.bitwig.graphics.rxJ");
            Class<?> erb = cl.loadClass("com.bitwig.base.geom.ERB");

            overlayChild = qme.getMethod("Nh");
            overlayBeatToX = qme.getMethod("TUp", double.class);
            transportCues = mfy.getMethod("NYl");
            cuesCount = oao.getMethod("UAA");
            cuesGet = oao.getMethod("v33", int.class);
            markerBeat = sgb.getMethod("T1L");
            markerColor = tFaClass.getMethod("EwU");
            colorWithAlpha = ieo.getMethod("v33", float.class);

            Constructor<?> ieoCtor = ieo.getConstructor(float.class, float.class, float.class, float.class);
            fallbackColor = ieoCtor.newInstance(0.85f, 0.85f, 0.85f, ALPHA);

            gClip = rxj.getMethod("ns_");
            gScale = rxj.getMethod("YLV");
            gSave = rxj.getMethod("AxB");
            gRestore = rxj.getMethod("LHs");
            gSetColor = rxj.getMethod("YLV", ieo);
            gRect = rxj.getMethod("TUp", double.class, double.class, double.class, double.class);
            gFill = rxj.getMethod("FSQ");

            erbLeft = erb.getMethod("jaQ");
            erbTop = erb.getMethod("EwU");
            erbRight = erb.getMethod("tGW");
            erbHeight = erb.getMethod("FHv");

            initialized = true;
            Log.info("[cue-lines] Reflection bindings initialized");
        } catch (Throwable t) {
            failed = true;
            Log.error("[cue-lines] Init failed", t);
        }
    }

    public static void drawOverlay(Object overlay, Object g, Object transport) {
        if (failed || overlay == null || g == null || transport == null) return;
        if (!initialized) {
            init(overlay.getClass().getClassLoader());
            if (!initialized) return;
        }
        try {
            Object child = overlayChild.invoke(overlay);
            if (!kidClass.isInstance(child)) return;

            Object cueTimeline = transportCues.invoke(transport);
            if (cueTimeline == null) return;
            int count = (Integer) cuesCount.invoke(cueTimeline);
            if (count <= 0) return;

            if (!loggedOnce) {
                loggedOnce = true;
                Log.info("[cue-lines] Active in arranger (" + count + " cue marker(s))");
            }

            Object clip = gClip.invoke(g);
            double clipLeft = ((Long) erbLeft.invoke(clip)).doubleValue();
            double clipTop = ((Long) erbTop.invoke(clip)).doubleValue();
            double clipRight = ((Long) erbRight.invoke(clip)).doubleValue();
            double clipHeight = ((Long) erbHeight.invoke(clip)).doubleValue();
            double lineWidth = WIDTH * ((Double) gScale.invoke(g));

            gSave.invoke(g);
            try {
                for (int i = 0; i < count; i++) {
                    Object marker = cuesGet.invoke(cueTimeline, i);
                    if (marker == null) continue;

                    double beat = (Double) markerBeat.invoke(marker);
                    double x = Math.floor((Double) overlayBeatToX.invoke(overlay, beat));
                    if (x + lineWidth < clipLeft || x > clipRight) continue;

                    Object color = fallbackColor;
                    if (USE_MARKER_COLOR && tFaClass.isInstance(marker)) {
                        Object mc = markerColor.invoke(marker);
                        if (mc != null) color = colorWithAlpha.invoke(mc, ALPHA);
                    }

                    gSetColor.invoke(g, color);
                    gRect.invoke(g, x, clipTop, lineWidth, clipHeight);
                    gFill.invoke(g);
                }
            } finally {
                gRestore.invoke(g);
            }
        } catch (Throwable t) {
            failed = true;
            Log.error("[cue-lines] drawOverlay failed", t);
        }
    }
}
