package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

/**
 * Last failure report for the setup screen. Contains exception types, framework
 * messages and stack frames only; editor text, strokes and URLs are never passed in.
 */
final class CrashReports {
    private static final String PREFS = "ime_crash_reports";
    private static final String KEY = "last";
    private static final int MAX_FRAMES = 40;
    private static final int MAX_MESSAGE = 120;
    private static final int MAX_REPORTS = 3;
    static final String SEPARATOR = "\n---- earlier ----\n";
    private static boolean installed;

    private CrashReports() {}

    static synchronized void install(Context context) {
        if (installed) return;
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try { store(app, "uncaught on " + thread.getName(), error, true); } catch (Throwable ignored) {}
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Record a contained failure. Rethrows fatal VM errors other than stack overflow. */
    static void caught(Context context, String where, Throwable error) {
        if (error instanceof VirtualMachineError && !(error instanceof StackOverflowError)) {
            throw (VirtualMachineError) error;
        }
        try {
            store(context, "contained in " + where, error, false);
            ImeDiagnostics.record(context, "failure contained in " + where + "; " + error.getClass().getSimpleName());
        } catch (Throwable ignored) {
            // Diagnostics must never become a second failure.
        }
    }

    /** Up to MAX_REPORTS recent reports, newest first. */
    static String last(Context context) {
        return prefs(context).getString(KEY, "");
    }

    static void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
    }

    static String format(String where, Throwable error) {
        StringBuilder out = new StringBuilder();
        out.append("Nomad Unistroke ").append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
                .append("Android ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT).append('\n')
                .append("Device ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                .append("Uptime ").append(SystemClock.elapsedRealtime()).append("ms; ").append(where).append('\n');
        int frames = 0;
        Throwable current = error;
        for (int depth = 0; current != null && depth < 6; depth++, current = current.getCause()) {
            out.append(depth == 0 ? "" : "Caused by: ").append(current.getClass().getName());
            String message = current.getMessage();
            if (message != null && !message.isEmpty()) {
                message = message.replace('\n', ' ');
                if (message.length() > MAX_MESSAGE) message = message.substring(0, MAX_MESSAGE) + "…";
                out.append(": ").append(message);
            }
            out.append('\n');
            for (StackTraceElement frame : current.getStackTrace()) {
                if (frames++ >= MAX_FRAMES) break;
                out.append("  at ").append(frame.getClassName()).append('.').append(frame.getMethodName())
                        .append(':').append(frame.getLineNumber()).append('\n');
            }
            if (current.getCause() == current) break;
        }
        return out.toString();
    }

    private static void store(Context context, String where, Throwable error, boolean synchronous) {
        // Keep a few reports: a first failure often causes later ones (newest first).
        String[] previous = last(context).isEmpty() ? new String[0] : last(context).split(java.util.regex.Pattern.quote(SEPARATOR));
        StringBuilder reports = new StringBuilder(format(where, error));
        for (int i = 0; i < previous.length && i < MAX_REPORTS - 1; i++) reports.append(SEPARATOR).append(previous[i]);
        SharedPreferences.Editor editor = prefs(context).edit().putString(KEY, reports.toString());
        if (synchronous) editor.commit(); else editor.apply();
        Log.e("NomadUnistroke", where, error);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
