package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Application;

/** Installs the crash recorder before any IME or setup component starts. */
public class NomadApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashReports.install(this);
    }
}
