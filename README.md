# E-ink Unistroke

E-ink Unistroke is a Graffiti-style handwriting keyboard for Android e-ink tablets. You write one letter at a time with a pen or finger, and the keyboard types it into any app. It is a fork of [Unistroke Keyboard](https://github.com/tmatz/android-unistroke-keyboard) by MATSUDA Takashi, adapted for the Penstar eNote Pro Color, the Supernote Nomad and other e-ink pen tablets.

> **Status: experimental.** It may not work on all Supernote models. On a Supernote Nomad the keyboard currently may not stay selected or open in other apps; the cause is being investigated (see [known issues](docs/troubleshooting.md#known-issues)). Keep your existing keyboard enabled as a fallback.

<img alt="Docked keyboard" src="docs/images/docked.png" width="600">

It uses the upstream unistroke alphabet. It is not Palm's Graffiti and contains no Palm code.

## Features

- Black-and-white, outline-only interface: no grey, shadows, animations or ripples, so the panel stays sharp on e-ink.
- Two writing areas: letters on the left, numbers on the right. Tap for symbols, hold for cursor mode, and use KEY for extra keys.
- A floating mode that you can drag anywhere, with the app underneath still usable.
- A stroke reminder strip showing every letter, number and symbol, drawn from the recogniser's own templates.
- Optional *fast pen ink* on Supernote and Hanvon/Penstar tablets, where the tablet firmware draws the stroke under the pen. See [pen ink](docs/pen-ink.md).
- A setup screen with keyboard status, a test field, stroke timing and privacy-safe diagnostics.
- No internet, notification or other platform permissions.

<img alt="Floating keyboard" src="docs/images/floating.png" width="300"> <img alt="Stroke reminder" src="docs/images/reminder.png" width="450">

## Install

Download the APK from [Releases](../../releases), install it, then open **E-ink Unistroke** from the app list:

1. Keep your existing keyboard enabled as a fallback.
2. Tap **Enable keyboard** and turn on E-ink Unistroke in Android settings.
3. Return and tap **Choose keyboard**, then select E-ink Unistroke.
4. Write in the **Try it** box.

Some e-ink firmware hides these settings screens. [Installation](docs/install.md) has the ADB fallback.

Android 5.0 (API 21) or later is required. It has been used on a Supernote Nomad (Android 11), a Penstar eNote Pro Color (Hanvon-based) tablet and a Rockchip M10C tablet (Android 14). Other devices have not been tested.

## Documentation

- [Installation](docs/install.md): install, enable, select and remove the keyboard
- [Using the keyboard](docs/usage.md): writing areas, special keys, floating mode and the reminder
- [Fast pen ink](docs/pen-ink.md): firmware pen ink on Supernote and Hanvon/Penstar, and its limits
- [Troubleshooting](docs/troubleshooting.md): diagnostics, error reports and ADB captures
- [Development](docs/development.md): building, testing and releasing
- [Testing status](docs/testing.md): what is covered by tests and what has been checked on devices
- [E-ink pen rendering research](docs/eink-research.md)
- [Changelog](CHANGELOG.md)

## Privacy

Every keyboard can read the text typed through it. This one keeps no typed text and no stroke shapes. Its diagnostics record lifecycle events, timings and error locations only, on the device, and nothing is sent anywhere: the app has no internet permission. Review an error report before sharing it.

## Building

```sh
make doctor   # check Java 21, Bun and the Android SDK
make sdk      # install the Android SDK packages if needed
make check    # tests, lint, debug APK and instrumentation APK
```

See [development](docs/development.md) for details.

## Credits

- **Upstream:** [Unistroke Keyboard](https://github.com/tmatz/android-unistroke-keyboard) by [MATSUDA Takashi (tmatz)](https://github.com/tmatz), GPL-3.0. This fork keeps the upstream history and authorship, and the unistroke alphabet, recogniser and keyboard core come from it. The original Android ID is `io.github.tmatz.hackers_unistroke_keyboard`.
- **Hanvon/Penstar pen ink:** code adapted from the [Hanvon Ink SDK](https://github.com/jdkruzr/hanvon-ink-sdk) by its contributors, Apache-2.0. See [third_party/hanvon-ink-sdk](third_party/hanvon-ink-sdk).
- **Supernote pen ink:** written independently from these references. No code was copied from either:
  - [inkread](https://github.com/j-raghavan/inkread) by j-raghavan (AGPL-3.0), for how the Supernote firmware draws pen ink.
  - Ratta's published [Nomad kernel source](https://github.com/Supernote-Ratta/kernel_Nomad_Manta), for the e-ink display hardware.

  The evidence behind each finding is in [E-ink pen rendering research](docs/eink-research.md).

## Licence

GNU General Public License version 3; see [LICENSE](LICENSE). Copyright © 2018–2024 MATSUDA Takashi (Unistroke Keyboard) and © 2026 Rui Carmo (this fork).

The Hanvon pen-ink code is adapted from the [Hanvon Ink SDK](https://github.com/jdkruzr/hanvon-ink-sdk) under the Apache License 2.0; see [third_party/hanvon-ink-sdk](third_party/hanvon-ink-sdk) and [NOTICE](NOTICE).

Supernote and Nomad are trademarks of Ratta. Hanvon and Penstar are trademarks of their owners, and Graffiti is a trademark of its owner. This project is not affiliated with or endorsed by any of them.
