package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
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
import static org.junit.Assert.*;

/** Pen-ink timing diagnostics. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InkRendererTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    @After public void reset() { InkGestureView.setStatsListener(null); FirmwareInk.resetForTesting(); }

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
        assertFalse(stats.firmware);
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

    /** Without a vendor pen interface the setup button is disabled and says why. */
    @Test public void setupShowsLastStrokeAndNoFastInkWithoutAVendorInterface() {
        FirmwareInk.setForTesting(null);
        prefs().edit().putBoolean(FirmwareInk.PREF, false).commit();
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
        stroke(decor, c[0] - 60, c[1], 0);
        ime.onDestroy();

        SetupActivity setup = Robolectric.buildActivity(SetupActivity.class).setup().get();
        Button mode = setup.findViewById(R.id.setup_ink_mode);
        TextView stats = setup.findViewById(R.id.setup_ink_stats);
        assertEquals("Fast pen ink: not available on this tablet", mode.getText().toString());
        assertFalse(mode.isEnabled());
        assertTrue(stats.getText().toString(), stats.getText().toString().startsWith("Last stroke: "));
        assertTrue(stats.getText().toString(), stats.getText().toString().contains(FirmwareInk.probeNote));
        mode.performClick();
        assertFalse(prefs().getBoolean(FirmwareInk.PREF, false));
    }
}
