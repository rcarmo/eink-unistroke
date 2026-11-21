package io.github.rcarmo.einkunistroke;

import android.gesture.Gesture;
import android.gesture.GestureOverlayView;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.content.res.Configuration;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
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
    private final EditorSession session = new EditorSession();
    private boolean inputViewActive;
    private boolean stopping;

    @Override
    public void onCreate()
    {
        setTheme(R.style.EinkImeTheme);
        super.onCreate();
        CrashReports.install(this);
        ImeDiagnostics.record(this, "service created");
        guard("create", () -> {
            if (Build.VERSION.SDK_INT >= 29 && getWindow() != null && getWindow().getWindow() != null) {
                getWindow().getWindow().getDecorView().setForceDarkAllowed(false);
            }
        });
        resources = new ApplicationResources(getApplicationContext());
        mViewController = new ViewController();
        getSharedPreferences(LAYOUT_PREFS, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(inkModeListener);
    }


    /** Strong reference: SharedPreferences keeps listeners weakly. */
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener inkModeListener =
        (prefs, key) -> {
            if (FirmwareInk.PREF.equals(key)) guard("ink mode", () -> mViewController.applyInkMode());
        };

    @Override
    public void onDestroy()
    {
        guard("destroy", () -> {
            getSharedPreferences(LAYOUT_PREFS, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(inkModeListener);
            stopGestures();
            session.end();
            ImeDiagnostics.record(this, "service destroyed");
        });
        super.onDestroy();
    }

    @Override
    public void onUnbindInput() {
        guard("unbind", () -> {
            stopGestures();
            session.end();
            ImeDiagnostics.record(this, "input unbound");
        });
        super.onUnbindInput();
    }

    @Override
    public View onCreateInputView()
    {
        try {
            return mViewController.onCreateInputView();
        } catch (Throwable error) {
            contain("create input view", error);
            return failureView();
        }
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting)
    {
        guard("start input cleanup", this::stopGestures);
        super.onStartInput(attribute, restarting);
        guard("start input", () -> {
            session.start(getCurrentInputConnection(), attribute);
            mViewModel.clearState();
            ImeDiagnostics.record(this, "input started; restart=" + restarting + "; session=" + session.generation());
            updateView();
        });
    }

    @Override
    public void onFinishInput() {
        guard("finish input", () -> {
            stopGestures();
            session.end();
            ImeDiagnostics.record(this, "input finished");
        });
        super.onFinishInput();
     }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting)
    {
        super.onStartInputView(info, restarting);
        guard("start input view", () -> {
            activateInputView();
            updateView();
            ImeDiagnostics.record(this, "input view started");
        });
    }

    @Override
    public void onFinishInputView(boolean finishingInput)
    {
        guard("finish input view", () -> {
            stopGestures();
            ImeDiagnostics.record(this, "input view finished");
        });
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onWindowHidden() {
        guard("window hidden", () -> {
            stopGestures();
            ImeDiagnostics.record(this, "window hidden");
        });
        super.onWindowHidden();
        // E-ink profile: no background notifications or broadcast receiver.
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        guard("window shown", () -> {
            activateInputView();
            ImeDiagnostics.record(this, "window shown");
        });
    }

    // Pen tablets still need a soft keyboard if Android reports physical keys.
    @Override
    public boolean onEvaluateInputViewShown() {
        super.onEvaluateInputViewShown();
        return true;
    }

    @Override
    public boolean onEvaluateFullscreenMode() { return false; }

    @Override public boolean onShowInputRequested(int flags, boolean configChange) {
        boolean framework = super.onShowInputRequested(flags, configChange);
        final boolean[] allowed = {framework};
        guard("show request", () -> {
            // Android also rejects implicit show requests for hardware-key configurations
            // independently of onEvaluateInputViewShown(). Accept an actual text-editor
            // request on this pen tablet; never initiate a show/reselection ourselves.
            EditorInfo info = getCurrentInputEditorInfo();
            if (!allowed[0] && info != null && info.inputType != android.text.InputType.TYPE_NULL
                    && getResources().getConfiguration().keyboard != Configuration.KEYBOARD_NOKEYS
                    && !onEvaluateFullscreenMode()) allowed[0] = true;
            ImeDiagnostics.record(this, "show requested; allowed=" + allowed[0] + "; config=" + configChange);
        });
        return allowed[0];
    }
    @Override public void onConfigurationChanged(Configuration config) {
        guard("configuration", () -> {
            stopGestures();
            ImeDiagnostics.record(this, "configuration changed; orientation=" + config.orientation);
        });
        super.onConfigurationChanged(config);
    }

    static final String LAYOUT_PREFS = "keyboard_layout";
    private FloatingKeyboardLayout floatingRoot;
    private final android.graphics.Rect panelRect = new android.graphics.Rect();
    private final int[] rootLocation = new int[2];

    /**
     * Floating mode: the IME window covers the screen but only the panel is touchable,
     * and the app is not resized or panned (content/visible insets at the window bottom).
     */
    @Override
    public void onComputeInsets(Insets outInsets)
    {
        super.onComputeInsets(outInsets);
        guard("insets", () -> {
            FloatingKeyboardLayout root = floatingRoot;
            if (root == null || !root.isFloating() || !root.isAttachedToWindow() || root.getHeight() == 0) return;
            View decor = getWindow().getWindow().getDecorView();
            root.getLocationInWindow(rootLocation);
            root.panelBounds(panelRect);
            panelRect.offset(rootLocation[0], rootLocation[1]);
            outInsets.contentTopInsets = decor.getHeight();
            outInsets.visibleTopInsets = decor.getHeight();
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
            outInsets.touchableRegion.set(panelRect);
        });
    }

    /** Run IME work without letting one defect kill the input method process. */
    boolean guard(String where, Runnable step) {
        try {
            step.run();
            return true;
        } catch (Throwable error) {
            contain(where, error);
            return false;
        }
    }
    private void contain(String where, Throwable error) {
        CrashReports.caught(this, where, error);
        inputViewActive = false;
        try { if (mViewController != null) mViewController.cancelGestures(); } catch (Throwable ignored) {}
        try { session.cancelInteraction(); } catch (Throwable ignored) {}
        try { mViewModel.clearState(); } catch (Throwable ignored) {}
        stopping = false;
    }
    private View failureView() {
        TextView view = new TextView(this);
        view.setText(R.string.ime_failure);
        view.setTextColor(android.graphics.Color.BLACK);
        view.setBackgroundColor(android.graphics.Color.WHITE);
        view.setTextSize(18);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        view.setPadding(pad, pad, pad, pad);
        view.setOnClickListener(v -> guard("failure picker", this::showInputMethodPicker));
        return view;
    }
    private void activateInputView() {
        inputViewActive = session.active();
        if (mViewController != null) mViewController.setInkActive(inputViewActive);
    }
    private boolean accepts(long token) {
        return inputViewActive && session.accepts(token) && session.owns(getCurrentInputConnection());
    }
    /**
     * Never claim firmware ink over the vendors' own note apps, which use the same
     * firmware ink for their pages. (Package prefixes; Hanvon's is unverified.)
     */
    boolean editorAllowsFirmwareInk() {
        EditorInfo info = getCurrentInputEditorInfo();
        String pkg = info != null ? info.packageName : null;
        return pkg == null || !(pkg.startsWith("com.ratta.") || pkg.startsWith("com.hanvon."));
    }
    /**
     * KBD: the system keyboard picker. The keyboard stays active, because dismissing
     * the picker does not restart input; choosing another keyboard goes through the
     * normal finish/unbind cleanup.
     */
    void showKeyboardPicker() {
        android.view.inputmethod.InputMethodManager imm =
            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        ImeDiagnostics.record(this, "keyboard picker requested");
        if (imm != null) imm.showInputMethodPicker();
    }

    /** KBD held: straight back to the previous keyboard, or the picker if there is none. */
    @SuppressWarnings("deprecation")
    void switchToPreviousKeyboard() {
        boolean switched = false;
        if (Build.VERSION.SDK_INT >= 28) {
            switched = switchToPreviousInputMethod();
        } else if (getWindow() != null && getWindow().getWindow() != null) {
            android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            android.os.IBinder token = getWindow().getWindow().getAttributes().token;
            switched = imm != null && token != null && imm.switchToLastInputMethod(token);
        }
        ImeDiagnostics.record(this, "previous keyboard requested, switched=" + switched);
        if (!switched) showKeyboardPicker();
    }

    private void stopGestures() {
        if (stopping) return;
        stopping = true;
        try {
            if (mViewController != null) mViewController.cancelGestures();
            session.cancelInteraction();
            inputViewActive = false;
            mViewModel.clearState();
        } finally { stopping = false; }
    }

    public void updateView() {
        if (mViewController != null) mViewController.update();
    }

    public boolean isEditorActionRequested() { return session.requestsAction(); }
    public boolean performEditorAction() {
        return dispatchResult(session.owns(getCurrentInputConnection()) && session.enter());
    }
    private boolean dispatchResult(boolean accepted) {
        if (!accepted) ImeDiagnostics.record(this, "dispatch rejected or disconnected");
        return accepted;
    }

    public void showInputMethodPicker()
    {
        InputMethodManager manager = (InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null)
        {
            ImeDiagnostics.record(this, "picker requested");
            manager.showInputMethodPicker();
        }
    }

    public boolean sendText(String str) {
        boolean accepted = dispatchResult(session.owns(getCurrentInputConnection()) && session.text(str));
        updateView();
        return accepted;
    }
    public boolean sendKey(int action, int keyCode, int metaState) {
        return dispatchResult(session.owns(getCurrentInputConnection()) && session.key(action, keyCode, metaState, false));
    }
    public boolean sendKeyRepeat(int keyCode, int metaState) {
        return dispatchResult(session.owns(getCurrentInputConnection()) && session.key(KeyEvent.ACTION_DOWN, keyCode, metaState, true));
    }

    private boolean vibrate(boolean strong) {
        // E-ink profile: no haptics or vibrator permission.
        return false;
    }

    private static class KeyEventUtils
    {
        public static int keyCodeFromTag(String tag)
        {
            return KeyEvent.keyCodeFromString("KEYCODE_" + tag.toUpperCase(Locale.ROOT));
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
        private OnTouchGestureListener extendListener;
        private final List<InkGestureView> inkViews = new ArrayList<>();
        private InkGestureView activeInk;
        private long strokeGeneration = -1;
        private long cursorGeneration = -1;
        private long viewGeneration;
        private AlphabetReminderView mReminder;
        private Button mReminderButton;
        private android.content.SharedPreferences reminderPrefs;
        private int reminderState = -1;

        /** 0 = hidden, else AlphabetReminderView.LETTERS/SYMBOLS. v9 stored a boolean. */
        private int reminderChoice()
        {
            if (reminderPrefs == null) return 0;
            if (reminderPrefs.contains("reminder_page")) return reminderPrefs.getInt("reminder_page", 0);
            return reminderPrefs.getBoolean("reminder", false) ? AlphabetReminderView.LETTERS : 0;
        }

        /** Symbols are shown automatically while special-character mode is on. */
        private void refreshReminder()
        {
            if (mReminder == null || mReminderButton == null) return;
            int chosen = reminderChoice();
            boolean shown = chosen != 0;
            int page = mViewModel.isSpecialOn() ? AlphabetReminderView.SYMBOLS : chosen;
            int state = shown ? page : 0;
            if (state == reminderState) return; // avoid needless e-ink refreshes
            reminderState = state;
            if (shown) mReminder.setPage(page);
            mReminder.setVisibility(shown ? View.VISIBLE : View.GONE);
            mReminderButton.setBackgroundResource(shown ? R.drawable.bar_active : R.drawable.key);
            mReminderButton.setText(state == AlphabetReminderView.SYMBOLS
                    ? R.string.reminder_button_symbols : R.string.reminder_button);
        }

        private void setupFloating(View view)
        {
            final FloatingKeyboardLayout root = (FloatingKeyboardLayout) view;
            final android.content.SharedPreferences prefs = getSharedPreferences(LAYOUT_PREFS, MODE_PRIVATE);
            root.setFloating(prefs.getBoolean("floating", false), prefs.getFloat("x", 0.5f), prefs.getFloat("y", 1f));
            floatingRoot = root;
            applyCompact(view, root.isFloating());
            final Button toggle = view.findViewById(R.id.button_float);
            final Runnable label = () -> {
                toggle.setText(root.isFloating() ? R.string.dock_keyboard : R.string.float_keyboard);
                toggle.setContentDescription(getString(root.isFloating()
                        ? R.string.dock_keyboard_description : R.string.float_keyboard_description));
            };
            label.run();
            toggle.setOnClickListener(v -> guard("float toggle", () -> {
                stopGestures();
                root.setFloating(!root.isFloating(), root.fractionX(), root.fractionY());
                applyCompact(view, root.isFloating());
                update(); // compact or full-size modifier outlines
                saveFloating(root);
                label.run();
                activateInputView();
                ImeDiagnostics.record(GestureInputMethod.this, "keyboard " + (root.isFloating() ? "floating" : "docked"));
            }));
            mReminder = view.findViewById(R.id.reminder);
            reminderState = -1; // new view: apply state once
            mReminderButton = view.findViewById(R.id.button_reminder);
            reminderPrefs = prefs;
            refreshReminder();
            mReminderButton.setOnClickListener(v -> guard("reminder toggle", () -> {
                // ABC cycles: hidden -> letters -> symbols -> hidden.
                int chosen = reminderChoice();
                int next = chosen == 0 ? AlphabetReminderView.LETTERS
                        : chosen == AlphabetReminderView.LETTERS ? AlphabetReminderView.SYMBOLS : 0;
                reminderPrefs.edit().putInt("reminder_page", next).apply();
                refreshReminder();
            }));
            View switcher = view.findViewById(R.id.button_switch);
            switcher.setOnClickListener(v -> guard("switch keyboard", GestureInputMethod.this::showKeyboardPicker));
            switcher.setOnLongClickListener(v -> {
                guard("previous keyboard", GestureInputMethod.this::switchToPreviousKeyboard);
                return true;
            });
            view.findViewById(R.id.button_hide).setOnClickListener(v -> guard("hide", () -> {
                stopGestures();
                requestHideSelf(0);
            }));
            final float[] last = new float[2];
            view.findViewById(R.id.drag_handle).setOnTouchListener(guarded("drag", (v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        last[0] = e.getRawX(); last[1] = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        root.moveBy(e.getRawX() - last[0], e.getRawY() - last[1]);
                        last[0] = e.getRawX(); last[1] = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        saveFloating(root);
                        return true;
                    default:
                        return true;
                }
            }));
        }

        /** Floating is compact (80% of the earlier compact size): smaller keys, bar and text. */
        private void applyCompact(View view, boolean compact)
        {
            android.content.res.Resources r = getResources();
            int width = r.getDimensionPixelSize(compact ? R.dimen.compact_button_width : R.dimen.button_width);
            int height = r.getDimensionPixelSize(compact ? R.dimen.compact_button_height : R.dimen.button_height);
            for (int panelId : new int[] { R.id.left_panel, R.id.right_panel })
            {
                ViewGroup panel = view.findViewById(panelId);
                for (int i = 0; i < panel.getChildCount(); i++)
                {
                    View key = panel.getChildAt(i);
                    ViewGroup.LayoutParams lp = key.getLayoutParams();
                    lp.width = width;
                    lp.height = height;
                    key.setLayoutParams(lp);
                    if (key instanceof TextView)
                        ((TextView) key).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, compact ? 10 : 14);
                }
            }
            View bar = view.findViewById(R.id.handle_bar);
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            lp.height = r.getDimensionPixelSize(compact ? R.dimen.compact_handle_height : R.dimen.handle_height);
            bar.setLayoutParams(lp);
            int barButton = r.getDimensionPixelSize(compact ? R.dimen.compact_handle_button_width : R.dimen.handle_button_width);
            for (int id : new int[] { R.id.button_float, R.id.button_reminder, R.id.button_switch, R.id.button_hide })
            {
                TextView button = view.findViewById(id);
                ViewGroup.LayoutParams blp = button.getLayoutParams();
                blp.width = barButton;
                button.setLayoutParams(blp);
                button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, compact ? 10 : 14);
            }
            ((TextView) view.findViewById(R.id.drag_handle)).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, compact ? 10 : 14);
        }

        private void saveFloating(FloatingKeyboardLayout root)
        {
            getSharedPreferences(LAYOUT_PREFS, MODE_PRIVATE).edit()
                    .putBoolean("floating", root.isFloating())
                    .putFloat("x", root.fractionX())
                    .putFloat("y", root.fractionY())
                    .apply();
        }

        private View.OnTouchListener guarded(String where, View.OnTouchListener listener) {
            return (v, e) -> {
                final boolean[] handled = {true};
                guard(where, () -> handled[0] = listener.onTouch(v, e));
                return handled[0];
            };
        }

        /** Vendor pen ink, if chosen on the setup screen and present on this tablet. */
        private FirmwareInk penInk;
        private boolean inkActive;
        private View gestureAreaView;

        void applyInkMode() {
            boolean wanted = getSharedPreferences(LAYOUT_PREFS, MODE_PRIVATE).getBoolean(FirmwareInk.PREF, false);
            FirmwareInk next = wanted ? FirmwareInk.detect(GestureInputMethod.this) : null;
            if (penInk != null && penInk != next) penInk.release();
            penInk = next;
            for (InkGestureView ink : inkViews) ink.setFirmwareInk(next);
            syncFirmwareInk();
        }

        void setInkActive(boolean active) {
            inkActive = active;
            for (InkGestureView ink : inkViews) ink.setInputActive(active);
            syncFirmwareInk();
        }

        /**
         * Claim firmware ink for exactly the visible writing area, or release it.
         * Called on every activation, deactivation, layout pass and panel switch;
         * repeated calls with the same area do nothing.
         */
        void syncFirmwareInk() {
            if (penInk == null) return;
            FirmwareInk.Area area = inkActive && viewsReady && editorAllowsFirmwareInk() ? writingArea() : null;
            if (area == null) penInk.release();
            else penInk.activate(area);
        }

        private FirmwareInk.Area writingArea() {
            View area = gestureAreaView;
            if (area == null || !area.isShown() || !area.isAttachedToWindow()
                    || area.getWidth() <= 0 || area.getHeight() <= 0) return null;
            android.view.Display display = area.getDisplay();
            if (display == null) return null;
            android.graphics.Point size = new android.graphics.Point();
            display.getRealSize(size);
            int[] at = new int[2];
            area.getLocationOnScreen(at);
            android.graphics.Rect rect = new android.graphics.Rect(at[0], at[1], at[0] + area.getWidth(), at[1] + area.getHeight());
            if (!rect.intersect(0, 0, size.x, size.y)) return null;
            return new FirmwareInk.Area(rect, size.x, size.y, display.getRotation());
        }

        public void cancelGestures() {
            // Release firmware ink first: nothing below may leave the pen claimed.
            inkActive = false;
            if (penInk != null) penInk.release();
            for (OnTouchKeyListener listener : keyListeners) listener.cancel();
            if (cursorListener != null) cursorListener.cancel();
            if (extendListener != null) extendListener.cancel();
            setInkActive(false);
            activeInk = null;
            strokeGeneration = -1;
            cursorGeneration = -1;
        }

        /** False until every view reference belongs to one complete inflation. */
        private boolean viewsReady;

        public View onCreateInputView()
        {
            stopGestures();
            viewsReady = false;
            keyListeners.clear();
            inkViews.clear();
            viewGeneration++;
            final View mainView = getLayoutInflater().inflate(R.layout.input_method, null);
            if (Build.VERSION.SDK_INT >= 29) mainView.setForceDarkAllowed(false);
            // Moving, docking or resizing the panel moves the firmware ink area with it.
            mainView.getViewTreeObserver().addOnGlobalLayoutListener(
                    () -> guard("ink area", this::syncFirmwareInk));
            mainView.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> guard("layout", () -> {
                if (r-l != or-ol || b-t != ob-ot) ImeDiagnostics.record(GestureInputMethod.this,
                        "input layout; width=" + (r-l) + "; height=" + (b-t));
            }));

            setupMainView(mainView);
            setupKeyboardView(mainView);
            setupExtendKey(mainView);
            setupFloating(mainView);
            if (mainView instanceof FloatingKeyboardLayout) {
                // Firmware ink left by a pen drag that did not start in the writing area.
                ((FloatingKeyboardLayout) mainView).setPenTouchListener(started -> guard("pen touch", () -> {
                    if (penInk == null) return;
                    if (started) penInk.penTouchStarted();
                    else penInk.penTouchEnded(InkGestureView.INK_HOLD_MS);
                }));
            }
            mInfoView.setup(mainView);
            viewsReady = true;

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
            final InkGestureView overlay = view.findViewById(R.id.gestures_overlay);
            final InkGestureView overlayNum = view.findViewById(R.id.gestures_overlay_num);
            gestureAreaView = view.findViewById(R.id.gesture_area);
            inkViews.add(overlay);
            inkViews.add(overlayNum);
            applyInkMode();

            overlay.addOnGestureListener(
                new OnGestureUnistrokeListener(GestureStore.FLAG_CATEGORY_ALPHABET)
                {
                    @Override
                    public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
                    {
                        guard("letter stroke", () -> {
                            mViewController.setAlphabetActive();
                            recognise(overlay);
                            overlay.clear(false);
                        });
                    }
                });

            overlayNum.addOnGestureListener(
                new OnGestureUnistrokeListener(GestureStore.FLAG_CATEGORY_NUMBER)
                {
                    @Override
                    public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
                    {
                        guard("number stroke", () -> {
                            mViewController.setNumberActive();
                            recognise(overlay);
                            overlay.clear(false);
                        });
                    }
                });

            final OnTouchCursorGestureListener onTouchCursorGestureListener =
                new GestureAreaOnTouchCursorGestureListener(resources, overlay, overlayNum);

            cursorListener = onTouchCursorGestureListener;
            overlay.setOnTouchListener(guarded("cursor touch", onTouchCursorGestureListener));
            overlayNum.setOnTouchListener(guarded("cursor touch", onTouchCursorGestureListener));
        }

        private void setupExtendKey(final View view)
        {
            final View keyboardArea = view.findViewById(R.id.keyboard_area);
            final View gestureArea = view.findViewById(R.id.gesture_area);
            final Button extendKey = view.findViewById(R.id.button_key);
            extendKey.setBackgroundTintList(null);
            extendKey.setTextColor(android.graphics.Color.BLACK);

            keyboardArea.setVisibility(View.INVISIBLE);

            final long ownerView = viewGeneration;
            final long[] extendGeneration = {-1};
            extendListener =
                new OnTouchGestureListener(view.getContext())
                {
                    @Override
                    public boolean onSingleTapUp(MotionEvent e)
                    {
                        if (!accepts(extendGeneration[0])) return true;
                        cancelGestures();
                        session.cancelInteraction();
                        toggleKeyboadOn(); // before re-activation: no pen ink over the key panel
                        setInkActive(inputViewActive);
                        return true;
                    }

                    @Override
                    public void onLongPress(MotionEvent e)
                    {
                        if (accepts(extendGeneration[0])) showInputMethodPicker();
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
                        syncFirmwareInk(); // no pen ink over the key panel
                    }
                };
            extendKey.setOnTouchListener(guarded("panel key", (v,e) -> {
                if (ownerView != viewGeneration) return true;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) extendGeneration[0] = session.generation();
                if (!accepts(extendGeneration[0])) { extendListener.cancel(); return true; }
                return extendListener.onTouch(v,e);
            }));
        }

        private void setupButtonKey(View rootView, int id)
        {
            final Button button = rootView.findViewById(id);
            button.setBackgroundTintList(null);
            button.setTextColor(android.graphics.Color.BLACK);
            final String tag = (String)button.getTag();
            final int keyCode = KeyEventUtils.keyCodeFromTag(tag);
            if (keyCode != KeyEvent.KEYCODE_UNKNOWN)
            {
                final long ownerView = viewGeneration;
                final long[] keyGeneration = {-1};
                OnTouchKeyListener listener =
                    new OnTouchKeyListener(GestureInputMethod.this, resources, keyCode)
                    {
                        @Override
                        protected void onKeyDown(int keyCode)
                        {
                            if (accepts(keyGeneration[0])) mViewModel.keyDown(keyCode);
                        }

                        @Override
                        protected void onKeyUp(int keyCode)
                        {
                            if (accepts(keyGeneration[0])) mViewModel.keyUp(keyCode);
                        }

                        @Override
                        protected void onKeyRepeat(int keyCode)
                        {
                            if (accepts(keyGeneration[0])) mViewModel.keyRepeat(keyCode);
                        }

                        @Override
                        protected void onFlick(int keyCode, FlickDirection direction)
                        {
                            if (!accepts(keyGeneration[0])) return;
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
                button.setOnTouchListener(guarded("key touch", (v,e) -> {
                    if (ownerView != viewGeneration) return true;
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) keyGeneration[0] = session.generation();
                    if (!accepts(keyGeneration[0])) { listener.cancel(); return true; }
                    return listener.onTouch(v,e);
                }));
            }
        }

        public void update()
        {
            // Editors may start before Android creates the input view.
            if (!viewsReady || mButtonShift == null) return;
            refreshReminder();
            boolean compact = floatingRoot != null && floatingRoot.isFloating();
            int active = compact ? R.drawable.button_active_compact : R.drawable.button_active;
            int locked = compact ? R.drawable.button_locked_compact : R.drawable.button_locked;
            if (mViewModel.isCapsLockOn())
            {
                mButtonShift.setBackgroundResource(locked);
            }
            else
            {
                mButtonShift.setBackgroundResource(mViewModel.isShiftOn() ? active : R.drawable.key);
            }

            mButtonCtrl.setBackgroundResource(mViewModel.isCtrlOn() ? active : R.drawable.key);
            mButtonAlt.setBackgroundResource(mViewModel.isAltOn() ? active : R.drawable.key);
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

            @Override public void onGestureStarted(GestureOverlayView overlay, MotionEvent event) {
                guard("stroke start", () -> started(overlay));
            }
            private void started(GestureOverlayView overlay) {
                if (!inputViewActive) return;
                if (activeInk != null && activeInk != overlay) activeInk.cancelInk();
                if (cursorListener != null) cursorListener.cancel();
                activeInk = (InkGestureView) overlay;
                strokeGeneration = session.generation();
                cursorGeneration = strokeGeneration;
            }
            @Override
            public void onGestureEnded(GestureOverlayView overlay, MotionEvent e)
            {
                guard("stroke", () -> recognise(overlay));
            }

            void recognise(GestureOverlayView overlay)
            {
                if (activeInk != overlay || !accepts(strokeGeneration)) return;
                Gesture gesture = overlay.getGesture();
                if (gesture == null || gesture.getStrokesCount() == 0) return;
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
                if (accepts(cursorGeneration)) mViewModel.key(keyCode);
            }

            @Override
            protected RectF getBounds()
            {
                return getCenterRect();
            }

            @Override
            protected void onStart()
            {
                if (!accepts(cursorGeneration)) return;
                strokeGeneration = -1; // Cursor mode must never commit the underlying ink.
                mViewController.update();

                if (!vibrate(false))
                {
                    Toast.makeText(GestureInputMethod.this, "cursor mode", Toast.LENGTH_SHORT).show();
                }

                for (GestureOverlayView v: overlay)
                {
                    if (v instanceof InkGestureView) ((InkGestureView) v).clearForCursor();
                    else v.clear(false);
                }

                super.onStart();
            }
        };
    }
}

