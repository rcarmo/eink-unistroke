package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.gesture.GestureOverlayView;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;

/**
 * A single-pointer ink surface that never completes a cancelled/palm stroke.
 *
 * E-ink: GestureOverlayView rewinds its path the instant the pen lifts, usually
 * before the panel has finished showing the stroke. We keep a copy of the finished
 * stroke (including the final pen-up segment the framework omits) for INK_HOLD_MS,
 * then clear it in one refresh. The next pen-down clears it immediately.
 */
public class InkGestureView extends GestureOverlayView {
    static final long INK_HOLD_MS = 700;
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
    public InkGestureView(Context context, AttributeSet attrs) {
        super(context, attrs);
        heldPaint.setStyle(Paint.Style.STROKE);
        heldPaint.setStrokeCap(Paint.Cap.ROUND);
        heldPaint.setStrokeJoin(Paint.Join.ROUND);
    }
    boolean hasHeldInk() { return held != null; }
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
    @Override public void draw(Canvas canvas) {
        super.draw(canvas);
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
        if (hadStroke) {
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }
        cancelClearAnimation();
        clear(false);
        dropHeld();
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
        Path finished = null;
        if (action == MotionEvent.ACTION_UP) {
            finished = new Path(getGesturePath());
            finished.lineTo(event.getX(), event.getY());
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP) {
            tracking = false;
            pointerId = -1;
            if (finished != null && inputActive && !suppressHold) {
                held = finished;
                removeCallbacks(releaseHeld);
                postDelayed(releaseHeld, INK_HOLD_MS);
                invalidate();
            }
        }
        return handled;
    }
}
