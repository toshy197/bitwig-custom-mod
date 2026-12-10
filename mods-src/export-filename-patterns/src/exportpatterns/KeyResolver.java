package exportpatterns;

import modloader.Log;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Resolves the active musical Key & Scale at any beat on Bitwig Studio 6.1.0,
 * respecting arranger automation lanes for Root Key and Scale when present.
 *
 * 6.1.0 call chain:
 *   jTJ.Nh() -> mfy (transport / global track)
 *   mfy.YeF() -> Tm (tonal space), Tm.v33() -> uXw (key/scale converter)
 *   uXw.qKA() -> Brb (root param), uXw.FHv() -> Rbm (scale param)
 *   mfy.UQt() -> r (automation map), r.v33(kJk) -> wNO (automation lane)
 *   wNO.jaQ() -> Mwd (automation timeline), wNO.dDz() -> bf (param ref)
 *   Mwd.v33(bf, from, to, qK, true, true, VY3) -> callbacks with zUj.TcB()
 *   uXw.v33(scaleNorm, rootNorm) -> txO (mZd: v33() root 0..11, jaQ() -> ilN: FHv() long, tGW() short)
 */
final class KeyResolver {
    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> qkClass;
    private static Class<?> vy3Class;
    private static Object acceptAllFilter;

    private static Method jtjTransport;
    private static Method mfyTonalSpace;
    private static Method mfyAutoMap;
    private static Method tmKeyScale;
    private static Method uxwRootParam;
    private static Method uxwScaleParam;
    private static Method uxwResolveKey;
    private static Method paramOwnValue;
    private static Method autoMapLookup;
    private static Method laneTimeline;
    private static Method laneParamRef;
    private static Method timelinePlay;
    private static Method pointValue;
    private static Method keyRoot;
    private static Method keyScale;
    private static Method scaleLongName;
    private static Method scaleShortName;

    private KeyResolver() {
    }

    static synchronized void init(ClassLoader cl) {
        if (initialized || failed) return;
        try {
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> mfy = cl.loadClass("mfy");
            Class<?> tm = cl.loadClass("Tm");
            Class<?> uxw = cl.loadClass("uXw");
            Class<?> kjk = cl.loadClass("kJk");
            Class<?> rCls = cl.loadClass("r");
            Class<?> wno = cl.loadClass("wNO");
            Class<?> mwd = cl.loadClass("Mwd");
            Class<?> bf = cl.loadClass("com.bitwig.flt.document.core.iface.bf");
            Class<?> zuj = cl.loadClass("zUj");
            Class<?> mzd = cl.loadClass("mZd");
            Class<?> iln = cl.loadClass("ilN");
            qkClass = cl.loadClass("qK");
            vy3Class = cl.loadClass("VY3");

            jtjTransport = jtj.getMethod("Nh");
            mfyTonalSpace = mfy.getMethod("YeF");
            mfyAutoMap = mfy.getMethod("UQt");
            tmKeyScale = tm.getMethod("v33");
            uxwRootParam = uxw.getMethod("qKA");
            uxwScaleParam = uxw.getMethod("FHv");
            uxwResolveKey = uxw.getMethod("v33", double.class, double.class);

            Class<?> brb = cl.loadClass("Brb");
            paramOwnValue = brb.getMethod("bTk");
            autoMapLookup = rCls.getMethod("v33", kjk);
            laneTimeline = wno.getMethod("jaQ");
            laneParamRef = wno.getMethod("dDz");
            timelinePlay = mwd.getMethod("v33", bf, double.class, double.class, qkClass, boolean.class, boolean.class, vy3Class);
            pointValue = zuj.getMethod("TcB");

            keyRoot = mzd.getMethod("v33");
            keyScale = mzd.getMethod("jaQ");
            scaleLongName = iln.getMethod("FHv");
            scaleShortName = iln.getMethod("tGW");

            acceptAllFilter = Proxy.newProxyInstance(cl, new Class<?>[]{qkClass}, (proxy, method, args) -> {
                String mn = method.getName();
                if ("accepts".equals(mn) || "test".equals(mn)) return Boolean.TRUE;
                if ("toString".equals(mn)) return "ExportPatternsAcceptAll";
                if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                if ("equals".equals(mn)) return proxy == args[0];
                return null;
            });

            initialized = true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-filename-patterns] KeyResolver init failed", t);
        }
    }

    /**
     * Returns {Integer root (0..11), String shortScale, String longScale}, or null if unavailable.
     */
    static Object[] keyAt(Object project, double beat) {
        if (project == null || failed) return null;
        if (!initialized) {
            init(project.getClass().getClassLoader());
            if (!initialized) return null;
        }
        try {
            Object global = jtjTransport.invoke(project);
            if (global == null) return null;
            Object space = mfyTonalSpace.invoke(global);
            if (space == null) return null;
            Object ks = tmKeyScale.invoke(space);
            if (ks == null) return null;

            Object autoMap = mfyAutoMap.invoke(global);
            Object rootParam = uxwRootParam.invoke(ks);
            Object scaleParam = uxwScaleParam.invoke(ks);
            if (rootParam == null || scaleParam == null) return null;

            double rootNorm = sampleParam(autoMap, rootParam, beat);
            double scaleNorm = sampleParam(autoMap, scaleParam, beat);

            Object key = uxwResolveKey.invoke(ks, scaleNorm, rootNorm);
            if (key == null) return null;
            int root = ((Integer) keyRoot.invoke(key)) & 0xFF;
            Object sc = keyScale.invoke(key);
            if (sc == null) return null;
            String longName = String.valueOf(scaleLongName.invoke(sc));
            String shortName = String.valueOf(scaleShortName.invoke(sc));
            return new Object[]{root, shortName, longName};
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] KeyResolver.keyAt failed", t);
            return null;
        }
    }

    private static double sampleParam(Object autoMap, Object param, double beat) throws Throwable {
        double own = ((Number) paramOwnValue.invoke(param)).doubleValue();
        if (autoMap == null) return own;
        Object lane = autoMapLookup.invoke(autoMap, param);
        if (lane == null) return own;
        Object timeline = laneTimeline.invoke(lane);
        if (timeline == null) return own;
        Object paramRef = laneParamRef.invoke(lane);

        final double[] captured = {Double.NaN};
        final int[] calls = {0};

        Object listener = Proxy.newProxyInstance(
            vy3Class.getClassLoader(),
            new Class<?>[]{vy3Class},
            (proxy, method, args) -> {
                String mn = method.getName();
                Object pt = null;
                if ("automationBeforeStartPointWillBePlayedBack".equals(mn)
                        || "automationAfterEndPointWillBePlayedBack".equals(mn)
                        || "automationSegmentWillBePlayedBack".equals(mn)) {
                    pt = args != null && args.length > 0 ? args[0] : null;
                } else if ("automationWillBePlayedBack".equals(mn)) {
                    pt = args != null && args.length > 1 ? args[1] : null;
                } else if ("mY_".equals(mn)) {
                    return Boolean.TRUE;
                } else if ("hI_".equals(mn)) {
                    return Boolean.FALSE;
                } else if ("toString".equals(mn)) {
                    return "ExportPatternsKeyListener";
                } else if ("hashCode".equals(mn)) {
                    return System.identityHashCode(proxy);
                } else if ("equals".equals(mn)) {
                    return proxy == args[0];
                }
                if (pt != null) {
                    calls[0]++;
                    captured[0] = ((Number) pointValue.invoke(pt)).doubleValue();
                }
                return null;
            }
        );

        timelinePlay.invoke(timeline, paramRef, beat, beat + 1e-4, acceptAllFilter, Boolean.TRUE, Boolean.TRUE, listener);
        return (calls[0] == 0 || Double.isNaN(captured[0])) ? own : captured[0];
    }
}
