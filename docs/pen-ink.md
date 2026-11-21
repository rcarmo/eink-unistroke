# Fast pen ink

On Supernote and Hanvon/Penstar tablets, an ordinary app's drawing reaches the e-ink panel only when the firmware refreshes the screen, so the stroke can appear after the pen lifts. These tablets' firmware can draw pen ink itself, directly under the nib. Fast pen ink asks the firmware to do that inside the keyboard's writing areas.

It is experimental and off by default. Test it on a device that does not hold important notes, with your stock keyboard still enabled.

## Turn it on

Setup → **Pen ink** shows *Fast pen ink: off (tap to try …)* when the tablet has a supported vendor pen interface, and *not available on this tablet* otherwise. The setting applies immediately.

| Tablet | Interface | Status |
|---|---|---|
| Supernote Nomad, Manta | Firmware HandWrite service (`service_myservice`), Ratta devices only | Pen moves reach the keyboard live (version 14). Firmware ink shows only a short trail behind the nib (version 17); stopping the keyboard's redraws made it worse (version 18). Version 19 draws keyboard ink behind the firmware ink; not yet tested |
| Hanvon, including Penstar (a rebadged Hanvon M10) | Vendor `hvpen` service, adapted from the [Hanvon Ink SDK](https://github.com/jdkruzr/hanvon-ink-sdk) | Briefly reported working on a Hanvon tablet (version 14); no detailed readout |

Other tablets use the keyboard's normal drawing.

## Behaviour

- The keyboard claims firmware pen ink for its visible writing area only. Recognition still uses Android's pen events.
- On Hanvon, the firmware draws pen strokes alone. On Supernote, ordinary apps' screen updates erase the firmware ink, so the keyboard also draws the stroke: the firmware covers the newest part under the nib, and the keyboard's ink appears behind it as the panel refreshes.
- Firmware ink is cleared when the pen lifts. Finger strokes are drawn by the keyboard as usual.
- A pen drag that starts elsewhere in the keyboard (a key, the bar or the drag grip) and crosses the writing area is also cleared when the pen lifts.
- Supernote: when the pen hovers out of the writing area, firmware ink pauses after 80 ms, so a drag that starts in the app is not inked when it reaches the keyboard. Ink resumes when the pen hovers over or touches the writing area. This depends on the pen reporting hover; without hover, such a drag can still leave ink until the next stroke.
- The claim is released when the keyboard hides, finishes, unbinds, rotates, switches to the KEY panel, hits an error, or the setting is turned off.
- It is never claimed over the vendors' own note apps (`com.ratta.*`, `com.hanvon.*`; the Hanvon package prefix is unverified).
- Any vendor error turns fast ink off until the keyboard restarts, and the keyboard draws the ink itself. **Show diagnostics** shows the backend status and the last error.

## Unknowns

- Whether every firmware version accepts a claim from a keyboard window, which never takes focus.
- Supernote rectangle units. The keyboard sends values that are correct whether the firmware reads right/bottom or width/height.
- Whether ink always stays inside the writing area. If ink appears in other apps, turn fast pen ink off.
- Whether Supernote pens report hover to a keyboard window, and how quickly the firmware applies a pause or resume.

## Stroke timing

Setup → **Show diagnostics** shows timing for the last stroke in the **Try it** box: pen or finger, duration, number of pen moves, largest delay between a move and its delivery, late moves (over 150 ms), screen updates drawn while the pen was down, and firmware-stroke redraws. A one-line verdict follows:

- *pen moves arrived late, in a burst*: the firmware holds pen input until the pen lifts; no keyboard can draw ink it has not received.
- *arrived live and the keyboard drew*, but nothing showed until pen-up: the panel is not refreshing during contact. Try fast pen ink.
- *arrived live but no screen update was drawn*: a keyboard bug. Please report it.

Only timings are kept, in memory. Positions, shapes and text are never recorded.

Background and sources: [e-ink pen rendering research](eink-research.md).
