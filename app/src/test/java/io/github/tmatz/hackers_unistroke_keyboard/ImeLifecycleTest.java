package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.res.Configuration;
import android.os.Looper;
import android.os.SystemClock;
import android.gesture.GestureOverlayView;
import android.graphics.Color;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import java.time.Duration;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class ImeLifecycleTest {
    public static class TestIme extends GestureInputMethod {
        InputConnection connection;
        EditorInfo editor;
        @Override public InputConnection getCurrentInputConnection() { return connection; }
        @Override public EditorInfo getCurrentInputEditorInfo() { return editor; }
    }

    @Test public void disconnectedEditorAndMissingViewDoNotCrash() {
        TestIme ime = Robolectric.buildService(TestIme.class).create().get();
        ime.updateView();
        ime.sendText("sample");
        ime.sendKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 0);
        ime.sendKeyRepeat(KeyEvent.KEYCODE_DEL, 0);
        assertFalse(ime.isEditorActionRequested());
        ime.performEditorAction();
        ime.onFinishInputView(true);
        ime.onUnbindInput();
        ime.onDestroy();
    }

    @Test public void editorRestartAndViewRecreationRemainUsable() {
        TestIme ime = Robolectric.buildService(TestIme.class).create().get();
        for (int inputType : new int[] {1, 1 | 0x20000, 1 | 0x10}) {
            EditorInfo info = new EditorInfo();
            info.inputType = inputType;
            info.imeOptions = EditorInfo.IME_ACTION_DONE;
            ime.editor = info;
            // Start can happen before the UI exists (or after the editor disconnects).
            ime.onStartInput(info, false);
            assertNotNull(ime.onCreateInputView());
            ime.onStartInputView(info, false);
            ime.onStartInput(info, true);
            ime.onFinishInputView(false);
            ime.onFinishInput();
        }
        ime.onDestroy();
    }

    @Test public void textCommitUsesRelativeCursorPositionOne() {
        TestIme ime = Robolectric.buildService(TestIme.class).create().get();
        final int[] cursor = {-1};
        final String[] text = {null};
        ime.connection = new BaseInputConnection(new View(ime), false) {
            @Override public boolean commitText(CharSequence value, int position) {
                text[0] = value.toString(); cursor[0] = position; return true;
            }
        };
        ime.editor = new EditorInfo();
        ime.onStartInput(ime.editor, false);
        ime.sendText("multiple characters");
        assertEquals("multiple characters", text[0]);
        assertEquals(1, cursor[0]);
        ime.onDestroy();
    }

    @Test @Config(qualifiers = "night")
    public void hardwareKeyboardDoesNotSuppressSoftInputAndNoFullscreen() {
        TestIme ime = Robolectric.buildService(TestIme.class).create().get();
        ime.getResources().getConfiguration().keyboard = Configuration.KEYBOARD_QWERTY;
        ime.getResources().getConfiguration().hardKeyboardHidden = Configuration.HARDKEYBOARDHIDDEN_NO;
        assertTrue(ime.onEvaluateInputViewShown());
        assertFalse(ime.onEvaluateFullscreenMode());
        View view = ime.onCreateInputView();
        assertFalse(view.isForceDarkAllowed());
        android.util.TypedValue forceDark = new android.util.TypedValue();
        assertTrue(ime.getTheme().resolveAttribute(android.R.attr.forceDarkAllowed, forceDark, true));
        assertEquals(0, forceDark.data);
        // Root stays transparent (floating mode); the panel carries the opaque white face + outline.
        assertNull(view.getBackground());
        android.graphics.drawable.Drawable face = view.findViewById(R.id.keyboard_panel).getBackground();
        assertNotNull(face);
        // White face inside the rounded frame (only the corners outside it are transparent).
        assertEquals(Color.WHITE, ((android.graphics.drawable.GradientDrawable) face).getColor().getDefaultColor());
        GestureOverlayView ink = view.findViewById(R.id.gestures_overlay);
        assertEquals(Color.BLACK, ink.getGestureColor());
        ime.onDestroy();
    }

    @Test public void cursorRepeatWithModifierStopsWithoutDereferencingClearedTrack() {
        TestIme ime = Robolectric.buildService(TestIme.class).create().get();
        View view = new View(ime);
        final boolean[] modifier = {false};
        final int[] keys = {0};
        OnTouchCursorGestureListener listener = new OnTouchCursorGestureListener(new ApplicationResources(ime)) {
            @Override protected boolean isSpecialOn() { return false; }
            @Override protected boolean isModifierOn() { return modifier[0]; }
            @Override protected RectF getBounds() { return new RectF(0, 0, 100, 100); }
            @Override protected void onKey(int code) { keys[0]++; }
        };
        // Attach the View so postDelayed is scheduled on the main looper.
        android.app.Activity activity = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        view = new View(activity);
        activity.setContentView(view);
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 50, 50, 0);
        listener.onTouch(view, down);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        MotionEvent move = MotionEvent.obtain(now, now + 300, MotionEvent.ACTION_MOVE, 150, 50, 0);
        listener.onTouch(view, move);
        modifier[0] = true;
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        assertEquals(1, keys[0]);
        listener.cancel();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        assertEquals(1, keys[0]);
        down.recycle(); move.recycle();
        ime.onDestroy();
    }

    @Test public void cancelledHeldKeyDoesNotRepeatIntoNextEditor() {
        android.app.Activity activity = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        View view = new View(activity);
        activity.setContentView(view);
        final int[] repeats = {0};
        OnTouchKeyListener listener = new OnTouchKeyListener(activity, new ApplicationResources(activity), KeyEvent.KEYCODE_DEL) {
            @Override protected void onKeyRepeat(int code) { repeats[0]++; }
        };
        long now = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10, 10, 0);
        listener.onTouch(view, down);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000));
        assertTrue(repeats[0] > 0);
        listener.cancel();
        int before = repeats[0];
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000));
        assertEquals(before, repeats[0]);
        down.recycle();
    }
}
