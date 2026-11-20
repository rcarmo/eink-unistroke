package io.github.tmatz.hackers_unistroke_keyboard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Setup uses public Android APIs only; firmware may hide their UI. */
public class SetupActivity extends Activity {
    private TextView status;
    private TextView message;
    private TextView diagnostics;
    private TextView crash;
    private TextView inkStats;
    private Button inkMode;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        int padding = dp(20);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(Color.WHITE);
        ScrollView scroll = new ScrollView(this);
        // E-ink: the scrollbar thumb is drawn grey; the screen still scrolls by touch.
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        scroll.addView(content);
        setContentView(scroll);

        TextView title = text(content, R.string.setup_title);
        title.setTextSize(25);
        text(content, R.string.setup_instructions);
        status = text(content, R.string.setup_checking);
        status.setTextIsSelectable(true);
        button(content, R.string.setup_enable, () -> openSettings(Settings.ACTION_INPUT_METHOD_SETTINGS));
        button(content, R.string.setup_choose, this::showPicker);
        button(content, R.string.setup_refresh, this::refreshStatus);
        text(content, R.string.setup_crash_label);
        crash = text(content, R.string.setup_crash_none);
        crash.setTextSize(13);
        crash.setTextIsSelectable(true);
        button(content, R.string.setup_crash_copy, this::copyCrash);
        button(content, R.string.setup_crash_clear, () -> { CrashReports.clear(this); refreshStatus(); });
        message = text(content, R.string.setup_firmware_notice);
        text(content, R.string.setup_test_label);
        EditText test = new EditText(this);
        test.setId(R.id.setup_test_input);
        test.setHint(R.string.setup_test_hint);
        test.setTextColor(Color.BLACK);
        test.setHintTextColor(Color.BLACK);
        test.setBackgroundResource(R.drawable.button);
        test.setPadding(dp(12), dp(12), dp(12), dp(12));
        test.setTextSize(20);
        test.setMinLines(3);
        test.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        content.addView(test, new LinearLayout.LayoutParams(-1, -2));
        text(content, R.string.setup_ink_label);
        inkMode = button(content, R.string.setup_ink_standard, this::toggleInkMode);
        inkMode.setId(R.id.setup_ink_mode);
        inkStats = text(content, R.string.setup_ink_none);
        inkStats.setId(R.id.setup_ink_stats);
        inkStats.setTextSize(14);
        inkStats.setTextIsSelectable(true);
        text(content, R.string.setup_adb_label);
        TextView adb = text(content, R.string.setup_checking);
        adb.setText(getString(R.string.setup_adb_commands, imeComponent().flattenToString()));
        adb.setTextIsSelectable(true);
        adb.setTextSize(14);
        button(content, R.string.setup_android_settings, () -> openSettings(Settings.ACTION_SETTINGS));
        text(content, R.string.setup_diagnostics_label);
        diagnostics = text(content, R.string.setup_checking);
        diagnostics.setTextSize(14);
        diagnostics.setTextIsSelectable(true);
        // Leave the test field unfocused until tapped, so setup controls stay visible.
        content.setFocusableInTouchMode(true);
        content.requestFocus();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshStatus();
        // Same process as the keyboard: show each test stroke's timing as it ends.
        InkGestureView.setStatsListener(stats -> runOnUiThread(this::refreshInk));
    }

    @Override
    public void onPause() {
        InkGestureView.setStatsListener(null);
        super.onPause();
    }

    private android.content.SharedPreferences layoutPrefs() {
        return getSharedPreferences(GestureInputMethod.LAYOUT_PREFS, MODE_PRIVATE);
    }

    private void toggleInkMode() {
        boolean direct = !layoutPrefs().getBoolean(GestureInputMethod.INK_DIRECT, false);
        layoutPrefs().edit().putBoolean(GestureInputMethod.INK_DIRECT, direct).apply();
        refreshInk();
    }

    private void refreshInk() {
        if (inkMode == null || inkStats == null) return;
        boolean direct = layoutPrefs().getBoolean(GestureInputMethod.INK_DIRECT, false);
        inkMode.setText(direct ? R.string.setup_ink_direct : R.string.setup_ink_standard);
        InkGestureView.Stats stats = InkGestureView.lastStats();
        if (stats == null) inkStats.setText(R.string.setup_ink_none);
        else inkStats.setText(getString(R.string.setup_ink_last, stats.summary()));
    }

    private ComponentName imeComponent() {
        return new ComponentName(this, GestureInputMethod.class);
    }

    private InputMethodManager inputManager() {
        return (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    }

    private void refreshStatus() {
        if (status == null) return;
        refreshInk();
        if (diagnostics != null) diagnostics.setText(ImeDiagnostics.recent(this));
        if (crash != null) {
            String report = CrashReports.last(this);
            if (report.isEmpty()) crash.setText(R.string.setup_crash_none); else crash.setText(report);
        }
        try {
            InputMethodManager manager = inputManager();
            if (manager == null) {
                status.setText(R.string.setup_no_manager);
                return;
            }
            ComponentName component = imeComponent();
            boolean registered = false;
            boolean enabled = false;
            for (InputMethodInfo info : manager.getInputMethodList()) {
                if (component.equals(info.getComponent())) registered = true;
            }
            for (InputMethodInfo info : manager.getEnabledInputMethodList()) {
                if (component.equals(info.getComponent())) enabled = true;
            }
            String defaultIme = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            boolean selected = defaultIme != null && component.equals(ComponentName.unflattenFromString(defaultIme));
            status.setText(getString(R.string.setup_status,
                    getString(registered ? R.string.setup_yes : R.string.setup_no),
                    getString(enabled ? R.string.setup_yes : R.string.setup_no),
                    getString(selected ? R.string.setup_yes : R.string.setup_no)));
        } catch (RuntimeException error) {
            status.setText(getString(R.string.setup_status_failed, error.getClass().getSimpleName()));
        }
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException | SecurityException error) {
            message.setText(R.string.setup_settings_unavailable);
        }
    }

    private void showPicker() {
        InputMethodManager manager = inputManager();
        if (manager == null) {
            message.setText(R.string.setup_no_manager);
            return;
        }
        try {
            manager.showInputMethodPicker();
            message.setText(R.string.setup_picker_notice);
        } catch (RuntimeException error) {
            message.setText(R.string.setup_picker_unavailable);
        }
    }

    private void copyCrash() {
        String report = CrashReports.last(this);
        if (report.isEmpty()) return;
        String diagnostics = ImeDiagnostics.recent(this);
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Nomad Unistroke error",
                report + "\nRecent lifecycle:\n" + diagnostics));
        message.setText(R.string.setup_crash_copied);
    }

    private TextView text(LinearLayout parent, int resource) {
        TextView view = new TextView(this);
        view.setText(resource);
        view.setTextColor(Color.BLACK);
        view.setTextSize(18);
        view.setPadding(0, dp(8), 0, dp(8));
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private Button button(LinearLayout parent, int resource, Runnable action) {
        Button button = new Button(this);
        button.setText(resource);
        button.setTextColor(Color.BLACK);
        // E-ink: outline only, no Material fill, ripple, tint or elevation shadow.
        button.setBackgroundResource(R.drawable.button);
        button.setBackgroundTintList(null);
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setAllCaps(false);
        button.setMinHeight(dp(52));
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8); // clear gap so neighbouring outlines do not read as a double line
        parent.addView(button, params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
