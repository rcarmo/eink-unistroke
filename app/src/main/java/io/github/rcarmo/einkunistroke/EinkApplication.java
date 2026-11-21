package io.github.rcarmo.einkunistroke;

import android.app.Application;

/** Installs the crash recorder before any IME or setup component starts. */
public class EinkApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        CrashReports.install(this);
    }
}
