package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnTouchListener;

public class OnTouchKeyListener
implements OnTouchListener
{
    public enum FlickDirection
    {
        FLICK_LEFT,
        FLICK_RIGHT,
        FLICK_UP,
        FLICK_DOWN,
    }

    private final ApplicationResources resources;
    private final int keyCode;
    private final PrivateKeyGestureDetector detector;

    public OnTouchKeyListener(Context context, ApplicationResources resources, int keyCode)
    {
        this.resources = resources;
        this.keyCode = keyCode;
        this.detector = new PrivateKeyGestureDetector(context);
    }

    protected void onKeyDown(int keyCode)
    {
        // override
    }

    protected void onKeyUp(int keyCode)
    {
        // override
    }

    protected void onKeyRepeat(int keyCode)
    {
        // override
    }

    protected void onFlick(int keyCode, FlickDirection direction)
    {
        // override
    }

    @Override
    public boolean onTouch(View view, MotionEvent e)
    {
        return detector.onTouchEvent(view, e);
    }

    public void cancel() { detector.cancel(); }

    private class PrivateKeyGestureDetector
    extends GestureDetector.SimpleOnGestureListener
    implements Runnable
    {
        private final GestureDetector gestureDetector;
        private View mView;
        public boolean mLongPress = false;
        private int pointerId = -1;
        private int tool;

        public PrivateKeyGestureDetector(Context context)
        {
            this.gestureDetector = new GestureDetector(context, this);
        }

        @Override
        public void run()
        {
            View owner = mView;
            try {
                if (mView == null || !mLongPress) return;
                onKeyRepeat(keyCode);
                if (mView != null) mView.postDelayed(this, resources.KEYREPEAT_DELAY_MS);
            } catch (Throwable error) {
                if (owner != null) CrashReports.caught(owner.getContext(), "key repeat", error);
                try { cancel(); } catch (Throwable ignored) {}
            }
        }

        public boolean onTouchEvent(View view, MotionEvent e)
        {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                cancel();
                pointerId = e.getPointerId(0);
                tool = e.getToolType(0);
            }
            if (e.getPointerCount() != 1 || e.getPointerId(0) != pointerId || e.getToolType(0) != tool || e.getActionMasked() == MotionEvent.ACTION_CANCEL
                    || e.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
                gestureDetector.onTouchEvent(e);
                cancel();
                return true;
            }
            boolean result = gestureDetector.onTouchEvent(e);
            switch (e.getActionMasked())
            {
                case MotionEvent.ACTION_DOWN:
                    if (result)
                    {
                        onDown(view);
                    }
                    break;

                case MotionEvent.ACTION_UP:
                    onUp();
                    break;

                default:
                    break;
            }
            return result;
        }

        private void onDown(View view)
        {
            mView = view;
            mLongPress = false;
        }

        public void cancel() {
            boolean release = mLongPress;
            mLongPress = false;
            if (mView != null) {
                // Cancel GestureDetector's pending long-press/double-tap work too.
                MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
                gestureDetector.onTouchEvent(cancel);
                cancel.recycle();
                mView.removeCallbacks(this);
            }
            mView = null;
            pointerId = -1;
            if (release) onKeyUp(keyCode);
        }

        private void onUp()
        {
            if (mView == null)
            {
                return;
            }

            if (mLongPress)
            {
                onKeyUp(keyCode);
                if (mView != null) mView.removeCallbacks(this);
            }

            mLongPress = false;
            mView = null;
            pointerId = -1;
        }

        @Override
        public boolean onDown(MotionEvent e)
        {
            return true;
        }

        @Override
        public boolean onSingleTapUp(MotionEvent e)
        {
            onKeyDown(keyCode);
            onKeyUp(keyCode);
            return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent e)
        {
            onKeyDown(keyCode);
            onKeyUp(keyCode);
            return true;
        }

        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY)
        {
            return false;
        }

        @Override
        public void onLongPress(MotionEvent e)
        {
            if (mView == null) return;
            mLongPress = true;
            onKeyDown(keyCode);
            if (mView != null && !KeyEvent.isModifierKey(keyCode))
            {
                mView.postDelayed(this, resources.KEYREPEAT_DELAY_MS);
            }
        }

        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY)
        {
            onFlick(keyCode, getFlickDirection(velocityX, velocityY));
            return true;
        }

        private FlickDirection getFlickDirection(float vx, float vy)
        {
            if (Math.abs(vx) > Math.abs(vy))
            {
                return (vx < 0) ? FlickDirection.FLICK_LEFT : FlickDirection.FLICK_RIGHT;
            }
            else
            {
                return (vy < 0) ? FlickDirection.FLICK_UP : FlickDirection.FLICK_DOWN;
            }
        }
    }
}

