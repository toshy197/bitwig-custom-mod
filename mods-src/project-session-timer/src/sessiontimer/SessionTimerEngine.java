package sessiontimer;

import modloader.Log;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Core 1-second time-tracking engine shared by both Direction A (Master Device Panel)
 * and Direction B (Bottom Status Bar).
 *
 * Design:
 * - Zero audio-thread hooks and zero AWT usage.
 * - Lock-free markActivity() called from Bitwig's mouse click/drag and key dispatchers.
 * - 1-second daemon tick dispatches a lightweight UI-thread update via Bitwig's doS.RzK().asyncExec().
 * - AFK auto-pause triggers only when idle >= afkMinutes AND transport is not playing.
 * - Cumulative Total Pj Time is keyed by Bitwig's persistent project UUID (jTJ.dxO()), so
 *   "Save as New Version" and renames automatically share one running project total.
 * - Session Time is per-project in-memory for the current Bitwig session (starts at 00:00:00).
 */
public final class SessionTimerEngine {
    public enum Status {
        ACTIVE,
        AFK_PAUSED,
        MANUAL_PAUSED,
        NO_PROJECT
    }

    private static final int FLUSH_EVERY_SECONDS = 30;
    private static final Object STATE_LOCK = new Object();

    private static final Map<String, Long> sessionSecondsMap = new HashMap<>();

    private static String activeProjectKey = null;
    private static String activeProjectName = null;
    private static WeakReference<Object> activeProjectRef = new WeakReference<>(null);

    private static volatile long lastActivityMs = System.currentTimeMillis();
    private static volatile boolean manualPaused = false;
    private static volatile boolean afkPaused = false;

    private static int dirtyTicks = 0;
    private static boolean dirty = false;

    private static final AtomicBoolean started = new AtomicBoolean(false);
    private static final AtomicBoolean uiTickPending = new AtomicBoolean(false);
    private static ScheduledExecutorService scheduler;

    private SessionTimerEngine() {
    }

    /**
     * Lock-free activity ping called directly from Bitwig input hooks (dmm/drg)
     * and from the 1s UI tick when transport is playing or focused mouse moved.
     */
    public static void markActivity() {
        lastActivityMs = System.currentTimeMillis();
        if (afkPaused) {
            afkPaused = false;
            SessionTimerHook.requestUiRefresh();
        }
    }

    static void ensureStarted() {
        if (!started.compareAndSet(false, true)) return;
        TimerConfig.ensureLoaded();
        lastActivityMs = System.currentTimeMillis();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                flushIfDirty();
            } catch (Throwable ignored) {
            }
        }, "SessionTimer-ShutdownFlush"));

        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "SessionTimer-Tick");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(() -> {
            if (!uiTickPending.compareAndSet(false, true)) {
                return;
            }
            SessionTimerHook.runOnUiThread(() -> {
                try {
                    onUiSecondTick();
                } finally {
                    uiTickPending.set(false);
                }
            });
        }, 1L, 1L, TimeUnit.SECONDS);
    }

    static void setActiveProject(Object projectObj) {
        TimerConfig.ensureLoaded();
        boolean changed;
        synchronized (STATE_LOCK) {
            if (projectObj == null) {
                changed = (activeProjectKey != null);
                if (dirty) {
                    flushLocked();
                }
                activeProjectKey = null;
                activeProjectName = null;
                activeProjectRef = new WeakReference<>(null);
            } else {
                String key = SessionTimerHook.extractProjectKey(projectObj);
                String name = SessionTimerHook.extractProjectName(projectObj);
                changed = !key.equals(activeProjectKey);
                if (changed && dirty) {
                    flushLocked();
                }
                activeProjectKey = key;
                activeProjectName = name;
                activeProjectRef = new WeakReference<>(projectObj);
                sessionSecondsMap.putIfAbsent(key, 0L);
            }
        }
        if (changed) {
            lastActivityMs = System.currentTimeMillis();
            afkPaused = false;
        }
        SessionTimerHook.refreshAllViews();
    }

    static void ensureActiveProjectIfMissing(Object projectObj) {
        if (projectObj == null) return;
        synchronized (STATE_LOCK) {
            if (activeProjectKey != null) return;
        }
        setActiveProject(projectObj);
    }

    private static void onUiSecondTick() {
        Object activeProj;
        String key;
        synchronized (STATE_LOCK) {
            activeProj = activeProjectRef.get();
            key = activeProjectKey;
        }

        if (activeProj == null || key == null) {
            SessionTimerHook.refreshAllViews();
            return;
        }

        // Refresh project name in case user saved/renamed it
        String freshName = SessionTimerHook.extractProjectName(activeProj);

        // Activity sources evaluated once per second on UI thread (zero overhead)
        boolean playing = SessionTimerHook.isTransportPlaying(activeProj);
        boolean mouseMovedFocused = SessionTimerHook.pollFocusedWindowMouseMoved();
        if (playing || mouseMovedFocused) {
            lastActivityMs = System.currentTimeMillis();
            if (afkPaused) {
                afkPaused = false;
            }
        }

        if (!manualPaused) {
            int afkMin = TimerConfig.getAfkMinutes();
            if (afkMin > 0) {
                long idleMs = System.currentTimeMillis() - lastActivityMs;
                if (idleMs >= afkMin * 60_000L) {
                    afkPaused = true;
                } else {
                    afkPaused = false;
                }
            } else {
                afkPaused = false;
            }
        }

        if (!manualPaused && !afkPaused) {
            synchronized (STATE_LOCK) {
                if (key.equals(activeProjectKey)) {
                    if (freshName != null && !freshName.isEmpty()) {
                        activeProjectName = freshName;
                    }
                    long total = TimerConfig.getProjectTotalSeconds(key) + 1L;
                    TimerConfig.setProjectTotalSeconds(key, total, activeProjectName);
                    long sess = sessionSecondsMap.getOrDefault(key, 0L) + 1L;
                    sessionSecondsMap.put(key, sess);
                    dirty = true;
                    dirtyTicks++;
                    if (dirtyTicks >= FLUSH_EVERY_SECONDS) {
                        flushLocked();
                    }
                }
            }
        } else if (dirty) {
            // Flush once right when pausing or going AFK so nothing is lost
            flushIfDirty();
        }

        SessionTimerHook.refreshAllViews();
    }

    public static boolean hasActiveProject() {
        synchronized (STATE_LOCK) {
            return activeProjectKey != null;
        }
    }

    public static Status getStatus() {
        synchronized (STATE_LOCK) {
            if (activeProjectKey == null) return Status.NO_PROJECT;
        }
        if (manualPaused) return Status.MANUAL_PAUSED;
        if (afkPaused) return Status.AFK_PAUSED;
        return Status.ACTIVE;
    }

    public static boolean isManualPaused() {
        return manualPaused;
    }

    public static void toggleManualPause() {
        manualPaused = !manualPaused;
        if (!manualPaused) {
            lastActivityMs = System.currentTimeMillis();
            afkPaused = false;
        } else {
            flushIfDirty();
        }
        SessionTimerHook.refreshAllViews();
    }

    public static long getActiveTotalSeconds() {
        synchronized (STATE_LOCK) {
            if (activeProjectKey == null) return 0L;
            return TimerConfig.getProjectTotalSeconds(activeProjectKey);
        }
    }

    public static long getActiveSessionSeconds() {
        synchronized (STATE_LOCK) {
            if (activeProjectKey == null) return 0L;
            return sessionSecondsMap.getOrDefault(activeProjectKey, 0L);
        }
    }

    public static void resetSessionTime() {
        synchronized (STATE_LOCK) {
            if (activeProjectKey != null) {
                sessionSecondsMap.put(activeProjectKey, 0L);
            }
        }
        SessionTimerHook.refreshAllViews();
    }

    public static void resetTotalTime() {
        synchronized (STATE_LOCK) {
            if (activeProjectKey != null) {
                TimerConfig.setProjectTotalSeconds(activeProjectKey, 0L, activeProjectName);
                dirty = true;
                flushLocked();
            }
        }
        SessionTimerHook.refreshAllViews();
    }

    public static void flushIfDirty() {
        synchronized (STATE_LOCK) {
            if (dirty) {
                flushLocked();
            }
        }
    }

    private static void flushLocked() {
        dirty = false;
        dirtyTicks = 0;
        try {
            TimerConfig.saveTimes();
        } catch (Throwable t) {
            Log.error("[project-session-timer] Failed to flush project times", t);
        }
    }

    public static String formatHMS(long totalSeconds) {
        if (totalSeconds < 0L) totalSeconds = 0L;
        long h = totalSeconds / 3600L;
        long m = (totalSeconds % 3600L) / 60L;
        long s = totalSeconds % 60L;
        return String.format("%02d:%02d:%02d", h, m, s);
    }

    // Package-private test helper for standalone JRE verification
    static void resetForTest() {
        synchronized (STATE_LOCK) {
            sessionSecondsMap.clear();
            activeProjectKey = null;
            activeProjectName = null;
            activeProjectRef = new WeakReference<>(null);
            dirty = false;
            dirtyTicks = 0;
        }
        manualPaused = false;
        afkPaused = false;
        lastActivityMs = System.currentTimeMillis();
    }
}
