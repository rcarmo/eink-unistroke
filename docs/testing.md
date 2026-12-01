# Testing status

## Automated tests

`make check` runs these on every push (see [development](development.md)):

| Suite | Covers |
|---|---|
| Bun, `tests/eink-resources.test.ts` | Black-and-white, outline-only resources; no ripples, elevation, animations or grey; key and panel sizes; single input layout |
| Bun, `tests/eink-profile.test.ts` | Package name, version, permissions, exported components, licences and notices |
| Robolectric, API 30 | IME lifecycle and window behaviour, editor-session ownership, key delivery and release, cancellation, floating mode, tablet qualifiers, reminder, ink hold, firmware ink backends (with fake vendor services), Setup screen and legal notice |
| Robolectric renders | Native-graphics renders of the docked, floating, reminder and Setup views, with pixel checks for colour and line placement |
| Android lint | No errors allowed |

The device test `BoundImeTest` is compiled by `make check` but only runs with `make instrument ALLOW_IME_TEST=1` on an attached device. It has not been run on hardware.

Local tests use Android's framework under Robolectric. They cannot reproduce vendor firmware, e-ink refresh behaviour, real pen hardware, or apps such as Firefox and Obsidian.

## Device reports

| Device | Version | Result |
|---|---|---|
| Supernote Nomad (Android 11) | 2 | Runs. Inverted panels, keyboard missing in Obsidian, blank keyboard then stock fallback in Firefox. Inversion traced to the stale tablet layout (fixed in 6) |
| Rockchip M10C (Android 14) | 4, 5 | Crash on use; the version 5 error report identified the stale tablet layout. Fixed in 6 |
| Supernote Nomad | 10 | Keyboard ink appears only after the pen lifts |
| Supernote Nomad | 13 | Pen moves delivered live (maximum delay 10 ms); Supernote service refused because it reports no interface name. Fixed in 14 |
| Hanvon-based tablet | 14 | Brief report that fast pen ink works and can be cleared at pen-up; a later Nomad report contrasts the Nomad with "the other devices", where full strokes show |
| Supernote Nomad | 17 | Fast pen ink works but only a short trail stays visible; Setup sometimes opens at half height |
| Supernote Nomad | 18 | Suppressing keyboard redraws during firmware strokes made pen ink worse. Replaced in 19 by keyboard ink behind the firmware ink |
| Supernote Nomad | 20–22 | Keyboard does not stay selected or open in other apps; reinstalling 19 and 18 on the same tablet also failed, and a restart did not help. Cause unknown |

Not yet reported on any device: versions 19 and 20, the Setup half-height fix from version 18, Firefox and Obsidian text delivery since version 4, rotation, sleep and wake, palm handling, and fast pen ink across app switches.

## Device acceptance checklist

Test on a device without important data, with the stock keyboard enabled:

- Setup appears in the app list, opens full screen, and shows status.
- Enable and select the keyboard; return to the stock keyboard with **KBD**.
- Letters, capitals, digits, symbols, space, backspace and Enter in a plain text field, Firefox and Obsidian.
- Switch between those apps repeatedly, dismiss and reopen the keyboard, change fields, sleep and wake. No input reaches the wrong field.
- Hold backspace and use cursor mode, including while switching apps.
- Rotate the device, docked and floating.
- Pen latency and ghosting compared with the stock keyboard; fast consecutive strokes.
- Accidental palm or finger contact during a pen stroke.
- With fast pen ink on: ink stays under the pen until pen-up, stays inside the writing area, and never appears in other apps or vendor note apps.
- No error report appears in Setup.

Stop using the keyboard if it crashes, repeats characters or blocks keyboard switching, and report it with the [device report template](../.github/ISSUE_TEMPLATE/device-report.md).
