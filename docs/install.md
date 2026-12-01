# Installation

E-ink Unistroke needs Android 5.0 (API 21) or later. Keep your existing keyboard enabled throughout: if this keyboard fails, you switch back to it.

## Install the APK

Download `eink-unistroke-<version>.apk` from [Releases](../../../releases) and open it on the tablet, or install it from a computer with ADB:

```sh
adb install -r eink-unistroke-<version>.apk
```

Android only installs an update over an existing copy when both are signed with the same key. Release APKs and your own debug builds use different keys, so switching between them requires uninstalling first, which also resets the keyboard's settings.

Release APKs are signed by the certificate with this SHA-256 fingerprint (also in [`.github/release-signing-cert.sha256`](../.github/release-signing-cert.sha256)):

```text
75b0bee08039173d3ebd1c5af4fc869bdb681079e659c2f962a97385f4469b40
```

To check a download: `apksigner verify --print-certs eink-unistroke-<version>.apk`.

## Upgrading from version 19 or earlier

Versions up to 1.0-nomad.19 used the application ID `io.github.tmatz.hackers_unistroke_keyboard.nomad`. Version 20 is a separate app as far as Android is concerned. Select another keyboard, uninstall the old one (or `adb uninstall io.github.tmatz.hackers_unistroke_keyboard.nomad`), install the new APK, then enable and select it again.

## Enable and select the keyboard

<img alt="Setup screen" src="images/setup.png" width="360">

1. Open **E-ink Unistroke** from the app list.
2. Tap **Enable keyboard** and turn on E-ink Unistroke in Android's keyboard settings. Android warns that a keyboard can read everything you type through it; see [privacy](../README.md#privacy).
3. Return to Setup and tap **Choose keyboard**, then pick E-ink Unistroke.
4. Write in the **Try it** box.

The status line shows whether Android reports the keyboard as installed, enabled and selected. It refreshes when you return to Setup; after dismissing the picker, use **Show diagnostics → Refresh status**.

## If the tablet hides settings

Some e-ink firmware hides the app entry, the keyboard settings or the picker. Setup says so when a screen does not open. With ADB access:

```sh
# open Setup
adb shell am start -n io.github.rcarmo.einkunistroke/.SetupActivity

# list keyboards; continue only if E-ink Unistroke appears
adb shell ime list -s

adb shell ime enable io.github.rcarmo.einkunistroke/.GestureInputMethod
adb shell ime set io.github.rcarmo.einkunistroke/.GestureInputMethod
```

Setup also shows these commands under **Show diagnostics → ADB fallback**.

## Switch back or remove

Tap **KBD** in the keyboard bar to open the picker, or hold it to return to the previous keyboard. To remove the app, select another keyboard first, then uninstall E-ink Unistroke normally or with:

```sh
adb uninstall io.github.rcarmo.einkunistroke
```

The package name differs from upstream Unistroke Keyboard, so both can be installed at once.
