# Version 1.0-nomad.18 verification

21 November 2026, after Rui's Nomad report: firmware ink shows only a short trail
behind the nib, and setup first opens at half the screen. Local results only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v18-check.log`. 17 Bun tests,
68 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings.

- `FirmwareInkTest.penInkIsClaimedForTheWritingAreaAndClearedAfterTheHold` now
  asserts no redraw requests reach Android during a firmware pen stroke and at
  least one per move for a finger stroke. With the suppression disabled it fails:
  19 redraw requests during the 15-move firmware stroke. With it, 0.
- `SetupScreenTest.setupFillsTheScreenAndLogsItsWindowSize`: window layout is
  match-parent in both directions; the lifecycle log records window/display
  sizes; the focus redraw runs once without an error report.

Not verified: that the Nomad now keeps the whole stroke on screen (cursor blink in
the target app may still refresh the panel), and the cause of the half-height
setup window. The new size line in diagnostics should tell a resized window from
an incomplete e-ink refresh.

# Version 1.0-nomad.17 verification (previous)

21 November 2026, after Rui asked for the floating keyboard to be 20% narrower.
Local results only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v17-check.log`. 17 Bun tests,
67 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings. A
comment-only edit to the two dimens files followed; the APK was rebuilt with
`make build` afterwards.

- `floating_max_width` 256 dp (294 dp on sw600dp), 80% of version 9; the
  resource test checks width at 64% of version 8 and keys at 80%.
- `FloatingKeyboardTest` (phone, Nomad and landscape tablet qualifiers): panel
  within the new maximum and narrower than the screen, compact keys unchanged,
  dragging and clamping still pass.
- Independent review of the floating renders: panel about 42% of screen width,
  no truncated labels or overlaps; writing areas about 41% and 31% of the panel.

Not verified on a device: whether the narrower writing areas are comfortable
for real strokes.

# Version 1.0-nomad.16 verification (previous)

21 November 2026, after Rui asked for Supernote ink to clear at pen-up as well.
Local results only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v16-check.log`. 17 Bun tests,
67 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings.

- `FirmwareInkTest.supernoteTransactionsFollowTheDocumentedLayout`: with a 300 ms
  keyboard hold, the Supernote clear (6) is sent at pen-up, before any delay.
- `FirmwareInkTest.hanvonSessionOpensConfiguresClearsAndCloses`: unchanged.
- `FirmwareInkTest.penInkIsClaimedForTheWritingAreaAndClearedAfterTheHold`: the
  generic hold path still works for a backend that keeps it.

Device evidence: Hanvon fast pen ink works (Rui). Not yet reported: the release
checks (other apps, vendor note app, rotation, sleep/wake) on either tablet.

# Version 1.0-nomad.15 verification (previous)

21 November 2026, after Rui reported that fast pen ink works on his Hanvon tablet
and can clear at pen-up. Local results only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v15-check.log`. 17 Bun tests,
67 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings.

- `FirmwareInkTest.hanvonSessionOpensConfiguresClearsAndCloses`: with a 300 ms
  keyboard hold, Hanvon `resetData()` runs at pen-up, before any delay.
- `FirmwareInkTest.supernoteTransactionsFollowTheDocumentedLayout`: Supernote
  sends nothing at pen-up and clears after 300 ms.

Device evidence: Hanvon fast pen ink works (Rui). Not yet reported: Supernote
firmware ink on the Nomad with version 14, and the release checks (other apps,
vendor note app, rotation, sleep/wake) on either tablet.

# Version 1.0-nomad.14 verification (previous)

20 November 2026, after Rui's Nomad readout: pen moves live (max delay 10 ms,
5 screen updates during a 0.19 s stroke) and "Supernote service
service_myservice has unexpected interface" with an empty name. Local results
only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v14-check.log`. 17 Bun tests,
67 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings.

- `FirmwareInkTest.supernoteServiceWithoutAnInterfaceNameIsAccepted`: empty and
  missing names and the documented name are accepted; another named interface is
  refused.
- `FirmwareInkTest.aSupernoteServiceThatRefusesOrIgnoresCallsCountsAsAFailure`:
  a reply carrying SecurityException, or a call the service does not recognise,
  marks the backend failed, returns pen ink to the keyboard and shows the reason;
  empty or "no exception" replies do not.

Not verified: that the Nomad's service accepts these calls from a keyboard window
and draws ink in the writing area. Version 13's device questions all still apply.

# Version 1.0-nomad.13 verification (previous)

20 November 2026, after Rui approved firmware pen ink for both Supernote and
Hanvon/Penstar and asked for a tidier Setup screen. Local results only; no
Supernote or Hanvon device was attached.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v13-check.log`. 17 Bun tests,
65 Robolectric API 30 tests (0 failures), lint 0 errors / 60 warnings.

- `FirmwareInkTest` (10 tests, fake vendor services): the pen is claimed for the
  visible writing area only and cleared after the 300 ms hold; finish, hide,
  unbind, destroy, configuration change, key panel and setting-off all release it
  and flush a pending clear; moving the floating panel moves the area; editors in
  `com.ratta.*` and `com.hanvon.*` are never claimed; a vendor exception falls back
  to keyboard-drawn ink for the rest of the process; Supernote parcels follow the
  documented transaction layout and the disabled areas leave exactly the writing
  area enabled whether the firmware reads right/bottom or width/height; Hanvon
  coordinates match the SDK mapping and its session opens, configures, clears and
  closes in the SDK order; on ordinary Android no backend is found and the Setup
  control is disabled.
- `SetupScreenTest`: error section, message line and diagnostics hidden by
  default; status is one line; Show/Hide diagnostics toggles; an error report
  appears near the top and disappears when cleared; folded and expanded renders
  are pure black and white. An independent visual review of both renders found no
  clipping, truncation, overlap or double outlines.
- APK `nomad-unistroke-1.0-nomad.13.apk`: versionCode 13, same signing
  certificate as versions 1–12, permissions identical to version 12.

Not verified: everything that depends on the vendor firmware. In particular
whether either firmware accepts an ink claim from an input-method window,
Supernote rectangle units, that firmware ink stays inside the writing area and is
released when another app takes over, behaviour after rotation and sleep, and
latency. Backend detection has only been tested against fakes.

# Version 1.0-nomad.12 verification (previous)

20 November 2026, after Rui's Nomad report that direct-surface ink made the
floating keyboard fill the screen, his request for a keyboard-switch button, and
"the persisted trace feels slow". Local results only.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v12-check.log`. 16 Bun tests,
55 Robolectric API 30 tests, lint 0 errors / 58 warnings.

- `InkRendererTest.directSurfaceNeverChangesKeyboardSize`: failed before the fix
  (docked panel height 366 px with standard ink, 1,872 px with direct ink). After
  it, panel width and height are identical with direct ink on and off, docked
  and floating, the surface exactly covers each visible writing area, and sizes
  survive input-view recreation.
- `KeyboardSwitchTest`: KBD sits between ABC and the grip at the same size as the
  other bar buttons, docked and floating. A real tap requests the system picker,
  and strokes still type afterwards. Holding it requests the previous keyboard and
  falls back to the picker when none is reported. No error reports.
- Ink hold is 300 ms; `InkHoldReminderTest` still checks held at 200 ms, cleared
  by 400 ms, and cleared at once by the next pen-down.

Not verified: the picker and previous-keyboard switch on the Nomad's firmware
(Robolectric does not show the system picker), direct ink on real hardware, and
whether 300 ms is long enough for the panel to show the finished stroke.

# Version 1.0-nomad.11 verification (previous)

20 November 2026, after Rui reported on the Nomad that ink appears only once the
pen lifts. Local results only; the cause on the Nomad is not yet established.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v11-check.log`. 16 Bun tests,
53 Robolectric API 30 tests, lint 0 errors / 58 warnings.

- `InkHoldReminderTest.inkFollowsThePenBeforePenUp`: rendering the ink view after
  every 5th move of a stroke, before pen-up, shows the line growing (38, 68, 98,
  128 dark pixels on the stroke row). The keyboard draws while the pen moves;
  the Nomad's delay is outside the app's drawing code.
- `InkRendererTest` (4 tests):
  - a live stroke reports 20 moves, none late, under 150 ms maximum delay, the
    duration, and the screen updates drawn while the pen was down; the verdict
    says moves arrived live and the keyboard drew;
  - moves whose event times are 600 ms old are all counted late and the verdict
    says the firmware is holding pen input;
  - turning direct-surface ink on from preferences adds a non-clickable
    full-size SurfaceView to both writing areas immediately. Until the surface
    exists, standard drawing continues and strokes are recognised. Once it
    exists, the view stops drawing ink itself and recognition is unchanged.
    When it is destroyed, standard drawing returns, and turning the option off
    removes it;
  - the Setup button toggles the preference and its label; the last-stroke line
    appears.

Not verified: whether the Nomad delivers pen moves live, whether its panel
refreshes during pen contact, and whether direct-surface ink is shown there.
Robolectric does not run real frames or SurfaceFlinger composition.

# Version 1.0-nomad.10 verification (previous)

20 November 2026, following Rui's request to show symbols in the reminder.
Local results only; no device acceptance.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v10-check.log`.

- 16 Bun tests and 48 Robolectric API 30 tests passed; lint 0 errors, 58 warnings.
- `InkHoldReminderTest` (5 tests): ABC cycles letters → symbols → hidden; a tap
  in the writing area switches the reminder to 36 symbol cells (first `@`, button
  `#!?`) with unchanged strip height and writing-area position; the symbols choice
  survives view recreation; a v9 boolean setting opens on letters.
- `EinkRenderTest` renders the symbols page (`reminder-symbols.png`) and checks it
  is monochrome. Independent review: all 36 labels present in order, unclipped,
  clear of strokes; no broken strokes, fills or doubled lines; both pages align.

# Version 1.0-nomad.9 verification (previous)

20 November 2026, following Rui's request for a floating keyboard 80% of the size,
an alphabet reminder button and better ink responsiveness. "80 percent smaller"
was taken to mean 80% of the previous size; a fifth of the size would leave a
writing area too small to use. Local results only; no device acceptance.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v9-check.log`.

- 16 Bun tests passed, adding: every compact floating dimension is 80% of v8
  (±0.5 dp), and the reminder and ink hold are wired (no filled reminder paint).
- 46 Robolectric API 30 tests passed (43 + `InkHoldReminderTest` 3):
  - After pen-up the framework path is empty but the held stroke is drawn (over
    100 dark pixels along the stroke row, final segment included). It is still
    there 600 ms later and gone after 700 ms, with no dark pixels left. A new
    pen-down clears it immediately, and a stroke on the other panel clears it
    too. Cursor-mode drags are not held. Detach/destroy clears it.
  - ABC shows 44 reminder cells (a–z, 0–9, then controls). The choice survives
    input-view recreation, writing works with the reminder open, and floating
    with it open stays inside the window.
  - `FloatingKeyboardTest` also checks that locked SHIFT uses the compact outline
    while floating. `EinkRenderTest` renders the reminder docked and floating,
    checks the compact locked rings by pixel, and asserts FLOAT clears modifiers.
- Independent render reviews: floating panel about 52% of screen width; labels
  clear of strokes; compact locked SHIFT readable with both rings visible; no
  doubled lines or fills. The reviewer still found the q, 4, t/7 and 9 templates
  somewhat ambiguous, and the arrow strokes narrow. These are the recogniser's
  own templates (most typical variant) and were not redrawn by hand.
- Android lint: zero errors, 58 warnings.
- APK: versionCode 9 / 1.0-nomad.9, four raw gesture libraries, no tablet layout
  variant, same certificate SHA-256
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.

Not verified: real e-ink stroke latency and whether the 0.7 s hold is enough or
too long on the Nomad; pen comfort in the smaller floating writing areas;
reminder legibility on the panel.

# Version 1.0-nomad.8 verification (previous)

20 November 2026, following Rui's request for compact floating, fewer lines and
rounded corners. Local results only; no device acceptance yet.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v8-check.log`.

- 14 Bun tests passed. `eink-resources.test.ts` now also requires rounded corners on
  every outline, exactly one outlined frame in the input view, shared dividers
  (5 in the input view, 4 in the extra-key grid), no outline on cells, and every
  key using the borderless cell background.
- 43 Robolectric API 30 tests passed. `FloatingKeyboardTest` now also checks that
  floating uses the compact key and bar sizes, the floating panel is shorter than
  the docked one, and docking restores full-size keys. `EinkRenderTest` checks the
  frame/divider lines around each region and white faces.
- Two independent model reviews of the renders: the first found nested group
  outlines creating seven doubled-line locations, which led to the shared-grid
  design; the second found no doubled lines, square outer corners, fills or
  colour, adequate SHIFT clearance, and a compact floating panel (about 66% of
  width and 17% of height on a Nomad-sized screen).
- Android lint: zero errors, 58 warnings (unused `border`, `paper` and
  `layout_margin` removed).
- APK: versionCode 8 / 1.0-nomad.8, no tablet layout variant, same certificate
  SHA-256 `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.

Not verified: e-ink rendering of the 1 dp lines and the narrow gap in the locked
ring, real touch pass-through, drag on the Nomad, and firmware handling of the
floating window.

# Version 1.0-nomad.7 verification (previous)

20 November 2026. E-ink styling (black and white, outlines only) and a floating
keyboard. Device acceptance is still open: these are local Robolectric/resource
results, not tests on the M10C or Nomad.

Command: `WORKSPACE_TMP_BASE=/tmp make clean && WORKSPACE_TMP_BASE=/tmp make check`
(exit 0). Log: `/workspace/tmp/nomad-unistroke/logs/v7-check.log`.

- 14 Bun tests passed, including new `tests/eink-resources.test.ts`: colour literals
  are black, white or transparent; key-state drawables have white faces and black
  outlines (active 4 dp, locked double); no animation, ripple, Material button
  style or emoji glyph; window animation and state-list animators are null; ink is
  black and does not fade.
- 43 Robolectric API 30 tests passed (previous 38, plus):
  - `FloatingKeyboardTest` (3: phone, Nomad-sized sw702dp portrait, sw800dp
    landscape): FLOAT/DOCK through real window touches; panel narrower than the
    window; `onComputeInsets` returns `TOUCHABLE_INSETS_REGION` equal to the panel
    bounds and content/visible insets at the window bottom, so the app is not
    resized; dragging clamps to the margins and the touch region follows; a
    stroke and RET still write while floating; mode/position survive input-view
    recreation; docking restores normal insets; HIDE records no failure.
  - `EinkRenderTest` (2, native graphics): draws docked, inking, SHIFT active,
    SHIFT locked, extra keys, floating window and setup. All pixels are neutral
    grey (no colour), under 5% are between near-black and near-white
    (anti-aliasing), faces are white and outlines black, the IME window has no
    animation or dim, and the floating root draws nothing outside the panel.
  - `ImeLifecycleTest` now expects a transparent root with an opaque outlined
    panel (needed for floating mode).
- An independent model review of the rendered PNGs found no filled or coloured
  keyboard regions and confirmed active and locked SHIFT are distinguishable. It
  flagged the grey setup scrollbar, which is now disabled. Remaining comments
  (unlabelled writing areas, sparse upstream extra-key layout, small arrows) are
  cosmetic and unchanged.
- Android lint: zero errors, 60 warnings (one new `ClickableViewAccessibility` on
  the non-clickable drag grip).
- APK: versionCode 7 / 1.0-nomad.7, only `res/layout/input_method.xml`, same
  certificate SHA-256
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.

Not verified: real e-ink refresh/ghosting, real IME touchable-region pass-through
in Firefox/Obsidian, drag smoothness on the Nomad, and firmware handling of a
full-height IME window with a region touch area.

# Version 1.0-nomad.6 verification (previous)

20 November 2026. Root cause from Rui's version 5 report (Android 14 / API 34,
Rockchip M10C): stale `layout-sw600dp/input_method.xml` inflated plain
`GestureOverlayView`; `onCreateInputView` threw ClassCastException at
`setupGestureOverlays`, followed by a contained NullPointerException in
`InfoView.setText`. The tablet layout is removed.

Reproduction: TabletWindowTouchTest (sw702dp portrait xhdpi; sw800dp 1280x800
landscape mdpi) with the old layout restored failed 3 of 5 tests, recording
`ClassCastException: class android.gesture.GestureOverlayView cannot be cast to
... InkGestureView` in `contained in create input view`. After removal and
`make clean`: 5 of 5 pass. (An incremental run after deletion still used stale
merged resources.)

Command: `WORKSPACE_TMP_BASE=/tmp make check` from clean build (exit 0).

- Ten Bun profile tests passed, including all input layout variants using
  InkGestureView and no black panel.
- Thirty-eight Robolectric API 30 tests passed: EditorSessionTest 7,
  ImeLifecycleTest 6, ImeWindowTest 3, InkSessionTest 7,
  SourceAuditRegressionTest 6, TabletWindowTouchTest 5, WindowTouchTest 4. Window
  tests now assert input-view creation/start recorded no failure.
- Android lint: zero errors, 59 warnings.
- APK contains only `res/layout/input_method.xml`; versionCode 6 / 1.0-nomad.6;
  both signatures verified with certificate SHA-256
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.
- `git diff --check` passed.

Device acceptance on the M10C and Nomad remains open. Full log:
`/workspace/tmp/nomad-unistroke/logs/v6-check.log`.

# Version 1.0-nomad.5 verification (previous)

18 November 2026, OpenJDK 21 / Gradle 8.9 / AGP 8.7.3 / Bun.

Rui reported that version 4 crashes during use on every Android device he tested.
No stack trace or device was available here: this VM has no /dev/kvm for an
emulator, and the RPi4 test device refused ADB. The crash cause is unknown and was
not reproduced. Version 5 adds failure containment and a setup-visible error report;
it is not a verified fix.

Command: `WORKSPACE_TMP_BASE=/tmp make check` (exit 0).

- Nine Bun profile tests passed (44 assertions).
- Thirty-two Robolectric API 30 tests passed, zero failures/errors/skips. New
  WindowTouchTest (3) attaches a window token, starts input and requests show
  through InputMethodService, then dispatches strokes, taps, held/repeating keys,
  flicks and cursor drags through the real SoftInputWindow decor view. It also
  injects throwing editor calls and checks that failures are contained, recorded
  with code locations, and that the next editor start recovers.
- Temporary probes (not committed) ran InkSessionTest and ImeLifecycleTest at
  Robolectric API 33 and 35: 26 tests, zero failures. Robolectric could not attach
  an API 33+ IME window token, so window-level touches ran at API 30 only.
- Android lint: zero errors, 66 warnings.
- Debug app and instrumentation APKs assembled; versionCode 5 / 1.0-nomad.5;
  manifest application is NomadApplication. Both signatures verified with the
  original certificate SHA-256
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.
- `git diff --check` passed.

Device acceptance remains open. Full log:
`/workspace/tmp/nomad-unistroke/logs/v5-check.log`.

# Version 1.0-nomad.4 verification (previous)

31 October 2026, OpenJDK 21 / Gradle 8.9 / AGP 8.7.3 / Bun 1.4.2.

Command: `WORKSPACE_TMP_BASE=/tmp make check`.

- Eight Bun profile tests passed (38 assertions).
- Twenty-nine Robolectric API 30 tests passed, zero failures/errors/skips:
  EditorSessionTest 7; ImeLifecycleTest 6; ImeWindowTest 3; InkSessionTest 7;
  SourceAuditRegressionTest 6.
- Android lint: zero errors, 64 warnings. Warnings include inherited touch
  accessibility, layout/string/resource and dependency/target-SDK notices; debug
  test-only JavaScript is deliberately enabled for a static offline document.
- Debug app APK and Android instrumentation APK assembled.
- App versionCode 4 / versionName 1.0-nomad.4; minimum API 21. Same package and
  launchable SetupActivity retained. Instrumentation runs on API 30+ only.
- Both APK signatures verified; app retains original certificate SHA-256:
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.
- `git diff --check` passed.
- `make instrument` without opt-in refused before running device tests.
- `adb devices` returned no attached devices. Device instrumentation was compiled,
  not executed. No emulator or real Firefox/Obsidian acceptance is claimed.

## Audit fixes and regressions

The five failing assertions from the a1529a5 source audit are now covered by
permanent regressions: IME panel-window semantics, stale overlay completion,
held-key cancellation/release, borrowed MotionEvent ownership and Shift text
handling. The passing long-press probe is retained. Tests now establish a live
editor/input-view session before dispatching the real overlay events.

Further tests cover semantic text/selection/code-point deletion with surrogate-safe
UTF-16 fallback, custom action IDs and newline behaviour, failed sends and Caps,
raw shortcut/repeat release ordering to the original connection, synchronous editor
replacement during a key-down, detached view rejection, cross-panel cancellation,
extra-pointer/palm cancellation, fresh ink after hide and editor change, delayed
picker cancellation, bounded diagnostics, actual SoftInputWindow type/size/flags,
night-mode force-dark configuration and implicit hardware-keyboard show requests.

BoundImeTest is an explicit opt-in device harness: Android binds/selects the IME,
shows/hides its actual window, switches native fields and an offline WebView
contenteditable, injects pen templates and checks text delivery. It restores the
previous selected/enabled state on normal completion or assertion failure. A hard
process/device interruption can prevent cleanup; record the previous IME before
running it. See NOMAD.md.

## Acceptance blocker

Version 2 ran on Rui's Nomad but had inverted colours, missing keyboard in Obsidian
and blank input followed by stock-keyboard fallback in Firefox. Version 4 implements
the audited fixes; those firmware/app failures have not been reproduced or verified
resolved here. Device acceptance remains open: actual Firefox and Obsidian fields,
app switches, rotation, sleep/wake, palm/pen cancellation, rendering and stock fallback.
The WebView harness is not a substitute for those apps.

No background keyboard reselection, root access or private Supernote refresh API.
Diagnostics contain lifecycle/size/session state only, not editor text, strokes,
selections or URLs. SDK/build/Maven/test caches follow the Makefile's scoped paths.
Full local log: `/workspace/tmp/nomad-unistroke/logs/fixes-check.log`.
