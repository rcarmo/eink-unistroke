import { test, expect } from 'bun:test';
import { readFileSync } from 'node:fs';
const read = (path: string) => readFileSync(new URL('../' + path, import.meta.url), 'utf8');

test('system-bindable IME with no requested permissions', () => {
  const manifest = read('app/src/main/AndroidManifest.xml');
  expect(manifest).toContain('android:exported="true"');
  expect(manifest).toContain('android.permission.BIND_INPUT_METHOD');
  expect(manifest).not.toContain('<uses-permission');
});
test('setup is launchable and is linked from keyboard settings', () => {
  const manifest = read('app/src/main/AndroidManifest.xml');
  expect(manifest).toMatch(/<activity[\s\S]*?android:name="\.SetupActivity"[\s\S]*?android:exported="true"/);
  expect(manifest).toContain('android.intent.action.MAIN');
  expect(manifest).toContain('android.intent.category.LAUNCHER');
  expect(read('app/src/main/res/xml/method.xml')).toContain('io.github.tmatz.hackers_unistroke_keyboard.SetupActivity');
});
test('setup provides diagnostics, editable test field and firmware error handling', () => {
  const source = read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/SetupActivity.java');
  for (const api of ['Settings.ACTION_INPUT_METHOD_SETTINGS', 'showInputMethodPicker()', 'getInputMethodList()', 'getEnabledInputMethodList()', 'Settings.Secure.DEFAULT_INPUT_METHOD', 'new EditText(this)', 'ActivityNotFoundException | SecurityException']) {
    expect(source).toContain(api);
  }
  expect(source).toMatch(/onResume\(\)[\s\S]*?refreshStatus\(\);/);
  expect(source).not.toMatch(/Settings\.(Secure|System)\.put|WRITE_SECURE_SETTINGS/);
  expect(read('app/build.gradle.kts')).toContain('versionCode = 16');
});
test('high contrast monochrome writing areas and enlarged targets', () => {
  const layout = read('app/src/main/res/layout/input_method.xml');
  expect(layout).not.toMatch(/#222222|#000000"\s*>/);
  expect((layout.match(/android:gestureColor="#FF000000"/g) || []).length).toBe(2);
  expect((layout.match(/android:fadeEnabled="false"/g) || []).length).toBe(2);
  expect(read('app/src/main/res/values/dimens.xml')).toContain('48dip');
  expect(read('app/src/main/res/values/colors.xml')).toContain('#FF000000');
});
test('stroke recognition precedes immediate clear in both panels', () => {
  const source = read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/GestureInputMethod.java');
  expect((source.match(/recognise\(overlay\);\s*overlay\.clear\(false\);/g) || []).length).toBe(2);
  expect(source).not.toContain('        setupNotification();');
  expect(source).not.toContain('vibrator.vibrate(');
});
test('IME theme opts out of automatic darkening', () => {
  expect(read('app/src/main/res/values-v29/styles.xml')).toContain('<item name="android:forceDarkAllowed">false</item>');
  expect(read('app/src/main/AndroidManifest.xml')).toContain('android:theme="@style/NomadSetupTheme"');
  expect(read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/GestureInputMethod.java')).toContain('mainView.setForceDarkAllowed(false)');
});
test('instrumentation is opt-in and restores the original keyboard', () => {
  const source = read('app/src/androidTest/java/io/github/tmatz/hackers_unistroke_keyboard/BoundImeTest.java');
  expect(source).toContain('allowImeChange');
  expect(source).toContain('finally {');
  expect(source).toContain('shell("ime set "+original)');
  expect(read('app/src/debug/AndroidManifest.xml')).toContain('android:exported="false"');
  expect(read('Makefile')).toContain('ALLOW_IME_TEST');
});
test('separate package and preserved upstream gesture libraries', () => {
  expect(read('app/build.gradle.kts')).toContain('io.github.tmatz.hackers_unistroke_keyboard.nomad');
  for (const name of ['alphabet', 'number', 'special', 'control']) {
    expect(readFileSync(new URL('../app/src/main/res/raw/gestures_' + name, import.meta.url)).length).toBeGreaterThan(100);
  }
});
test('failures are contained and reported in setup without editor contents', () => {
  const manifest = read('app/src/main/AndroidManifest.xml');
  const ime = read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/GestureInputMethod.java');
  const setup = read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/SetupActivity.java');
  const reports = read('app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/CrashReports.java');
  expect(manifest).toContain('android:name=".NomadApplication"');
  expect(ime).toContain('CrashReports.install(this)');
  expect(ime).toContain('return failureView();');
  expect(setup).toContain('CrashReports.last(this)');
  expect(reports).toContain('MAX_FRAMES');
  expect(reports).not.toContain('getTextBeforeCursor');
});
test('every input layout variant uses the monochrome InkGestureView', () => {
  const { readdirSync, existsSync } = require('node:fs');
  const res = new URL('../app/src/main/res/', import.meta.url);
  const variants = readdirSync(res).filter((d: string) => d.startsWith('layout'))
    .filter((d: string) => existsSync(new URL(d + '/input_method.xml', res)));
  expect(variants.length).toBeGreaterThan(0);
  for (const d of variants) {
    const xml = readFileSync(new URL(d + '/input_method.xml', res), 'utf8');
    expect(xml).not.toContain('<android.gesture.GestureOverlayView');
    expect((xml.match(/<io\.github\.tmatz\.hackers_unistroke_keyboard\.InkGestureView/g) || []).length).toBe(2);
    expect(xml).not.toContain('#000000"');
  }
});

test('vendor pen ink is opt-in, released on every exit and attributed', () => {
  const base = 'app/src/main/java/io/github/tmatz/hackers_unistroke_keyboard/';
  const ime = read(base + 'GestureInputMethod.java');
  const setup = read(base + 'SetupActivity.java');
  expect(ime).toContain('getBoolean(FirmwareInk.PREF, false)');
  expect(setup).toContain('getBoolean(FirmwareInk.PREF, false)');
  // cancelGestures runs on finish, hide, unbind, destroy, configuration and contained failures.
  expect(ime).toMatch(/public void cancelGestures\(\) \{[\s\S]*?penInk\.release\(\)/);
  const hanvon = read(base + 'HanvonFirmwareInk.java');
  expect(hanvon).toContain('Licensed under the Apache License');
  expect(read('third_party/hanvon-ink-sdk/LICENSE')).toContain('Apache License');
  expect(read('third_party/hanvon-ink-sdk/NOTICE')).toContain('Hanvon Ink SDK');
  const supernote = read(base + 'SupernoteFirmwareInk.java');
  expect(supernote).toContain('if (!isSupernote()) return null;');
  expect(supernote).toContain('TOKEN.equals(descriptor)');
  expect(read('app/src/main/AndroidManifest.xml')).not.toContain('uses-permission');
});
