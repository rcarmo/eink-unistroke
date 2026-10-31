# Version 1.0-nomad.4 verification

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
