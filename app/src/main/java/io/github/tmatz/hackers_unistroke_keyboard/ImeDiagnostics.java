package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

/** Fixed-vocabulary lifecycle status only. Never pass editor text or identifiers. */
final class ImeDiagnostics {
    private static final String PREFS = "ime_diagnostics";
    static synchronized void record(Context context, String state) {
        String line = SystemClock.elapsedRealtime() + "ms " + state;
        Log.i("NomadUnistroke", line);
        String old = recent(context);
        String[] lines = (old + "\n" + line).trim().split("\n");
        StringBuilder bounded = new StringBuilder();
        for (int i = Math.max(0, lines.length - 24); i < lines.length; i++) {
            if (bounded.length() > 0) bounded.append('\n');
            bounded.append(lines[i]);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("recent", bounded.toString()).apply();
    }
    static String recent(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("recent", "");
    }
}
