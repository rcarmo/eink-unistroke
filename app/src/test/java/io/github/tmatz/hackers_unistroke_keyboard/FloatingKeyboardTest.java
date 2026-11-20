package io.github.tmatz.hackers_unistroke_keyboard;

import android.graphics.Rect;
import android.inputmethodservice.InputMethodService;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/** Detach/float/drag/dock through the real SoftInputWindow, phone and tablet sizes. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30) @LooperMode(LooperMode.Mode.PAUSED)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) // real Region
public class FloatingKeyboardTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    private void tap(View decor, int id) {
        float[] c = harness.centre(decor.findViewById(id));
        harness.stroke(decor, c[0], c[1], 0, 0, 1, 10);
    }
    private Rect panelInWindow(View decor) {
        View panel = decor.findViewById(R.id.keyboard_panel);
        int[] at = new int[2];
        panel.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + panel.getWidth(), at[1] + panel.getHeight());
    }
    private void drag(View decor, float dx, float dy) {
        float[] h = harness.centre(decor.findViewById(R.id.drag_handle));
        harness.stroke(decor, h[0], h[1], dx, dy, 8, 10);
    }

    private void detachDragDock() {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        FloatingKeyboardLayout root = decor.findViewById(R.id.keyboard_root);
        assertFalse("docked by default", root.isFloating());
        InputMethodService.Insets docked = new InputMethodService.Insets();
        ime.onComputeInsets(docked);
        assertNotEquals(InputMethodService.Insets.TOUCHABLE_INSETS_REGION, docked.touchableInsets);

        int dockedHeight = decor.findViewById(R.id.keyboard_panel).getHeight();
        tap(decor, R.id.button_float);
        harness.idle(100);
        assertTrue(root.isFloating());
        assertTrue("compact floating panel is shorter", decor.findViewById(R.id.keyboard_panel).getHeight() < dockedHeight);
        assertEquals("DOCK", ((android.widget.Button) decor.findViewById(R.id.button_float)).getText().toString());
        View panel = decor.findViewById(R.id.keyboard_panel);
        assertTrue("root spans the window, panel floats inside it", root.getHeight() > panel.getHeight());
        int maxWidth = ime.getResources().getDimensionPixelSize(R.dimen.floating_max_width);
        assertTrue(panel.getWidth() <= maxWidth && panel.getWidth() < root.getWidth());
        int compactWidth = ime.getResources().getDimensionPixelSize(R.dimen.compact_button_width);
        int compactHeight = ime.getResources().getDimensionPixelSize(R.dimen.compact_button_height);
        assertEquals("compact keys while floating", compactWidth, decor.findViewById(R.id.button_ctrl).getWidth());
        assertEquals(compactHeight, decor.findViewById(R.id.button_alt).getHeight());
        assertEquals(ime.getResources().getDimensionPixelSize(R.dimen.compact_handle_height),
                decor.findViewById(R.id.handle_bar).getHeight());
        // Compact modifier outlines while floating (SHIFT locked = two taps).
        float[] shift = harness.centre(decor.findViewById(R.id.button_shift));
        harness.stroke(decor, shift[0], shift[1], 0, 0, 1, 10);
        harness.stroke(decor, shift[0], shift[1], 0, 0, 1, 10);
        assertEquals(R.drawable.button_locked_compact,
                org.robolectric.Shadows.shadowOf(decor.findViewById(R.id.button_shift).getBackground()).getCreatedFromResId());
        harness.stroke(decor, shift[0], shift[1], 0, 0, 1, 10);

        InputMethodService.Insets floating = new InputMethodService.Insets();
        ime.onComputeInsets(floating);
        assertEquals(InputMethodService.Insets.TOUCHABLE_INSETS_REGION, floating.touchableInsets);
        assertEquals(panelInWindow(decor), floating.touchableRegion.getBounds());
        assertEquals("app is not resized under a floating keyboard", decor.getHeight(), floating.contentTopInsets);
        assertEquals(decor.getHeight(), floating.visibleTopInsets);

        // Drag far up-left, then far down-right: always clamped inside the window.
        int margin = ime.getResources().getDimensionPixelSize(R.dimen.floating_margin);
        int[] rootAt = new int[2];
        root.getLocationInWindow(rootAt);
        drag(decor, -5000, -5000);
        harness.idle(50);
        Rect topLeft = panelInWindow(decor);
        assertEquals(rootAt[0] + margin, topLeft.left);
        assertEquals(rootAt[1] + margin, topLeft.top);
        ime.onComputeInsets(floating);
        assertEquals("touch region follows the panel", topLeft, floating.touchableRegion.getBounds());
        drag(decor, 5000, 5000);
        harness.idle(50);
        Rect bottomRight = panelInWindow(decor);
        assertEquals(rootAt[0] + root.getWidth() - margin, bottomRight.right);
        assertEquals(rootAt[1] + root.getHeight() - margin, bottomRight.bottom);

        // Writing still works while floating.
        int before = harness.writes;
        float[] c = harness.centre(decor.findViewById(R.id.gestures_overlay));
        harness.stroke(decor, c[0] - 40, c[1], 80, 0, 20, 10);
        tap(decor, R.id.button_enter);
        assertTrue(harness.writes > before);

        // Position and mode survive input-view recreation (rotation, config change).
        float fx = root.fractionX(), fy = root.fractionY();
        View recreated = ime.onCreateInputView();
        FloatingKeyboardLayout again = recreated.findViewById(R.id.keyboard_root);
        assertTrue(again.isFloating());
        assertEquals(fx, again.fractionX(), 0.0001f);
        assertEquals(fy, again.fractionY(), 0.0001f);
        ime.setInputView(recreated);
        ime.onStartInputView(ime.editor, false);
        harness.idle(100);

        // Dock again: normal docked insets.
        tap(decor, R.id.button_float);
        harness.idle(100);
        FloatingKeyboardLayout current = decor.findViewById(R.id.keyboard_root);
        assertFalse(current.isFloating());
        InputMethodService.Insets redocked = new InputMethodService.Insets();
        ime.onComputeInsets(redocked);
        assertNotEquals(InputMethodService.Insets.TOUCHABLE_INSETS_REGION, redocked.touchableInsets);
        assertEquals(current.getWidth(), decor.findViewById(R.id.keyboard_panel).getWidth());
        assertEquals("full-size keys when docked", ime.getResources().getDimensionPixelSize(R.dimen.button_width),
                decor.findViewById(R.id.button_ctrl).getWidth());

        tap(decor, R.id.button_hide);
        harness.idle(100);
        assertEquals("no contained failures", "", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void phoneDetachDragDock() { detachDragDock(); }

    @Config(qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
    @Test public void nomadSizedDetachDragDock() { detachDragDock(); }

    @Config(qualifiers = "sw800dp-w1280dp-h800dp-land-mdpi")
    @Test public void landscapeTabletDetachDragDock() { detachDragDock(); }
}
