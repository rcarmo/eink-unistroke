package io.github.tmatz.hackers_unistroke_keyboard;

import org.robolectric.annotation.Config;

/**
 * Tablet-sized configurations (Nomad, 10-inch Android tablets). Version 5 failed here:
 * a stale sw600dp layout inflated plain GestureOverlayView and the cast to
 * InkGestureView threw during onCreateInputView. Every window-touch scenario must
 * also pass at these resource qualifiers.
 */
@Config(qualifiers = "sw702dp-w702dp-h936dp-port-xhdpi")
public class TabletWindowTouchTest extends WindowTouchTest {
    @Config(qualifiers = "sw800dp-w1280dp-h800dp-land-mdpi")
    @org.junit.Test public void landscapeTenInchTabletCreatesInkViews() {
        strokesTapsAndHoldsThroughWindowDoNotCrash();
    }
}
