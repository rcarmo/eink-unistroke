package io.github.rcarmo.einkunistroke;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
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
    private LinearLayout crashSection;
    private LinearLayout details;
    private Button detailsToggle;
    private TextView inkStats;
    private Button inkMode;

    /**
     * One short column: status, then three steps (set up, try, pen ink). Errors appear
     * only when there is one; everything for troubleshooting is folded under Diagnostics.
     */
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
        // Some firmware has opened setup at part of the screen height (Nomad, first open).
        getWindow().setLayout(-1, -1);
        recordWindowSize(scroll);

        TextView title = text(content, R.string.setup_title);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        status = text(content, R.string.setup_checking);
        status.setId(R.id.setup_status);
        status.setTextIsSelectable(true);
        message = text(content, R.string.setup_checking);
        message.setId(R.id.setup_message);
        message.setVisibility(View.GONE);

        // Shown only when the keyboard recorded an error.
        crashSection = section(content);
        crashSection.setId(R.id.setup_crash_section);
        heading(crashSection, R.string.setup_crash_label);
        crash = small(crashSection, R.string.setup_crash_none);
        LinearLayout crashButtons = row(crashSection);
        button(crashButtons, R.string.setup_crash_copy, this::copyCrash);
        button(crashButtons, R.string.setup_crash_clear, () -> { CrashReports.clear(this); refreshStatus(); });

        heading(content, R.string.setup_step_setup);
        LinearLayout setupButtons = row(content);
        button(setupButtons, R.string.setup_enable, () -> openSettings(Settings.ACTION_INPUT_METHOD_SETTINGS));
        button(setupButtons, R.string.setup_choose, this::showPicker);
        small(content, R.string.setup_instructions);

        heading(content, R.string.setup_test_label);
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

        heading(content, R.string.setup_ink_heading);
        inkMode = button(content, R.string.setup_ink_unavailable, this::toggleInkMode);
        inkMode.setId(R.id.setup_ink_mode);
        small(content, R.string.setup_ink_label);

        detailsToggle = button(content, R.string.setup_details_show, this::toggleDetails);
        detailsToggle.setId(R.id.setup_details_toggle);
        ((LinearLayout.LayoutParams) detailsToggle.getLayoutParams()).topMargin = dp(16);
        details = section(content);
        details.setId(R.id.setup_details);
        details.setVisibility(View.GONE);
        heading(details, R.string.setup_ink_timing);
        inkStats = small(details, R.string.setup_ink_none);
        inkStats.setId(R.id.setup_ink_stats);
        heading(details, R.string.setup_diagnostics_label);
        diagnostics = small(details, R.string.setup_checking);
        heading(details, R.string.setup_adb_label);
        TextView adb = small(details, R.string.setup_checking);
        adb.setId(R.id.setup_adb);
        adb.setText(getString(R.string.setup_adb_commands, imeComponent().flattenToShortString()));
        LinearLayout detailButtons = row(details);
        button(detailButtons, R.string.setup_refresh, this::refreshStatus);
        button(detailButtons, R.string.setup_android_settings, () -> openSettings(Settings.ACTION_SETTINGS));
        // GPL-3.0 "appropriate legal notices" and the Hanvon Ink SDK (Apache-2.0) notice.
        TextView about = small(content, R.string.setup_about);
        about.setId(R.id.setup_about);
        about.setText(getString(R.string.setup_about, BuildConfig.VERSION_NAME));
        ((LinearLayout.LayoutParams) about.getLayoutParams()).topMargin = dp(24);
        // Leave the test field unfocused until tapped, so setup controls stay visible.
        content.setFocusableInTouchMode(true);
        content.requestFocus();
    }

    private String lastWindowSize;
    private boolean refreshedOnFocus;

    /** Record window vs display size in the lifecycle log (sizes only), when it changes. */
    private void recordWindowSize(View view) {
        view.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            try {
                View decor = getWindow().getDecorView();
                android.util.DisplayMetrics display = getResources().getDisplayMetrics();
                int ime = 0;
                if (android.os.Build.VERSION.SDK_INT >= 30 && decor.getRootWindowInsets() != null) {
                    ime = decor.getRootWindowInsets().getInsets(android.view.WindowInsets.Type.ime()).bottom;
                }
                String size = "setup window " + decor.getWidth() + "x" + decor.getHeight()
                        + ", content " + view.getWidth() + "x" + view.getHeight()
                        + ", display " + display.widthPixels + "x" + display.heightPixels
                        + ", keyboard inset " + ime;
                if (!size.equals(lastWindowSize)) {
                    lastWindowSize = size;
                    ImeDiagnostics.record(this, size);
                }
            } catch (Throwable ignored) { }
        });
    }

    /** E-ink: redraw the whole window once it is shown, in case the first refresh was partial. */
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !refreshedOnFocus) {
            refreshedOnFocus = true;
            View decor = getWindow().getDecorView();
            decor.requestLayout();
            decor.invalidate();
        }
    }

    private void toggleDetails() {
        boolean show = details.getVisibility() != View.VISIBLE;
        details.setVisibility(show ? View.VISIBLE : View.GONE);
        detailsToggle.setText(show ? R.string.setup_details_hide : R.string.setup_details_show);
        if (show) refreshStatus();
    }

    private void showMessage(int resource) {
        message.setText(resource);
        message.setVisibility(View.VISIBLE);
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
        if (FirmwareInk.detect(this) == null) { refreshInk(); return; }
        boolean on = !layoutPrefs().getBoolean(FirmwareInk.PREF, false);
        layoutPrefs().edit().putBoolean(FirmwareInk.PREF, on).apply();
        refreshInk();
    }

    private void refreshInk() {
        if (inkMode == null || inkStats == null) return;
        FirmwareInk firmware = FirmwareInk.detect(this);
        boolean on = layoutPrefs().getBoolean(FirmwareInk.PREF, false);
        inkMode.setEnabled(firmware != null);
        if (firmware == null) inkMode.setText(R.string.setup_ink_unavailable);
        else inkMode.setText(getString(on ? R.string.setup_ink_on : R.string.setup_ink_off, firmware.name()));
        InkGestureView.Stats stats = InkGestureView.lastStats();
        String text = stats == null ? getString(R.string.setup_ink_none) : getString(R.string.setup_ink_last, stats.summary());
        text += "\n" + (firmware != null ? firmware.status() : FirmwareInk.probeNote);
        inkStats.setText(text);
    }

    private String lastDefaultIme;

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
            crash.setText(report.isEmpty() ? getString(R.string.setup_crash_none) : report);
            crashSection.setVisibility(report.isEmpty() ? View.GONE : View.VISIBLE);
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
            // Which keyboard Android has selected (an input-method ID, not user data), so a
            // report shows what replaced this one when it does not stay selected.
            if (defaultIme != null && !defaultIme.equals(lastDefaultIme)) {
                lastDefaultIme = defaultIme;
                ImeDiagnostics.record(this, "setup: selected keyboard " + defaultIme + ", this one enabled=" + enabled);
            }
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
            showMessage(R.string.setup_settings_unavailable);
        }
    }

    private void showPicker() {
        InputMethodManager manager = inputManager();
        if (manager == null) {
            showMessage(R.string.setup_no_manager);
            return;
        }
        try {
            manager.showInputMethodPicker();
            showMessage(R.string.setup_picker_notice);
        } catch (RuntimeException error) {
            showMessage(R.string.setup_picker_unavailable);
        }
    }

    private void copyCrash() {
        String report = CrashReports.last(this);
        if (report.isEmpty()) return;
        String diagnostics = ImeDiagnostics.recent(this);
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("E-ink Unistroke error",
                report + "\nRecent lifecycle:\n" + diagnostics));
        showMessage(R.string.setup_crash_copied);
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

    private TextView heading(LinearLayout parent, int resource) {
        TextView view = text(parent, resource);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(20), 0, dp(4));
        return view;
    }

    private TextView small(LinearLayout parent, int resource) {
        TextView view = text(parent, resource);
        view.setTextSize(14);
        view.setPadding(0, dp(4), 0, dp(4));
        view.setTextIsSelectable(true);
        return view;
    }

    private LinearLayout section(LinearLayout parent) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        parent.addView(section, new LinearLayout.LayoutParams(-1, -2));
        return section;
    }

    /** Buttons side by side, equal width. */
    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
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
        boolean inRow = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams params = inRow
                ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8); // clear gap so neighbouring outlines do not read as a double line
        if (inRow && parent.getChildCount() > 0) params.leftMargin = dp(8);
        parent.addView(button, params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
