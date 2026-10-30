# Version 1.0-nomad.3 verification

30 October 2026, OpenJDK 21 / Gradle 8.9 / AGP 8.7.3 / Bun 1.4.2.

Command: `WORKSPACE_TMP_BASE=/tmp make check`.

- Seven Bun profile tests passed (33 assertions).
- Six Robolectric API 30 tests passed, zero failures/errors/skips.
- Android lint: zero errors, 58 warnings (includes inherited layout/string warnings).
- Debug APK assembled with versionCode 3 and versionName 1.0-nomad.3.
- `aapt dump badging` confirms SetupActivity is launchable and the original package ID is retained.
- `apksigner verify --print-certs` confirms original certificate SHA-256:
  `e2670809c94d7d5f69d9a4b7ec55d51c37079632e5dbe6fc480000a4a9bfd55f`.
- `git diff --check` passed.

Regression tests exercise disconnected editors, repeated input starts and view recreation,
relative cursor position for multi-character commits, forced soft-keyboard availability,
night-mode colour/force-dark settings, cursor-repeat cancellation with a modifier and
held-key cancellation. Test runtime and downloads use documented disposable paths.

Version 2 was reported working on Rui's Nomad but with white-on-black colours,
missing keyboard in Obsidian and a blank keyboard followed by stock-keyboard fallback
in Firefox. No failing-device log was available. Version 3 repairs identified unsafe
code paths; it has not been verified on the Nomad or in actual Firefox/Obsidian.

No background reselection of this IME, root access or private Supernote refresh API.
