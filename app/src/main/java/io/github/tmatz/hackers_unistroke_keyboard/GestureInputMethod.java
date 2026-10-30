package io.github.tmatz.hackers_unistroke_keyboard;

import android.gesture.Gesture;
import android.gesture.GestureOverlayView;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.view.inputmethod.*;

public class GestureInputMethod
extends InputMethodService
implements IKeyboardService
{

    private ApplicationResources resources;
    private ViewController mViewController;
    private final KeyboardViewModel mViewModel = new KeyboardViewModel(this);

    @Override
    public void onCreate()
    {
        setTheme(R.style.NomadTheme);
        super.onCreate();
        Log.i("NomadUnistroke", "service created");
        resources = new ApplicationResources(getApplicationContext());
        mViewController = new ViewController();
    }

    @Override
    public void onDestroy()
    {
        stopGestures();
        Log.i("NomadUnistroke", "service destroyed");
        super.onDestroy();
    }

    @Override
    public void onBindInput() {
        super.onBindInput();
    }

    @Override
    public void onUnbindInput() {
        stopGestures();
        super.onUnbindInput();
    }

    @Override
    public View onCreateInputView()
    {
        View view = mViewController.onCreateInputView();
        return view;
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting)
    {
        super.onStartInput(attribute, restarting);
        stopGestures();
        if (!restarting) mViewModel.clearState();
        Log.i("NomadUnistroke", "start input; restarting=" + restarting);
        updateView();
    }

    @Override
    public void onFinishInput() {
        stopGestures();
        super.onFinishInput();
     }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting)
    {
        super.onStartInputView(info, restarting);
        updateView();
        Log.i("NomadUnistroke", "input view started");
    }

    @Override
    public void onFinishInputView(boolean finishingInput)
    {
        stopGestures();
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onWindowHidden() {
        stopGestures();
        super.onWindowHidden();
        // Nomad profile: no background notifications or broadcast receiver.
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
    }

    // Pen tablets still need a soft keyboard if Android reports physical keys.
    @Override
    public boolean onEvaluateInputViewShown() {
        super.onEvaluateInputViewShown();
        return true;
    }

    @Override
    public boolean onEvaluateFullscreenMode() { return false; }

    private void stopGestures() {
        if (mViewController != null) mViewController.cancelGestures();
    }

    public void updateView() {
        if (mViewController != null) mViewController.update();
    }

    private int getEditorAction()
    {
        EditorInfo info = getCurrentInputEditorInfo();
        return info == null ? EditorInfo.IME_ACTION_NONE
            : info.imeOptions & (EditorInfo.IME_MASK_ACTION | EditorInfo.IME_FLAG_NO_ENTER_ACTION);
    }

    public boolean isEditorActionRequested()
    {
        int action = getEditorAction();

        if ((action & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0)
        {
            return false;
        }

        switch (action)
        {
            case EditorInfo.IME_ACTION_NONE:
            case EditorInfo.IME_ACTION_UNSPECIFIED:
                return false;

            default:
                return true;
        }
    }

    public void performEditorAction()
    {
        InputConnection connection = getCurrentInputConnection();
        if (connection != null) connection.performEditorAction(getEditorAction());
    }

    public void showInputMethodPicker()
    {
        InputMethodManager manager = (InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null)
        {
            manager.showInputMethodPicker();
        }
    }

    public void sendText(String str)
    {
        InputConnection connection = getCurrentInputConnection();
        if (connection == null) {
            Log.w("NomadUnistroke", "text ignored: editor disconnected");
            return;
        }
        connection.commitText(str, 1);
        updateView();
    }

    public void sendKey(int action, int keyCode, int metaState)
    {
        long time = SystemClock.uptimeMillis();
        KeyEvent event = new KeyEvent(time, time, action, keyCode, 0, metaState);
        InputConnection connection = getCurrentInputConnection();
        if (connection != null) connection.sendKeyEvent(event);
    }

    public void sendKeyRepeat(int keyCode, int metaState)
    {
        long time = SystemClock.uptimeMillis();
        KeyEvent event = new KeyEvent(time, time, KeyEvent.ACTION_DOWN, keyCode, 1, metaState);
        InputConnection connection = getCurrentInputConnection();
        if (connection != null) connection.sendKeyEvent(event);
    }

    private boolean vibrate(boolean strong) {
        // Nomad profile: no haptics or vibrator permission.
        return false;
    }

    private static class KeyEventUtils
    {
        public static int keyCodeFromTag(String tag)
        {
            return KeyEvent.keyCodeFromString("KEYCODE_" + tag.toUpperCase());
        }
    }

    private class ViewController
    {
        private ViewGroup mCenterPanel;
        private Button mButtonShift;
        private Button mButtonCtrl;
        private Button mButtonAlt;
        private final InfoView mInfoView = new InfoView();
        private final List<OnTouchKeyListener> keyListeners = new ArrayList<>();
        private OnTouchCursorGestureListener cursorListener;

        public void cancelGestures() {
            for (OnTouchKeyListener listener : keyListeners) listener.cancel();
            if (cursorListener != null) cursorListener.cancel();
        }

        public View onCreateInputView()
        {
            cancelGestures();
            keyListeners.clear();
            final View mainView = getLayoutInflater().inflate(R.layout.input_method, null);
            if (Build.VERSION.SDK_INT >= 29) mainView.setForceDarkAllowed(false);

            setupMainView(mainView);
            setupKeyboardView(mainView);
            setupExtendKey(mainView);
            mInfoView.setup(mainView);

            update();

            return mainView;
        }

        private void setupMainView(View view)
        {
            mCenterPanel = view.findViewById(R.id.center_panel);
            mButtonShift = view.findViewById(R.id.button_shift);
            mButtonCtrl = view.findViewById(R.id.button_ctrl);
            mButtonAlt = view.findViewById(R.id.button_alt);

            setupGestureOverlays(view);
            setupButtonKey(view, R.id.button_shift);
            setupButtonKey(view, R.id.button_ctrl);
            setupButtonKey(view, R.id.button_alt);
            setupButtonKey(view, R.id.button_del);
            setupButtonKey(view, R.id.button_enter);
        }

        private void setupKeyboardView(final View view)
        {
            setupButtonKey(view, R.id.keyboard_button_h);
            setupButtonKey(view, R.id.keyboard_button_j);
            setupButtonKey(view, R.id.keyboard_button_k);
            setupButtonKey(view, R.id.keyboard_button_l);
            setupButtonKey(view, R.id.keyboard_button_z);
            setupButtonKey(view, R.id.keyboard_button_x);
            setupButtonKey(view, R.id.keyboard_button_c);
            setupButtonKey(view, R.id.keyboard_button_v);
            setupButtonKey(view, R.id.keyboard_button_home);
            setupButtonKey(view, R.id.keyboard_button_move_end);
            setupButtonKey(view, R.id.keyboard_button_dpad_left);
            setupButtonKey(view, R.id.keyboard_button_dpad_right);
            setupButtonKey(view, R.id.keyboard_button_dpad_up);
            setupButtonKey(view, R.id.keyboard_button_dpad_down);
            setupButtonKey(view, R.id.keyboard_button_forward_del);
        }

        private void setupGestureOverlays(View view)
        {
            final GestureOverlayView overlay = view.findViewById(R.id.gestures_overlay);
            final GestureOverlayView overlayNum = view.findViewById(R.id.gestures_overlay_num);

            overlay.addOnGestureListener(
                new OnGestureUnistrokeListener(GestureStore.FLAG_CATEGORY_ALPHABET)
                {
                    @Override
                    public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
                    {
                        mViewController.setAlphabetActive();
                        super.onGestureEnded(overlay, e);
                        overlay.clear(false);
                    }
                });

            overlayNum.addOnGestureListener(
                new OnGestureUnistrokeListener(GestureStore.FLAG_CATEGORY_NUMBER)
                {
                    @Override
                    public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
                    {
                        mViewController.setNumberActive();
                        super.onGestureEnded(overlay, e);
                        overlay.clear(false);
                    }
                });

            final OnTouchCursorGestureListener onTouchCursorGestureListener =
                new GestureAreaOnTouchCursorGestureListener(resources, overlay, overlayNum);

            cursorListener = onTouchCursorGestureListener;
            overlay.setOnTouchListener(onTouchCursorGestureListener);
            overlayNum.setOnTouchListener(onTouchCursorGestureListener);
        }

        private void setupExtendKey(final View view)
        {
            final View keyboardArea = view.findViewById(R.id.keyboard_area);
            final View gestureArea = view.findViewById(R.id.gesture_area);
            final Button extendKey = view.findViewById(R.id.button_key);

            keyboardArea.setVisibility(View.INVISIBLE);

            extendKey.setOnTouchListener(
                new OnTouchGestureListener(view.getContext())
                {
                    @Override
                    public boolean onSingleTapUp(MotionEvent e)
                    {
                        toggleKeyboadOn();
                        return true;
                    }

                    @Override
                    public void onLongPress(MotionEvent e)
                    {
                        showInputMethodPicker();
                    }

                    private void toggleKeyboadOn()
                    {
                        if (keyboardArea.getVisibility() == View.VISIBLE)
                        {
                            keyboardArea.setVisibility(View.INVISIBLE);
                            gestureArea.setVisibility(View.VISIBLE);
                        }
                        else
                        {
                            keyboardArea.setVisibility(View.VISIBLE);
                            gestureArea.setVisibility(View.INVISIBLE);
                        }
                    }
                });
        }

        private void setupButtonKey(View rootView, int id)
        {
            final Button button = rootView.findViewById(id);
            final String tag = (String)button.getTag();
            final int keyCode = KeyEventUtils.keyCodeFromTag(tag);
            if (keyCode != KeyEvent.KEYCODE_UNKNOWN)
            {
                OnTouchKeyListener listener =
                    new OnTouchKeyListener(GestureInputMethod.this, resources, keyCode)
                    {
                        @Override
                        protected void onKeyDown(int keyCode)
                        {
                            mViewModel.keyDown(keyCode);
                        }

                        @Override
                        protected void onKeyUp(int keyCode)
                        {
                            mViewModel.keyUp(keyCode);
                        }

                        @Override
                        protected void onKeyRepeat(int keyCode)
                        {
                            mViewModel.keyRepeat(keyCode);
                        }

                        @Override
                        protected void onFlick(int keyCode, FlickDirection direction)
                        {
                            if (keyCode == KeyEvent.KEYCODE_DEL && direction == FlickDirection.FLICK_LEFT)
                            {
                                mViewModel.key(KeyEvent.KEYCODE_FORWARD_DEL);
                            }
                            else if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT && direction == FlickDirection.FLICK_RIGHT)
                            {
                                mViewModel.setShiftOn(false);
                            }
                            else
                            {
                                mViewModel.key(keyCode);
                            }
                        }
                    };
                keyListeners.add(listener);
                button.setOnTouchListener(listener);
            }
        }

        public void update()
        {
            // Editors may start before Android creates the input view.
            if (mButtonShift == null) return;
            if (mViewModel.isCapsLockOn())
            {
                mButtonShift.setBackgroundResource(R.drawable.button_locked);
            }
            else
            {
                mButtonShift.setBackgroundResource(mViewModel.isShiftOn() ? R.drawable.button_active : R.drawable.button);
            }

            mButtonCtrl.setBackgroundResource(mViewModel.isCtrlOn() ? R.drawable.button_active : R.drawable.button);
            mButtonAlt.setBackgroundResource(mViewModel.isAltOn() ? R.drawable.button_active : R.drawable.button);
            mInfoView.setText(mViewModel.isSpecialOn() ? "special" : "");
        }

        public void setAlphabetActive()
        {
            mInfoView.setAlphabetActive();
        }

        public void setNumberActive()
        {
            mInfoView.setNumberActive();
        }

        public RectF getCenterRect()
        {
            return ViewUtils.getViewRect(mCenterPanel);
        }

        private class InfoView
        {
            private TextView mInfo;
            private TextView mInfoNum;
            private TextView mInfoCurrent;

            public void setup(View view)
            {
                mInfo = view.findViewById(R.id.info);
                mInfoNum = view.findViewById(R.id.info_num);
                mInfoCurrent = mInfo;
            }

            public void setText(String text)
            {
                mInfoView.mInfoCurrent.setText(text);
            }

            public void setAlphabetActive()
            {
                setActiveInfo(mInfo);
            }

            public void setNumberActive()
            {
                setActiveInfo(mInfoNum);
            }

            private void setActiveInfo(TextView info)
            {
                if (!mInfoView.mInfoCurrent.equals(info))
                {
                    info.setText(mInfoView.mInfoCurrent.getText());
                    mInfoView.mInfoCurrent.setText("");
                    mInfoView.mInfoCurrent = info;
                }
            }
        }

        private class OnGestureUnistrokeListener
        extends GestureOverlayViewOnGestureListener
        {
            private final int category;

            public OnGestureUnistrokeListener(int category)
            {
                this.category = category;
            }

            @Override
            public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
            {
                Gesture gesture = overlay.getGesture();
                PredictionResult prediction = resources.gestures.recognize(gesture, makeFlags());
                if (prediction.score == 0)
                {
                    vibrate(true);
                    return;
                }

                int keyCode = KeyEventUtils.keyCodeFromTag(prediction.name);
                if (keyCode == KeyEvent.KEYCODE_UNKNOWN)
                {
                    mViewModel.sendText(prediction.name);
                }
                else
                {
                    mViewModel.key(keyCode);
                }
            }

            private int makeFlags()
            {
                int flags;

                if (mViewModel.isSpecialOn())
                {
                    flags = GestureStore.FLAG_CATEGORY_SPECIAL;
                }
                else
                {
                    flags = this.category | GestureStore.FLAG_CATEGORY_CONTROL;
                }

                if (mViewModel.isCtrlOn() || mViewModel.isAltOn())
                {
                    flags |= GestureStore.FLAG_STRICT;
                }

                return flags;
            }
        }

        private class GestureAreaOnTouchCursorGestureListener
        extends OnTouchCursorGestureListener
        {
            private final GestureOverlayView[] overlay;

            public GestureAreaOnTouchCursorGestureListener(ApplicationResources resources, GestureOverlayView ...overlay)
            {
                super(resources);
                this.overlay = overlay;
            }

            @Override
            protected boolean isSpecialOn()
            {
                return mViewModel.isSpecialOn();
            }

            @Override
            protected boolean isModifierOn()
            {
                return mViewModel.isCtrlOn() || mViewModel.isAltOn();
            }

            @Override
            protected void onKey(int keyCode)
            {
                mViewModel.key(keyCode);
            }

            @Override
            protected RectF getBounds()
            {
                return getCenterRect();
            }

            @Override
            protected void onStart()
            {
                mViewController.update();

                if (!vibrate(false))
                {
                    Toast.makeText(GestureInputMethod.this, "cursor mode", Toast.LENGTH_SHORT).show();
                }

                for (GestureOverlayView v: overlay)
                {
                    v.clear(false);
                }

                super.onStart();
            }
        };
    }
}

