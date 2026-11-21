# Using the keyboard

Write one character per stroke in the writing areas. The keyboard recognises each stroke when the pen or finger lifts and types the result into the focused field.

<img alt="Docked keyboard" src="images/docked.png" width="600">

## Writing areas

- **Left area**: letters, space, backspace, shift and the editing strokes.
- **Right area**: digits.
- **Tap** either area to enter special-character mode for the next stroke; the reminder switches to the symbols page.
- **Hold** in a writing area to enter cursor mode, then drag to move the cursor.

The stroke shapes are upstream Unistroke Keyboard's; see the [gesture chart](images/gesture.png) or the reminder strip.

## Keys

| Key | Action |
|---|---|
| SHIFT, CTRL, ALT | Tap once for the next character (thick outline); tap again to lock (double outline); tap again to release |
| BS | Backspace, repeats while held |
| RET | Enter, or the field's action such as Search or Send |
| KEY | Tap to swap the writing areas for extra keys: arrows, HOME, END, DEL, and H J K L Z X C V for shortcuts with CTRL. Tap again to return to writing. Hold to open the keyboard picker |

## Bar

The bar above the keyboard has, from left to right:

| Control | Action |
|---|---|
| FLOAT / DOCK | Detach the keyboard as a floating panel, or dock it at the bottom of the screen |
| ABC / #!? | Show the letters reminder, the symbols reminder, or hide it; the choice is remembered |
| KBD | Open Android's keyboard picker; hold to return to the previous keyboard |
| ═══ | Drag grip for the floating panel |
| HIDE | Close the keyboard |

## Floating mode

<img alt="Floating keyboard" src="images/floating.png" width="300">

Floating mode shows a compact panel over the app. The app keeps its full size and remains usable outside the panel. Drag the grip to move the panel; it stays inside the screen. Mode and position are remembered, including across rotation. Switching between FLOAT and DOCK cancels any stroke in progress and clears SHIFT, CTRL and ALT.

## Stroke reminder

<img alt="Stroke reminder" src="images/reminder.png" width="600">

The reminder draws each character from the recogniser's own templates, with a small open circle where the stroke starts. The letters page has a–z, 0–9, space, backspace, shift, ctrl and the arrows. The symbols page has the 36 special-character strokes and appears automatically in special-character mode. You can keep writing while the reminder is shown.

## Ink

The keyboard draws your stroke while you write and keeps the finished stroke on screen for 300 ms, so a slow e-ink panel has time to show it; the next stroke clears it immediately. On Supernote and Hanvon tablets you can let the firmware draw the pen stroke instead; see [fast pen ink](pen-ink.md).

Palm rejection is basic: a second touch or a change of tool (pen to finger) cancels the stroke in progress.
