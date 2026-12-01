# Troubleshooting

## The keyboard misbehaves

If the keyboard shows an error message, disappears or switches back to another keyboard:

1. Switch to your stock keyboard.
2. Open Setup. If an error report is shown at the top, tap **Copy error report**.
3. Tap **Show diagnostics**, then **Refresh status**, and note the **Recent keyboard events**.

The keyboard catches its own errors and stops the panel instead of crashing. If the input view cannot be created, it shows a message; tap it to open the keyboard picker. Setup keeps the three most recent error reports, newest first.

## What diagnostics contain

Error reports contain the app version, Android version and API level, device model, exception types, exception messages (up to 120 characters), up to 40 code locations, and recent lifecycle lines. Lifecycle lines record show and hide decisions, layout sizes, configuration and editor-session changes. Nothing is sent anywhere.

Diagnostics never include typed text, stroke shapes, selections or URLs. Exception messages can still contain unexpected details, so read a report before sharing it.

## ADB capture

With authorised ADB access, capture right after a failure, before clearing logs:

```sh
adb logcat -d -b crash
adb logcat -d -s EinkUnistroke:I AndroidRuntime:E
adb shell ime list -s
adb shell settings get secure default_input_method
```

`EinkUnistroke` lines are this keyboard's lifecycle messages. `AndroidRuntime` can include crashes from other apps, so review it before sharing. These captures distinguish a crash, an application-not-responding (ANR) error, a refused show request, a zero-height layout and the system selecting another keyboard. The keyboard never reselects itself in the background.

## Known issues

- Supernote: the keyboard may not stay selected, or may be selected but not open in other apps. Reported on a Nomad from version 20 onwards (a retest of version 18 on the same tablet also failed); the cause is unknown and no app code selects another keyboard. A report should include the Setup status line and **Recent keyboard events** after one failed attempt.
- Setup may open at half height on the Supernote Nomad. Version 18 adds a fix and logs a `setup window …` line under **Recent keyboard events**; include it in a report if the problem remains.
- E-ink panels may show the keyboard's own ink late. See [fast pen ink](pen-ink.md).
- Palm rejection is basic: a second touch cancels the stroke in progress.

## Reporting a problem

Open an issue with the device model, Android version, app version (shown at the bottom of Setup), what you did, what happened, and the error report or **Recent keyboard events** if available.

## Keyboard does not stay selected

1. Uninstall any older Nomad Unistroke (version 19 or earlier). It is a separate app.
2. In Setup, check that the status line shows Installed, Enabled and Selected as Yes.
3. Some firmware has its own keyboard setting in addition to Android's. If the device settings offer a keyboard choice, select E-ink Unistroke there too.
4. Open another app, return to Setup and open Show diagnostics. Each change of the selected keyboard appears as `setup: selected keyboard <ID>` in Recent keyboard events. Send these lines and the status line with a report.

With ADB, `adb shell settings get secure default_input_method` shows the selected keyboard and `adb logcat -d | grep -i InputMethodManager` can show why Android changed it.
