package io.github.tmatz.hackers_unistroke_keyboard;

import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Drive touches through the real SoftInputWindow decor, as the framework does. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=30) @LooperMode(LooperMode.Mode.PAUSED)
public class WindowTouchTest {
    private int writes;
    private boolean failing;
    private ImeLifecycleTest.TestIme start() {
        ImeLifecycleTest.TestIme ime = Robolectric.buildService(ImeLifecycleTest.TestIme.class).create().get();
        CrashReports.clear(ime);
        ime.connection = new BaseInputConnection(new View(ime), false) {
            private void check() { if (failing) throw new IllegalStateException("editor exploded"); }
            @Override public boolean commitText(CharSequence s, int c) { check(); writes++; return true; }
            @Override public boolean sendKeyEvent(android.view.KeyEvent e) { check(); writes++; return true; }
            @Override public boolean deleteSurroundingTextInCodePoints(int b, int a) { check(); writes++; return true; }
            @Override public CharSequence getSelectedText(int flags) { check(); return null; }
        };
        ime.editor = new EditorInfo();
        ime.editor.inputType = android.text.InputType.TYPE_CLASS_TEXT;
        // Public InputMethod interface: attach a window token, start input, request show.
        android.view.inputmethod.InputMethod method = (android.view.inputmethod.InputMethod) ime.onCreateInputMethodInterface();
        method.attachToken(new android.os.Binder());
        try {
            java.lang.reflect.Method startInput = android.inputmethodservice.InputMethodService.class.getDeclaredMethod("doStartInput", android.view.inputmethod.InputConnection.class, EditorInfo.class, boolean.class);
            startInput.setAccessible(true);
            startInput.invoke(ime, ime.connection, ime.editor, false);
            java.lang.reflect.Method request = android.inputmethodservice.InputMethodService.class.getDeclaredMethod("dispatchOnShowInputRequested", int.class, boolean.class);
            request.setAccessible(true);
            assertTrue((Boolean) request.invoke(ime, 0, false));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        ime.showWindow(true);
        idle(100);
        assertEquals("input view creation and start must not fail", "", CrashReports.last(ime));
        return ime;
    }
    private void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
    private void touch(View root, int action, float x, float y, long down, long t) {
        MotionEvent e = MotionEvent.obtain(down, t, action, x, y, 0);
        e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        root.dispatchTouchEvent(e);
        e.recycle();
    }
    private float[] centre(View v) {
        int[] at = new int[2]; v.getLocationInWindow(at);
        return new float[] {at[0] + v.getWidth() / 2f, at[1] + v.getHeight() / 2f};
    }
    private void stroke(View root, float x0, float y0, float dx, float dy, int steps, long stepMs) {
        long down = SystemClock.uptimeMillis();
        touch(root, MotionEvent.ACTION_DOWN, x0, y0, down, down);
        for (int i = 1; i <= steps; i++) {
            idle(stepMs);
            touch(root, MotionEvent.ACTION_MOVE, x0 + dx * i / steps, y0 + dy * i / steps, down, SystemClock.uptimeMillis());
        }
        idle(stepMs);
        touch(root, MotionEvent.ACTION_UP, x0 + dx, y0 + dy, down, SystemClock.uptimeMillis());
        idle(500);
    }
    @Test public void strokesTapsAndHoldsThroughWindowDoNotCrash() {
        ImeLifecycleTest.TestIme ime = start();
        View decor = ime.getWindow().getWindow().getDecorView();
        View ink = decor.findViewById(R.id.gestures_overlay);
        assertNotNull(ink);
        if (ink.getWidth() == 0) { decor.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST)); decor.layout(0, 0, 800, decor.getMeasuredHeight()); }
        assertTrue(ink.getWidth() > 0 && ink.getHeight() > 0);
        float[] c = centre(ink);
        stroke(decor, c[0] - 40, c[1], 80, 0, 20, 10);      // fast horizontal
        stroke(decor, c[0], c[1] - 40, 0, 80, 20, 10);      // fast vertical
        stroke(decor, c[0], c[1], 2, 2, 10, 60);            // slow hold -> cursor mode
        stroke(decor, c[0], c[1], 200, 0, 30, 40);          // cursor drag out of area
        View num = decor.findViewById(R.id.gestures_overlay_num);
        float[] n = centre(num);
        stroke(decor, n[0], n[1] - 30, 0, 60, 15, 10);
        for (int id : new int[] {R.id.button_del, R.id.button_enter, R.id.button_shift, R.id.button_ctrl, R.id.button_alt, R.id.button_key}) {
            float[] b = centre(decor.findViewById(id));
            stroke(decor, b[0], b[1], 0, 0, 1, 10);         // tap
        }
        float[] k = centre(decor.findViewById(R.id.button_key));
        stroke(decor, k[0], k[1], 0, 0, 1, 10);             // toggle back
        float[] d = centre(decor.findViewById(R.id.button_del));
        stroke(decor, d[0], d[1], 0, 0, 20, 100);           // held delete repeat
        stroke(decor, d[0], d[1], -150, 0, 3, 10);          // flick
        ime.onFinishInputView(true);
        ime.onFinishInput();
        ime.hideWindow();
        idle(1000);
        assertTrue("strokes and keys reached the editor", writes > 0);
        assertEquals("no contained failures in the normal path", "", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void editorFailuresAreContainedRecordedAndRecoverable() {
        ImeLifecycleTest.TestIme ime = start();
        View decor = ime.getWindow().getWindow().getDecorView();
        View ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = centre(ink);
        failing = true;
        for (int i = 0; i < 3; i++) stroke(decor, c[0] - 40, c[1], 80, 0, 20, 10); // must not throw
        float[] d = centre(decor.findViewById(R.id.button_del));
        stroke(decor, d[0], d[1], 0, 0, 20, 100);             // held delete: timer path
        float[] e = centre(decor.findViewById(R.id.button_enter));
        stroke(decor, e[0], e[1], 0, 0, 1, 10);
        String report = CrashReports.last(ime);
        assertTrue(report, report.contains("contained in"));
        assertTrue(report, report.contains("java.lang.IllegalStateException: editor exploded"));
        assertTrue(report, report.contains("at io.github.tmatz.hackers_unistroke_keyboard."));
        assertTrue(ImeDiagnostics.recent(ime).contains("failure contained in"));
        // Next editor start re-enables the panel.
        failing = false;
        int before = writes;
        ime.onStartInput(ime.editor, true);
        ime.onStartInputView(ime.editor, true);
        stroke(decor, c[0] - 40, c[1], 80, 0, 20, 10);
        stroke(decor, e[0], e[1], 0, 0, 1, 10);
        assertTrue(writes > before);
        ime.onDestroy();
    }

    @Test public void reportFormatIncludesCausesFramesAndBoundsMessages() {
        StringBuilder longMessage = new StringBuilder();
        for (int i = 0; i < 300; i++) longMessage.append('x');
        RuntimeException error = new RuntimeException(longMessage.toString(), new IllegalArgumentException("inner\nline"));
        String report = CrashReports.format("test", error);
        assertTrue(report.contains("Nomad Unistroke " + BuildConfig.VERSION_NAME));
        assertTrue(report.contains("Caused by: java.lang.IllegalArgumentException: inner line"));
        assertTrue(report.contains("  at io.github.tmatz.hackers_unistroke_keyboard.WindowTouchTest."));
        assertFalse(report.contains(longMessage.toString()));
    }

    @Test public void recentReportsKeepTheOriginalFailureNewestFirst() {
        android.content.Context context = org.robolectric.RuntimeEnvironment.getApplication();
        CrashReports.clear(context);
        CrashReports.caught(context, "first", new ClassCastException("root cause"));
        CrashReports.caught(context, "second", new NullPointerException("consequence"));
        for (int i = 0; i < 4; i++) CrashReports.caught(context, "later", new IllegalStateException("repeat " + i));
        String reports = CrashReports.last(context);
        assertEquals(3, reports.split(java.util.regex.Pattern.quote(CrashReports.SEPARATOR)).length);
        assertTrue(reports.startsWith("Nomad Unistroke"));
        assertTrue(reports.indexOf("repeat 3") < reports.indexOf("repeat 2"));
        CrashReports.clear(context);
        CrashReports.caught(context, "create input view", new ClassCastException("root cause"));
        CrashReports.caught(context, "start input view", new NullPointerException("consequence"));
        reports = CrashReports.last(context);
        assertTrue(reports.contains("ClassCastException: root cause"));
        assertTrue(reports.indexOf("NullPointerException") < reports.indexOf("ClassCastException"));
    }
}
