package io.github.rcarmo.einkunistroke;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Root of the input view. Docked: wraps the keyboard panel at full width. Floating:
 * takes all height the IME window may use and places a narrower panel at a stored
 * position, expressed as fractions of the free space so it survives rotation and
 * resizing. Only the panel is touchable and it never resizes the app underneath;
 * GestureInputMethod.onComputeInsets reports that to Android.
 */
public class FloatingKeyboardLayout extends FrameLayout {
    private boolean floating;
    private float fractionX = 0.5f;
    private float fractionY = 1f;
    private final int maxFloatingWidth;
    private final int margin;

    public FloatingKeyboardLayout(Context context) { this(context, null); }

    public FloatingKeyboardLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        maxFloatingWidth = context.getResources().getDimensionPixelSize(R.dimen.floating_max_width);
        margin = context.getResources().getDimensionPixelSize(R.dimen.floating_margin);
        setClipChildren(true);
        setWillNotDraw(true); // Transparent root: nothing outside the panel is painted.
    }

    /** Told when a pen touch anywhere in the keyboard window starts and ends. */
    interface PenTouchListener { void onPenTouch(boolean started); }
    private PenTouchListener penTouchListener;
    void setPenTouchListener(PenTouchListener listener) { penTouchListener = listener; }

    /**
     * Firmware pen ink can mark the writing area during a pen drag that began elsewhere
     * in the window (a key, the bar, the drag grip). The listener hears every pen touch
     * before and after the views do, so such ink can be cleared at pen-up.
     */
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        int action = event.getActionMasked();
        PenTouchListener listener = penTouchListener;
        if (listener != null && action == android.view.MotionEvent.ACTION_DOWN
                && event.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_STYLUS) {
            listener.onPenTouch(true);
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (listener != null && (action == android.view.MotionEvent.ACTION_UP
                || action == android.view.MotionEvent.ACTION_CANCEL)) {
            listener.onPenTouch(false);
        }
        return handled;
    }

    boolean isFloating() { return floating; }

    void setFloating(boolean value, float x, float y) {
        floating = value;
        fractionX = clamp(x);
        fractionY = clamp(y);
        requestLayout();
    }

    float fractionX() { return fractionX; }
    float fractionY() { return fractionY; }

    private View panel() { return getChildCount() == 0 ? null : getChildAt(0); }

    /** Move the floating panel by a pixel delta, clamped inside the window. */
    void moveBy(float dx, float dy) {
        View panel = panel();
        if (!floating || panel == null) return;
        int freeX = Math.max(0, getWidth() - panel.getWidth() - 2 * margin);
        int freeY = Math.max(0, getHeight() - panel.getHeight() - 2 * margin);
        if (freeX > 0) fractionX = clamp(fractionX + dx / freeX);
        if (freeY > 0) fractionY = clamp(fractionY + dy / freeY);
        requestLayout();
    }

    /** Panel bounds in this view's coordinates. */
    void panelBounds(Rect out) {
        View panel = panel();
        if (panel == null) out.setEmpty();
        else out.set(panel.getLeft(), panel.getTop(), panel.getRight(), panel.getBottom());
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        View panel = panel();
        if (!floating || panel == null || MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
            super.onMeasure(widthSpec, heightSpec);
            return;
        }
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        int panelWidth = Math.max(0, Math.min(width - 2 * margin, maxFloatingWidth));
        panel.measure(MeasureSpec.makeMeasureSpec(panelWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, height - 2 * margin), MeasureSpec.AT_MOST));
        setMeasuredDimension(width, Math.max(height, panel.getMeasuredHeight()));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        View panel = panel();
        if (!floating || panel == null) {
            super.onLayout(changed, left, top, right, bottom);
            return;
        }
        int w = panel.getMeasuredWidth(), h = panel.getMeasuredHeight();
        int freeX = Math.max(0, (right - left) - w - 2 * margin);
        int freeY = Math.max(0, (bottom - top) - h - 2 * margin);
        int x = margin + Math.round(fractionX * freeX);
        int y = margin + Math.round(fractionY * freeY);
        panel.layout(x, y, x + w, y + h);
    }

    private static float clamp(float value) {
        if (Float.isNaN(value)) return 0.5f;
        return Math.max(0f, Math.min(1f, value));
    }
}
