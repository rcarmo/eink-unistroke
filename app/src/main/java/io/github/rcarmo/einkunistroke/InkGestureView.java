package io.github.rcarmo.einkunistroke;

import android.content.Context;
import android.gesture.GestureOverlayView;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import java.util.Locale;

/**
 * A single-pointer ink surface that never completes a cancelled/palm stroke.
 *
 * E-ink: GestureOverlayView rewinds its path the instant the pen lifts, usually
 * before the panel has finished showing the stroke. We keep a copy of the finished
 * stroke (including the final pen-up segment the framework omits) for INK_HOLD_MS,
 * then clear it in one refresh. The next pen-down clears it immediately.
 *
 * Where a vendor pen-ink backend is active (FirmwareInk), the tablet firmware draws
 * pen strokes itself and this view tells the backend when each stroke starts and ends.
 * On Hanvon this view does not draw pen strokes. On Supernote it draws them as well
 * (FirmwareInk.keyboardAlsoDraws). Finger strokes are always drawn here.
 *
 * Timing-only stroke statistics (no coordinates, no shapes) are kept in memory for
 * the setup screen, to tell held-back pen input from a held-back display.
 */
public class InkGestureView extends GestureOverlayView {
    static final long INK_HOLD_MS = 300; // v12: 700 ms felt slow on the Nomad

    /** Last stroke timing, in memory only. Never includes positions or recognised text. */
    static final class Stats {
        long durationMs;
        int moves;
        long maxDelayMs;
        int lateMoves;
        int screenUpdates;
        boolean firmware;
        boolean hybrid;
        boolean stylus;

        String summary() {
            String renderer = firmware ? "firmware" : "keyboard";
            String verdict;
            if (moves == 0) verdict = "no pen movement reported";
            else if (lateMoves * 2 > moves) verdict = "pen moves arrived late, in a burst: the firmware is holding pen input";
            else if (hybrid) verdict = "pen moves arrived live; the firmware drew ink under the nib and the keyboard drew the stroke behind it";
            else if (firmware && screenUpdates > 0) verdict = "the keyboard redrew during a firmware stroke, which can erase the firmware's ink";
            else if (firmware) verdict = "pen moves arrived live; the firmware drew the ink";
            else if (screenUpdates == 0) verdict = "pen moves arrived live but no screen update was drawn";
            else verdict = "pen moves arrived live and the keyboard drew while the pen was down";
            return String.format(Locale.ROOT,
                    "%s, %.2f s, %d moves, max delay %d ms, %d late, %d screen updates (%s drawing)%n→ %s",
                    stylus ? "Pen" : "Finger", durationMs / 1000f, moves, maxDelayMs, lateMoves,
                    screenUpdates, renderer, verdict);
        }
    }

    interface StatsListener { void onStroke(Stats stats); }

    private static Stats lastStats;
    private static StatsListener statsListener;

    static synchronized Stats lastStats() { return lastStats; }
    static synchronized void setStatsListener(StatsListener listener) { statsListener = listener; }

    private final Paint heldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path held;
    private final Runnable releaseHeld = () -> {
        if (held != null) { held = null; invalidate(); }
    };
    private boolean inputActive;
    private boolean suppressHold;
    private boolean tracking;
    private int pointerId = -1;
    private int tool;
    private Stats stroke;

    /** Set while a vendor backend may draw pen ink; null otherwise. */
    private FirmwareInk firmware;
    private boolean firmwareStroke;
    /** Supernote: the keyboard keeps drawing the stroke behind the firmware's ink. */
    private boolean keyboardAlsoDraws;

    public InkGestureView(Context context, AttributeSet attrs) {
        super(context, attrs);
        heldPaint.setStyle(Paint.Style.STROKE);
        heldPaint.setStrokeCap(Paint.Cap.ROUND);
        heldPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    boolean hasHeldInk() { return held != null; }
    void setFirmwareInk(FirmwareInk ink) { firmware = ink; }
    boolean isFirmwareStroke() { return firmwareStroke; }

    /** Cursor mode took over this touch: clear ink and do not hold its trail. */
    void clearForCursor() {
        clear(false);
        dropHeld();
        suppressHold = true;
    }
    private void dropHeld() {
        removeCallbacks(releaseHeld);
        if (held != null) { held = null; invalidate(); }
    }
    /*
     * While the firmware alone draws a pen stroke (Hanvon), this view does not redraw;
     * Android's gesture view invalidates on every move even with its trace hidden, and
     * those requests are dropped until pen-up. Version 18 did this on Supernote too, after
     * a Nomad showed only a short firmware trail; that was reported worse, so Supernote
     * now keeps drawing and redrawing its own ink (keyboardAlsoDraws).
     */
    /** Redraw requests that reached Android during the current stroke (tests). */
    int strokeRedraws;
    private boolean redrawAllowed() {
        if (firmwareStroke && !keyboardAlsoDraws) return false;
        if (tracking) strokeRedraws++;
        return true;
    }
    @Override public void invalidate() {
        if (redrawAllowed()) super.invalidate();
    }
    @SuppressWarnings("deprecation")
    @Override public void invalidate(android.graphics.Rect dirty) {
        if (redrawAllowed()) super.invalidate(dirty);
    }
    @SuppressWarnings("deprecation")
    @Override public void invalidate(int l, int t, int r, int b) {
        if (redrawAllowed()) super.invalidate(l, t, r, b);
    }
    @Override public void postInvalidateOnAnimation() {
        if (redrawAllowed()) super.postInvalidateOnAnimation();
    }

    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
        if (tracking && stroke != null) stroke.screenUpdates++;
        if (held != null) {
            heldPaint.setColor(getGestureColor());
            heldPaint.setStrokeWidth(getGestureStrokeWidth());
            canvas.drawPath(held, heldPaint);
        }
    }
    @Override protected void onDetachedFromWindow() {
        dropHeld();
        super.onDetachedFromWindow();
    }
    void setInputActive(boolean active) {
        if (!active) cancelInk();
        inputActive = active;
    }
    void cancelInk() {
        boolean hadStroke = tracking;
        tracking = false;
        pointerId = -1;
        stroke = null;
        if (hadStroke) {
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }
        cancelClearAnimation();
        clear(false);
        dropHeld();
        endFirmwareStroke(0);
    }
    /** Hand a finished or abandoned firmware stroke back for clearing; restore our own ink. */
    private void endFirmwareStroke(long holdMs) {
        if (!firmwareStroke) return;
        firmwareStroke = false;
        setGestureVisible(true);
        if (firmware != null) firmware.strokeEnded(holdMs);
        super.invalidate(); // catch up once, at pen-up, when the firmware ink is cleared anyway
    }
    /**
     * Pen hover tells the firmware backend where the pen is: leaving the writing area
     * pauses its ink (so a drag from the app is not inked), coming back resumes it.
     */
    @Override public boolean dispatchHoverEvent(MotionEvent event) { // public for tests
        try {
            if (firmware != null && inputActive && event.getPointerCount() > 0
                    && event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_HOVER_EXIT) firmware.penAway();
                else if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) firmware.penNear();
            }
        } catch (Throwable error) {
            CrashReports.caught(getContext(), "ink hover", error);
        }
        return super.dispatchHoverEvent(event);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        try {
            return dispatchInk(event);
        } catch (Throwable error) {
            CrashReports.caught(getContext(), "ink touch", error);
            inputActive = false; // Re-enabled by the next input-view start.
            try { cancelInk(); } catch (Throwable ignored) { tracking = false; pointerId = -1; }
            return true;
        }
    }
    private boolean dispatchInk(MotionEvent event) {
        int action = event.getActionMasked();
        if (!inputActive) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            cancelInk();
            if (event.getPointerCount() != 1) return true;
            tool = event.getToolType(0);
            if (tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_FINGER
                    && tool != MotionEvent.TOOL_TYPE_UNKNOWN) return true;
            pointerId = event.getPointerId(0);
            tracking = true;
            strokeRedraws = 0;
            suppressHold = false;
            stroke = new Stats();
            stroke.stylus = tool == MotionEvent.TOOL_TYPE_STYLUS;
            firmwareStroke = stroke.stylus && firmware != null && firmware.drawsStylus();
            stroke.firmware = firmwareStroke;
            keyboardAlsoDraws = firmwareStroke && firmware.keyboardAlsoDraws();
            stroke.hybrid = keyboardAlsoDraws;
            if (firmwareStroke && !keyboardAlsoDraws) {
                setGestureVisible(false);
            }
            if (firmwareStroke) {
                firmware.strokeStarted();
            }
            // Deliver every pen move as it happens instead of once per UI frame.
            requestUnbufferedDispatch(event);
        } else if (!tracking) return true;
        if (event.getPointerCount() != 1 || event.findPointerIndex(pointerId) != 0
                || event.getToolType(0) != tool || action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_POINTER_UP) {
            cancelInk();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelInk();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && stroke != null) {
            long delay = SystemClock.uptimeMillis() - event.getEventTime();
            stroke.moves++;
            stroke.maxDelayMs = Math.max(stroke.maxDelayMs, delay);
            if (delay > 150) stroke.lateMoves++;
        }
        Path finished = null;
        if (action == MotionEvent.ACTION_UP) {
            finished = new Path(getGesturePath());
            finished.lineTo(event.getX(), event.getY());
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP) {
            boolean firmwareDrew = firmwareStroke && !keyboardAlsoDraws;
            endFirmwareStroke(INK_HOLD_MS);
            if (firmwareDrew) finished = null; // the firmware's ink is cleared after the same hold
            Stats done = stroke;
            tracking = false;
            pointerId = -1;
            stroke = null;
            if (finished != null && inputActive && !suppressHold) {
                held = finished;
                removeCallbacks(releaseHeld);
                postDelayed(releaseHeld, INK_HOLD_MS);
                invalidate();
            }
            if (done != null) {
                done.durationMs = event.getEventTime() - event.getDownTime();
                publish(done);
            }
        }
        return handled;
    }

    private static void publish(Stats stats) {
        StatsListener listener;
        synchronized (InkGestureView.class) {
            lastStats = stats;
            listener = statsListener;
        }
        if (listener != null) listener.onStroke(stats);
    }
}
