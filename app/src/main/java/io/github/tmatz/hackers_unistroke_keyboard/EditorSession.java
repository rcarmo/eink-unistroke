package io.github.tmatz.hackers_unistroke_keyboard;

import android.os.Build;
import android.os.SystemClock;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

/** Owns dispatch and pressed keys. A release always goes to the original editor. */
final class EditorSession {
    private InputConnection connection;
    private EditorInfo editor;
    private long generation;
    private final Map<Integer, Press> pressed = new LinkedHashMap<>();
    private static final class Press {
        final boolean raw;
        final long downTime = SystemClock.uptimeMillis();
        final int meta;
        boolean success;
        boolean downAccepted;
        boolean released;
        int repeats;
        Press(boolean raw, int meta) { this.raw = raw; this.meta = meta; }
    }

    void start(InputConnection next, EditorInfo info) {
        end();
        connection = next;
        editor = info;
    }
    boolean active() { return connection != null; }
    boolean owns(InputConnection current) { return active() && connection == current; }
    long generation() { return generation; }
    boolean accepts(long token) { return active() && token == generation; }
    void cancelInteraction() { releasePressed(connection); }
    private void releasePressed(InputConnection owner) {
        // Remove before callbacks: a connection can synchronously trigger lifecycle work.
        Map<Integer, Press> releases = new LinkedHashMap<>(pressed);
        pressed.clear();
        generation++;
        if (owner == null) return;
        List<Map.Entry<Integer, Press>> ordered = new ArrayList<>(releases.entrySet());
        for (int i = ordered.size() - 1; i >= 0; i--) {
            Map.Entry<Integer, Press> entry = ordered.get(i);
            Press press = entry.getValue();
            if (press.raw && press.downAccepted) {
                press.released = true;
                owner.sendKeyEvent(event(KeyEvent.ACTION_UP, entry.getKey(), press));
            }
        }
    }
    void end() {
        InputConnection owner = connection;
        connection = null;
        editor = null;
        releasePressed(owner);
    }
    boolean text(String value) {
        InputConnection owner = connection;
        long token = generation;
        return owner != null && owner.commitText(value, 1) && owner == connection && token == generation;
    }
    boolean requestsAction() {
        if (editor == null || (editor.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return false;
        if (editor.actionLabel != null && editor.actionId != 0) return true;
        int action = editor.imeOptions & EditorInfo.IME_MASK_ACTION;
        return action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED;
    }
    boolean enter() {
        if (connection == null) return false;
        if (!requestsAction()) return text("\n");
        int action = editor.actionLabel != null && editor.actionId != 0
                ? editor.actionId : editor.imeOptions & EditorInfo.IME_MASK_ACTION;
        InputConnection owner = connection;
        long token = generation;
        return owner.performEditorAction(action) && owner == connection && token == generation;
    }
    private boolean delete(boolean forward) {
        InputConnection owner = connection;
        long token = generation;
        CharSequence selected = owner.getSelectedText(0);
        if (owner != connection || token != generation) return false;
        if (selected != null && selected.length() > 0) return text("");
        if (Build.VERSION.SDK_INT >= 24
                && owner.deleteSurroundingTextInCodePoints(forward ? 0 : 1, forward ? 1 : 0)) return owner == connection && token == generation;
        if (owner != connection || token != generation) return false;
        // Older/custom editors may not implement the code-point operation. Preserve
        // surrogate pairs when falling back to their UTF-16 deletion API.
        CharSequence near = forward ? owner.getTextAfterCursor(2, 0) : owner.getTextBeforeCursor(2, 0);
        if (owner != connection || token != generation) return false;
        int units = 1;
        if (near != null && near.length() >= 2) {
            int i = forward ? 0 : near.length() - 2;
            if (Character.isSurrogatePair(near.charAt(i), near.charAt(i + 1))) units = 2;
        }
        return owner.deleteSurroundingText(forward ? 0 : units, forward ? units : 0) && owner == connection && token == generation;
    }
    boolean key(int action, int code, int meta, boolean repeat) {
        if (connection == null) return false;
        InputConnection owner = connection;
        long token = generation;
        if (action == KeyEvent.ACTION_UP) {
            Press press = pressed.remove(code);
            if (press == null) return false; // No orphan release into a different editor.
            if (!press.raw) return press.success;
            if (!press.downAccepted) return false;
            press.released = true;
            return owner.sendKeyEvent(event(action, code, press)) && owner == connection && token == generation;
        }
        if (action != KeyEvent.ACTION_DOWN) return false;
        Press previous = pressed.get(code);
        if (repeat && previous == null) return false;
        if (previous != null && !repeat) return previous.success;
        boolean shortcut = (meta & (KeyEvent.META_CTRL_MASK | KeyEvent.META_ALT_MASK | KeyEvent.META_META_MASK)) != 0;
        int character = shortcut ? 0 : KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).get(code, meta);
        boolean semantic = !shortcut && (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL
                || code == KeyEvent.KEYCODE_ENTER || (character > 0 && (character & KeyCharacterMap.COMBINING_ACCENT) == 0
                && !Character.isISOControl(character)));
        Press press = previous != null ? previous : new Press(!semantic, meta);
        pressed.put(code, press);
        if (repeat) press.repeats++;
        boolean result;
        if (!semantic) result = owner.sendKeyEvent(event(action, code, press));
        else if (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL) result = delete(code == KeyEvent.KEYCODE_FORWARD_DEL);
        else if (code == KeyEvent.KEYCODE_ENTER) result = enter();
        else {
            String value = new String(Character.toChars(character));
            if ((meta & KeyEvent.META_CAPS_LOCK_ON) != 0 && Character.isLetter(character)) value = value.toUpperCase(Locale.ROOT);
            result = text(value);
        }
        press.success = result;
        if (press.raw && result) press.downAccepted = true;
        if (owner != connection || token != generation) {
            // A local editor can synchronously end input before DOWN returns.
            if (press.raw && press.downAccepted && !press.released) {
                press.released = true;
                owner.sendKeyEvent(event(KeyEvent.ACTION_UP, code, press));
            }
            return false;
        }
        return result;
    }
    private static KeyEvent event(int action, int code, Press press) {
        return new KeyEvent(press.downTime, SystemClock.uptimeMillis(), action, code,
                action == KeyEvent.ACTION_DOWN ? press.repeats : 0, press.meta,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_SOFT_KEYBOARD);
    }
}
