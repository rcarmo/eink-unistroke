# E-ink pen rendering on the Supernote Nomad: research

20 November 2026, written for version 13 after Nomad reports that ink appeared only after the
pen lifted (v10), that direct-surface ink made the keyboard fill the screen (v11), and that
the held trace felt slow (v12). This note records the research as it stood then; for what
has since been confirmed on devices, see [fast pen ink](pen-ink.md) and [testing](testing.md).

Evidence levels: **Ratta source** = Ratta's own published code or documentation;
**third-party, on Nomad** = another project's report from a physical Nomad; **third-party,
other RK3566** = reported on a different Rockchip RK3566 e-reader; **inference** = our reading.

## Findings

1. **The Nomad is a Rockchip RK3566 e-ink device running Android 11.**
   Ratta's GPL kernel drop has `rk3566_ht_eink_SupernoteA6X2.dts` (A6X2 = Nomad).
   *Ratta source:* https://github.com/Supernote-Ratta/kernel_Nomad_Manta

2. **Drawing to a window or surface does not, by itself, refresh the e-ink panel for a
   sideloaded app.** Only the window's first draw is refreshed automatically; later changes
   need an explicit `EinkManager.sendOneFullFrame()`, which refreshes the whole screen.
   This matches the Nomad report: our ink is drawn during the stroke (locally verified), but
   the panel shows it only when something else triggers a refresh, apparently at pen-up.
   It also explains why direct-surface ink cannot help: a surface post is the same
   "blit" that the panel does not show.
   *Third-party, on Supernote:* inkread `SupernoteEinkAdapter.kt` ("a blit to our Surface does
   NOT refresh the EPD on its own — only the very first window draw is auto-refreshed").
   https://github.com/j-raghavan/inkread (AGPL-3.0)

3. **Sideloaded apps cannot choose fast waveforms or partial refresh on this device.**
   `EinkManager.setMode` (A2 = "12", DU = "14", …) is a no-op for an untrusted window;
   `com.ratta.DrawService` returns a null binder; `/dev/ebc` is unproven and risky.
   KOReader's RK3566 controller is "full-only" and leaves its A2 `setMode("12")` call commented out;
   KOReader's launcher has no Supernote device entry.
   *Third-party, on Supernote:* inkread `docs/EINK-LIMITS.md`, `SupernoteEinkAdapter.kt`.
   *Third-party, other RK3566:* https://github.com/koreader/android-luajit-launcher
   (`RK35xxEPDController.kt`, `RK3566EPDController.kt`); AgentDeck `EinkRefreshHelper`
   (https://github.com/puritysb/AgentDeck), which documents the mode strings.

4. **Live ink under the nib comes from the firmware, not the app.** A system service
   (`service_myservice`, interface token `android.demo.IMyService`) paints stylus strokes
   straight onto the display controller's overlay at sub-frame latency. Ratta's Notes app
   uses it. The app only tells it: who owns the pen (transaction 0), where not to ink
   (transaction 1, disabled rectangles), which pen (transaction 2: type, EMR size, colour),
   and when to wipe the overlay (transaction 6). The app does not render the wet stroke.
   *Third-party, on Nomad:* KOReader Supernote fork ADR ("Nomad confirmed … live ink under
   the pen tip with no perceptible lag"), https://github.com/plateaukao/ADR
   (`koreader-supernote-stylus-ink.md`); inkread `SupernoteInk.kt` ("proven reachable from a
   sideloaded app (penspike Route 5, on a Nomad)").

5. **Known hazards of that service.**
   - If the claim is not released when the app goes away, the firmware keeps painting ink
     in whatever app is in front (inkread issue #157). Release by sending a full-screen
     disabled rectangle (sentinel 19999) and clearing the overlay.
   - Ownership resets when another window takes focus; apps re-claim on resume.
   - `EinkManager.enableFullUiAuto(true)` is used by KOReader but reported as a silent no-op
     for untrusted apps (inkread) and as display-only (a Supernote plugin developer guide).
   - The firmware ink is a separate pipeline from Android touch input. Inside Ratta's Notes
     app, pen strokes over an overlay can also land in the note unless the pen is disabled
     for that area.
     *Third-party:* `pen-emr.md` in https://github.com/philips/readwise-supernote-digest
     (`.claude/skills/supernote-plugin-dev/references/`).
   - The interface is private and undocumented by Ratta; firmware updates may change it.

6. **Ratta's official plugin SDK has no display or pen-latency API.** The full developer
   documentation (https://docs.supernote.com/llms-full.txt, 283 KB) has no refresh modes,
   waveform, latency or input-method material; its only e-ink advice is to keep the UI static.
   *Ratta source.*

7. **Generic Android low-latency ink does not solve this.** Front-buffered rendering
   (`androidx.graphics` `CanvasFrontBufferedRenderer`, API 29+) and unbuffered dispatch reduce
   the app-to-compositor delay. On the Nomad the bottleneck is the panel refresh after
   composition (finding 2), which those APIs do not control. *Inference from findings 2–3.*

## What this means for the keyboard

| Approach | Verdict |
|---|---|
| Standard view drawing (current default) | Ink is drawn but the panel shows it only when the firmware refreshes. This is the reported Nomad symptom. |
| Direct-surface ink (v11–v12 option) | Cannot help on the Nomad: the panel does not show surface posts either. Should be removed. |
| `sendOneFullFrame()` during a stroke | Possible, but each call refreshes the whole screen. Repeated calls while writing would flash or ghost the whole display. Not recommended. |
| Waveform/partial refresh (A2, DU) | Not available to sideloaded apps. |
| **Firmware pen ink (`service_myservice`)** | The only reported way to get ink under the nib on a Nomad from a sideloaded app. Recommended as an opt-in, Supernote-only mode. |

### Keyboard-specific unknowns for firmware ink

These are not covered by the sources, which are all full-screen apps:

- Whether the firmware honours a pen claim from an input-method window, which never takes
  focus. The app underneath stays focused.
- The coordinate system of disabled rectangles (screen pixels or EMR units). That decides
  whether we can limit ink to the writing area.
- Whether ink appears over the app underneath outside the writing area, before the
  disabled rectangles take effect.
- Whether setting the firmware pen changes the user's pen in Ratta's Notes app.

### Implemented in version 13 (not device-tested)

- Setup → Pen ink: "Fast pen ink", off by default, enabled only when a vendor backend is found.
- Supernote backend (`SupernoteFirmwareInk`): only on a Ratta/Supernote device whose
  service reports interface `android.demo.IMyService`. Claim (0), pen (2: fineliner, 400,
  black), disabled areas (1) around the writing area; clear (6) 300 ms after pen-up;
  release = clear, disable everywhere (19999 sentinel), `enableFullUiAuto(false)`.
  Written from the documented contract only; no AGPL code copied.
- Rectangles are sent as left, top, right, bottom, arranged so that a firmware reading the
  last two fields as width/height still leaves exactly the writing area enabled (tested).
- Released on finish, hide, unbind, destroy, configuration change, key-panel switch,
  contained errors and the setting turning off. Never claimed for `com.ratta.*` or
  `com.hanvon.*` editors.
- Setup → Show diagnostics: backend name, claims/releases/clears, last event and error.
  No stroke positions.

## Hanvon and Penstar

Penstar's eNote Pro is a rebadged Hanvon M10 (Android 14). Its firmware exposes a different
native-ink interface: framework service `hvpen` (`HvPenDrawManager`), documented and
physically tested in a full-screen app by https://github.com/jdkruzr/hanvon-ink-sdk
(Apache-2.0, 0.2.1). The author reports mode 0 with continuous pen enablement as "visually
flawless" on the M10; numeric latency is unmeasured and other models are unvalidated.
*Third-party, on Hanvon M10.*

Version 13's `HanvonFirmwareInk` ports the SDK's method signatures, session order
(initService → pen settings → setOrientation/setDrawArea → setAreaActive/enablePen;
close = disable, deactivate, endService) and screen-to-digitizer mapping, with the SDK's
licence and notice in `third_party/hanvon-ink-sdk`. Unlike the SDK it does not require
window focus, because an input-method window never has it; whether the firmware accepts
that is unknown. `resetData()` is global, so it runs only while the keyboard owns its area.

Other e-ink Android tablets (Boox, Bigme, Meebook, other RK3566 readers) have neither
interface; the keyboard uses ordinary drawing there.

## Sources consulted

- Ratta kernel: https://github.com/Supernote-Ratta/kernel_Nomad_Manta
- Supernote plugin docs: https://docs.supernote.com (llms.txt, llms-full.txt)
- inkread: https://github.com/j-raghavan/inkread — `docs/EINK-LIMITS.md`,
  `docs/spike-rr19-fr4b-pen-latency.md`, `spike/README.md`,
  `app/.../eink/SupernoteInk.kt`, `app/.../eink/SupernoteEinkAdapter.kt`
- KOReader Supernote fork ADRs: https://github.com/plateaukao/ADR —
  `koreader-supernote-stylus-ink.md`, `koreader-supernote-ink-refactor.md`
- KOReader launcher EPD controllers: https://github.com/koreader/android-luajit-launcher
- AgentDeck e-ink helper: https://github.com/puritysb/AgentDeck
- Supernote plugin pen/EMR guide: https://github.com/philips/readwise-supernote-digest
- Supernote plugin SDK notes: https://github.com/apclark31/supernote-plugin-research

Searches that found nothing useful: SearXNG/web-search backends (all failed or empty),
DuckDuckGo (bot challenge), Reddit JSON search (blocked).
