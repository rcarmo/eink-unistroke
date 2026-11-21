# Nomad Unistroke 1.0-nomad.18

Experimental Supernote Nomad adaptation of [Unistroke Keyboard](https://github.com/tmatz/android-unistroke-keyboard), licensed GPL-3.0. This uses upstream unistroke templates; it is not Palm's proprietary Graffiti implementation.

## Version 18: full Supernote strokes, setup window size

Rui (Nomad, 21 November 2026): fast pen ink works, but only a short trail follows
the nib instead of the whole stroke staying until pen-up; and the first time setup
opens it takes only half the screen.

- **Short trail.** On Supernote, any redraw of an ordinary app's window refreshes the
  panel from the app's frame, which does not include the firmware's ink (inkread
  documents that sideloaded apps get full-screen updates only). Android's gesture
  view asked for a redraw on every pen move even with the keyboard's own trace
  hidden: 19 requests in the test stroke, each erasing the ink drawn so far. The
  writing area now makes no redraw requests during a firmware stroke and catches up
  once at pen-up, when the firmware ink is cleared anyway. Hanvon draws on its own
  layer, so it was not affected. Stroke diagnostics now count redraws during
  firmware strokes too and say so if any happen.
  An editor's blinking cursor in the app being typed into may still trigger
  refreshes; the keyboard cannot stop that.
- **Half-height setup.** Not reproduced locally. Setup now asks for a full-screen
  window explicitly, redraws the whole window once when it is first shown (in case
  the first e-ink refresh was partial), and records window, content and display
  sizes and the keyboard inset in Show diagnostics → Recent keyboard events.

## Version 17: narrower floating keyboard

At Rui's request the floating panel is 20% narrower: up to 256 dp wide (294 dp on
tablets), down from 320/368 dp. Only the width changes; side keys, bar and labels
keep their version 9 sizes, so the writing areas take the reduction. On a
Nomad-sized screen the panel is about 42% of the width (was about 52%). Docked
size is unchanged.

## Version 16: Supernote ink also clears at pen-up

At Rui's request (21 November 2026) the Supernote backend now wipes its firmware
ink at pen-up too, like Hanvon. The 300 ms hold applies only to ink the keyboard
draws itself (finger strokes, or when fast pen ink is off or unavailable).

## Version 15: Hanvon ink clears at pen-up

Rui confirmed fast pen ink works on his Hanvon tablet (21 November 2026) and that
the ink can be cleared as soon as the pen lifts. The Hanvon backend now wipes it at
pen-up instead of after the 300 ms hold. Supernote keeps the hold until it has been
tested on a Nomad.

## Version 14: Supernote pen ink on the Nomad's actual service

Rui's Nomad readout from version 13: "Pen, 0.19 s, 29 moves, max delay 10 ms, 0
late, 5 screen updates", then "Supernote service service_myservice has unexpected
interface". Pen moves reach the keyboard live and it draws during the stroke, so
the delay is the panel refresh, as expected. The firmware service is present but
reports no interface name, so version 13 refused it.

- A Supernote service that reports **no** interface name is now accepted (inkread
  does not check it either); the service checks the token the keyboard sends. A
  service with a different, named interface is still refused. Only on a
  Ratta/Supernote device, only at the documented service names.
- A call the service does not recognise, or refuses with an Android exception (for
  example a wrong token), now counts as a failure: fast ink switches off and the
  keyboard draws pen ink itself, instead of leaving the pen drawing nothing.
- Diagnostics quote the reported interface name, so an empty one is visible.

## Version 13: fast pen ink on Supernote and Hanvon/Penstar, tidier setup

On these tablets an ordinary app's drawing reaches the e-ink panel only when the
firmware refreshes, which is why ink appeared after the pen lifted. The firmware
itself can draw the stroke under the pen. See docs/EINK-RESEARCH.md for sources.

- **Fast pen ink (Setup → Pen ink; experimental, off by default).** Shown only when
  the tablet has a known vendor pen interface:
  - Supernote (Nomad, Manta): the firmware HandWrite service. Used only on a
    Ratta/Supernote device whose service reports the expected interface.
  - Hanvon, including Penstar (a rebadged Hanvon M10): the vendor `hvpen` service.
    Ported from the Apache-2.0 Hanvon Ink SDK (third_party/hanvon-ink-sdk).

  When on, the keyboard claims pen ink for its visible writing area only and does
  not draw pen strokes itself. Recognition still uses Android pen events. The
  firmware ink is wiped 300 ms after the pen lifts, like the keyboard's own trace.
  Finger strokes are drawn by the keyboard as before. The claim is released when
  the keyboard hides, finishes, unbinds, rotates, switches to the key panel, hits
  an error or the setting is turned off. It is never claimed over Ratta's or
  Hanvon's own note apps (`com.ratta.*`, `com.hanvon.*`; Hanvon's package name is
  unverified). Any vendor error turns fast ink off until the keyboard restarts;
  Setup → Show diagnostics shows the backend status and last error.
- **Direct-surface ink removed.** The panel does not show surface posts from an
  ordinary app either, so it could not help.
- **Setup is shorter.** One status line, then Set up, Try it and Pen ink. The error
  report appears at the top only when there is one. Stroke timing, ink status,
  keyboard events, ADB commands, Refresh and Android settings are under
  **Show diagnostics**.

Not tested on a device. Unknowns: whether the firmware accepts a claim from a
keyboard window (which never takes focus), Supernote rectangle units (sent so
they are correct whether the firmware reads right/bottom or width/height), and
whether the ink stays inside the writing area. Test on a non-critical device
first, and turn fast pen ink off if ink appears in other apps.

## Version 12: keyboard switch, shorter ink hold, direct-ink size fix

- **KBD button** in the bar, docked and floating. Tap opens Android's keyboard
  picker; dismissing it leaves this keyboard working. Hold goes straight back to
  the previous keyboard, or opens the picker if Android reports none.
- **Shorter ink hold.** A finished stroke now stays on screen for 300 ms instead
  of 700 ms (Rui: the held trace felt slow). The next pen-down still clears it at
  once.
- **Direct-surface ink no longer resizes the keyboard.** In version 11 the ink
  layer reported all the space it was offered, so the keyboard grew to fill the
  screen (reproduced docked: 366 px to 1,872 px). It now takes no space of its own
  and is laid out to cover exactly the writing area. Direct ink is still
  experimental and off by default. (Removed in version 13.)

## Version 11: pen-ink diagnostics and direct-surface ink (experimental)

Rui reported on the Nomad that ink appears only after the pen lifts. Locally the
keyboard draws while the pen moves (a regression test renders mid-stroke and sees
the line grow), so the hold-up is between the app and the panel: either the
firmware delivers pen moves late, or it does not refresh the screen while the pen
is down. This build tells those apart and offers an alternative renderer.

- **Pen-ink timing in Setup (section 4).** After each stroke in the test field,
  Setup shows: pen or finger, duration, number of pen moves, the largest delay
  between a move happening and reaching the keyboard, how many moves were late
  (over 150 ms), and how many screen updates the keyboard drew while the pen was
  down. It ends with a one-line verdict. Only timing is kept, in memory; never
  positions, shapes or text.
- **Unbuffered pen input.** The keyboard asks Android to deliver each pen move as
  it happens rather than once per frame.
- **Direct-surface ink (off by default).** The Setup button switches the keyboard
  to drawing ink on a transparent surface layer that is posted to the display on
  every pen move, bypassing the normal frame. It applies immediately. If that
  surface is unavailable the keyboard keeps drawing ink the standard way.

How to read the verdict:
- "pen moves arrived late, in a burst": the firmware holds pen input until the pen
  lifts. No keyboard can draw ink it has not been given.
- "arrived live and the keyboard drew" but nothing on screen until pen-up: the
  display is not refreshing during contact. Try direct-surface ink.
- "arrived live but no screen update was drawn": a keyboard problem; report it.

## Version 10: symbols in the reminder

- The reminder has a symbols page: the 36 special-character strokes (@ # $ % & *
  + - = _ / \ | ~ ^ ` ' " ! ? : ; , ( ) [ ] { } < > tab esc BS home end), drawn
  from the recogniser's templates like the letters.
- It switches to symbols automatically while special-character mode is on (after
  a tap in the writing area), and back when the mode ends.
- The reminder button cycles: ABC (letters) → #!? (symbols) → hidden. Its label
  shows the page on screen, and the choice is remembered. A v9 "shown" setting
  carries over as letters.
- Both pages use the same strip height, so switching never moves the writing areas.

## Version 9: smaller floating, stroke reminder, steadier ink

- **Floating is 80% of the v8 size**: up to 320 dp wide (368 dp on tablets),
  35×30 dp side keys (38×34 dp on tablets), a 22 dp bar and 10 sp labels. On a
  Nomad-sized screen the panel is about 52% of the width. Modifier outlines use
  smaller compact variants there.
- **ABC reminder.** The ABC button in the bar shows or hides a reminder strip above
  the writing areas: a–z, 0–9, then space, backspace, shift, ctrl and the four
  arrows. Each cell draws the recogniser's own template, using the most typical
  variant of each character, with a small open circle where the stroke starts.
  ABC gets a rounded outline while the reminder is shown, and the choice is
  remembered. Writing still works with it open.
- **Ink stays visible after the pen lifts.** Android's gesture view erased the
  stroke the moment the pen lifted, often before the e-ink panel had finished
  drawing it, and dropped the last segment. The finished stroke, including that
  segment, now stays on screen for 0.7 s and is then cleared in one update.
  Starting the next stroke clears it at once. Cursor-mode drags are not held.
- FLOAT/DOCK cancels any input in progress and clears SHIFT/CTRL/ALT, as before;
  the keys now show that correctly.

## Version 8: compact floating, single lines, rounded frame

- **One rounded frame, single lines inside.** The keyboard has one rounded outline.
  The bar, side keys, writing areas and extra-key grid share 1 dp dividers, so no
  two lines run side by side. SHIFT/CTRL/ALT "on" is a thick rounded outline and
  "locked" is a double rounded outline, both clear of the cell lines. Setup
  buttons are rounded and spaced apart.
- **Compact floating.** FLOAT now uses a compact panel: up to 400 dp wide (460 dp
  on tablets), smaller side keys (44×38 dp; 48×42 dp on tablets) and a 28 dp
  bar, with a 16 dp margin from the screen edges. DOCK restores full size.
- Side-key labels are less condensed, and the arrow keys are larger.

## Version 7: e-ink styling and floating keyboard

- **Black and white, outlines only.** Keys, writing areas and setup controls are
  white with black outlines and black text. There are no grey or filled states,
  ripples, elevation shadows, press animations, IME slide animation, background dim,
  setup scrollbar or overscroll glow. SHIFT/CTRL/ALT show *active* as a thicker
  outline and *locked* as a double outline. Arrow keys use plain text arrows
  instead of colour emoji. Text and ink edges are still anti-aliased.
- **Floating keyboard.** A handle bar sits above the keyboard:
  - **FLOAT** detaches the keyboard. It becomes a narrower outlined panel (up to
    560 dp, or 640 dp on tablets). The app underneath keeps its full size and stays
    usable outside the panel.
  - Drag the middle **═══** grip to move the floating panel; it is kept inside the
    screen. Position and mode are remembered, including across rotation.
  - **DOCK** returns to the bottom of the screen. **HIDE** closes the keyboard.
- The writing areas still work while floating.

## Version 6: tablet crash fix

Rui's version 5 error report (Android 14 / API 34, Rockchip M10C tablet) identified the crash: tablets with a smallest width of at least 600 dp loaded a stale upstream `layout-sw600dp/input_method.xml`. It still declared plain `GestureOverlayView`, so input-view creation failed casting it to `InkGestureView`. Version 4 crashed there; version 5 contained the failure and showed the error panel. The same stale layout also explains version 2's white-on-black panels on the Nomad.

- Removed the stale tablet layout; all screen sizes use the monochrome Nomad layout. Tablet button sizes from `values-sw600dp/dimens.xml` remain.
- Panel updates are skipped until one inflation has completed, avoiding the secondary `TextView.setText` NullPointerException.
- Setup keeps the three most recent error reports, newest first, so a root failure is not overwritten by consequences.
- Regressions run the full window-touch scenarios at tablet portrait and 10-inch landscape qualifiers. With the old layout restored they reproduce the reported ClassCastException; without it they pass. A profile test rejects any input layout variant that uses plain GestureOverlayView or a black panel.

Local Robolectric tests do not replace device testing on the M10C and Nomad.

## Version 5: crash containment and error report

Rui reported that version 4 crashes during use on every Android device tried. The cause has not been identified or reproduced: local Robolectric tests pass at API 30, 33 and 35, including touches driven through the real input-method window. Version 5 does not claim to fix the crash. It makes the next failure safe and diagnosable:

- IME lifecycle callbacks, input-view creation, touch listeners, stroke recognition and timers catch internal exceptions. The panel stops accepting input until the next editor starts instead of terminating the keyboard process.
- If input-view creation fails, the keyboard shows a plain message; tapping it opens the keyboard picker.
- An application-wide handler stores the last uncaught exception before Android's normal crash handling runs.
- Setup shows the last error report with **Copy error report** and **Clear error report**. Reports contain version, Android/API, device model, exception types, exception messages (120-character limit) and up to 40 code locations, plus recent lifecycle lines. They never include editor text, strokes, selections or URLs, but should still be reviewed before sharing.

Crashes in Android or firmware code outside this app's process or callbacks may still occur and may not appear in the report.

## Changes

- Separate setup/activity and IME/panel themes; transparent IME window, white ink surfaces, black text and untinted buttons. Android force-dark is disabled on theme, decor and input content; firmware inversion still needs device testing.
- Editor-session and view-generation ownership: cancelled strokes, detached views, delayed picker gestures and repeats cannot send input to another editor. Pressed hardware/shortcut keys release to their original connection before detach.
- Single-pointer ink surfaces cancel on extra pointers or tool changes. Cursor tracking owns/recycles event copies. This deliberately cancels a pen stroke when a palm enters; it does not promise native palm rejection.
- Printable recognition uses InputConnection text commits. Selection deletion, Unicode backspace/forward delete, labelled editor actions, multiline Enter and modifier shortcuts have separate paths. Failed sends preserve pending modifiers; Caps and Shift apply to direct text.
- Requested soft input remains available with hardware-keyboard configurations, including implicit show requests for actual text fields. Full-screen extract mode is disabled. No background show/reselection loop.
- Privacy-safe `NomadUnistroke` diagnostics for show decisions, layout dimensions, hide/finish/unbind, configuration and session changes. The last 24 lifecycle lines appear in setup; no typed text, stroke data, selection or URLs are recorded.
- Launchable setup screen with enable/select controls, registration status and a test field. Android keyboard settings can also open this screen.
- White writing panels, black ink and text, monochrome button states.
- Larger buttons: 52 × 48 dp.
- Immediate stroke clearing after recognition; fading remains disabled.
- System-bindable IME protected by Android's BIND_INPUT_METHOD permission.
- Separate package: `io.github.tmatz.hackers_unistroke_keyboard.nomad`.
- No requested platform permissions, network access, background notification or haptics. AndroidX adds an app-private signature permission to the merged APK.

Android's normal rendering path is used unless fast pen ink is turned on (version 13). Pen latency, ghosting, palm rejection and firmware compatibility need testing on a Nomad. No private refresh or waveform API is used. The recogniser accepts touch input as well as pen input.

## Install and use

1. Keep the existing system keyboard enabled as a fallback.
2. Sideload `nomad-unistroke-debug.apk`, or run `adb install -r nomad-unistroke-debug.apk` from an authorised computer.
3. Open **Nomad Unistroke** in the device app list. Tap **Enable keyboard**, enable Nomad Unistroke in Android settings, return, then tap **Choose keyboard**.
4. Select Nomad Unistroke and tap the test field. Status shows whether Android reports the keyboard as registered, enabled and selected. It refreshes when you return to setup; after dismissing the picker, use **Refresh** under **Show diagnostics**.

This update uses the same package and signing key as versions 1–17 and should install over them; uninstalling is not required. Minimum Android version is now API 21 (Nomad uses Android 11). Rui confirmed version 2 can run on Nomad, but reported inverted colours, missing keyboard in Obsidian, and a blank keyboard followed by stock-keyboard fallback in Firefox. Those failures have not been reproduced on hardware here. Version 4 crashed on tablets because of a stale tablet layout; version 6 fixes that and requires device verification. Firmware may hide the app entry, settings or picker. With authorised ADB, launch setup using `adb shell am start -n io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.SetupActivity`. Inspect `adb shell ime list -s` and enable/select the component below only if it appears. Setup also displays these commands and handles missing or blocked settings screens.

```sh
adb shell ime enable io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.GestureInputMethod
adb shell ime set io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.GestureInputMethod
```

The left panel recognises letters; the right recognises numbers. Upstream controls include tap for special-character mode, KEY for extra keys, and long press for cursor mode. See the upstream README and `docs/images` for gesture references.

Every keyboard can read text entered through it. Test in a disposable note, not a password field. This APK is debug-signed for personal testing; keep its signing key to install future updates without uninstalling.

## Failure diagnostics

If the keyboard shows an error message, disappears or reverts, switch to the stock keyboard, open setup, tap **Show diagnostics**, then **Refresh**. Copy the error report if one is shown. If you have authorised ADB access, immediately capture:

```sh
adb logcat -d -b crash
adb logcat -d -s NomadUnistroke:I AndroidRuntime:E
adb shell ime list -s
adb shell settings get secure default_input_method
```

The first command collects this IME's lifecycle messages and fatal Android exceptions. Review logs before sharing: AndroidRuntime can contain exceptions from other apps. Do not clear logs before capturing a failure. A denied show request, zero-height layout, crash, ANR and system-selected IME change are different failures. A process may crash without logging service destruction. Only with consent, collect relevant InputMethodManager/ActivityManager system logs or dumpsys output to distinguish ANR/system reselection; those broader logs can expose app details. No keyboard is forcibly reselected in the background.

## Device acceptance

- Check the setup app appears in the device app list, opens and displays status.
- Check enable/select, return-to-setup status updates and return to the stock keyboard.
- If firmware hides a settings screen or picker, check the fallback messages and ADB diagnostics.
- Test letters, capitals, digits, punctuation, space, backspace and enter in a simple text field, Firefox and Obsidian.
- Switch among those apps repeatedly, dismiss and reopen the keyboard, change fields and test after sleep/wake.
- Test held backspace and cursor mode, including cancellation during app switching; no input should continue in another editor.
- Compare pen latency and ghosting with the stock keyboard; test fast consecutive strokes.
- Check accidental palm/finger strokes, orientation, keyboard height, sleep/wake and app switching.
- Stop using it if it crashes, inserts repeated characters or blocks keyboard switching.

## Build

Java 21, Bun, Android platform 35/build-tools 35.0.0, Gradle wrapper 8.9 and AGP 8.7.3. `make check` runs Bun profile tests, Android/Robolectric API 30 regressions, lint, debug packaging and compilation of the device instrumentation APK. See VERIFICATION.md for exact results. Upstream Kotlin example files are unused. Local tests do not reproduce Supernote firmware or establish Firefox/Obsidian compatibility.

### Device instrumentation (explicit opt-in)

The debug-only, non-exported ImeTestActivity provides offline native text fields and a WebView contenteditable. BoundImeTest uses Android's actual IME manager/window and pen injection to check show/hide, editor switches and text delivery. It temporarily enables/selects this keyboard and restores the previous selection/enabled state in a finally block. It requires API 30+, authorised ADB and a working fallback keyboard; it does not exercise Firefox or Obsidian.

On a disposable test device, first record `adb shell settings get secure default_input_method`, then run:

```sh
WORKSPACE_TMP_BASE=/tmp make instrument ALLOW_IME_TEST=1
```

Without the opt-in flag the Make target refuses to run; the test itself also requires an explicit instrumentation argument. Test APK compilation (`make instrument-build`) does not run it or change settings. If the process/device is interrupted before cleanup, manually restore the recorded IME with `adb shell ime set <previous-component>`. Keep the stock keyboard enabled throughout.

Makefile defines disposable cache/build paths and CI fallback; see AGENTS.md. For a different temporary base: `WORKSPACE_TMP_BASE=/tmp make check`. Gradle and Robolectric download dependencies. NOMAD_TEST_MAVEN_CACHE redirects Robolectric's Maven cache, and the test JVM temporary directory follows TMPDIR. Signing key: `$HOME/.local/share/nomad-unistroke/signing/debug.keystore`, overridable with NOMAD_SIGNING_KEY; keep it outside source control and disposable caches. A new checkout needs its own debug key generated with Android's standard debug alias/password, or the existing key supplied through that override.
