package io.github.rcarmo.einkunistroke;

import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/** v13: a short setup screen; errors and diagnostics appear only when wanted. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "w468dp-h624dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SetupScreenTest {
    @After public void reset() { FirmwareInk.resetForTesting(); }

    private SetupActivity open() {
        return Robolectric.buildActivity(SetupActivity.class).setup().resume().get();
    }
    private static View content(SetupActivity setup) {
        return ((ViewGroup) setup.findViewById(android.R.id.content)).getChildAt(0);
    }

    @Test public void quietByDefaultWithDiagnosticsFolded() throws Exception {
        CrashReports.clear(org.robolectric.RuntimeEnvironment.getApplication());
        SetupActivity setup = open();
        assertEquals(View.GONE, setup.findViewById(R.id.setup_crash_section).getVisibility());
        assertEquals(View.GONE, setup.findViewById(R.id.setup_message).getVisibility());
        assertEquals(View.GONE, setup.findViewById(R.id.setup_details).getVisibility());
        String status = ((TextView) setup.findViewById(R.id.setup_status)).getText().toString();
        assertFalse("status fits on one line: " + status, status.contains("\n"));
        Bitmap folded = EinkRenderTest.render(content(setup));
        EinkRenderTest.save(folded, "setup-folded");
        EinkRenderTest.assertMonochrome(folded, "setup folded");

        Button toggle = setup.findViewById(R.id.setup_details_toggle);
        assertEquals("Show diagnostics", toggle.getText().toString());
        toggle.performClick();
        assertEquals(View.VISIBLE, setup.findViewById(R.id.setup_details).getVisibility());
        assertEquals("Hide diagnostics", toggle.getText().toString());
        String stats = ((TextView) setup.findViewById(R.id.setup_ink_stats)).getText().toString();
        assertTrue(stats, stats.contains(FirmwareInk.probeNote)); // vendor ink status, here: none found
        Bitmap open = EinkRenderTest.render(content(setup));
        EinkRenderTest.save(open, "setup-diagnostics");
        EinkRenderTest.assertMonochrome(open, "setup diagnostics");
        toggle.performClick();
        assertEquals(View.GONE, setup.findViewById(R.id.setup_details).getVisibility());
    }

    @Test public void anErrorReportAppearsAtTheTopUntilCleared() {
        android.content.Context app = org.robolectric.RuntimeEnvironment.getApplication();
        CrashReports.caught(app, "test", new IllegalStateException("boom"));
        SetupActivity setup = open();
        View section = setup.findViewById(R.id.setup_crash_section);
        assertEquals(View.VISIBLE, section.getVisibility());
        ViewGroup column = (ViewGroup) ((ViewGroup) content(setup)).getChildAt(0);
        int index = column.indexOfChild(section);
        assertTrue("error shown before the setup steps", index >= 0 && index < 5);
        Button clear = null;
        for (View v : section.getTouchables()) {
            if (v instanceof Button && ((Button) v).getText().toString().startsWith("Clear")) clear = (Button) v;
        }
        assertNotNull(clear);
        clear.performClick();
        assertEquals(View.GONE, section.getVisibility());
    }

    @Test public void setupFillsTheScreenAndLogsItsWindowSize() {
        SetupActivity setup = open();
        android.view.WindowManager.LayoutParams lp = setup.getWindow().getAttributes();
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, lp.width);
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, lp.height);
        String log = ImeDiagnostics.recent(setup);
        assertTrue(log, log.contains("setup window "));
        assertTrue(log, log.contains(", display "));
        setup.onWindowFocusChanged(true);
        setup.onWindowFocusChanged(true);
        assertEquals("", CrashReports.last(setup));
    }

    @Test public void setupShowsTheLegalNotices() {
        SetupActivity setup = open();
        TextView about = setup.findViewById(R.id.setup_about);
        String text = about.getText().toString();
        assertEquals(View.VISIBLE, about.getVisibility());
        for (String part : new String[] {BuildConfig.VERSION_NAME, "MATSUDA Takashi", "GNU General Public License version 3",
                "NO WARRANTY", "Hanvon Ink SDK", "Apache License 2.0", "https://github.com/rcarmo/eink-unistroke"}) {
            assertTrue(part, text.contains(part));
        }
    }

    @Test public void adbFallbackUsesTheImeIdAndroidStores() {
        SetupActivity setup = open();
        String id = new android.content.ComponentName(setup, GestureInputMethod.class).flattenToShortString();
        assertEquals("io.github.rcarmo.einkunistroke/.GestureInputMethod", id);
        TextView adb = setup.findViewById(R.id.setup_adb);
        assertTrue(adb.getText().toString(), adb.getText().toString().contains("adb shell ime set " + id));
    }
}
