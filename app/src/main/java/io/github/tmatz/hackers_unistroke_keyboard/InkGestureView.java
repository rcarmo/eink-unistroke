package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.gesture.GestureOverlayView;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;

/** A single-pointer ink surface that never completes a cancelled/palm stroke. */
public class InkGestureView extends GestureOverlayView {
    private boolean inputActive;
    private boolean tracking;
    private int pointerId = -1;
    private int tool;
    public InkGestureView(Context context, AttributeSet attrs) { super(context, attrs); }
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
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP) {
            tracking = false;
            pointerId = -1;
        }
        return handled;
    }
}
