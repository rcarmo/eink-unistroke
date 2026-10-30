# Nomad Unistroke 1.0-nomad.2

Experimental Supernote Nomad adaptation of [Unistroke Keyboard](https://github.com/tmatz/android-unistroke-keyboard), licensed GPL-3.0. This uses upstream unistroke templates; it is not Palm's proprietary Graffiti implementation.

## Changes

- Launchable setup screen with enable/select controls, registration status and a test field. Android keyboard settings can also open this screen.
- White writing panels, black ink and text, monochrome button states.
- Larger buttons: 52 × 48 dp.
- Immediate stroke clearing after recognition; fading remains disabled.
- System-bindable IME protected by Android's BIND_INPUT_METHOD permission.
- Separate package: `io.github.tmatz.hackers_unistroke_keyboard.nomad`.
- No requested platform permissions, network access, background notification or haptics. AndroidX adds an app-private signature permission to the merged APK.

Android's normal rendering path is used. Pen latency, ghosting, palm rejection and firmware compatibility need testing on a Nomad. No Supernote private refresh API is used. The recogniser accepts touch input as well as pen input.

## Install and use

1. Keep the existing system keyboard enabled as a fallback.
2. Sideload `nomad-unistroke-debug.apk`, or run `adb install -r nomad-unistroke-debug.apk` from an authorised computer.
3. Open **Nomad Unistroke** in the device app list. Tap **Enable keyboard**, enable Nomad Unistroke in Android settings, return, then tap **Choose keyboard**.
4. Select Nomad Unistroke and tap the test field. Status shows whether Android reports the keyboard as registered, enabled and selected. It refreshes when you return to setup; use **Refresh status** after dismissing the picker.

This update uses the same package and signing key as version 1 and should install over it. Firmware may hide the app entry, settings or picker; this has not been tested on a Nomad. With authorised ADB, launch setup using `adb shell am start -n io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.SetupActivity`. Inspect `adb shell ime list -s` and enable/select the component below only if it appears. Setup also displays these commands and handles missing or blocked settings screens.

```sh
adb shell ime enable io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.GestureInputMethod
adb shell ime set io.github.tmatz.hackers_unistroke_keyboard.nomad/io.github.tmatz.hackers_unistroke_keyboard.GestureInputMethod
```

The left panel recognises letters; the right recognises numbers. Upstream controls include tap for special-character mode, KEY for extra keys, and long press for cursor mode. See the upstream README and `docs/images` for gesture references.

Every keyboard can read text entered through it. Test in a disposable note, not a password field. This APK is debug-signed for personal testing; keep its signing key to install future updates without uninstalling.

## Device acceptance

- Check the setup app appears in the device app list, opens and displays status.
- Check enable/select, return-to-setup status updates and return to the stock keyboard.
- If firmware hides a settings screen or picker, check the fallback messages and ADB diagnostics.
- Test letters, capitals, digits, punctuation, space, backspace and enter in a simple text field and Obsidian.
- Compare pen latency and ghosting with the stock keyboard; test fast consecutive strokes.
- Check accidental palm/finger strokes, orientation, keyboard height, sleep/wake and app switching.
- Stop using it if it crashes, inserts repeated characters or blocks keyboard switching.

## Build

Java 21, Bun, Android platform 35/build-tools 35.0.0, Gradle wrapper 8.9 and AGP 8.7.3. `make check` runs static profile tests, Android unit-test task, lint and debug packaging. Upstream Kotlin example tests have no configured Kotlin plugin; the Android unit-test task has no sources. Profile tests do not validate recognition quality.

Makefile defines disposable cache/build paths and CI fallback; see AGENTS.md. For a different temporary base: `WORKSPACE_TMP_BASE=/tmp make check`. Gradle downloads dependencies. Signing key: `$HOME/.local/share/nomad-unistroke/signing/debug.keystore`, overridable with NOMAD_SIGNING_KEY; keep it outside source control and disposable caches. A new checkout needs its own debug key generated with Android's standard debug alias/password, or the existing key supplied through that override.
