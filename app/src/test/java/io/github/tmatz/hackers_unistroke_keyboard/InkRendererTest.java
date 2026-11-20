package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowSurfaceView;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Pen-ink timing diagnostics and the optional direct-surface renderer. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InkRendererTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    @After public void reset() { InkGestureView.setStatsListener(null); }

    private android.content.SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication()
                .getSharedPreferences(GestureInputMethod.LAYOUT_PREFS, Context.MODE_PRIVATE);
    }

    /** Horizontal stroke; each move's event time lags dispatch by lagMs. */
    private void stroke(View decor, float x0, float y, long lagMs) { stroke(decor, x0, y, lagMs, null); }

    /** Optionally draws the ink view after every 5th move, as a display frame would. */
    private void stroke(View decor, float x0, float y, long lagMs, View drawEach) {
        long down = SystemClock.uptimeMillis();
        harness.touch(decor, MotionEvent.ACTION_DOWN, x0, y, down, down);
        for (int i = 1; i <= 20; i++) {
            harness.idle(16);
            harness.touch(decor, MotionEvent.ACTION_MOVE, x0 + 6 * i, y, down, SystemClock.uptimeMillis() - lagMs);
            if (drawEach != null && i % 5 == 0) EinkRenderTest.render(drawEach);
        }
        harness.idle(16);
        harness.touch(decor, MotionEvent.ACTION_UP, x0 + 120, y, down, SystemClock.uptimeMillis());
    }

    private SurfaceView surfaceOf(InkGestureView ink) {
        for (int i = 0; i < ink.getChildCount(); i++) {
            if (ink.getChildAt(i) instanceof SurfaceView) return (SurfaceView) ink.getChildAt(i);
        }
        return null;
    }

    @Test public void liveStrokeTimingIsReportedWithoutPositions() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        final InkGestureView.Stats[] heard = {null};
        InkGestureView.setStatsListener(stats -> heard[0] = stats);

        stroke(decor, c[0] - 60, c[1], 0, ink);
        InkGestureView.Stats stats = InkGestureView.lastStats();
        assertNotNull(stats);
        assertSame(stats, heard[0]);
        assertEquals(20, stats.moves);
        assertEquals(0, stats.lateMoves);
        assertTrue(stats.maxDelayMs < 150);
        assertTrue(stats.durationMs >= 20 * 16);
        assertFalse(stats.direct);
        assertTrue("frames drawn while the pen was down: " + stats.screenUpdates, stats.screenUpdates >= 4);
        String summary = stats.summary();
        assertTrue(summary, summary.contains("arrived live and the keyboard drew"));
        assertFalse("no coordinates in the report", summary.matches("(?s).*\\d+\\.\\d+\\s*,\\s*\\d+\\.\\d+.*px.*"));
        ime.onDestroy();
    }

    @Test public void pointsArrivingInABurstAreFlagged() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
        stroke(decor, c[0] - 60, c[1], 600);
        InkGestureView.Stats stats = InkGestureView.lastStats();
        assertEquals(20, stats.lateMoves);
        assertTrue(stats.maxDelayMs >= 600);
        assertTrue(stats.summary(), stats.summary().contains("firmware is holding pen input"));
        ime.onDestroy();
    }

    @Test public void directSurfaceSwitchesLiveAndFallsBackUntilTheSurfaceExists() {
        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        InkGestureView num = decor.findViewById(R.id.gestures_overlay_num);
        assertNull(surfaceOf(ink));

        // The setup screen's choice applies to the running keyboard at once.
        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, true).commit();
        harness.idle(50);
        assertTrue(ink.isDirectRequested() && num.isDirectRequested());
        SurfaceView surface = surfaceOf(ink);
        assertNotNull(surface);
        assertFalse(surface.isClickable());
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, surface.getLayoutParams().width);

        // No surface yet: standard drawing continues and strokes still work.
        assertFalse(ink.isDirectDrawing());
        assertTrue(ink.isGestureVisible());
        float[] c = harness.centre(ink);
        int before = harness.writes;
        stroke(decor, c[0] - 60, c[1], 0);
        assertTrue(harness.writes > before);
        assertTrue(ink.hasHeldInk());

        // Surface created: the view stops drawing ink itself and the surface takes over.
        ShadowSurfaceView.FakeSurfaceHolder holder = shadowOf(surface).getFakeSurfaceHolder();
        for (SurfaceHolder.Callback callback : holder.getCallbacks()) callback.surfaceCreated(holder);
        assertTrue(ink.isDirectDrawing());
        assertFalse(ink.isGestureVisible());
        before = harness.writes;
        stroke(decor, c[0] - 60, c[1], 0);
        assertTrue("recognition unchanged with direct drawing", harness.writes > before);
        assertTrue(InkGestureView.lastStats().direct);
        assertTrue(ink.hasHeldInk());

        // Surface destroyed: back to standard drawing.
        for (SurfaceHolder.Callback callback : holder.getCallbacks()) callback.surfaceDestroyed(holder);
        assertFalse(ink.isDirectDrawing());
        assertTrue(ink.isGestureVisible());

        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
        harness.idle(50);
        assertNull(surfaceOf(ink));
        assertFalse(ink.isDirectRequested());
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }

    private int[] panelSize(View decor) {
        View panel = decor.findViewById(R.id.keyboard_panel);
        return new int[] {panel.getWidth(), panel.getHeight()};
    }

    /** Rui, v11 on the Nomad: direct mode made the floating keyboard fill the screen. */
    @Test public void directSurfaceNeverChangesKeyboardSize() {
        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        for (boolean floating : new boolean[] {false, true}) {
            FloatingKeyboardLayout root = decor.findViewById(R.id.keyboard_root);
            if (root.isFloating() != floating) {
                float[] f = harness.centre(decor.findViewById(R.id.button_float));
                harness.stroke(decor, f[0], f[1], 0, 0, 1, 10);
                harness.idle(100);
            }
            assertEquals(floating, ((FloatingKeyboardLayout) decor.findViewById(R.id.keyboard_root)).isFloating());
            prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
            harness.idle(100);
            int[] standard = panelSize(decor);
            prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, true).commit();
            harness.idle(100);
            int[] direct = panelSize(decor);
            String mode = floating ? "floating" : "docked";
            assertEquals(mode + " width", standard[0], direct[0]);
            assertEquals(mode + " height", standard[1], direct[1]);
            for (int id : new int[] {R.id.gestures_overlay, R.id.gestures_overlay_num}) {
                InkGestureView ink = decor.findViewById(id);
                SurfaceView surface = surfaceOf(ink);
                assertNotNull(surface);
                if (ink.getVisibility() != View.VISIBLE) continue;
                assertEquals(mode + " surface covers the writing area", ink.getWidth(), surface.getWidth());
                assertEquals(ink.getHeight(), surface.getHeight());
            }
            // Recreated input view (rotation): still the same size with direct ink on.
            View recreated = ime.onCreateInputView();
            ime.setInputView(recreated);
            ime.onStartInputView(ime.editor, false);
            harness.idle(100);
            assertArrayEquals(mode + " after recreation", standard, panelSize(decor));
        }
        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
        ime.onDestroy();
    }

    @Test public void setupTogglesInkModeAndShowsLastStroke() {
        prefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, false).commit();
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
        stroke(decor, c[0] - 60, c[1], 0);
        ime.onDestroy();

        SetupActivity setup = Robolectric.buildActivity(SetupActivity.class).setup().get();
        Button mode = setup.findViewById(R.id.setup_ink_mode);
        TextView stats = setup.findViewById(R.id.setup_ink_stats);
        assertTrue(mode.getText().toString().startsWith("Ink drawing: standard"));
        assertTrue(stats.getText().toString(), stats.getText().toString().startsWith("Last stroke: "));
        mode.performClick();
        assertTrue(prefs().getBoolean(GestureInputMethod.INK_DIRECT, false));
        assertTrue(mode.getText().toString().startsWith("Ink drawing: direct surface"));
        mode.performClick();
        assertFalse(prefs().getBoolean(GestureInputMethod.INK_DIRECT, false));
    }
}
