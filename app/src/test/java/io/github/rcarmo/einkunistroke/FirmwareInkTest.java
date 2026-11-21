package io.github.rcarmo.einkunistroke;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Binder;
import android.os.Parcel;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/**
 * Vendor pen ink (Supernote, Hanvon/Penstar): the keyboard claims the firmware only
 * for its visible writing area and releases it on every exit. Real firmware behaviour
 * needs a device; these tests pin the keyboard's side of the contract.
 */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 30, qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FirmwareInkTest {
    private final WindowTouchTest harness = new WindowTouchTest();

    /** Records vendor operations; runs them inline. */
    static final class FakeInk extends FirmwareInk {
        final List<String> ops = new ArrayList<>();
        final List<Area> areas = new ArrayList<>();
        boolean claimed;
        FakeInk() { super(Runnable::run); }
        boolean alsoDraws;
        @Override boolean keyboardAlsoDraws() { return alsoDraws; }
        @Override String name() { return "Fake pen ink"; }
        @Override protected void configure(Area area, boolean first) {
            ops.add(first ? "claim" : "move");
            areas.add(area);
            claimed = true;
        }
        @Override protected void clearInk() { ops.add("clear"); }
        @Override protected void releasePen() { ops.add("release"); claimed = false; }
        boolean pausable;
        @Override protected boolean canPause() { return pausable; }
        @Override protected void pauseInk() { ops.add("pause"); }
        String last() { return ops.isEmpty() ? "" : ops.get(ops.size() - 1); }
    }

    private FakeInk fake;

    private android.content.SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication()
                .getSharedPreferences(GestureInputMethod.LAYOUT_PREFS, Context.MODE_PRIVATE);
    }

    @Before public void install() {
        fake = new FakeInk();
        FirmwareInk.setForTesting(fake);
        prefs().edit().putBoolean(FirmwareInk.PREF, true).commit();
    }
    @After public void reset() {
        prefs().edit().putBoolean(FirmwareInk.PREF, false).commit();
        FirmwareInk.resetForTesting();
    }

    private static Rect onScreen(View v) {
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        return new Rect(at[0], at[1], at[0] + v.getWidth(), at[1] + v.getHeight());
    }

    /** A pen (stylus) stroke; returns whether the view hid its own ink mid-stroke. */
    private boolean penStroke(View decor, InkGestureView ink, float x0, float y, int tool) {
        long down = SystemClock.uptimeMillis();
        dispatch(decor, MotionEvent.ACTION_DOWN, x0, y, down, tool);
        boolean hiddenMidStroke = true;
        for (int i = 1; i <= 15; i++) {
            harness.idle(16);
            dispatch(decor, MotionEvent.ACTION_MOVE, x0 + 8 * i, y, down, tool);
            hiddenMidStroke &= !ink.isGestureVisible() && ink.isFirmwareStroke();
        }
        harness.idle(16);
        dispatch(decor, MotionEvent.ACTION_UP, x0 + 120, y, down, tool);
        return hiddenMidStroke;
    }

    private static void dispatch(View root, int action, float x, float y, long down, int tool) {
        MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
        props.id = 0;
        props.toolType = tool;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = x;
        coords.y = y;
        coords.pressure = 1;
        coords.size = 1;
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1,
                new MotionEvent.PointerProperties[] {props}, new MotionEvent.PointerCoords[] {coords},
                0, 0, 1, 1, 0, 0, tool == MotionEvent.TOOL_TYPE_STYLUS
                        ? InputDevice.SOURCE_STYLUS | InputDevice.SOURCE_TOUCHSCREEN : InputDevice.SOURCE_TOUCHSCREEN, 0);
        root.dispatchTouchEvent(e);
        e.recycle();
    }

    @Test public void penInkIsClaimedForTheWritingAreaAndClearedAfterTheHold() {
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        assertEquals(Arrays.asList("claim"), fake.ops);
        assertEquals("exactly the writing area", onScreen(decor.findViewById(R.id.gesture_area)), fake.areas.get(0).rect);
        assertTrue(fake.drawsStylus());

        float[] c = harness.centre(ink);
        int before = harness.writes;
        assertTrue("keyboard ink hidden while the firmware draws", penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS));
        assertTrue("recognition still uses Android pen events", harness.writes > before);
        assertTrue(ink.isGestureVisible());
        assertFalse("no keyboard-drawn trace on top of the firmware ink", ink.hasHeldInk());
        assertTrue(InkGestureView.lastStats().firmware);
        assertEquals("no keyboard redraw during a firmware stroke (it erases Supernote ink)", 0, ink.strokeRedraws);
        assertEquals(0, InkGestureView.lastStats().screenUpdates);
        assertTrue(InkGestureView.lastStats().summary().contains("firmware drew the ink"));
        assertEquals("not cleared before the hold", "claim", fake.last());
        harness.idle(InkGestureView.INK_HOLD_MS + 20);
        assertEquals(Arrays.asList("claim", "clear"), fake.ops);

        // A new stroke within the hold keeps the earlier ink until the new one ends.
        penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS);
        harness.idle(100);
        penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS);
        harness.idle(InkGestureView.INK_HOLD_MS + 20);
        assertEquals(Arrays.asList("claim", "clear", "clear"), fake.ops);

        // Fingers are not drawn by pen firmware: the keyboard draws them as before.
        assertFalse(penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_FINGER));
        assertTrue(ink.hasHeldInk());
        assertFalse(InkGestureView.lastStats().firmware);
        assertTrue("the keyboard still redraws finger ink live: " + ink.strokeRedraws, ink.strokeRedraws >= 15);
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
        assertEquals("release", fake.last());
    }

    private static void hover(InkGestureView view, int action, float x, float y) {
        MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
        props.id = 0;
        props.toolType = MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.x = x;
        coords.y = y;
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, 1,
                new MotionEvent.PointerProperties[] {props}, new MotionEvent.PointerCoords[] {coords},
                0, 0, 1, 1, 0, 0, InputDevice.SOURCE_STYLUS, 0);
        view.dispatchHoverEvent(e);
        e.recycle();
    }

    /** Rui, version 21: a drag that ended inside the keyboard left a loose firmware stroke. */
    @Test public void penDragFromAKeyAcrossTheWritingAreaIsCleared() {
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] k = harness.centre(decor.findViewById(R.id.button_ctrl));
        float[] c = harness.centre(ink);
        long down = SystemClock.uptimeMillis();
        dispatch(decor, MotionEvent.ACTION_DOWN, k[0], k[1], down, MotionEvent.TOOL_TYPE_STYLUS);
        for (int i = 1; i <= 10; i++) {
            harness.idle(16);
            dispatch(decor, MotionEvent.ACTION_MOVE, k[0] + (c[0] - k[0]) * i / 10, k[1] + (c[1] - k[1]) * i / 10,
                    down, MotionEvent.TOOL_TYPE_STYLUS);
        }
        dispatch(decor, MotionEvent.ACTION_UP, c[0], c[1], down, MotionEvent.TOOL_TYPE_STYLUS);
        assertFalse("the writing area never saw this touch", ink.isFirmwareStroke());
        harness.idle(InkGestureView.INK_HOLD_MS + 20);
        assertEquals("ink the drag left in the writing area is wiped", Arrays.asList("claim", "clear"), fake.ops);

        // A finger drag is not drawn by pen firmware: nothing to clear.
        harness.stroke(decor, k[0], k[1], c[0] - k[0], c[1] - k[1], 10, 16);
        harness.idle(InkGestureView.INK_HOLD_MS + 20);
        assertEquals(Arrays.asList("claim", "clear"), fake.ops);

        // A writing-area stroke is cleared once, not again by the window-wide check.
        penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS);
        harness.idle(InkGestureView.INK_HOLD_MS + 20);
        assertEquals(Arrays.asList("claim", "clear", "clear"), fake.ops);
        assertEquals("", CrashReports.last(ime));
    }

    @Test public void penHoveringAwayPausesInkUntilItReturns() {
        fake.pausable = true;
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        hover(ink, MotionEvent.ACTION_HOVER_ENTER, c[0], c[1]);
        hover(ink, MotionEvent.ACTION_HOVER_EXIT, c[0], c[1]);
        harness.idle(FirmwareInk.PAUSE_DELAY_MS + 20);
        assertTrue(fake.paused());
        assertEquals("a drag from the app is not inked", Arrays.asList("claim", "pause"), fake.ops);

        // The panel moves while paused: the new area is sent only when the pen returns.
        fake.activate(new FirmwareInk.Area(new Rect(0, 0, 100, 100), 1000, 1000, 0));
        harness.idle(FirmwareInk.AREA_SETTLE_MS + 50);
        assertEquals(Arrays.asList("claim", "pause"), fake.ops);
        hover(ink, MotionEvent.ACTION_HOVER_ENTER, c[0], c[1]);
        assertFalse(fake.paused());
        assertEquals(Arrays.asList("claim", "pause", "move"), fake.ops);
        fake.activate(new FirmwareInk.Area(onScreen(decor.findViewById(R.id.gesture_area)), 1000, 1000, 0));
        harness.idle(FirmwareInk.AREA_SETTLE_MS + 50);
        fake.ops.clear();

        // Touching down leaves hover first; the stroke that follows keeps its ink.
        hover(ink, MotionEvent.ACTION_HOVER_EXIT, c[0], c[1]);
        penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS);
        assertFalse(fake.paused());
        // The pen lifts away: the pending clear runs before ink pauses.
        hover(ink, MotionEvent.ACTION_HOVER_EXIT, c[0], c[1]);
        harness.idle(FirmwareInk.PAUSE_DELAY_MS + 20);
        assertEquals(Arrays.asList("clear", "pause"), fake.ops);

        // Exit resets the pause; the next activation claims normally.
        ime.onDestroy();
        assertFalse(fake.paused());
        assertEquals("", CrashReports.last(ime));
    }

    @Test public void backendsThatCannotPauseKeepInking() {
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        InkGestureView ink = ime.getWindow().getWindow().getDecorView().findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        hover(ink, MotionEvent.ACTION_HOVER_EXIT, c[0], c[1]);
        harness.idle(FirmwareInk.PAUSE_DELAY_MS + 20);
        assertFalse(fake.paused());
        assertEquals(Arrays.asList("claim"), fake.ops);
    }

    @Test public void supernoteStyleBackendKeepsKeyboardInkBehindTheFirmwareInk() {
        fake.alsoDraws = true;
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        int before = harness.writes;
        assertFalse("keyboard ink stays visible during the firmware stroke", penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS));
        assertTrue(harness.writes > before);
        assertTrue("the keyboard redraws live, so any panel refresh shows the stroke: " + ink.strokeRedraws, ink.strokeRedraws >= 15);
        assertTrue("finished keyboard ink is held as without firmware ink", ink.hasHeldInk());
        harness.idle(400);
        assertTrue("firmware ink is still cleared: " + fake.ops, fake.ops.contains("clear"));
        InkGestureView.Stats stats = InkGestureView.lastStats();
        assertTrue(stats.firmware && stats.hybrid);
        assertTrue(stats.summary(), stats.summary().contains("keyboard drew the stroke behind it"));
    }

    @Test public void everyExitReleasesThePenAndFlushesAPendingClear() {
        String[] exits = {"finish view", "hidden", "finish input", "unbind", "configuration", "keys panel", "setting off", "destroy"};
        for (String exit : exits) {
            fake.ops.clear();
            prefs().edit().putBoolean(FirmwareInk.PREF, true).commit();
            ImeLifecycleTest.TestIme ime = harness.start();
            harness.idle(50);
            View decor = ime.getWindow().getWindow().getDecorView();
            InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
            assertTrue(exit, fake.claimed);
            float[] c = harness.centre(ink);
            penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS);
            switch (exit) {
                case "finish view": ime.onFinishInputView(false); break;
                case "hidden": ime.onWindowHidden(); break;
                case "finish input": ime.onFinishInput(); break;
                case "unbind": ime.onUnbindInput(); break;
                case "configuration": ime.onConfigurationChanged(new Configuration(ime.getResources().getConfiguration())); break;
                case "keys panel": {
                    float[] k = harness.centre(decor.findViewById(R.id.button_key));
                    harness.stroke(decor, k[0], k[1], 0, 0, 1, 10);
                    harness.idle(50);
                    break;
                }
                case "setting off": prefs().edit().putBoolean(FirmwareInk.PREF, false).commit(); break;
                default: ime.onDestroy();
            }
            assertFalse(exit + ": pen still claimed", fake.claimed);
            assertEquals(exit, Arrays.asList("claim", "clear", "release"), fake.ops);
            harness.idle(1000);
            if (exit.equals("configuration")) {
                // Android rebuilds the still-visible keyboard: a fresh claim for its new area.
                assertEquals(Arrays.asList("claim", "clear", "release", "claim"), fake.ops);
                View rebuilt = ime.getWindow().getWindow().getDecorView().findViewById(R.id.gesture_area);
                assertEquals(onScreen(rebuilt), fake.areas.get(fake.areas.size() - 1).rect);
                ime.onDestroy();
                assertEquals("release", fake.last());
                continue;
            }
            assertEquals(exit + ": nothing after release", "release", fake.last());
            if (!exit.equals("destroy")) ime.onDestroy();
        }
    }

    @Test public void movingThePanelMovesTheAreaAndVendorNoteAppsAreLeftAlone() {
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        View decor = ime.getWindow().getWindow().getDecorView();
        Rect docked = fake.areas.get(0).rect;
        float[] f = harness.centre(decor.findViewById(R.id.button_float));
        harness.stroke(decor, f[0], f[1], 0, 0, 1, 10);
        harness.idle(FirmwareInk.AREA_SETTLE_MS + 100);
        assertTrue(((FloatingKeyboardLayout) decor.findViewById(R.id.keyboard_root)).isFloating());
        assertEquals("move", fake.last());
        Rect floating = fake.areas.get(fake.areas.size() - 1).rect;
        assertNotEquals(docked, floating);
        assertEquals(onScreen(decor.findViewById(R.id.gesture_area)), floating);

        // Ratta's own Notes app uses the same firmware ink for its pages.
        ime.onFinishInputView(false);
        ime.editor.packageName = "com.ratta.supernote.note";
        ime.onStartInput(ime.editor, false);
        ime.onStartInputView(ime.editor, false);
        harness.idle(100);
        assertFalse(fake.claimed);
        ime.editor.packageName = "org.mozilla.firefox";
        ime.onStartInput(ime.editor, false);
        ime.onStartInputView(ime.editor, false);
        harness.idle(100);
        assertTrue(fake.claimed);
        ime.onDestroy();
        assertFalse(fake.claimed);
    }

    /** One vendor failure stops firmware ink; the keyboard draws ink itself again. */
    @Test public void aVendorFailureFallsBackToKeyboardInk() {
        final int[] releases = {0};
        FirmwareInk broken = new FirmwareInk(Runnable::run) {
            @Override String name() { return "Broken"; }
            @Override protected void configure(Area area, boolean first) { throw new SecurityException("denied"); }
            @Override protected void clearInk() { }
            @Override protected void releasePen() { releases[0]++; }
        };
        FirmwareInk.setForTesting(broken);
        ImeLifecycleTest.TestIme ime = harness.start();
        harness.idle(50);
        assertTrue(broken.failed());
        assertFalse(broken.drawsStylus());
        assertEquals("best-effort release after the failure", 1, releases[0]);
        assertTrue(broken.status(), broken.status().contains("SecurityException denied"));
        View decor = ime.getWindow().getWindow().getDecorView();
        InkGestureView ink = decor.findViewById(R.id.gestures_overlay);
        float[] c = harness.centre(ink);
        assertFalse(penStroke(decor, ink, c[0] - 60, c[1], MotionEvent.TOOL_TYPE_STYLUS));
        assertTrue(ink.hasHeldInk());
        assertEquals("", CrashReports.last(ime));
        ime.onDestroy();
    }

    @Test public void setupSwitchesFastPenInkAndShowsItsStatus() {
        prefs().edit().putBoolean(FirmwareInk.PREF, false).commit();
        SetupActivity setup = Robolectric.buildActivity(SetupActivity.class).setup().resume().get();
        Button mode = setup.findViewById(R.id.setup_ink_mode);
        TextView stats = setup.findViewById(R.id.setup_ink_stats);
        assertTrue(mode.isEnabled());
        assertEquals("Fast pen ink: off (tap to try Fake pen ink)", mode.getText().toString());
        assertTrue(stats.getText().toString(), stats.getText().toString().contains("Fake pen ink: ready"));
        mode.performClick();
        assertTrue(prefs().getBoolean(FirmwareInk.PREF, false));
        assertEquals("Fast pen ink: Fake pen ink, on (tap to turn off)", mode.getText().toString());
        mode.performClick();
        assertFalse(prefs().getBoolean(FirmwareInk.PREF, false));
    }

    // --- Supernote wire format -------------------------------------------------------

    /** Every point of the screen is disabled iff it lies outside the area, for both field readings. */
    @Test public void supernoteDisabledAreasCoverExactlyTheOutsideEitherWay() {
        int w = 1404, h = 1872;
        Rect[] areas = {new Rect(100, 1300, 1300, 1700), new Rect(0, 1400, 1404, 1872),
                new Rect(0, 0, 1404, 1872), new Rect(5, 7, 9, 11)};
        for (Rect area : areas) {
            List<int[]> rects = SupernoteFirmwareInk.disabledAround(area, w, h);
            for (int x = 0; x < w; x += 13) for (int y = 0; y < h; y += 17) {
                boolean inside = area.contains(x, y);
                boolean asEdges = false, asSizes = false;
                for (int[] r : rects) {
                    asEdges |= x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
                    asSizes |= x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
                }
                assertEquals(area + " right/bottom at " + x + "," + y, !inside, asEdges);
                assertFalse(area + " width/height covers the writing area at " + x + "," + y, inside && asSizes);
                assertTrue(area + " width/height leaves outside enabled at " + x + "," + y, inside || asSizes);
            }
        }
    }

    @Test public void supernoteTransactionsFollowTheDocumentedLayout() {
        final List<String> calls = new ArrayList<>();
        Binder service = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                data.enforceInterface(SupernoteFirmwareInk.TOKEN);
                StringBuilder call = new StringBuilder(code + ":" + data.readString());
                while (data.dataAvail() > 0) call.append(' ').append(data.readInt());
                calls.add(call.toString());
                return true;
            }
        };
        SupernoteFirmwareInk ink = new SupernoteFirmwareInk(service, null, Runnable::run);
        assertTrue("Supernote: keyboard ink fills in behind the firmware trail", ink.keyboardAlsoDraws());
        ink.activate(new FirmwareInk.Area(new Rect(0, 1400, 1404, 1872), 1404, 1872, 0));
        assertEquals(Arrays.asList(
                "0:eink-unistroke 0 0",
                "2:eink-unistroke 10 400 0",
                "1:eink-unistroke 1 0 0 1404 1400 0"), calls);
        calls.clear();
        ink.strokeEnded(300);
        assertEquals("Supernote clears at pen-up, ignoring the keyboard's hold",
                Arrays.asList("6:eink-unistroke 255 0"), calls);
        calls.clear();
        ink.release();
        assertEquals(Arrays.asList("6:eink-unistroke 255 0", "1:eink-unistroke 1 0 0 19999 19999 0"), calls);
        calls.clear();
        ink.release();
        assertTrue("release is idempotent", calls.isEmpty());
    }

    // --- Hanvon / Penstar -----------------------------------------------------------------

    @Test public void hanvonCoordinatesMatchTheSdkMapping() {
        // Origin 2 is the screen's own orientation.
        HanvonFirmwareInk.Coordinates same = new HanvonFirmwareInk.Coordinates(2, 0, 1000, 2000);
        assertArrayEquals(new int[] {10, 20, 30, 40}, same.toNative(new Rect(10, 20, 30, 40)));
        assertEquals(3, same.orientation());
        // Origin 0 turns three quarters: (x, y) -> (y, width - x).
        HanvonFirmwareInk.Coordinates turned = new HanvonFirmwareInk.Coordinates(0, 0, 1000, 2000);
        assertArrayEquals(new int[] {20, 970, 40, 990}, turned.toNative(new Rect(10, 20, 30, 40)));
        assertEquals(11, turned.orientation());
        // Origin 1 at rotation 1 is a half turn: (x, y) -> (width - x, height - y).
        HanvonFirmwareInk.Coordinates half = new HanvonFirmwareInk.Coordinates(1, 1, 2000, 1000);
        assertArrayEquals(new int[] {1970, 960, 1990, 980}, half.toNative(new Rect(10, 20, 30, 40)));
        assertEquals(8, half.orientation());
    }

    @Test public void hanvonSessionOpensConfiguresClearsAndCloses() {
        final List<String> calls = new ArrayList<>();
        HanvonFirmwareInk.Vendor vendor = new HanvonFirmwareInk.Vendor() {
            @Override public Object call(String name, Object... args) {
                calls.add(name + Arrays.toString(args).replace("listener", "L"));
                return name.equals("initService") ? 77L : null;
            }
            @Override public Object newListener() { return "listener"; }
        };
        HanvonFirmwareInk ink = new HanvonFirmwareInk(vendor, 2, Runnable::run);
        assertFalse("Hanvon: firmware ink alone", ink.keyboardAlsoDraws());
        ink.activate(new FirmwareInk.Area(new Rect(0, 1400, 1404, 1872), 1404, 1872, 0));
        assertEquals(Arrays.asList(
                "initService[0, 0, 0, 0, L]",
                "setAreaActive[77, false]", "enablePen[77, false]", "setPen[77, 15]",
                "setPenColor[77, 1]", "setPenWidth[77, 4]", "setDrawStatus[77, 0]",
                "enablePen[77, false]", "setAreaActive[77, false]", "setOrientation[3]",
                "setDrawArea[77, 0, 1400, 1404, 1872]", "setExceptionArea[77, 0, 0, 0, 0]",
                "setAreaActive[77, true]", "enablePen[77, true]"), calls);
        calls.clear();
        ink.strokeEnded(300);
        assertEquals("Hanvon clears at pen-up, ignoring the keyboard's hold",
                Arrays.asList("resetData[]"), calls);
        calls.clear();
        ink.release();
        assertEquals(Arrays.asList("enablePen[77, false]", "setAreaActive[77, false]", "endService[77, L]"), calls);
        calls.clear();
        ink.release();
        assertTrue(calls.isEmpty());
    }

    /** No vendor interface in the test environment: nothing is detected. */
    @Test public void detectionFindsNothingOnOrdinaryAndroid() {
        FirmwareInk.resetForTesting();
        assertNull(FirmwareInk.detect(RuntimeEnvironment.getApplication()));
    }

    @Test public void supernoteServiceWithoutAnInterfaceNameIsAccepted() {
        // A Nomad in the field: service_myservice exists but reports an empty interface name.
        assertTrue(SupernoteFirmwareInk.acceptsDescriptor(""));
        assertTrue(SupernoteFirmwareInk.acceptsDescriptor(null));
        assertTrue(SupernoteFirmwareInk.acceptsDescriptor("android.demo.IMyService"));
        assertFalse(SupernoteFirmwareInk.acceptsDescriptor("com.example.IOtherService"));
    }

    @Test public void aSupernoteServiceThatRefusesOrIgnoresCallsCountsAsAFailure() {
        Binder refuses = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                reply.writeException(new SecurityException("wrong token"));
                return true;
            }
        };
        SupernoteFirmwareInk refused = new SupernoteFirmwareInk(refuses, null, Runnable::run);
        refused.activate(new FirmwareInk.Area(new Rect(0, 1400, 1404, 1872), 1404, 1872, 0));
        assertTrue(refused.failed());
        assertFalse("keyboard draws pen ink again", refused.drawsStylus());
        assertTrue(refused.status(), refused.status().contains("wrong token"));

        Binder ignores = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) { return false; }
        };
        SupernoteFirmwareInk ignored = new SupernoteFirmwareInk(ignores, null, Runnable::run);
        ignored.activate(new FirmwareInk.Area(new Rect(0, 1400, 1404, 1872), 1404, 1872, 0));
        assertTrue(ignored.failed());
        assertTrue(ignored.status(), ignored.status().contains("did not recognise call 0"));

        // A plain reply (no status, or "no exception") is fine.
        Binder quiet = new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                if (code == 2) reply.writeNoException();
                return true;
            }
        };
        SupernoteFirmwareInk ok = new SupernoteFirmwareInk(quiet, null, Runnable::run);
        ok.activate(new FirmwareInk.Area(new Rect(0, 1400, 1404, 1872), 1404, 1872, 0));
        assertFalse(ok.status(), ok.failed());
        assertTrue(ok.drawsStylus());
        ok.release();
    }
}
