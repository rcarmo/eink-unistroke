package io.github.tmatz.hackers_unistroke_keyboard;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowToast;
import static org.junit.Assert.*;

/** E-ink ink hold after pen-up, and the ABC stroke reminder. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InkHoldReminderTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    /** Down + moves + up, without the harness's trailing idle. */
    private void rawStroke(View decor, float x0, float y0, float dx, float dy) {
        long down = SystemClock.uptimeMillis();
        harness.touch(decor, MotionEvent.ACTION_DOWN, x0, y0, down, down);
        for (int i = 1; i <= 20; i++) {
            harness.idle(10);
            harness.touch(decor, MotionEvent.ACTION_MOVE, x0 + dx * i / 20, y0 + dy * i / 20, down, SystemClock.uptimeMillis());
        }
        harness.touch(decor, MotionEvent.ACTION_UP, x0 + dx, y0 + dy, down, SystemClock.uptimeMillis());
    }

    private int darkPixelsAlongRow(InkGestureView ink, int y) {
        Bitmap bitmap = EinkRenderTest.render(ink);
        int dark = 0;
        for (int x = 0; x < bitmap.getWidth(); x++) if (Color.red(bitmap.getPixel(x, y)) < 128) dark++;
        return dark;
    }

    @Test public void finishedStrokeStaysVisibleThenClearsAndNextStrokeClearsAtOnce() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        int[] at = new int[2];
        ink.getLocationInWindow(at);
        int row = Math.round(c[1]) - at[1];
        int before = harness.writes;

        rawStroke(decor, c[0] - 60, c[1], 120, 0);
        assertTrue("recognised and sent", harness.writes > before);
        assertTrue("framework path is rewound at pen-up", ink.getGesturePath().isEmpty());
        assertTrue("finished stroke is held for the e-ink panel", ink.hasHeldInk());
        assertTrue("held stroke is drawn, including its last segment", darkPixelsAlongRow(ink, row) > 100);

        harness.idle(InkGestureView.INK_HOLD_MS - 100);
        assertTrue(ink.hasHeldInk());
        harness.idle(200);
        assertFalse("cleared after the hold", ink.hasHeldInk());
        assertEquals("nothing left on the panel", 0, darkPixelsAlongRow(ink, row));

        rawStroke(decor, c[0] - 60, c[1], 120, 0);
        assertTrue(ink.hasHeldInk());
        long down = SystemClock.uptimeMillis();
        harness.touch(decor, MotionEvent.ACTION_DOWN, c[0], c[1] - 30, down, down);
        assertFalse("next pen-down clears the held stroke immediately", ink.hasHeldInk());
        harness.touch(decor, MotionEvent.ACTION_CANCEL, c[0], c[1] - 30, down, SystemClock.uptimeMillis());

        // Hold on the numbers panel; starting a letter clears it.
        InkGestureView num = decor.findViewById(R.id.gestures_overlay_num);
        float[] n = harness.centre(num);
        rawStroke(decor, n[0], n[1] - 40, 0, 80);
        assertTrue(num.hasHeldInk());
        rawStroke(decor, c[0] - 60, c[1], 120, 0);
        assertFalse("switching panels clears the other panel's held ink", num.hasHeldInk());
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
        assertFalse(ink.hasHeldInk());
    }

    @Test public void inkFollowsThePenBeforePenUp() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        int[] at = new int[2];
        ink.getLocationInWindow(at);
        int row = Math.round(c[1]) - at[1];
        long down = SystemClock.uptimeMillis();
        harness.touch(decor, MotionEvent.ACTION_DOWN, c[0] - 60, c[1], down, down);
        int[] seen = new int[4];
        for (int i = 1; i <= 20; i++) {
            harness.idle(16);
            harness.touch(decor, MotionEvent.ACTION_MOVE, c[0] - 60 + 6 * i, c[1], down, SystemClock.uptimeMillis());
            if (i % 5 == 0) seen[i / 5 - 1] = darkPixelsAlongRow(ink, row);
        }
        System.out.println("mid-stroke dark pixels: " + java.util.Arrays.toString(seen));
        for (int k = 1; k < 4; k++) assertTrue("ink grows with the pen: " + java.util.Arrays.toString(seen), seen[k] > seen[k - 1]);
        assertTrue(seen[0] > 0);
        harness.touch(decor, MotionEvent.ACTION_UP, c[0] + 60, c[1], down, SystemClock.uptimeMillis());
        ime.onDestroy();
    }

    @Test public void cursorModeTrailIsNotHeld() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        long down = SystemClock.uptimeMillis();
        harness.touch(decor, MotionEvent.ACTION_DOWN, c[0], c[1], down, down);
        for (int i = 1; i <= 12; i++) { // still pen -> cursor mode
            harness.idle(60);
            harness.touch(decor, MotionEvent.ACTION_MOVE, c[0] + i * 0.2f, c[1], down, SystemClock.uptimeMillis());
        }
        assertEquals("cursor mode", ShadowToast.getTextOfLatestToast());
        for (int i = 1; i <= 10; i++) {
            harness.idle(20);
            harness.touch(decor, MotionEvent.ACTION_MOVE, c[0] + 8 * i, c[1], down, SystemClock.uptimeMillis());
        }
        harness.touch(decor, MotionEvent.ACTION_UP, c[0] + 80, c[1], down, SystemClock.uptimeMillis());
        assertFalse(ink.hasHeldInk());
        ime.onDestroy();
    }

    @Test public void abcShowsStrokeReminderAndRemembersIt() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        AlphabetReminderView reminder = decor.findViewById(R.id.reminder);
        assertEquals(View.GONE, reminder.getVisibility());
        assertEquals("26 letters, 10 digits, 8 control strokes", 44, reminder.glyphCount());
        for (int i = 0; i < 26; i++) assertEquals(String.valueOf((char) ('a' + i)), reminder.label(i));
        for (int i = 0; i < 10; i++) assertEquals(String.valueOf(i), reminder.label(26 + i));
        assertEquals("spc", reminder.label(36));

        float[] abc = harness.centre(decor.findViewById(R.id.button_reminder));
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10);
        assertEquals(View.VISIBLE, reminder.getVisibility());
        assertTrue(reminder.getHeight() > 0 && reminder.getWidth() > 0);

        // Survives recreation; writing still works with the reminder open.
        View recreated = ime.onCreateInputView();
        assertEquals(View.VISIBLE, recreated.findViewById(R.id.reminder).getVisibility());
        ime.setInputView(recreated);
        ime.onStartInputView(ime.editor, false);
        harness.idle(100);
        int before = harness.writes;
        float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
        harness.stroke(decor, c[0] - 60, c[1], 120, 0, 20, 10);
        assertTrue(harness.writes > before);

        // Floating with the reminder open stays inside the window.
        float[] f = harness.centre(decor.findViewById(R.id.button_float));
        harness.stroke(decor, f[0], f[1], 0, 0, 1, 10);
        harness.idle(100);
        View root = decor.findViewById(R.id.keyboard_root);
        View panel = decor.findViewById(R.id.keyboard_panel);
        assertTrue(panel.getTop() >= 0 && panel.getBottom() <= root.getHeight());
        assertTrue(decor.findViewById(R.id.reminder).getWidth() <= panel.getWidth());

        abc = harness.centre(decor.findViewById(R.id.button_reminder));
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10); // letters -> symbols
        AlphabetReminderView shown = decor.findViewById(R.id.reminder);
        assertEquals(AlphabetReminderView.SYMBOLS, shown.page());
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10); // symbols -> hidden
        assertEquals(View.GONE, decor.findViewById(R.id.reminder).getVisibility());
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void symbolsPageCyclesAndFollowsSpecialMode() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        AlphabetReminderView reminder = decor.findViewById(R.id.reminder);
        android.widget.Button abc = decor.findViewById(R.id.button_reminder);
        float[] b = harness.centre(abc);

        harness.stroke(decor, b[0], b[1], 0, 0, 1, 10);
        assertEquals(View.VISIBLE, reminder.getVisibility());
        assertEquals(AlphabetReminderView.LETTERS, reminder.page());
        assertEquals("ABC", abc.getText().toString());
        harness.idle(100);
        int height = reminder.getHeight();
        View ink = decor.findViewById(R.id.gestures_overlay);
        int[] inkAt = new int[2];
        ink.getLocationInWindow(inkAt);

        // A tap in the writing area enters special-character mode: symbols appear.
        float[] c = harness.centre(ink);
        harness.stroke(decor, c[0], c[1], 0, 0, 1, 10);
        assertEquals(AlphabetReminderView.SYMBOLS, reminder.page());
        assertEquals("36 special-character strokes", 36, reminder.glyphCount());
        assertEquals("@", reminder.label(0));
        assertEquals("#!?", abc.getText().toString());
        harness.idle(100);
        assertEquals("same height on both pages", height, reminder.getHeight());
        int[] after = new int[2];
        ink.getLocationInWindow(after);
        assertArrayEquals("writing area does not move", inkAt, after);

        // ABC cycles letters -> symbols -> hidden, and remembers the choice.
        harness.stroke(decor, b[0], b[1], 0, 0, 1, 10);
        assertEquals(AlphabetReminderView.SYMBOLS, reminder.page());
        View recreated = ime.onCreateInputView();
        AlphabetReminderView again = recreated.findViewById(R.id.reminder);
        assertEquals(View.VISIBLE, again.getVisibility());
        assertEquals(AlphabetReminderView.SYMBOLS, again.page());
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void v9ReminderSettingCarriesOver() {
        org.robolectric.RuntimeEnvironment.getApplication()
                .getSharedPreferences(GestureInputMethod.LAYOUT_PREFS, android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("reminder", true).commit();
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        AlphabetReminderView reminder = decor.findViewById(R.id.reminder);
        assertEquals(View.VISIBLE, reminder.getVisibility());
        assertEquals(AlphabetReminderView.LETTERS, reminder.page());
        ime.onDestroy();
    }
}
