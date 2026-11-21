# Changelog

Version N has `versionCode` N. Versions 1–19 were named `1.0-nomad.N` (application ID `io.github.tmatz.hackers_unistroke_keyboard.nomad`); from version 20 they are `1.0-eink.N` (`io.github.rcarmo.einkunistroke`). Device reports below come from the Supernote Nomad, a Hanvon-based tablet and a Rockchip M10C tablet; everything else was tested locally with Robolectric and Android lint. See [testing status](docs/testing.md).

## Version 22

- Reported on version 21: a pen drag that ended inside the keyboard left a loose firmware stroke. The firmware inks every pen movement in the writing area, but only strokes that started there were cleared. A pen touch that starts elsewhere in the keyboard (a key, the bar, the drag grip) is now cleared when the pen lifts. On Supernote, firmware ink also pauses 80 ms after the pen hovers out of the writing area and resumes when it returns, so a drag from the app is not inked. Hanvon gets the clear but no pause. New regression tests; untested on a device.
- Show diagnostics counts pauses.

## Version 21

- Reported on version 20: the keyboard does not stay selected and does not open in ordinary apps. Cause not yet known; no app code selects another keyboard. Setup now records each change of the system-selected keyboard (its input-method ID only) in Recent keyboard events, so a report shows what replaced this one.
- The ADB commands in Setup and the install guide now use the short ID, `io.github.rcarmo.einkunistroke/.GestureInputMethod`. Since version 20 the application ID equals the Java package, so Android stores this form and `ime set` may not accept the long form.

## Version 20

- Renamed **E-ink Unistroke**, with application ID and Java package `io.github.rcarmo.einkunistroke` and version names `1.0-eink.N`, replacing upstream's namespace and the Nomad-specific name. Android treats it as a different app: uninstall versions 1–19 (`io.github.tmatz.hackers_unistroke_keyboard.nomad`), then enable and select the keyboard again. Settings such as floating position and fast pen ink start from defaults. Log tag `EinkUnistroke`; build variables `EINK_*`; debug key path `~/.local/share/eink-unistroke/signing/debug.keystore`.

## Version 19

- Supernote: the version 18 change made fast pen ink worse on the Nomad. With Supernote firmware ink on, the keyboard now also draws the stroke itself and redraws normally, so each panel refresh shows the stroke so far while the firmware draws the newest ink under the nib. Hanvon is unchanged. Not yet tested on a device.
- Setup shows the version, copyright, GPL no-warranty notice, Hanvon Ink SDK notice and source link.
- Release builds are no longer shrunk with R8, and are signed when the `NOMAD_RELEASE_*` variables are set.
- Public README, documentation, CI workflow, `make sdk`, `make doctor`, `make release` and `make dist`.

## Version 18: full Supernote strokes, Setup window size

- On the Nomad, fast pen ink showed only a short trail behind the nib. Any redraw of an ordinary app's window refreshes the panel from the app's frame, which does not contain the firmware ink. Android's gesture view requested a redraw on every pen move (19 in the test stroke). The writing area now makes no redraw requests during a firmware stroke and redraws once at pen-up. Hanvon draws on its own layer and was not affected. Stroke diagnostics count redraws during firmware strokes. A blinking cursor in the target app can still cause refreshes.
- Setup sometimes opened at half height on the Nomad. Not reproduced locally. Setup now requests a full-screen window, redraws the whole window once when first shown, and logs window, content, display and keyboard-inset sizes under **Show diagnostics → Recent keyboard events**.

## Version 17: narrower floating keyboard

The floating panel is 20% narrower: up to 256 dp (294 dp on tablets), down from 320/368 dp. Keys, bar and labels keep their size; the writing areas take the reduction. Docked size is unchanged.

## Version 16: Supernote ink clears at pen-up

Supernote firmware ink is wiped at pen-up, as on Hanvon. The 300 ms hold applies only to ink the keyboard draws itself.

## Version 15: Hanvon ink clears at pen-up

After a brief report that fast pen ink works on a Hanvon tablet, the Hanvon backend wipes the ink at pen-up instead of after 300 ms.

## Version 14: Supernote service with no interface name

A Nomad reported live pen moves (maximum delay 10 ms) and `Supernote service service_myservice has unexpected interface`: the service reports an empty interface name, which version 13 refused.

- A Supernote service with no interface name is accepted, on Ratta devices and at the documented service names only. A different, named interface is still refused.
- A call the service rejects, or answers with an Android exception, turns fast ink off; the keyboard then draws pen ink itself.
- Diagnostics quote the reported interface name.

## Version 13: fast pen ink, shorter Setup

- **Fast pen ink** (Setup → Pen ink; experimental, off by default), shown only when a known vendor pen interface is present: the Supernote HandWrite service, or the Hanvon/Penstar `hvpen` service (adapted from the Apache-2.0 Hanvon Ink SDK). See [pen ink](docs/pen-ink.md).
- Direct-surface ink (version 11) removed: the panel does not show surface posts from an ordinary app either.
- Setup shows one status line, then Set up, Try it and Pen ink. Diagnostics moved under **Show diagnostics**.

## Version 12: keyboard switch, shorter ink hold

- **KBD** in the bar opens Android's keyboard picker; holding it returns to the previous keyboard.
- A finished stroke stays on screen for 300 ms instead of 700 ms.
- Direct-surface ink no longer makes the keyboard fill the screen.

## Version 11: pen-ink timing diagnostics

On the Nomad, ink appeared only after the pen lifted, although the keyboard draws during the stroke locally.

- Setup shows, for each test stroke: pen or finger, duration, number of pen moves, largest delivery delay, late moves (over 150 ms) and screen updates drawn while the pen was down, with a one-line verdict. Only timings are kept, in memory.
- Pen moves are requested unbuffered.
- Experimental direct-surface ink (removed in version 13).

## Version 10: symbols in the reminder

The reminder has a symbols page with the 36 special-character strokes. It appears automatically in special-character mode. The reminder button cycles ABC → #!? → hidden and remembers the choice.

## Version 9: smaller floating, stroke reminder, steadier ink

- Floating panel at 80% of the version 8 size.
- The **ABC** reminder strip draws a–z, 0–9 and the editing strokes from the recogniser's own templates, with an open circle at each stroke start.
- A finished stroke, including its last segment, stays visible briefly before being cleared in one update, so the e-ink panel has time to show it.

## Version 8: compact floating, single lines

One rounded outer frame with shared 1 dp dividers. SHIFT/CTRL/ALT use rounded outlines (thick for on, double for locked). Compact floating panel with smaller keys and bar.

## Version 7: e-ink styling and floating keyboard

- Black and white, outlines only: no grey or filled states, ripples, shadows, press or IME animations, background dim, scrollbar or overscroll glow. Plain text arrows instead of colour emoji.
- Handle bar with **FLOAT**, a **═══** drag grip, and **HIDE**. The floating panel leaves the app underneath at full size and usable. Position and mode are remembered.

## Version 6: tablet crash fix

An error report from the M10C tablet (Android 14) identified the version 4 crash: on screens at least 600 dp wide, a stale upstream `layout-sw600dp/input_method.xml` declared a plain `GestureOverlayView`, and inflating the keyboard failed with `ClassCastException`. The same layout explained the inverted panels seen in version 2. The tablet layout was removed; regressions run the window-touch scenarios at tablet qualifiers and reject any layout variant with a plain `GestureOverlayView` or black panel.

## Version 5: crash containment and error reports

IME callbacks, view creation, touch listeners, recognition and timers catch internal exceptions and stop the panel instead of the process. A failed input view shows a message that opens the keyboard picker. An uncaught-exception handler stores an error report; Setup shows the three most recent with **Copy** and **Clear**. Reports contain version, device, exception types, messages (120 characters) and code locations, never editor text or strokes.

## Versions 1 to 4: initial adaptation

- Separate package, so it installs alongside upstream.
- White writing panels, black ink and text, monochrome buttons, 52 × 48 dp keys. Android force-dark disabled.
- Launchable Setup screen with enable/select controls, status and a test field.
- Editor-session ownership: cancelled strokes, delayed gestures and key repeats cannot reach another editor; pressed keys are released to their original connection.
- Single-pointer ink surfaces cancel on a second pointer or a tool change.
- Text committed through `InputConnection`; separate paths for selection deletion, Unicode backspace, editor actions, multiline Enter and modifier shortcuts.
- Privacy-safe lifecycle diagnostics; no typed text, strokes, selections or URLs recorded.
- No requested platform permissions, network access, notifications or haptics.

Upstream history before these versions is in the git log.
