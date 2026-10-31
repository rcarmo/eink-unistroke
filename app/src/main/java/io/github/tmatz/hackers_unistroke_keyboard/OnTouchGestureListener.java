package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnTouchListener;

abstract class OnTouchGestureListener
extends GestureDetector.SimpleOnGestureListener
implements OnTouchListener
{
    private final GestureDetector mGestureDetector;
    private int pointerId = -1;
    private int tool;

    public OnTouchGestureListener(Context context)
    {
        mGestureDetector = new GestureDetector(context, this);
    }

    public GestureDetector getGetGestureDetector()
    {
        return mGestureDetector;
    }

    public void cancel() {
        MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        mGestureDetector.onTouchEvent(cancel);
        cancel.recycle();
        pointerId = -1;
    }

    @Override public boolean onDown(MotionEvent e) { return true; }

    @Override
    public boolean onTouch(View view, MotionEvent e)
    {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            cancel();
            pointerId = e.getPointerId(0);
            tool = e.getToolType(0);
        }
        if (e.getPointerCount() != 1 || e.getPointerId(0) != pointerId
                || e.getToolType(0) != tool || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            cancel();
            return true;
        }
        boolean handled = mGestureDetector.onTouchEvent(e);
        if (e.getActionMasked() == MotionEvent.ACTION_UP) pointerId = -1;
        return handled;
    }
}

