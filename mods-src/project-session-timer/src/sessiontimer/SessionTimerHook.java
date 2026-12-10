package sessiontimer;

import modloader.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runtime UI hook for Project & Session Time Counter on Bitwig Studio 6.1.0.
 *
 * Implements BOTH UI surfaces inside one unified mod, sharing SessionTimerEngine & TimerConfig:
 * - Direction A: Collapsible M4L-style card in the Master track's Device Panel (aYi).
 *   Automatically hides completely on any non-Master track, and collapses to a 26u vertical strip.
 * - Direction B: Collapsible pill in the bottom status bar (aCe.TUp(dVD)) right before the
 *   right-side separator & icons. 100% responsive Flexbox, zero overlap on resize.
 */
public final class SessionTimerHook {
    private static final String HOVER_BUTTON_STYLE = "Hover Icon button";
    private static final long CARD_WIDTH_U = 164L;
    private static final long STRIP_WIDTH_U = 26L;
    private static final int[] AFK_PRESETS = {0, 2, 3, 5, 10};

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    // Bitwig reflection bindings
    private static Class<?> duhClass;
    private static Class<?> umsClass;

    private static Field aceQsField;
    private static Method mzwAddListener;
    private static Method mzwGetValue;
    private static Method dtfIsActive;
    private static Method dtfGetDisplay;
    private static Method dmmPointerPos;
    private static Method dpGetX;
    private static Method dpGetY;

    private static Field ayiProjectField;
    private static Method aymSelectedChannel;
    private static Method ayqSetContent;
    private static Method abiGetProject;

    private static Method jtjUuid;
    private static Method jtjName;
    private static Method jtjAltName;
    private static Method jtjRootGroup;
    private static Method rnGetMaster;
    private static Method jlfGetTrack;
    private static Method jtjTransport;
    private static Method mfyIsPlaying;

    private static Method dvdCol;
    private static Method dvdRow;
    private static Method dvdAlign;
    private static Method dvdAdd;
    private static Method dvdAddFlex;
    private static Method dvdSpacer;
    private static Method dvdFlexSpacer;

    private static Method dmmWrapPad;
    private static Method dmmSetBg;
    private static Method dmmSetBorder;

    private static Method dttSmall;
    private static Method dttSmallQuiet;
    private static Method dttLarge;
    private static Method dttSetText;
    private static Method dttSetColor;
    private static Constructor<?> ieoCtor;

    private static Method dzhCreate;
    private static Method dzhCreateCustom;
    private static Object noOpButtonBehavior;
    private static Method dzhSetStyle;
    private static Method dzhSetAction;

    private static Method duhSetWidth;
    private static Method duhSetHeight;
    private static Method duhAlignX;
    private static Method duhAlignY;
    private static Method duhSetVisible;
    private static Method duhSetTooltip;
    private static Method duhThemeColors;
    private static Method duhBorders;
    private static Method eeiDarkBg;
    private static Method eeiPanelBg;
    private static Method borderContainer;
    private static Method borderFrame;

    private static Constructor<?> cvpCtor;
    private static Constructor<?> bbbCtor;
    private static Method ohiFitContent;

    private static Method dkdCreate;
    private static Method dkdAddTitle;
    private static Method dkdAddAction;
    private static Method dkdAddSubmenu;
    private static Method dkdAddSeparator;
    private static Method dkdShow;
    private static Constructor<?> dozCtor;
    private static Object donLeft;
    private static Object donAbove;

    private static Method dosInstance;
    private static Method dosAsyncExec;

    // Prebuilt status dot colors (Ieo)
    private static Object colorActiveGreen;
    private static Object colorAfkAmber;
    private static Object colorPausedGrey;
    private static Object colorMutedText;

    // Live UI registries (weak keys so closed windows/tabs are GC'd cleanly without premature view GC)
    private static final List<WeakReference<Object>> mainWindows = new ArrayList<>();
    private static final Map<Object, StatusBarView> statusViews =
        Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, MasterCardView> masterViews =
        Collections.synchronizedMap(new WeakHashMap<>());

    // Mouse-move polling state (only compared once per second on UI thread)
    private static double lastPointerX = Double.NaN;
    private static double lastPointerY = Double.NaN;
    private static final AtomicBoolean uiRefreshQueued = new AtomicBoolean(false);

    private SessionTimerHook() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            duhClass = cl.loadClass("duh");
            umsClass = cl.loadClass("ums");

            Class<?> ace = cl.loadClass("aCe");
            Class<?> mzw = cl.loadClass("Mzw");
            Class<?> dtf = cl.loadClass("dtF");
            Class<?> dmm = cl.loadClass("dmm");
            Class<?> dp = cl.loadClass("com.bitwig.base.geom.DoublePoint");

            Class<?> ayi = cl.loadClass("aYi");
            Class<?> abi = cl.loadClass("aBI");
            Class<?> jtj = cl.loadClass("com.bitwig.flt.document.core.iface.jTJ");
            Class<?> rn = cl.loadClass("com.bitwig.flt.document.core.iface.RN");
            Class<?> jlf = cl.loadClass("com.bitwig.flt.document.core.iface.jLF");
            Class<?> mfy = cl.loadClass("mfy");

            Class<?> dvd = cl.loadClass("dVD");
            Class<?> dmmBox = cl.loadClass("dmM");
            Class<?> eik = cl.loadClass("eiK");
            Class<?> dxq = cl.loadClass("dxQ");
            Class<?> dtt = cl.loadClass("dtt");
            Class<?> ieo = cl.loadClass("Ieo");
            Class<?> dzh = cl.loadClass("dzh");
            Class<?> dye = cl.loadClass("dye");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> cvp = cl.loadClass("CVP");
            Class<?> bbb = cl.loadClass("Bbb");
            Class<?> ohi = cl.loadClass("ohI");
            Class<?> eei = cl.loadClass("eeI");

            Class<?> dkd = cl.loadClass("dKd");
            Class<?> dro = cl.loadClass("drO");
            Class<?> doz = cl.loadClass("dOz");
            Class<?> don = cl.loadClass("dOn");
            Class<?> dos = cl.loadClass("doS");

            aceQsField = ace.getDeclaredField("QS");
            aceQsField.setAccessible(true);
            mzwAddListener = mzw.getMethod("addListener", umsClass);
            mzwGetValue = mzw.getMethod("getValue");
            dtfIsActive = dtf.getMethod("xyK");
            dtfGetDisplay = dtf.getMethod("kH_");
            dmmPointerPos = dmm.getMethod("YLV", duhClass);
            dpGetX = dp.getMethod("v33");
            dpGetY = dp.getMethod("TUp");

            ayiProjectField = ayi.getDeclaredField("Iz2");
            ayiProjectField.setAccessible(true);
            aymSelectedChannel = ayi.getMethod("fVT");
            ayqSetContent = ayi.getMethod("YLV", duhClass);
            abiGetProject = abi.getMethod("QSj");

            jtjUuid = jtj.getMethod("dxO");
            jtjName = jtj.getMethod("vyF");
            jtjAltName = jtj.getMethod("Jbj");
            jtjRootGroup = jtj.getMethod("peG");
            rnGetMaster = rn.getMethod("DQP");
            jlfGetTrack = jlf.getMethod("mQv");
            jtjTransport = jtj.getMethod("Nh");
            mfyIsPlaying = mfy.getMethod("Fxw");

            dvdCol = dvd.getMethod("qKA", int.class);
            dvdRow = dvd.getMethod("EwU", int.class);
            dvdAlign = dvd.getMethod("qKA", float.class);
            dvdAdd = dvd.getMethod("ATl", duhClass);
            dvdAddFlex = dvd.getMethod("v33", duhClass, float.class);
            dvdSpacer = dvd.getMethod("YLV", long.class);
            dvdFlexSpacer = dvd.getMethod("EVR");

            dmmWrapPad = dmmBox.getMethod("v33", duhClass, int.class, int.class, int.class, int.class);
            dmmSetBg = dmmBox.getMethod("qKA", eik);
            dmmSetBorder = dmmBox.getMethod("v33", dxq);

            dttSmall = dtt.getMethod("zeN", String.class);
            dttSmallQuiet = dtt.getMethod("FSQ", String.class);
            dttLarge = dtt.getMethod("XOR", String.class);
            dttSetText = dtt.getMethod("d3J", String.class);
            dttSetColor = dtt.getMethod("YLV", ieo);
            ieoCtor = ieo.getConstructor(float.class, float.class, float.class, float.class);

            dzhCreate = dzh.getMethod("YEn", String.class);
            dzhCreateCustom = dzh.getMethod("TUp", duhClass, dye);
            noOpButtonBehavior = Proxy.newProxyInstance(
                dye.getClassLoader(),
                new Class<?>[]{dye},
                (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) return "SessionTimerButtonBehavior";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) {
                        return proxy == (args != null && args.length > 0 ? args[0] : null);
                    }
                    return null;
                }
            );
            dzhSetStyle = dzh.getMethod("mQv", String.class);
            dzhSetAction = dzh.getMethod("YLV", Runnable.class);

            duhSetWidth = duhClass.getMethod("a_", tsb);
            duhSetHeight = duhClass.getMethod("TUp", tsb);
            duhAlignX = duhClass.getMethod("Iz2", float.class);
            duhAlignY = duhClass.getMethod("zeN", float.class);
            duhSetVisible = duhClass.getMethod("t_", boolean.class);
            duhSetTooltip = duhClass.getMethod("bRk", String.class);
            duhThemeColors = duhClass.getMethod("puN");
            duhBorders = duhClass.getMethod("pLL");
            eeiDarkBg = eei.getMethod("CDr");
            eeiPanelBg = eei.getMethod("wmO");

            Class<?> bordersCls = duhBorders.getReturnType();
            borderContainer = bordersCls.getMethod("XOR");
            borderFrame = borderContainer.getReturnType().getMethod("EwU");

            cvpCtor = cvp.getConstructor(long.class);
            bbbCtor = bbb.getConstructor(long.class, long.class, long.class);
            ohiFitContent = ohi.getMethod("v33");

            dkdCreate = dkd.getMethod("jaQ", duhClass);
            dkdAddTitle = dkd.getMethod("TUp", String.class);
            dkdAddAction = dkd.getMethod("v33", String.class, Runnable.class);
            dkdAddSubmenu = dkd.getMethod("YLV", String.class);
            dkdAddSeparator = dkd.getMethod("w2l");
            dkdShow = dkd.getMethod("v33", dro, boolean.class);
            dozCtor = doz.getConstructor(duhClass, don, don);
            donLeft = don.getField("TUp").get(null);
            donAbove = don.getField("v33").get(null);

            dosInstance = dos.getMethod("RzK");
            dosAsyncExec = dos.getMethod("asyncExec", Runnable.class);

            colorActiveGreen = ieoCtor.newInstance(0.20f, 0.83f, 0.60f, 1.0f);
            colorAfkAmber = ieoCtor.newInstance(0.96f, 0.62f, 0.04f, 1.0f);
            colorPausedGrey = ieoCtor.newInstance(0.55f, 0.55f, 0.55f, 1.0f);
            colorMutedText = ieoCtor.newInstance(0.65f, 0.65f, 0.65f, 1.0f);

            initialized = true;
            Log.info("[project-session-timer] Reflection bindings initialized");
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[project-session-timer] Reflection init failed", t);
            return false;
        }
    }

    /**
     * Hooked at the start of aCe.TUp(dVD) solely to register the main window for
     * active-project (aCe.QS) and window-focus/mouse-move tracking. Adds NO UI to titlebar.
     */
    public static void registerMainWindow(Object aceWindow) {
        if (aceWindow == null) return;
        try {
            if (!ensureInit(aceWindow.getClass().getClassLoader())) return;
            SessionTimerEngine.ensureStarted();

            synchronized (mainWindows) {
                for (WeakReference<Object> ref : mainWindows) {
                    if (ref.get() == aceWindow) return;
                }
                mainWindows.add(new WeakReference<>(aceWindow));
            }

            // Observe active project changes on aCe.QS (Mzw holding jTJ or null)
            Object qsObservable = aceQsField.get(aceWindow);
            if (qsObservable != null) {
                Object listener = Proxy.newProxyInstance(
                    umsClass.getClassLoader(),
                    new Class<?>[]{umsClass},
                    (proxy, method, args) -> {
                        if ("toString".equals(method.getName())) return "SessionTimerProjectListener";
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == (args != null && args.length > 0 ? args[0] : null);
                        try {
                            Object activeProj = mzwGetValue.invoke(qsObservable);
                            SessionTimerEngine.setActiveProject(activeProj);
                        } catch (Throwable t) {
                            Log.error("[project-session-timer] Project listener error", t);
                        }
                        return null;
                    }
                );
                mzwAddListener.invoke(qsObservable, listener);
                Object initialProj = mzwGetValue.invoke(qsObservable);
                if (initialProj != null) {
                    SessionTimerEngine.setActiveProject(initialProj);
                }
            }
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to register main window", t);
        }
    }

    /**
     * Hooked into aBI.KUf() right after adding this.Lua (flexible middle Info Bar)
     * and right before the 5 bottom-right panel icons.
     */
    public static void attachBottomBar(Object projectView, Object bottomRow) {
        if (projectView == null || bottomRow == null) return;
        try {
            if (!ensureInit(projectView.getClass().getClassLoader())) return;
            SessionTimerEngine.ensureStarted();

            Object proj = abiGetProject.invoke(projectView);
            if (proj != null) {
                SessionTimerEngine.ensureActiveProjectIfMissing(proj);
            }

            StatusBarView view = buildStatusBarView(projectView);
            statusViews.put(projectView, view);
            dvdAdd.invoke(bottomRow, view.rootHost);
            view.refresh();
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to attach bottom status bar timer", t);
        }
    }

    /**
     * Replaces aYi.YLV(this.EwU) in aYi.TUp(aBI, ajR).
     * Wraps the Device Panel's H3Y chain with our collapsible Master Timer Card on the left.
     */
    public static void wrapDevicePanelContent(Object devicePanel, Object ewU) {
        if (devicePanel == null || ewU == null) return;
        try {
            if (!ensureInit(devicePanel.getClass().getClassLoader())) {
                fallbackSetContent(devicePanel, ewU);
                return;
            }
            SessionTimerEngine.ensureStarted();

            MasterCardView view = buildMasterCardView(devicePanel);
            masterViews.put(devicePanel, view);

            Object row = dvdRow.invoke(null, 0);
            dvdAdd.invoke(row, view.cardHost);
            dvdAddFlex.invoke(row, ewU, 1.0f);
            ayqSetContent.invoke(devicePanel, row);

            Object proj = ayiProjectField.get(devicePanel);
            if (proj != null) {
                SessionTimerEngine.ensureActiveProjectIfMissing(proj);
            }
            view.refresh();
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to wrap Device Panel content", t);
            fallbackSetContent(devicePanel, ewU);
        }
    }

    /**
     * Hooked at the end of aYi.v33(jLF) whenever the Device Panel's selected track changes.
     */
    public static void onDevicePanelTrackChanged(Object devicePanel) {
        if (devicePanel == null || !initialized) return;
        try {
            MasterCardView view = masterViews.get(devicePanel);
            if (view != null) {
                view.refresh();
            }
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to update Master card visibility", t);
        }
    }

    private static void fallbackSetContent(Object devicePanel, Object ewU) {
        try {
            Method m = devicePanel.getClass().getMethod("YLV", devicePanel.getClass().getClassLoader().loadClass("duh"));
            m.invoke(devicePanel, ewU);
        } catch (Throwable t) {
            Log.error("[project-session-timer] Fallback setContent failed", t);
        }
    }

    private static StatusBarView buildStatusBarView(Object themeSource) throws Throwable {
        Object fit = ohiFitContent.invoke(null);
        Object darkBg = eeiDarkBg.invoke(duhThemeColors.invoke(themeSource));
        Object roundedFrame = borderFrame.invoke(borderContainer.invoke(duhBorders.invoke(themeSource)));

        Object dotLabel = dttSmall.invoke(null, "\u25CF");
        Object textLabel = dttSmall.invoke(null, "Pj 00:00:00 \u00B7 S 00:00:00");

        Object pillInnerRow = dvdRow.invoke(null, 4);
        dvdAlign.invoke(pillInnerRow, 0.5f);
        dvdAdd.invoke(pillInnerRow, dotLabel);
        dvdAdd.invoke(pillInnerRow, textLabel);

        Object pillPad = dmmWrapPad.invoke(null, pillInnerRow, 5, 5, 1, 1);
        Object pillBtn = dzhCreateCustom.invoke(null, pillPad, noOpButtonBehavior);
        dzhSetStyle.invoke(pillBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(pillBtn, fit);
        duhSetHeight.invoke(pillBtn, fit);
        dzhSetAction.invoke(pillBtn, (Runnable) () -> {
            TimerConfig.toggleStatusCollapsed();
            refreshAllViews();
        });

        Object menuBtn = dzhCreate.invoke(null, "\u2022\u2022\u2022");
        dzhSetStyle.invoke(menuBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(menuBtn, fit);
        duhSetHeight.invoke(menuBtn, fit);
        duhSetTooltip.invoke(menuBtn, "Project & Session Time Counter options");
        dzhSetAction.invoke(menuBtn, (Runnable) () -> openOptionsMenu(menuBtn));

        Object pillRow = dvdRow.invoke(null, 0);
        dvdAlign.invoke(pillRow, 0.5f);
        dvdAdd.invoke(pillRow, pillBtn);
        dvdAdd.invoke(pillRow, menuBtn);

        Object pillBox = dmmWrapPad.invoke(null, pillRow, 2, 2, 0, 0);
        dmmSetBg.invoke(pillBox, darkBg);
        dmmSetBorder.invoke(pillBox, roundedFrame);
        duhSetWidth.invoke(pillBox, fit);
        duhSetHeight.invoke(pillBox, fit);

        Object rootHost = dmmWrapPad.invoke(null, pillBox, 4, 4, 1, 1);
        duhSetWidth.invoke(rootHost, fit);
        duhSetHeight.invoke(rootHost, fit);
        duhAlignY.invoke(rootHost, 0.5f);

        return new StatusBarView(rootHost, pillBtn, dotLabel, textLabel);
    }

    private static MasterCardView buildMasterCardView(Object devicePanel) throws Throwable {
        Object fit = ohiFitContent.invoke(null);
        Object colors = duhThemeColors.invoke(devicePanel);
        Object darkBg = eeiDarkBg.invoke(colors);
        Object headerBg = eeiPanelBg.invoke(colors);
        Object roundedFrame = borderFrame.invoke(borderContainer.invoke(duhBorders.invoke(devicePanel)));

        // --- Expanded M4L-style card ---
        Object headerDot = dttSmall.invoke(null, "\u25CF");
        Object headerTitle = dttSmall.invoke(null, "Time Counter");

        Object collapseBtn = dzhCreate.invoke(null, "\u2039");
        dzhSetStyle.invoke(collapseBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(collapseBtn, fit);
        duhSetTooltip.invoke(collapseBtn, "Collapse Time Counter");
        dzhSetAction.invoke(collapseBtn, (Runnable) () -> {
            TimerConfig.setMasterCollapsed(true);
            refreshAllViews();
        });

        Object menuBtn = dzhCreate.invoke(null, "\u2022\u2022\u2022");
        dzhSetStyle.invoke(menuBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(menuBtn, fit);
        duhSetTooltip.invoke(menuBtn, "Time Counter options");
        dzhSetAction.invoke(menuBtn, (Runnable) () -> openOptionsMenu(menuBtn));

        Object headerRow = dvdRow.invoke(null, 4);
        dvdAlign.invoke(headerRow, 0.5f);
        dvdAdd.invoke(headerRow, headerDot);
        dvdAdd.invoke(headerRow, headerTitle);
        dvdFlexSpacer.invoke(headerRow);
        dvdAdd.invoke(headerRow, collapseBtn);
        dvdAdd.invoke(headerRow, menuBtn);

        Object headerBox = dmmWrapPad.invoke(null, headerRow, 7, 4, 3, 3);
        dmmSetBg.invoke(headerBox, headerBg);

        // Body with Total Pj Time & Session Time in Ableton M4L layout
        Object totalHeader = dttSmallQuiet.invoke(null, "Total Pj Time");
        Object totalValueLabel = dttLarge.invoke(null, "00:00:00");
        Object totalValueBtn = dzhCreateCustom.invoke(null,
            dmmWrapPad.invoke(null, totalValueLabel, 6, 6, 1, 1), noOpButtonBehavior);
        dzhSetStyle.invoke(totalValueBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(totalValueBtn, fit);
        duhSetHeight.invoke(totalValueBtn, fit);
        duhSetTooltip.invoke(totalValueBtn, "Click to hide or show numbers (keeps counting)");
        dzhSetAction.invoke(totalValueBtn, (Runnable) () -> {
            TimerConfig.toggleNumbersHidden();
            refreshAllViews();
        });

        Object sessionHeader = dttSmallQuiet.invoke(null, "Session Time");
        Object sessionValueLabel = dttLarge.invoke(null, "00:00:00");
        Object sessionValueBtn = dzhCreateCustom.invoke(null,
            dmmWrapPad.invoke(null, sessionValueLabel, 6, 6, 1, 1), noOpButtonBehavior);
        dzhSetStyle.invoke(sessionValueBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(sessionValueBtn, fit);
        duhSetHeight.invoke(sessionValueBtn, fit);
        duhSetTooltip.invoke(sessionValueBtn, "Click to hide or show numbers (keeps counting)");
        dzhSetAction.invoke(sessionValueBtn, (Runnable) () -> {
            TimerConfig.toggleNumbersHidden();
            refreshAllViews();
        });

        Object statusFooter = dttSmallQuiet.invoke(null, "Active \u00B7 AFK 5m");
        Object statusFooterBtn = dzhCreateCustom.invoke(null,
            dmmWrapPad.invoke(null, statusFooter, 4, 4, 1, 1), noOpButtonBehavior);
        dzhSetStyle.invoke(statusFooterBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(statusFooterBtn, fit);
        duhSetHeight.invoke(statusFooterBtn, fit);
        duhSetTooltip.invoke(statusFooterBtn, "Click to pause or resume counting");
        dzhSetAction.invoke(statusFooterBtn, (Runnable) SessionTimerEngine::toggleManualPause);

        Object bodyCol = dvdCol.invoke(null, 2);
        dvdAlign.invoke(bodyCol, 0.5f);
        dvdFlexSpacer.invoke(bodyCol);
        dvdAdd.invoke(bodyCol, totalHeader);
        dvdAdd.invoke(bodyCol, totalValueBtn);
        dvdSpacer.invoke(bodyCol, 10L);
        dvdAdd.invoke(bodyCol, sessionHeader);
        dvdAdd.invoke(bodyCol, sessionValueBtn);
        dvdFlexSpacer.invoke(bodyCol);
        dvdAdd.invoke(bodyCol, statusFooterBtn);

        duhAlignX.invoke(bodyCol, 0.5f);
        Object bodyPad = dmmWrapPad.invoke(null, bodyCol, 8, 8, 6, 6);

        Object cardCol = dvdCol.invoke(null, 0);
        dvdAdd.invoke(cardCol, headerBox);
        dvdAddFlex.invoke(cardCol, bodyPad, 1.0f);

        Object expandedCard = dmmWrapPad.invoke(null, cardCol, 0, 0, 0, 0);
        dmmSetBg.invoke(expandedCard, darkBg);
        dmmSetBorder.invoke(expandedCard, roundedFrame);
        duhSetWidth.invoke(expandedCard, cvpCtor.newInstance(CARD_WIDTH_U));
        duhSetHeight.invoke(expandedCard, bbbCtor.newInstance(160L, 210L, 10000L));

        // --- Collapsed 26u vertical strip ---
        Object stripDot = dttSmall.invoke(null, "\u25CF");

        Object expandBtn = dzhCreate.invoke(null, "\u203A");
        dzhSetStyle.invoke(expandBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(expandBtn, fit);
        duhSetTooltip.invoke(expandBtn, "Expand Time Counter");
        dzhSetAction.invoke(expandBtn, (Runnable) () -> {
            TimerConfig.setMasterCollapsed(false);
            refreshAllViews();
        });

        Object stripMenuBtn = dzhCreate.invoke(null, "\u2022\u2022\u2022");
        dzhSetStyle.invoke(stripMenuBtn, HOVER_BUTTON_STYLE);
        duhSetWidth.invoke(stripMenuBtn, fit);
        duhSetTooltip.invoke(stripMenuBtn, "Time Counter options");
        dzhSetAction.invoke(stripMenuBtn, (Runnable) () -> openOptionsMenu(stripMenuBtn));

        Object stripCol = dvdCol.invoke(null, 4);
        dvdAlign.invoke(stripCol, 0.5f);
        dvdAdd.invoke(stripCol, stripDot);
        dvdFlexSpacer.invoke(stripCol);
        dvdAdd.invoke(stripCol, expandBtn);
        dvdFlexSpacer.invoke(stripCol);
        dvdAdd.invoke(stripCol, stripMenuBtn);

        Object collapsedStrip = dmmWrapPad.invoke(null, stripCol, 2, 2, 6, 6);
        dmmSetBg.invoke(collapsedStrip, darkBg);
        dmmSetBorder.invoke(collapsedStrip, roundedFrame);
        duhSetWidth.invoke(collapsedStrip, cvpCtor.newInstance(STRIP_WIDTH_U));
        duhSetHeight.invoke(collapsedStrip, bbbCtor.newInstance(160L, 210L, 10000L));

        // Outer switch row wrapped in padding
        Object switchRow = dvdRow.invoke(null, 0);
        dvdAdd.invoke(switchRow, expandedCard);
        dvdAdd.invoke(switchRow, collapsedStrip);

        Object cardHost = dmmWrapPad.invoke(null, switchRow, 6, 4, 6, 6);
        duhSetWidth.invoke(cardHost, fit);

        return new MasterCardView(
            devicePanel,
            cardHost,
            expandedCard,
            collapsedStrip,
            headerDot,
            stripDot,
            totalValueLabel,
            sessionValueLabel,
            statusFooter
        );
    }

    static void openOptionsMenu(Object anchor) {
        if (anchor == null || !initialized) return;
        try {
            Object menu = dkdCreate.invoke(null, anchor);
            dkdAddTitle.invoke(menu, "Project & Session Timer");

            boolean paused = SessionTimerEngine.isManualPaused();
            dkdAddAction.invoke(menu, paused ? "Resume Counting" : "Pause Counting",
                (Runnable) SessionTimerEngine::toggleManualPause);

            boolean hidden = TimerConfig.isNumbersHidden();
            dkdAddAction.invoke(menu, hidden ? "Show Numbers" : "Hide Numbers", (Runnable) () -> {
                TimerConfig.toggleNumbersHidden();
                refreshAllViews();
            });

            dkdAddSeparator.invoke(menu);

            boolean showMaster = TimerConfig.isShowInMaster();
            boolean showStatus = TimerConfig.isShowInStatusBar();
            dkdAddAction.invoke(menu, (showMaster ? "\u2713 " : "   ") + "Show in Master Device Panel", (Runnable) () -> {
                TimerConfig.toggleShowInMaster();
                refreshAllViews();
            });
            dkdAddAction.invoke(menu, (showStatus ? "\u2713 " : "   ") + "Show in Bottom Status Bar", (Runnable) () -> {
                TimerConfig.toggleShowInStatusBar();
                refreshAllViews();
            });

            dkdAddSeparator.invoke(menu);

            int currentAfk = TimerConfig.getAfkMinutes();
            String afkLabel = currentAfk == 0 ? "Off" : (currentAfk + " min");
            Object afkSub = dkdAddSubmenu.invoke(menu, "AFK Auto-Pause (" + afkLabel + ")");
            for (int minutes : AFK_PRESETS) {
                final int preset = minutes;
                String label = (preset == currentAfk ? "\u2713 " : "   ")
                    + (preset == 0 ? "Off" : (preset + " min"));
                dkdAddAction.invoke(afkSub, label, (Runnable) () -> {
                    TimerConfig.setAfkMinutes(preset);
                    if (preset == 0) {
                        SessionTimerEngine.markActivity();
                    }
                    refreshAllViews();
                });
            }

            dkdAddSeparator.invoke(menu);

            dkdAddAction.invoke(menu, "Reset Session Time", (Runnable) SessionTimerEngine::resetSessionTime);
            dkdAddAction.invoke(menu, "Reset Total Project Time", (Runnable) SessionTimerEngine::resetTotalTime);

            Object anchorPos = dozCtor.newInstance(anchor, donLeft, donAbove);
            dkdShow.invoke(menu, anchorPos, Boolean.TRUE);
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to open options menu", t);
        }
    }

    static void requestUiRefresh() {
        if (!initialized) return;
        if (!uiRefreshQueued.compareAndSet(false, true)) return;
        runOnUiThread(() -> {
            try {
                refreshAllViews();
            } finally {
                uiRefreshQueued.set(false);
            }
        });
    }

    static void runOnUiThread(Runnable task) {
        if (!initialized || task == null) return;
        try {
            Object dos = dosInstance.invoke(null);
            if (dos != null) {
                dosAsyncExec.invoke(dos, task);
            }
        } catch (Throwable t) {
            Log.error("[project-session-timer] asyncExec failed", t);
        }
    }

    static void refreshAllViews() {
        if (!initialized) return;
        List<StatusBarView> sList;
        synchronized (statusViews) {
            sList = new ArrayList<>(statusViews.values());
        }
        for (StatusBarView v : sList) {
            try {
                v.refresh();
            } catch (Throwable t) {
                Log.error("[project-session-timer] StatusBarView refresh failed", t);
            }
        }
        List<MasterCardView> mList;
        synchronized (masterViews) {
            mList = new ArrayList<>(masterViews.values());
        }
        for (MasterCardView v : mList) {
            try {
                v.refresh();
            } catch (Throwable t) {
                Log.error("[project-session-timer] MasterCardView refresh failed", t);
            }
        }
    }

    // --- Engine bridge helpers (called on Bitwig UI thread) ---

    static String extractProjectKey(Object projectObj) {
        if (projectObj == null) return null;
        try {
            Object uuid = jtjUuid.invoke(projectObj);
            if (uuid instanceof UUID) {
                return uuid.toString();
            }
            if (uuid != null) {
                return String.valueOf(uuid);
            }
        } catch (Throwable ignored) {
        }
        return "project-" + System.identityHashCode(projectObj);
    }

    static String extractProjectName(Object projectObj) {
        if (projectObj == null) return "";
        try {
            Object n = jtjName.invoke(projectObj);
            if (n instanceof String && !((String) n).isEmpty()) {
                return (String) n;
            }
            Object alt = jtjAltName.invoke(projectObj);
            if (alt instanceof String) {
                return (String) alt;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    static boolean isTransportPlaying(Object projectObj) {
        if (projectObj == null || !initialized) return false;
        try {
            Object transport = jtjTransport.invoke(projectObj);
            if (transport == null) return false;
            return Boolean.TRUE.equals(mfyIsPlaying.invoke(transport));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Checks once per second if any main Bitwig window is currently active/focused AND
     * the mouse pointer moved since the last second. Zero event overhead.
     */
    static boolean pollFocusedWindowMouseMoved() {
        if (!initialized) return false;
        synchronized (mainWindows) {
            Iterator<WeakReference<Object>> it = mainWindows.iterator();
            while (it.hasNext()) {
                Object win = it.next().get();
                if (win == null) {
                    it.remove();
                    continue;
                }
                try {
                    boolean active = Boolean.TRUE.equals(dtfIsActive.invoke(win));
                    if (!active) continue;
                    Object dmm = dtfGetDisplay.invoke(win);
                    if (dmm == null) continue;
                    Object pos = dmmPointerPos.invoke(dmm, win);
                    if (pos == null) continue;
                    double x = ((Number) dpGetX.invoke(pos)).doubleValue();
                    double y = ((Number) dpGetY.invoke(pos)).doubleValue();
                    boolean moved = !Double.isNaN(lastPointerX) && (x != lastPointerX || y != lastPointerY);
                    lastPointerX = x;
                    lastPointerY = y;
                    if (moved) return true;
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    private static boolean isMasterSelectedInDevicePanel(Object devicePanel) {
        if (devicePanel == null || !initialized) return false;
        try {
            Object selected = aymSelectedChannel.invoke(devicePanel);
            if (selected == null) return false;
            Object proj = ayiProjectField.get(devicePanel);
            if (proj == null) return false;
            Object rootGroup = jtjRootGroup.invoke(proj);
            if (rootGroup == null) return false;
            Object master = rnGetMaster.invoke(rootGroup);
            if (master == null) return false;
            if (selected.equals(master)) return true;
            Object owningTrack = jlfGetTrack.invoke(selected);
            return owningTrack != null && owningTrack.equals(master);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object statusDotColor(SessionTimerEngine.Status status) {
        switch (status) {
            case ACTIVE:
                return colorActiveGreen;
            case AFK_PAUSED:
                return colorAfkAmber;
            default:
                return colorPausedGrey;
        }
    }

    private static String statusFooterText(SessionTimerEngine.Status status) {
        switch (status) {
            case MANUAL_PAUSED:
                return "Paused (click to resume)";
            case AFK_PAUSED:
                return "AFK Paused";
            case ACTIVE:
                int afk = TimerConfig.getAfkMinutes();
                return afk > 0 ? ("Active \u00B7 AFK " + afk + "m") : "Active";
            default:
                return "Idle";
        }
    }

    private static final class StatusBarView {
        final Object rootHost;
        final Object pillBtn;
        final Object dotLabel;
        final Object textLabel;

        StatusBarView(Object rootHost, Object pillBtn, Object dotLabel, Object textLabel) {
            this.rootHost = rootHost;
            this.pillBtn = pillBtn;
            this.dotLabel = dotLabel;
            this.textLabel = textLabel;
        }

        void refresh() throws Throwable {
            boolean visible = TimerConfig.isShowInStatusBar() && SessionTimerEngine.hasActiveProject();
            duhSetVisible.invoke(rootHost, visible);
            if (!visible) return;

            SessionTimerEngine.Status status = SessionTimerEngine.getStatus();
            dttSetColor.invoke(dotLabel, statusDotColor(status));

            boolean collapsed = TimerConfig.isStatusCollapsed();
            boolean hidden = TimerConfig.isNumbersHidden();

            String totalStr = hidden ? "\u2022\u2022:\u2022\u2022:\u2022\u2022"
                : SessionTimerEngine.formatHMS(SessionTimerEngine.getActiveTotalSeconds());
            String sessStr = hidden ? "\u2022\u2022:\u2022\u2022:\u2022\u2022"
                : SessionTimerEngine.formatHMS(SessionTimerEngine.getActiveSessionSeconds());

            if (collapsed) {
                dttSetText.invoke(textLabel, "T");
                duhSetTooltip.invoke(pillBtn,
                    "Total Pj Time: " + totalStr + " | Session: " + sessStr + "\nClick to expand");
            } else {
                String suffix = status == SessionTimerEngine.Status.AFK_PAUSED ? " (AFK)"
                    : (status == SessionTimerEngine.Status.MANUAL_PAUSED ? " (Paused)" : "");
                dttSetText.invoke(textLabel, "Pj " + totalStr + " \u00B7 S " + sessStr + suffix);
                duhSetTooltip.invoke(pillBtn,
                    "Total Project Time & Session Time\nClick to collapse");
            }
        }
    }

    private static final class MasterCardView {
        final WeakReference<Object> devicePanelRef;
        final Object cardHost;
        final Object expandedCard;
        final Object collapsedStrip;
        final Object headerDot;
        final Object stripDot;
        final Object totalValueLabel;
        final Object sessionValueLabel;
        final Object statusFooter;

        MasterCardView(
            Object devicePanel,
            Object cardHost,
            Object expandedCard,
            Object collapsedStrip,
            Object headerDot,
            Object stripDot,
            Object totalValueLabel,
            Object sessionValueLabel,
            Object statusFooter
        ) {
            this.devicePanelRef = new WeakReference<>(devicePanel);
            this.cardHost = cardHost;
            this.expandedCard = expandedCard;
            this.collapsedStrip = collapsedStrip;
            this.headerDot = headerDot;
            this.stripDot = stripDot;
            this.totalValueLabel = totalValueLabel;
            this.sessionValueLabel = sessionValueLabel;
            this.statusFooter = statusFooter;
        }

        void refresh() throws Throwable {
            Object dp = devicePanelRef.get();
            boolean visible = dp != null
                && TimerConfig.isShowInMaster()
                && isMasterSelectedInDevicePanel(dp);
            duhSetVisible.invoke(cardHost, visible);
            if (!visible) return;

            boolean collapsed = TimerConfig.isMasterCollapsed();
            duhSetVisible.invoke(expandedCard, !collapsed);
            duhSetVisible.invoke(collapsedStrip, collapsed);

            SessionTimerEngine.Status status = SessionTimerEngine.getStatus();
            Object dotColor = statusDotColor(status);
            dttSetColor.invoke(headerDot, dotColor);
            dttSetColor.invoke(stripDot, dotColor);

            if (!collapsed) {
                boolean hidden = TimerConfig.isNumbersHidden();
                String totalStr = hidden ? "\u2022\u2022:\u2022\u2022:\u2022\u2022"
                    : SessionTimerEngine.formatHMS(SessionTimerEngine.getActiveTotalSeconds());
                String sessStr = hidden ? "\u2022\u2022:\u2022\u2022:\u2022\u2022"
                    : SessionTimerEngine.formatHMS(SessionTimerEngine.getActiveSessionSeconds());

                dttSetText.invoke(totalValueLabel, totalStr);
                dttSetText.invoke(sessionValueLabel, sessStr);
                dttSetText.invoke(statusFooter, statusFooterText(status));
                if (status == SessionTimerEngine.Status.AFK_PAUSED) {
                    dttSetColor.invoke(statusFooter, colorAfkAmber);
                } else {
                    dttSetColor.invoke(statusFooter, colorMutedText);
                }
            }
        }
    }
}
