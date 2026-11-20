package io.github.tmatz.hackers_unistroke_keyboard;

import android.view.View;
import android.widget.Button;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/** KBD: switch keyboards from the bar, docked and floating, without disabling this one. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KeyboardSwitchTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    private void tap(View decor, int id) {
        float[] c = harness.centre(decor.findViewById(id));
        harness.stroke(decor, c[0], c[1], 0, 0, 1, 10);
        harness.idle(50);
    }

    private void assertInBarBetween(View decor, int leftId, int id, int rightId) {
        View left = decor.findViewById(leftId), button = decor.findViewById(id), right = decor.findViewById(rightId);
        assertEquals(View.VISIBLE, button.getVisibility());
        assertTrue(button.getWidth() > 0 && button.getHeight() > 0);
        assertTrue("after " + leftId, button.getLeft() >= left.getRight());
        assertTrue("before " + rightId, button.getRight() <= right.getLeft());
        assertEquals(left.getWidth(), button.getWidth());
        assertEquals(left.getHeight(), button.getHeight());
    }

    private int pickerRequests(GestureInputMethod ime) {
        String log = ImeDiagnostics.recent(ime);
        return log.split("keyboard picker requested", -1).length - 1;
    }

    @Test public void switchButtonOpensPickerAndKeepsKeyboardWorking() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        for (boolean floating : new boolean[] {false, true}) {
            if (((FloatingKeyboardLayout) decor.findViewById(R.id.keyboard_root)).isFloating() != floating) {
                tap(decor, R.id.button_float);
                harness.idle(100);
            }
            Button kbd = decor.findViewById(R.id.button_switch);
            assertEquals("KBD", kbd.getText().toString());
            assertNotNull(kbd.getContentDescription());
            assertInBarBetween(decor, R.id.button_reminder, R.id.button_switch, R.id.drag_handle);

            int before = pickerRequests(ime);
            tap(decor, R.id.button_switch); // real touch through the window
            assertEquals("tap opens the system picker", before + 1, pickerRequests(ime));

            // Dismissing the picker leaves this keyboard usable: strokes still type.
            int writes = harness.writes;
            float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
            harness.stroke(decor, c[0] - 40, c[1], 80, 0, 20, 10);
            tap(decor, R.id.button_enter);
            assertTrue((floating ? "floating" : "docked") + " keyboard still active", harness.writes > writes);

            // Hold: previous keyboard; none in this test environment, so the picker.
            before = pickerRequests(ime);
            assertTrue(kbd.performLongClick());
            assertTrue(ImeDiagnostics.recent(ime).contains("previous keyboard requested"));
            assertEquals("no previous keyboard falls back to the picker", before + 1, pickerRequests(ime));
        }
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }
}
