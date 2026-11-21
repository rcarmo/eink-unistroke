# Agent notes

Nomad Unistroke is a GPL-3.0 fork of https://github.com/tmatz/android-unistroke-keyboard for e-ink pen tablets. Keep upstream attribution, `LICENSE`, `NOTICE`, `third_party/hanvon-ink-sdk/` and the About notice in Setup. It is Graffiti-style; never describe it as Palm Graffiti.

## Build and test

Use the Makefile: `make doctor`, `make sdk`, `make test`, `make lint`, `make check`. Java 21, Bun, Android platform 35, build-tools 35.0.0, Gradle wrapper 8.9, AGP 8.7.3, minimum API 21. `make check` runs Bun resource tests, Robolectric (API 30) tests, lint and builds the debug and instrumentation APKs. It does not run device tests.

After deleting or renaming resources, run `make clean` before tests; stale merged resources survived an incremental run in the past.

## Temporary paths

Caches, build output and test scratch go under `<base>/nomad-unistroke/{cache,build,tests,logs}`. Base: `WORKSPACE_TMP_BASE`; otherwise in CI (`CI` set and not empty/`0`/`false`) `RUNNER_TEMP`, inherited `TMPDIR` or `/tmp`; otherwise writable `/workspace/tmp`, inherited `TMPDIR` or `/tmp`. The inherited `TMPDIR` is read before the Makefile exports its own. `GRADLE_USER_HOME`, `ANDROID_USER_HOME`, `ANDROID_HOME` (unless set), Gradle project cache, `NOMAD_BUILD_ROOT`, `NOMAD_TEST_MAVEN_CACHE` and the test JVM `java.io.tmpdir` follow it. Only `dist/` is written in the checkout. Never clean another project's caches.

## Signing

The debug key lives at `$HOME/.local/share/nomad-unistroke/signing/debug.keystore` or `NOMAD_SIGNING_KEY`; never commit it or put it in disposable storage. Release signing uses the `NOMAD_RELEASE_*` variables described in `docs/development.md`.

## Invariants

- No internet, notification or other platform permissions, and no haptics. The IME is exported only with `BIND_INPUT_METHOD`.
- Diagnostics and error reports never contain editor text, strokes, selections or URLs.
- Every IME entry point is guarded; failures stop the panel, not the process.
- One input layout for all screen sizes. A stale `layout-sw600dp` variant caused the version 4 tablet crash; `TabletWindowTouchTest` covers tablet qualifiers.
- Black-and-white, outline-only resources; `tests/eink-resources.test.ts` enforces them.
- Never reselect the keyboard in the background.
- Do not state vendor firmware behaviour as fact unless it has been confirmed on a device; record evidence in `docs/testing.md`.

## Device tests

`make instrument ALLOW_IME_TEST=1` needs an authorised API 30+ device and temporarily changes the selected keyboard. Record the current one first; the harness restores it in `finally`, but an interruption may require manual restoration. The debug-only `ImeTestActivity` is not exported, has no launcher and loads only static offline content; never give the harness internet permission.
