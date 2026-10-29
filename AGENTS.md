# Nomad Unistroke

GPL-3.0 adaptation of https://github.com/tmatz/android-unistroke-keyboard.
Keep attribution and licence. This is Graffiti-style, not Palm licensed Graffiti.

Use `make build`, `make test`, `make lint`, `make check`. Java 21, Android platform
35/build-tools 35.0.0, Gradle wrapper 8.9. No device acceptance yet.

Makefile selects WORKSPACE_TMP_BASE, otherwise CI RUNNER_TEMP/inherited TMPDIR/system
temp, otherwise writable /workspace/tmp or inherited TMPDIR/system temp. Always
appends nomad-unistroke. CI unset/empty/0/false is local. Inherited TMPDIR is
snapshotted before export. Disposable cache/, build/, tests/, logs/ live there.
GRADLE_USER_HOME, ANDROID_USER_HOME, ANDROID_HOME and Gradle project/build paths
are redirected. Durable APKs go in dist/. Never clean another project’s caches.

No internet permission, notification permission or haptics. IME is exported with
BIND_INPUT_METHOD so only Android's input framework can bind. Do not claim native
Supernote low-latency rendering or firmware compatibility until hardware tested.
