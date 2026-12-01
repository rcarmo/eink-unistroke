# Development

## Requirements

- JDK 21
- [Bun](https://bun.sh), for the resource and profile tests in `tests/`
- Android SDK platform 35, build-tools 35.0.0 and platform-tools (`make sdk` installs them)
- GNU Make, curl and unzip

The Gradle wrapper (8.9) and the Android Gradle plugin (8.7.3) are downloaded on first build.

```sh
make doctor   # check Java, Bun and the SDK
make sdk      # install SDK packages into ANDROID_HOME if missing
make check    # Bun tests, Robolectric tests, lint, debug APK, instrumentation APK
```

`make help` lists all targets.

## Build paths

The Makefile keeps caches and build output outside the checkout, under `<base>/eink-unistroke/`:

| Base | When |
|---|---|
| `WORKSPACE_TMP_BASE` | if set |
| `RUNNER_TEMP`, then `TMPDIR`, then `/tmp` | in CI (`CI` set and not `0` or `false`) |
| `/workspace/tmp` if writable, otherwise `TMPDIR` or `/tmp` | locally |

Below that, `cache/` holds Gradle, Android user files, the Robolectric runtime and (unless `ANDROID_HOME` or `ANDROID_SDK_ROOT` is set) the SDK; `build/` holds Gradle output; `tests/` is the test JVM's temporary directory. `make clean` removes `build/` and `tests/`. APKs are copied to `dist/`, which git ignores.

After deleting or renaming resources, run `make clean` before testing: stale merged resources can survive an incremental build.

## Signing

Debug builds are signed with the key at `$HOME/.local/share/eink-unistroke/signing/debug.keystore` when it exists, or `EINK_SIGNING_KEY` if set; otherwise (for example in CI) with the standard Android debug key. Keep it outside the checkout and outside the build directories: Android installs an update over an existing copy only if both are signed with the same key.

`make release` builds an unshrunk release APK. It is signed when all of these are set, and left unsigned otherwise; `make verify-release` checks the signer against `.github/release-signing-cert.sha256`:

| Variable | Value |
|---|---|
| `EINK_RELEASE_KEYSTORE` | path to the keystore |
| `EINK_RELEASE_KEYSTORE_PASSWORD` | keystore password |
| `EINK_RELEASE_KEY_ALIAS` | key alias |
| `EINK_RELEASE_KEY_PASSWORD` | key password |

`make dist` copies a versioned debug APK and a `git archive` source tarball to `dist/` and writes SHA-256 checksums.

## Continuous integration

`.github/workflows/android.yml` runs `make check` on every push and pull request and uploads the APKs.

On a published release it builds the release APK, signed from the `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` repository secrets, and attaches it and `SHA256SUMS` to the release. The job fails if any secret is missing, and `make verify-release` fails it if the APK is not signed by the certificate in `.github/release-signing-cert.sha256`. A manual run (**Run workflow**) does the same but only uploads a workflow artifact, which tests the secrets without publishing.

To release: bump `versionCode` and `versionName` in `app/build.gradle.kts`, update `CHANGELOG.md`, push, then publish a GitHub release with a new tag.

The release key is kept outside the repository; GitHub secrets cannot be read back, so keep an offline backup. Changing the key stops existing installs from updating.

## Device tests

`app/src/androidTest` contains `BoundImeTest`, which uses Android's real input-method manager, an offline debug-only `ImeTestActivity` (native fields and a WebView `contenteditable`) and pen injection to check show/hide, editor switches and text delivery. It needs API 30 or later and authorised ADB.

It temporarily enables and selects this keyboard, so it only runs with an explicit opt-in:

```sh
adb shell settings get secure default_input_method   # record the current keyboard
make instrument ALLOW_IME_TEST=1
```

The test restores the previous keyboard when it finishes. If it is interrupted, restore it with `adb shell ime set <recorded component>`. Use a disposable device with a working fallback keyboard. `make instrument-build` only compiles the test APK.

## Source layout

All code is in `app/src/main/java/io/github/rcarmo/einkunistroke/`.

| File | Purpose |
|---|---|
| `GestureInputMethod` | The input method service: views, bar, floating mode, recognition dispatch |
| `KeyboardViewModel`, `EditorSession` | Modifier state, text and key delivery, per-editor ownership |
| `InkGestureView`, `MotionTrack`, `OnTouch*Listener` | Stroke capture, ink drawing and hold, cursor mode, key repeat |
| `GestureStore`, `AlphabetReminderView` | Stroke templates and the reminder strip |
| `FloatingKeyboardLayout` | Floating panel position and touchable region |
| `FirmwareInk`, `SupernoteFirmwareInk`, `HanvonFirmwareInk` | Fast pen ink backends |
| `SetupActivity` | Setup screen and diagnostics |
| `ImeDiagnostics`, `CrashReports`, `EinkApplication` | Privacy-safe lifecycle log and error reports |

## Rules for changes

- Keep the UI black and white with outlines only; `tests/eink-resources.test.ts` checks resources.
- Do not add the internet, notification or other platform permissions, or haptics.
- Never record typed text, stroke shapes, selections or URLs in diagnostics.
- Keep one input layout; `TabletWindowTouchTest` exercises tablet qualifiers.
- Guard every input-method entry point; a failure must stop the panel, not the process.
- Keep the GPL and Hanvon Ink SDK notices and the attribution in Setup.
