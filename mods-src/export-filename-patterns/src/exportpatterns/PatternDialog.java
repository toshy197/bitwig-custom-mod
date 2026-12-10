package exportpatterns;

import modloader.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Native Bitwig 6.1.0 "Filename Patterns" dialog built directly on dsY.RqV(),
 * dAK (Master | Tracks switch), ect/ebK/ebP (native crisp text editor),
 * live preview labels, and category-colored tag picker rows.
 *
 * Uses zero custom widget subclasses and zero background daemon threads.
 */
final class PatternDialog {
    private static final String[] MODES = {"Master", "Tracks"};
    private static final String HOVER_BUTTON_STYLE = "Hover Icon button";
    private static final long MIN_DIALOG_WIDTH = 590L;
    private static final long MIN_TAGS_HEIGHT = 122L;
    private static final long LINE_HEIGHT_U = 11L;
    private static final long FIELD_PAD_U = 10L;
    private static final long TILE_PAD_U = 3L;
    private static final long MAX_LINES = 4L;
    private static final long CATEGORY_WIDTH_U = 92L;

    private static final String MODIFIERS_TIP = String.join("\n",
        "Click a tag below to insert it at the cursor.",
        "",
        "Modifiers (advanced):",
        "Append after a tag name using colons:",
        "  [Track Name:upper:_] -> LEAD_VOX",
        "",
        "  :upper  :lower  :title  - letter case",
        "  :_  :-                  - spaces to _ or -",
        "  :nospace                - remove spaces",
        "  :8                      - first N characters",
        "",
        "Applied left to right."
    );

    private static volatile boolean initialized = false;
    private static volatile boolean failed = false;

    private static Class<?> umsClass;
    private static Class<?> ecpClass;
    private static Class<?> dvrClass;

    private static Method dsyCreate;
    private static Method dsySetTitle;
    private static Method dsyShowOk;
    private static Method dsyShowCancel;
    private static Method dsyDisposeOnClose;
    private static Method dsySetContent;
    private static Method dsyAddCloseListener;
    private static Method dsyOpenOn;
    private static Method dsyTriggerOk;
    private static Method dsyCreateButton;
    private static Method dvrExitCode;
    private static int okExitCode;

    private static Method dvdCol;
    private static Method dvdRow;
    private static Method dvdAlign;
    private static Method dvdAdd;
    private static Method dvdAddFlex;
    private static Method dvdSpacer;
    private static Method dvdFlexSpacer;

    private static Constructor<?> mzwCtor;
    private static Method mzwAddListener;
    private static Method mzwGetValue;
    private static Method dakCreate;

    private static Constructor<?> ebkCtor;
    private static Method ebkGetText;
    private static Method ebkSetText;
    private static Method ebkAddListener;
    private static Method ectCreate;
    private static Method ectGetEditor;
    private static Method ebpInsert;
    private static Method ebpLineCount;

    private static Method dmmWrapPad;
    private static Method dmmSetBg;
    private static Method dmmSetBorder;

    private static Method dttPlain;
    private static Method dttQuiet;
    private static Method dttSetText;
    private static Method dttSetColor;
    private static Constructor<?> ieoCtor;

    private static Method dzhCreate;
    private static Method dzhSetStyle;
    private static Method dzhSetAction;

    private static Method duhSetWidth;
    private static Method duhSetHeight;
    private static Method duhSetVisible;
    private static Method duhSetTooltip;
    private static Method duhAlignX;
    private static Method duhFocus;
    private static Method duhParent;
    private static Method duhThemeColors;
    private static Method duhBorders;
    private static Method eeiDarkBg;
    private static Method borderContainer;
    private static Method borderFrame;

    private static Constructor<?> cvpCtor;
    private static Constructor<?> bbbCtor;
    private static Method ohiFitContent;
    private static Object stdButtonHeight;

    private static Method dosInstance;
    private static Method dosAsyncExec;

    private PatternDialog() {
    }

    static synchronized boolean ensureInit(ClassLoader cl) {
        if (initialized) return true;
        if (failed) return false;
        try {
            Class<?> dsy = cl.loadClass("dsY");
            Class<?> dsz = cl.loadClass("dsZ");
            dvrClass = cl.loadClass("dvr");
            umsClass = cl.loadClass("ums");
            ecpClass = cl.loadClass("ecp");

            Class<?> duh = cl.loadClass("duh");
            Class<?> dvd = cl.loadClass("dVD");
            Class<?> dmm = cl.loadClass("dmM");
            Class<?> dtt = cl.loadClass("dtt");
            Class<?> dzh = cl.loadClass("dzh");
            Class<?> dak = cl.loadClass("dAK");
            Class<?> mzw = cl.loadClass("Mzw");
            Class<?> xob = cl.loadClass("XoB");
            Class<?> ebk = cl.loadClass("ebK");
            Class<?> eco = cl.loadClass("eco");
            Class<?> ect = cl.loadClass("ect");
            Class<?> ebp = cl.loadClass("ebP");
            Class<?> ieo = cl.loadClass("Ieo");
            Class<?> eik = cl.loadClass("eiK");
            Class<?> eei = cl.loadClass("eeI");
            Class<?> dxq = cl.loadClass("dxQ");
            Class<?> tsb = cl.loadClass("tsb");
            Class<?> cvp = cl.loadClass("CVP");
            Class<?> bbb = cl.loadClass("Bbb");
            Class<?> ohi = cl.loadClass("ohI");
            Class<?> wgz = cl.loadClass("wGZ");
            Class<?> dos = cl.loadClass("doS");

            dsyCreate = dsy.getMethod("RqV");
            dsySetTitle = dsy.getMethod("Zlo", String.class);
            dsyShowOk = dsy.getMethod("yWt", boolean.class);
            dsyShowCancel = dsy.getMethod("vyF", boolean.class);
            dsyDisposeOnClose = dsy.getMethod("d3J", boolean.class);
            dsySetContent = dsy.getMethod("EwU", duh);
            dsyAddCloseListener = dsy.getMethod("GTj", umsClass);
            dsyOpenOn = dsy.getMethod("jaQ", duh);
            dsyTriggerOk = dsy.getMethod("kd_");
            dsyCreateButton = dsy.getDeclaredMethod("UMc", String.class);
            dsyCreateButton.setAccessible(true);
            dvrExitCode = dvrClass.getMethod("YLV");

            Field okField = dsz.getField("v33");
            okExitCode = ((Enum<?>) okField.get(null)).ordinal();

            dvdCol = dvd.getMethod("qKA", int.class);
            dvdRow = dvd.getMethod("EwU", int.class);
            dvdAlign = dvd.getMethod("qKA", float.class);
            dvdAdd = dvd.getMethod("ATl", duh);
            dvdAddFlex = dvd.getMethod("v33", duh, float.class);
            dvdSpacer = dvd.getMethod("YLV", long.class);
            dvdFlexSpacer = dvd.getMethod("EVR");

            mzwCtor = mzw.getConstructor(Object.class);
            mzwAddListener = mzw.getMethod("addListener", umsClass);
            mzwGetValue = mzw.getMethod("getValue");
            dakCreate = dak.getMethod("v33", xob, Object[].class);

            ebkCtor = ebk.getConstructor(String.class);
            ebkGetText = ebk.getMethod("qKA");
            ebkSetText = ebk.getMethod("v33", String.class);
            ebkAddListener = ebk.getMethod("v33", ecpClass);
            ectCreate = ect.getMethod("v33", eco);
            ectGetEditor = ect.getMethod("tlX");
            ebpInsert = ebp.getMethod("m_", String.class);
            ebpLineCount = ebp.getMethod("bTk");

            dmmWrapPad = dmm.getMethod("v33", duh, int.class, int.class, int.class, int.class);
            dmmSetBg = dmm.getMethod("qKA", eik);
            dmmSetBorder = dmm.getMethod("v33", dxq);

            dttPlain = dtt.getMethod("tGW", String.class);
            dttQuiet = dtt.getMethod("ncc", String.class);
            dttSetText = dtt.getMethod("d3J", String.class);
            dttSetColor = dtt.getMethod("YLV", ieo);
            ieoCtor = ieo.getConstructor(float.class, float.class, float.class, float.class);

            dzhCreate = dzh.getMethod("YEn", String.class);
            dzhSetStyle = dzh.getMethod("mQv", String.class);
            dzhSetAction = dzh.getMethod("YLV", Runnable.class);

            duhSetWidth = duh.getMethod("a_", tsb);
            duhSetHeight = duh.getMethod("TUp", tsb);
            duhSetVisible = duh.getMethod("t_", boolean.class);
            duhSetTooltip = duh.getMethod("bRk", String.class);
            duhAlignX = duh.getMethod("Iz2", float.class);
            duhFocus = duh.getMethod("jt_");
            duhParent = duh.getMethod("xxo");
            duhThemeColors = duh.getMethod("puN");
            duhBorders = duh.getMethod("pLL");
            eeiDarkBg = eei.getMethod("CDr");

            // pLL().XOR().EwU() -> rounded frame dxQ (exact same box border used in Export Audio cIL)
            Class<?> bordersCls = duhBorders.getReturnType();
            borderContainer = bordersCls.getMethod("XOR");
            borderFrame = borderContainer.getReturnType().getMethod("EwU");

            cvpCtor = cvp.getConstructor(long.class);
            bbbCtor = bbb.getConstructor(long.class, long.class, long.class);
            ohiFitContent = ohi.getMethod("v33");
            stdButtonHeight = wgz.getField("TUp").get(null);

            dosInstance = dos.getMethod("RzK");
            dosAsyncExec = dos.getMethod("asyncExec", Runnable.class);

            initialized = true;
            return true;
        } catch (Throwable t) {
            failed = true;
            Log.error("[export-filename-patterns] PatternDialog init failed", t);
            return false;
        }
    }

    static void open(Object exportDialog, Object clickedButton) throws Throwable {
        if (!ensureInit(exportDialog.getClass().getClassLoader())) return;
        new Session(exportDialog).show(clickedButton);
    }

    private static final class Session {
        private final Object exportDialog;
        private String tracksPattern;
        private String masterPattern;
        private boolean masterMode;

        private Object popup;
        private Object textDoc;
        private Object textField;
        private Object textEditor;
        private Object resetBtn;
        private Object exampleLabel;
        private Object moreLabel;
        private long lastFieldH = -1L;
        private boolean suppressDocEvents = false;
        private boolean saved = false;

        private final List<Object[]> tagButtons = new ArrayList<>();   // {dzh, String tagName}
        private final List<Object[]> categoryRows = new ArrayList<>(); // {dVD, String[] category}

        Session(Object exportDialog) {
            this.exportDialog = exportDialog;
            ExportPatternsHook.activeDialog = exportDialog;
            this.tracksPattern = ExportPatternsHook.getPattern(false);
            this.masterPattern = ExportPatternsHook.getPattern(true);
            this.masterMode = isMasterOnlyTicked();
        }

        private boolean isMasterOnlyTicked() {
            List<?> ticked = ExportPatternsHook.getTickedTracks(exportDialog);
            return ticked.size() == 1 && ExportPatternsHook.isTopMaster(ticked.get(0));
        }

        void show(Object clickedButton) throws Throwable {
            popup = dsyCreate.invoke(null);
            dsySetTitle.invoke(popup, "Filename Patterns");
            dsyShowOk.invoke(popup, Boolean.TRUE);
            dsyShowCancel.invoke(popup, Boolean.TRUE);
            dsyDisposeOnClose.invoke(popup, Boolean.TRUE);
            duhSetWidth.invoke(popup, bbbCtor.newInstance(MIN_DIALOG_WIDTH, MIN_DIALOG_WIDTH, 20000L));

            Object col = dvdCol.invoke(null, 5);

            // 1. Master | Tracks switch
            Object modeModel = mzwCtor.newInstance(masterMode ? MODES[0] : MODES[1]);
            Object modeListener = Proxy.newProxyInstance(
                umsClass.getClassLoader(),
                new Class<?>[]{umsClass},
                (proxy, method, args) -> {
                    if ("eventOccurred".equals(method.getName())) {
                        try {
                            Object val = mzwGetValue.invoke(modeModel);
                            switchMode(MODES[0].equals(val));
                        } catch (Throwable t) {
                            Log.error("[export-filename-patterns] Mode switch failed", t);
                        }
                    }
                    return null;
                }
            );
            mzwAddListener.invoke(modeModel, modeListener);
            Object modeSwitch = dakCreate.invoke(null, modeModel, MODES);
            duhSetHeight.invoke(modeSwitch, stdButtonHeight);
            dvdAdd.invoke(col, modeSwitch);

            // 2. Native text editor in dark rounded tile + Default button
            Object fieldRow = dvdRow.invoke(null, 6);
            dvdAlign.invoke(fieldRow, 0.5f);

            String initial = masterMode ? masterPattern : tracksPattern;
            textDoc = ebkCtor.newInstance(initial);
            ebkAddListener.invoke(textDoc, createDocListener());
            textField = ectCreate.invoke(null, textDoc);
            textEditor = ectGetEditor.invoke(textField);
            duhSetTooltip.invoke(textField, MODIFIERS_TIP);
            Object flexFieldWidth = bbbCtor.newInstance(120L, 420L, 20000L);
            duhSetWidth.invoke(textField, flexFieldWidth);

            Object tile = dmmWrapPad.invoke(null, textField, (int) TILE_PAD_U, (int) TILE_PAD_U, (int) TILE_PAD_U, (int) TILE_PAD_U);
            try {
                Object themeColors = duhThemeColors.invoke(exportDialog);
                Object darkBg = eeiDarkBg.invoke(themeColors);
                dmmSetBg.invoke(tile, darkBg);
                Object borders = duhBorders.invoke(exportDialog);
                Object frame = borderFrame.invoke(borderContainer.invoke(borders));
                dmmSetBorder.invoke(tile, frame);
            } catch (Throwable ignored) {
            }
            duhSetWidth.invoke(tile, flexFieldWidth);
            dvdAddFlex.invoke(fieldRow, tile, 1.0f);

            resetBtn = dsyCreateButton.invoke(popup, "Default");
            dzhSetAction.invoke(resetBtn, (Runnable) this::onResetClicked);
            duhSetTooltip.invoke(resetBtn,
                "Restore Bitwig's default name for this mode:\n"
                + "[Track Name] for Tracks;\n"
                + "[Project Name] [Year]-[Month]-[Day] [Hour][Minute] for Master.");
            duhSetHeight.invoke(resetBtn, cvpCtor.newInstance(LINE_HEIGHT_U + FIELD_PAD_U + 2L * TILE_PAD_U));
            dvdAdd.invoke(fieldRow, resetBtn);
            dvdAdd.invoke(col, fieldRow);

            fitFieldHeight();

            // 3. Live filename preview row
            dvdSpacer.invoke(col, 6L);
            Object previewRow = dvdRow.invoke(null, 6);
            dvdAlign.invoke(previewRow, 0.5f);
            exampleLabel = dttPlain.invoke(null, "");
            moreLabel = dttQuiet.invoke(null, "");
            dvdAdd.invoke(previewRow, exampleLabel);
            dvdAdd.invoke(previewRow, moreLabel);
            dvdFlexSpacer.invoke(previewRow);
            dvdAdd.invoke(col, previewRow);

            // 4. Categorized tag picker rows
            dvdSpacer.invoke(col, 6L);
            dvdAdd.invoke(col, buildTagsSection());

            dsySetContent.invoke(popup, col);

            // 5. Close callback (OK saves both patterns; Cancel/Esc discards)
            Object closeListener = Proxy.newProxyInstance(
                umsClass.getClassLoader(),
                new Class<?>[]{umsClass},
                (proxy, method, args) -> {
                    if ("eventOccurred".equals(method.getName()) && args != null && args.length > 0) {
                        Object ev = args[0];
                        if (ev != null && dvrClass.isInstance(ev)) {
                            try {
                                int code = (Integer) dvrExitCode.invoke(ev);
                                if (code == okExitCode) {
                                    commitPatterns();
                                }
                            } catch (Throwable t) {
                                Log.error("[export-filename-patterns] Close listener error", t);
                            }
                        }
                    }
                    return null;
                }
            );
            dsyAddCloseListener.invoke(popup, closeListener);

            updatePreview();

            Object root = findRootWidget(clickedButton != null ? clickedButton : exportDialog);
            dsyOpenOn.invoke(popup, root);
            runAsync(() -> {
                fitFieldHeight();
                focusEditor();
            });
        }

        private Object buildTagsSection() throws Throwable {
            Object col = dvdCol.invoke(null, 3);
            boolean showCues = ExportPatternsHook.cueSectionsOn()
                && ExportPatternsHook.cueCount(ExportPatternsHook.getProject(exportDialog)) > 0;
            boolean showFx = ExportPatternsHook.stemFxOn() != null;
            Map<String, String> now = sampleNowValues();

            Object fitContent = ohiFitContent.invoke(null);
            Object catWidth = cvpCtor.newInstance(CATEGORY_WIDTH_U);

            for (String[] cat : PatternEngine.CATEGORIES) {
                String catName = cat[0];
                if (PatternEngine.CUE_CATEGORY.equals(catName) && !showCues) continue;
                if (PatternEngine.FX_CATEGORY.equals(catName) && !showFx) continue;

                Object row = dvdRow.invoke(null, 6);
                dvdAlign.invoke(row, 0.5f);

                Object label = dttPlain.invoke(null, catName);
                int[] rgb = PatternEngine.CATEGORY_RGB.get(catName);
                if (rgb != null) {
                    Object color = ieoCtor.newInstance(rgb[0] / 255.0f, rgb[1] / 255.0f, rgb[2] / 255.0f, 1.0f);
                    dttSetColor.invoke(label, color);
                }
                duhAlignX.invoke(label, 0.0f);
                duhSetWidth.invoke(label, catWidth);
                dvdAdd.invoke(row, label);

                for (int i = 1; i < cat.length; i++) {
                    String tagName = cat[i];
                    String tagText = "[" + tagName + "]";
                    Object btn = dzhCreate.invoke(null, tagText);
                    try {
                        dzhSetStyle.invoke(btn, HOVER_BUTTON_STYLE);
                    } catch (Throwable ignored) {
                    }
                    duhSetWidth.invoke(btn, fitContent);
                    dzhSetAction.invoke(btn, (Runnable) () -> insertTag(tagText));
                    duhSetTooltip.invoke(btn, formatTagTooltip(tagName, now));
                    dvdAdd.invoke(row, btn);
                    tagButtons.add(new Object[]{btn, tagName});
                }

                dvdFlexSpacer.invoke(row);
                dvdAdd.invoke(col, row);
                categoryRows.add(new Object[]{row, cat});
            }

            applyModeVisibility();
            duhSetHeight.invoke(col, bbbCtor.newInstance(MIN_TAGS_HEIGHT, MIN_TAGS_HEIGHT, 20000L));
            return col;
        }

        private Object createDocListener() {
            return Proxy.newProxyInstance(
                ecpClass.getClassLoader(),
                new Class<?>[]{ecpClass},
                (proxy, method, args) -> {
                    String mn = method.getName();
                    if ("v33".equals(mn) || "YLV".equals(mn)) {
                        if (!suppressDocEvents) {
                            onDocEdited();
                        }
                    }
                    return null;
                }
            );
        }

        private void onDocEdited() {
            try {
                String current = getCurrentText();
                if (current.indexOf('\n') >= 0 || current.indexOf('\r') >= 0) {
                    String singleLine = current.replace("\r", "").replace("\n", "");
                    runAsync(() -> {
                        setDocText(singleLine);
                        try {
                            dsyTriggerOk.invoke(popup);
                        } catch (Throwable t) {
                            Log.error("[export-filename-patterns] Trigger OK on Enter failed", t);
                        }
                    });
                    return;
                }
                updatePreview();
                runAsync(this::fitFieldHeight);
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Document edit handler error", t);
            }
        }

        private void switchMode(boolean toMaster) throws Throwable {
            if (toMaster == masterMode) return;
            String current = getCurrentText();
            if (masterMode) {
                masterPattern = current;
            } else {
                tracksPattern = current;
            }
            masterMode = toMaster;
            setDocText(masterMode ? masterPattern : tracksPattern);
            applyModeVisibility();
            refreshTooltips();
            updatePreview();
            runAsync(this::fitFieldHeight);
            focusEditor();
        }

        private void applyModeVisibility() {
            try {
                for (Object[] entry : tagButtons) {
                    boolean show = !(masterMode && PatternEngine.TRACKS_ONLY.contains(entry[1]));
                    duhSetVisible.invoke(entry[0], show);
                }
                for (Object[] entry : categoryRows) {
                    String[] cat = (String[]) entry[1];
                    boolean anyVisible = false;
                    for (int i = 1; i < cat.length; i++) {
                        if (!(masterMode && PatternEngine.TRACKS_ONLY.contains(cat[i]))) {
                            anyVisible = true;
                            break;
                        }
                    }
                    duhSetVisible.invoke(entry[0], anyVisible);
                }
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed updating mode visibility", t);
            }
        }

        private void refreshTooltips() {
            Map<String, String> now = sampleNowValues();
            for (Object[] entry : tagButtons) {
                try {
                    duhSetTooltip.invoke(entry[0], formatTagTooltip((String) entry[1], now));
                } catch (Throwable ignored) {
                }
            }
        }

        private Map<String, String> sampleNowValues() {
            try {
                List<?> ticked = ExportPatternsHook.getTickedTracks(exportDialog);
                Object first = !ticked.isEmpty() ? ticked.get(0) : null;
                return ExportPatternsHook.collectValues(exportDialog, first, 1, Math.max(1, ticked.size()));
            } catch (Throwable t) {
                return new HashMap<>();
            }
        }

        private static String formatTagTooltip(String tagName, Map<String, String> now) {
            String desc = PatternEngine.TAG_DESCRIPTIONS.get(tagName);
            String wrapped = PatternEngine.wrapTooltip(desc);
            if (PatternEngine.FX_TAG.equals(tagName)) return wrapped;
            String val = now.get(tagName);
            if (tagName.startsWith("Cue")) {
                val = ExportPatternsHook.expandPreviewPlaceholders(val == null ? "" : val);
            }
            return wrapped + "\nNow: " + (val == null || val.isEmpty() ? "(empty)" : val);
        }

        private void insertTag(String tagText) {
            try {
                if (textEditor != null) {
                    ebpInsert.invoke(textEditor, tagText);
                    focusEditor();
                    return;
                }
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed inserting tag at cursor", t);
            }
            setDocText(getCurrentText() + tagText);
            updatePreview();
        }

        private void onResetClicked() {
            setDocText(ExportPatternsHook.shownDefault(masterMode));
            updatePreview();
            runAsync(this::fitFieldHeight);
            focusEditor();
        }

        private void updatePreview() {
            if (exampleLabel == null) return;
            String main = "";
            String extra = "";
            try {
                String pat = getCurrentText();
                List<?> ticked = ExportPatternsHook.getTickedTracks(exportDialog);
                Object first = null;
                int total = 1;
                if (masterMode) {
                    if (!ticked.isEmpty() && ExportPatternsHook.isTopMaster(ticked.get(0))) {
                        first = ticked.get(0);
                    }
                } else if (!ticked.isEmpty()) {
                    first = ticked.get(0);
                    total = ticked.size();
                }

                Map<String, String> vals = ExportPatternsHook.collectValues(exportDialog, first, 1, total);
                if (masterMode && first == null) vals.put("Track Name", "Master");
                String raw = PatternEngine.render(pat, vals, ExportPatternsHook::cleanName);
                String name = ExportPatternsHook.expandPreviewPlaceholders(raw);

                List<String> exts = ExportPatternsHook.getExtensions(exportDialog);
                String ext = exts.isEmpty() ? "" : exts.get(0);
                if (name.isEmpty()) {
                    extra = "empty result: Bitwig's default name will be used";
                } else {
                    main = name + ext;
                    if (!masterMode && total > 1) {
                        extra = "+ " + (total - 1) + " more";
                    }
                }
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed updating preview", t);
            }
            try { dttSetText.invoke(exampleLabel, main); } catch (Throwable ignored) {}
            try { dttSetText.invoke(moreLabel, extra); } catch (Throwable ignored) {}
        }

        private void fitFieldHeight() {
            if (textField == null) return;
            try {
                int lines = 1;
                if (textEditor != null) {
                    try {
                        lines = Math.max(1, (Integer) ebpLineCount.invoke(textEditor));
                    } catch (Throwable ignored) {
                    }
                }
                long h = Math.min(MAX_LINES, lines) * LINE_HEIGHT_U + FIELD_PAD_U;
                if (h != lastFieldH) {
                    lastFieldH = h;
                    duhSetHeight.invoke(textField, cvpCtor.newInstance(h));
                }
            } catch (Throwable ignored) {
            }
        }

        private void commitPatterns() {
            if (saved) return;
            saved = true;
            String current = getCurrentText();
            if (masterMode) {
                masterPattern = current;
            } else {
                tracksPattern = current;
            }
            ExportPatternsHook.setPattern(false, tracksPattern);
            ExportPatternsHook.setPattern(true, masterPattern);
        }

        private String getCurrentText() {
            try {
                Object s = ebkGetText.invoke(textDoc);
                return s == null ? "" : s.toString();
            } catch (Throwable ignored) {
                return "";
            }
        }

        private void setDocText(String next) {
            suppressDocEvents = true;
            try {
                ebkSetText.invoke(textDoc, next == null ? "" : next);
            } catch (Throwable t) {
                Log.error("[export-filename-patterns] Failed updating document text", t);
            } finally {
                suppressDocEvents = false;
            }
        }

        private void focusEditor() {
            try {
                if (textEditor != null) duhFocus.invoke(textEditor);
            } catch (Throwable ignored) {
            }
        }
    }

    private static Object findRootWidget(Object w) {
        Object cur = w;
        for (int i = 0; cur != null && i < 200; i++) {
            try {
                Object up = duhParent.invoke(cur);
                if (up == null) break;
                cur = up;
            } catch (Throwable ignored) {
                break;
            }
        }
        return cur;
    }

    private static void runAsync(Runnable r) {
        try {
            Object app = dosInstance.invoke(null);
            dosAsyncExec.invoke(app, (Runnable) () -> {
                try {
                    r.run();
                } catch (Throwable t) {
                    Log.error("[export-filename-patterns] Async UI task error", t);
                }
            });
        } catch (Throwable t) {
            Log.error("[export-filename-patterns] asyncExec failed", t);
        }
    }
}
