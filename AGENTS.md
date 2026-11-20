# Nomad Unistroke

GPL-3.0 adaptation of https://github.com/tmatz/android-unistroke-keyboard.
Keep attribution and licence. This is Graffiti-style, not Palm licensed Graffiti.

Use `make build`, `make test`, `make lint`, `make check`. Java 21, Android platform
35/build-tools 35.0.0, Gradle wrapper 8.9. Version 4 implements the source-audit fixes;
minimum API 21. Version 2 ran on Rui's Nomad but had visibility/fallback and colour
issues. Version 4 crashed during use on every device Rui tried; cause unknown and
Version 5 contains IME failures and records setup-visible error reports
(CrashReports/NomadApplication). Its M10C report identified the cause: a stale
layout-sw600dp/input_method.xml with plain GestureOverlayView (ClassCastException);
removed in version 6. Keep a single input layout or test every resource variant
(TabletWindowTouchTest). Keep every IME entry point guarded and never put editor
text/strokes in reports. After deleting resources, run `make clean` before tests:
stale merged resources survived an incremental run.
Tests include 38 Robolectric API30 regressions and 10 Bun profile checks. `make check`
also compiles the instrumentation APK; it does not execute device tests.
`make instrument ALLOW_IME_TEST=1` is explicitly opt-in, needs authorised API30+ ADB,
and temporarily changes the selected keyboard. Record the previous IME first.
The harness restores it in finally; interruption may require manual restoration.

Makefile selects WORKSPACE_TMP_BASE, otherwise CI RUNNER_TEMP/inherited TMPDIR/system
temp, otherwise writable /workspace/tmp or inherited TMPDIR/system temp. Always
appends nomad-unistroke. CI unset/empty/0/false is local. Inherited TMPDIR is
snapshotted before export. Disposable cache/, build/, tests/, logs/ live there.
GRADLE_USER_HOME, ANDROID_USER_HOME, ANDROID_HOME and Gradle project/build paths
are redirected. NOMAD_TEST_MAVEN_CACHE redirects Robolectric's downloaded Android
runtime; the test JVM java.io.tmpdir follows TMPDIR. Durable APKs go in dist/.
Keep signing keys outside source and disposable storage at the path in NOMAD.md.
The debug test Activity is non-exported and has no launcher. Test WebView content is
static/offline; never load user pages or enable internet permission for the harness.
Never clean another project’s caches.

No internet permission, notification permission or haptics. IME is exported with
BIND_INPUT_METHOD so only Android's input framework can bind. Do not claim native
Supernote low-latency rendering or firmware compatibility until hardware tested.
