package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.gesture.GestureOverlayView;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.ViewGroup;
import java.util.Locale;

/**
 * A single-pointer ink surface that never completes a cancelled/palm stroke.
 *
 * E-ink: GestureOverlayView rewinds its path the instant the pen lifts, usually
 * before the panel has finished showing the stroke. We keep a copy of the finished
 * stroke (including the final pen-up segment the framework omits) for INK_HOLD_MS,
 * then clear it in one refresh. The next pen-down clears it immediately.
 *
 * Two ways to put ink on screen while the pen moves:
 * - standard: the view redraws through the normal UI frame (default);
 * - direct: a transparent on-top SurfaceView that is drawn and posted straight from
 *   each pen event, bypassing the view-tree frame. Used only once its surface exists;
 *   until then (or if it is destroyed) standard drawing continues.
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
        boolean direct;
        boolean stylus;

        String summary() {
            String renderer = direct ? "direct surface" : "standard";
            String verdict;
            if (moves == 0) verdict = "no pen movement reported";
            else if (lateMoves * 2 > moves) verdict = "pen moves arrived late, in a burst: the firmware is holding pen input";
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
        if (held != null) { held = null; invalidate(); renderDirect(null); }
    };
    private boolean inputActive;
    private boolean suppressHold;
    private boolean tracking;
    private int pointerId = -1;
    private int tool;
    private Stats stroke;

    private boolean directWanted;
    private SurfaceView direct;
    private boolean directReady;

    public InkGestureView(Context context, AttributeSet attrs) {
        super(context, attrs);
        heldPaint.setStyle(Paint.Style.STROKE);
        heldPaint.setStrokeCap(Paint.Cap.ROUND);
        heldPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    boolean hasHeldInk() { return held != null; }
    boolean isDirectRequested() { return directWanted; }
    boolean isDirectDrawing() { return directWanted && directReady; }

    /** Switch between standard and direct-surface ink. Safe to call repeatedly. */
    void setDirectInk(boolean wanted) {
        if (wanted == directWanted) return;
        directWanted = wanted;
        if (wanted) {
            direct = new InkSurface(getContext());
            direct.setZOrderOnTop(true);
            direct.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            direct.getHolder().addCallback(new SurfaceHolder.Callback() {
                @Override public void surfaceCreated(SurfaceHolder holder) {
                    directReady = true;
                    setGestureVisible(false);
                    renderDirect(held);
                }
                @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                    renderDirect(held);
                }
                @Override public void surfaceDestroyed(SurfaceHolder holder) {
                    directReady = false;
                    setGestureVisible(true);
                }
            });
            direct.setFocusable(false);
            direct.setClickable(false);
            addView(direct, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            directReady = false;
            setGestureVisible(true);
            if (direct != null) removeView(direct);
            direct = null;
        }
        invalidate();
    }

    /**
     * The direct-ink layer must never size the keyboard. A plain SurfaceView reports
     * all the space it is offered (v11: the keyboard filled the screen on the Nomad),
     * so it measures as nothing and is laid out to exactly cover this view.
     */
    static final class InkSurface extends SurfaceView {
        InkSurface(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(exact(widthSpec), exact(heightSpec));
        }
        private static int exact(int spec) {
            return MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(spec) : 0;
        }
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (direct != null) {
            int w = right - left, h = bottom - top;
            direct.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            direct.layout(0, 0, w, h);
        }
    }

    /** Draw the given path (or nothing) into the direct surface and post it now. */
    private void renderDirect(Path path) {
        if (!isDirectDrawing() || direct == null) return;
        SurfaceHolder holder = direct.getHolder();
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas == null) return;
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            if (path != null) {
                heldPaint.setColor(getGestureColor());
                heldPaint.setStrokeWidth(getGestureStrokeWidth());
                canvas.drawPath(path, heldPaint);
            }
        } catch (RuntimeException ignored) {
            // Surface went away mid-frame; standard drawing resumes via surfaceDestroyed.
        } finally {
            if (canvas != null) {
                try { holder.unlockCanvasAndPost(canvas); } catch (RuntimeException ignored) { }
            }
        }
        if (tracking && stroke != null) stroke.screenUpdates++;
    }

    /** Cursor mode took over this touch: clear ink and do not hold its trail. */
    void clearForCursor() {
        clear(false);
        dropHeld();
        renderDirect(null);
        suppressHold = true;
    }
    private void dropHeld() {
        removeCallbacks(releaseHeld);
        if (held != null) { held = null; invalidate(); }
    }
    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
        if (tracking && stroke != null && !isDirectDrawing()) stroke.screenUpdates++;
        if (held != null && !isDirectDrawing()) {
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
        renderDirect(null);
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
            suppressHold = false;
            stroke = new Stats();
            stroke.direct = isDirectDrawing();
            stroke.stylus = tool == MotionEvent.TOOL_TYPE_STYLUS;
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
        if (action == MotionEvent.ACTION_MOVE && tracking && !suppressHold) {
            renderDirect(getGesturePath());
        }
        if (action == MotionEvent.ACTION_UP) {
            Stats done = stroke;
            tracking = false;
            pointerId = -1;
            stroke = null;
            if (finished != null && inputActive && !suppressHold) {
                held = finished;
                removeCallbacks(releaseHeld);
                postDelayed(releaseHeld, INK_HOLD_MS);
                invalidate();
                renderDirect(held);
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
