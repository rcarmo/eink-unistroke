package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Vendor pen ink: the tablet firmware paints the pen stroke straight onto the
 * e-ink panel while the pen moves, which an ordinary app cannot do (see
 * docs/eink-research.md). The keyboard still reads the stroke from Android touch
 * events for recognition; firmware ink is only what the user sees.
 *
 * Opt-in, and only on devices where a known vendor interface is found:
 * Supernote (Nomad, Manta) or Hanvon/Penstar. Everywhere else detect() returns null
 * and the keyboard draws ink itself.
 *
 * Rules, because the keyboard floats over another app:
 * - ink is limited to the keyboard's writing area on screen;
 * - every exit path calls release(), which is idempotent and never throws;
 * - any vendor failure disables this backend until the process restarts.
 *
 * All vendor calls run in order on one worker thread. Public methods are main-thread only.
 */
abstract class FirmwareInk {
    static final String PREF = "ink_firmware";
    /** Wait for a moving or resizing panel to settle before re-sending its area. */
    static final long AREA_SETTLE_MS = 150;

    /** Screen geometry for one activation, in real display pixels. */
    static final class Area {
        final Rect rect;
        final int screenWidth, screenHeight, rotation;
        Area(Rect rect, int screenWidth, int screenHeight, int rotation) {
            this.rect = new Rect(rect);
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.rotation = rotation;
        }
        boolean same(Area other) {
            return other != null && rect.equals(other.rect) && screenWidth == other.screenWidth
                    && screenHeight == other.screenHeight && rotation == other.rotation;
        }
        @Override public String toString() {
            return String.format(Locale.ROOT, "%dx%d at %d,%d on %dx%d r%d", rect.width(), rect.height(),
                    rect.left, rect.top, screenWidth, screenHeight, rotation);
        }
    }

    private static FirmwareInk instance;
    private static boolean probed;

    /** The vendor backend for this device, or null. Probed once per process. */
    static synchronized FirmwareInk detect(Context context) {
        if (!probed) {
            probed = true;
            Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            try {
                instance = SupernoteFirmwareInk.probe(app);
                if (instance == null) instance = HanvonFirmwareInk.probe(app);
            } catch (Throwable error) {
                instance = null;
                probeNote = "probe failed: " + error.getClass().getSimpleName();
            }
        }
        return instance;
    }
    /** Why detection found nothing, for the setup screen. */
    static volatile String probeNote = "no Supernote or Hanvon pen interface found";

    static synchronized void setForTesting(FirmwareInk ink) { instance = ink; probed = true; }
    static synchronized void resetForTesting() { instance = null; probed = false; }

    private final Executor worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Area wanted;      // last area requested by the keyboard
    private Area applied;     // last area sent to the worker
    private boolean active;   // keyboard has an area claimed
    private volatile boolean failed;
    private volatile String lastError;
    private volatile String lastEvent = "not used yet";
    private int activations, releases, clears;
    private final Runnable applyArea = this::applyWanted;
    private final Runnable clearTask = this::clearNow;
    private boolean clearPending;

    protected FirmwareInk() { this(Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "firmware-ink");
        t.setDaemon(true);
        return t;
    })); }
    protected FirmwareInk(Executor worker) { this.worker = worker; }

    /** Short vendor name for the setup screen. */
    abstract String name();

    /**
     * True when the keyboard should keep drawing the stroke itself under the firmware's ink.
     * Supernote's overlay ink is erased by any screen update from ordinary apps, so only a
     * short trail stays visible; the keyboard's own ink fills in behind it.
     */
    boolean keyboardAlsoDraws() { return false; }
    /** Claim the pen (if not yet claimed) and limit ink to the area. Worker thread. */
    protected abstract void configure(Area area, boolean first) throws Exception;
    /** Wipe the firmware's ink. Worker thread, only while this keyboard owns the area. */
    protected abstract void clearInk() throws Exception;
    /** Stop painting and give the pen back. Worker thread. Must try every step. */
    protected abstract void releasePen() throws Exception;

    /** True while firmware ink should replace the keyboard's own stylus ink. */
    boolean drawsStylus() { return active && !failed; }
    boolean failed() { return failed; }

    /** Ink only inside this screen area. Repeated identical calls do nothing. */
    void activate(Area area) {
        if (failed || area == null || area.rect.isEmpty()) { release(); return; }
        if (active && area.same(wanted)) return;
        wanted = area;
        main.removeCallbacks(applyArea);
        if (!active) {
            active = true;
            activations++;
            applyWanted();
        } else {
            main.postDelayed(applyArea, AREA_SETTLE_MS);
        }
    }

    private void applyWanted() {
        if (!active || failed || wanted == null || wanted.same(applied)) return;
        final boolean first = applied == null;
        final Area area = wanted;
        applied = area;
        run(first ? "claimed " + area : "moved to " + area, () -> configure(area, first));
    }

    /** A pen stroke began in the writing area: keep the previous ink until this one ends. */
    void strokeStarted() {
        main.removeCallbacks(clearTask);
    }

    /**
     * How long firmware ink stays after pen-up, given the keyboard's own hold. The hold
     * exists so a slow panel can finish showing the stroke; a backend whose ink is already
     * on screen when the pen lifts can return 0.
     */
    protected long clearHoldMs(long keyboardHoldMs) { return keyboardHoldMs; }

    /** A pen stroke ended: wipe the firmware ink, after the hold if the backend needs one. */
    void strokeEnded(long holdMs) {
        if (!drawsStylus()) return;
        clearPending = true;
        main.removeCallbacks(clearTask);
        long hold = clearHoldMs(holdMs);
        if (hold <= 0) clearNow(); else main.postDelayed(clearTask, hold);
    }

    private void clearNow() {
        main.removeCallbacks(clearTask);
        if (!clearPending || !active || failed || applied == null) { clearPending = false; return; }
        clearPending = false;
        clears++;
        run(null, this::clearInk);
    }

    /** Stop painting everywhere. Safe to call at any time, any number of times. */
    void release() {
        main.removeCallbacks(applyArea);
        if (!active) { clearPending = false; main.removeCallbacks(clearTask); return; }
        // Wipe a just-finished stroke while the keyboard still owns the area.
        if (clearPending) clearNow();
        main.removeCallbacks(clearTask);
        boolean claimed = applied != null;
        active = false;
        wanted = null;
        applied = null;
        if (!claimed) return;
        releases++;
        worker.execute(() -> {
            try {
                releasePen();
                lastEvent = "released at " + SystemClock.uptimeMillis() / 1000 + " s";
            } catch (Throwable error) {
                fail("release", error);
            }
        });
    }

    private void run(String event, ThrowingRunnable step) {
        worker.execute(() -> {
            if (failed) return;
            try {
                step.run();
                if (event != null) lastEvent = event;
            } catch (Throwable error) {
                fail(event != null ? "configure" : "clear", error);
                try { releasePen(); } catch (Throwable ignored) { }
            }
        });
    }

    private void fail(String where, Throwable error) {
        failed = true;
        Throwable cause = error.getCause() != null && error instanceof java.lang.reflect.InvocationTargetException
                ? error.getCause() : error;
        lastError = where + ": " + cause.getClass().getSimpleName()
                + (cause.getMessage() != null ? " " + cause.getMessage() : "");
        main.post(() -> { active = false; clearPending = false; main.removeCallbacks(clearTask); });
    }

    /** One status paragraph for the setup screen. No positions of strokes, ever. */
    String status() {
        StringBuilder text = new StringBuilder(name());
        text.append(failed ? ": stopped after an error" : active ? ": active" : ": ready");
        text.append(String.format(Locale.ROOT, "%nClaims %d, releases %d, clears %d. Last: %s",
                activations, releases, clears, lastEvent));
        if (lastError != null) text.append("\nError: ").append(lastError);
        return text.toString();
    }

    interface ThrowingRunnable { void run() throws Exception; }
}
