package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/**
 * Draws the real views with Robolectric native graphics and checks they suit an
 * e-ink panel: neutral greys only (no colour), almost all pixels pure black or pure
 * white (only anti-aliased text/stroke edges in between), white faces, black
 * outlines, no animation on the IME window. PNGs are written for visual review.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EinkRenderTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    static Bitmap render(View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE); // e-ink paper under any transparent pixels
        view.draw(canvas);
        return bitmap;
    }

    static void save(Bitmap bitmap, String name) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "render");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    /** Returns the fraction of pixels that are neither near-black nor near-white. */
    static double assertMonochrome(Bitmap bitmap, String name) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        int mid = 0, black = 0;
        for (int p : pixels) {
            int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
            assertTrue(name + ": coloured pixel " + Integer.toHexString(p),
                    Math.abs(r - g) <= 3 && Math.abs(g - b) <= 3 && Math.abs(r - b) <= 3);
            if (r > 16 && r < 240) mid++;
            if (r <= 16) black++;
        }
        double midFraction = mid / (double) pixels.length;
        assertTrue(name + ": too many grey pixels " + midFraction, midFraction < 0.05);
        assertTrue(name + ": no black outlines/text", black > 0);
        return midFraction;
    }

    static void assertWhiteFaceBlackOutline(Bitmap bitmap, View root, View view, String name) {
        int[] r = new int[2], v = new int[2];
        root.getLocationInWindow(r);
        view.getLocationInWindow(v);
        int x = v[0] - r[0], y = v[1] - r[1];
        int density = Math.round(view.getResources().getDisplayMetrics().density);
        // Faces are white just inside the outline at mid-height.
        int faceX = x + 12 * density, faceY = y + view.getHeight() / 2;
        assertEquals(name + " face", Color.WHITE, bitmap.getPixel(faceX, faceY) | 0xFF000000);
        // A black outline crosses the vertical centre line near the left edge.
        boolean outline = false;
        // Shared grid: the line may be the frame or divider just outside the cell.
        for (int dx = -3 * density; dx < 6 * density && !outline; dx++) {
            int p = bitmap.getPixel(Math.max(0, Math.min(bitmap.getWidth() - 1, x + dx)), y + view.getHeight() / 2);
            outline = Color.red(p) <= 16;
        }
        assertTrue(name + " outline", outline);
    }

    @Test public void dockedFloatingAndKeyPanelsAreMonochromeOutlines() throws Exception {
        ImeLifecycleTest.TestIme ime = harness.start();
        View decor = ime.getWindow().getWindow().getDecorView();
        WindowManager.LayoutParams attributes = ime.getWindow().getWindow().getAttributes();
        assertEquals("no IME window animation", 0, attributes.windowAnimations);
        assertEquals("no dim behind", 0, attributes.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        View panel = decor.findViewById(R.id.keyboard_panel);
        Bitmap docked = render(panel);
        save(docked, "docked");
        assertMonochrome(docked, "docked");
        // One frame + shared dividers bound every region.
        for (int id : new int[] {R.id.left_panel, R.id.gesture_area, R.id.right_panel}) {
            assertWhiteFaceBlackOutline(docked, panel, decor.findViewById(id), "docked " + ime.getResources().getResourceEntryName(id));
        }

        // Ink: a recognised stroke is cleared immediately; an in-progress stroke is black.
        View ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        long down = android.os.SystemClock.uptimeMillis();
        harness.touch(decor, android.view.MotionEvent.ACTION_DOWN, c[0] - 60, c[1] - 30, down, down);
        for (int i = 1; i <= 12; i++) {
            harness.idle(10);
            harness.touch(decor, android.view.MotionEvent.ACTION_MOVE, c[0] - 60 + 10 * i, c[1] - 30 + 5 * i, down, android.os.SystemClock.uptimeMillis());
        }
        Bitmap inking = render(panel);
        save(inking, "inking");
        assertMonochrome(inking, "inking");
        harness.touch(decor, android.view.MotionEvent.ACTION_UP, c[0] + 60, c[1] + 30, down, android.os.SystemClock.uptimeMillis());
        harness.idle(500);

        // Modifier states: active (thick outline) and locked (double outline), never filled.
        float[] shift = harness.centre(decor.findViewById(R.id.button_shift));
        harness.stroke(decor, shift[0], shift[1], 0, 0, 1, 10);
        Bitmap active = render(panel);
        save(active, "shift-active");
        assertMonochrome(active, "shift active");
        assertWhiteFaceBlackOutline(active, panel, decor.findViewById(R.id.button_shift), "active shift");
        harness.stroke(decor, shift[0], shift[1], 0, 0, 1, 10);
        Bitmap locked = render(panel);
        save(locked, "shift-locked");
        assertMonochrome(locked, "shift locked");

        // Extra key panel.
        float[] key = harness.centre(decor.findViewById(R.id.button_key));
        harness.stroke(decor, key[0], key[1], 0, 0, 1, 10);
        Bitmap keys = render(panel);
        save(keys, "keys");
        assertMonochrome(keys, "keys");
        assertWhiteFaceBlackOutline(keys, panel, decor.findViewById(R.id.keyboard_area), "extra-key grid");
        harness.stroke(decor, key[0], key[1], 0, 0, 1, 10);

        // ABC stroke reminder, docked.
        float[] abc = harness.centre(decor.findViewById(R.id.button_reminder));
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10);
        harness.idle(100);
        Bitmap reminderDocked = render(panel);
        save(reminderDocked, "reminder-docked");
        assertMonochrome(reminderDocked, "reminder docked");
        // Tap the writing area: special-character mode shows the symbols page.
        float[] w = harness.centre(decor.findViewById(R.id.gestures_overlay));
        harness.stroke(decor, w[0], w[1], 0, 0, 1, 10);
        harness.idle(InkGestureView.INK_HOLD_MS + 100);
        Bitmap reminderSymbols = render(panel);
        save(reminderSymbols, "reminder-symbols");
        assertMonochrome(reminderSymbols, "reminder symbols");
        abc = harness.centre(decor.findViewById(R.id.button_reminder));
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10); // letters -> symbols (chosen)
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10); // symbols -> hidden
        harness.idle(100);

        // Floating: the window outside the panel draws nothing at all.
        float[] f = harness.centre(decor.findViewById(R.id.button_float));
        harness.stroke(decor, f[0], f[1], 0, 0, 1, 10);
        harness.idle(100);
        View root = decor.findViewById(R.id.keyboard_root);
        Bitmap transparent = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(transparent));
        View floatingPanel = decor.findViewById(R.id.keyboard_panel);
        assertEquals("nothing drawn above the floating panel", 0, Color.alpha(transparent.getPixel(root.getWidth() / 2, Math.max(0, floatingPanel.getTop() / 2))));
        View floatingShift = decor.findViewById(R.id.button_shift);
        assertEquals("FLOAT/DOCK cancels input and clears modifiers", R.drawable.key,
                org.robolectric.Shadows.shadowOf(floatingShift.getBackground()).getCreatedFromResId());
        float[] fs = harness.centre(floatingShift);
        harness.stroke(decor, fs[0], fs[1], 0, 0, 1, 10);
        harness.stroke(decor, fs[0], fs[1], 0, 0, 1, 10);
        assertEquals("SHIFT locked again, compact outline", R.drawable.button_locked_compact,
                org.robolectric.Shadows.shadowOf(floatingShift.getBackground()).getCreatedFromResId());
        Bitmap shiftCell = render(floatingShift);
        int ringPixels = 0;
        for (int y = 0; y < shiftCell.getHeight(); y++) if (Color.red(shiftCell.getPixel(Math.round(3 * ime.getResources().getDisplayMetrics().density), y)) < 128) ringPixels++;
        assertTrue("locked rings drawn in compact cell: " + ringPixels + " of " + shiftCell.getHeight(), ringPixels > shiftCell.getHeight() / 3);
        Bitmap floating = render(root);
        save(floating, "floating-window");
        assertMonochrome(floating, "floating");
        abc = harness.centre(decor.findViewById(R.id.button_reminder));
        harness.stroke(decor, abc[0], abc[1], 0, 0, 1, 10);
        harness.idle(100);
        Bitmap floatingReminder = render(root);
        save(floatingReminder, "floating-reminder");
        assertMonochrome(floatingReminder, "floating reminder");
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void setupScreenIsMonochromeOutlines() throws Exception {
        Activity setup = Robolectric.buildActivity(SetupActivity.class).setup().get();
        View content = ((ViewGroup) setup.findViewById(android.R.id.content)).getChildAt(0);
        assertFalse("no grey scrollbar thumb", content.isVerticalScrollBarEnabled());
        assertEquals("no overscroll glow", View.OVER_SCROLL_NEVER, content.getOverScrollMode());
        Bitmap bitmap = render(content);
        save(bitmap, "setup");
        assertMonochrome(bitmap, "setup");
        android.widget.Button first = null;
        ViewGroup column = (ViewGroup) ((ViewGroup) content).getChildAt(0);
        for (int i = 0; i < column.getChildCount() && first == null; i++) {
            if (column.getChildAt(i) instanceof android.widget.Button) first = (android.widget.Button) column.getChildAt(i);
        }
        assertNotNull(first);
        assertEquals(0f, first.getElevation(), 0f);
        assertNull(first.getStateListAnimator());
    }
}
