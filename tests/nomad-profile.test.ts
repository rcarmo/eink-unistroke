import { test, expect } from 'bun:test';
import { readFileSync } from 'node:fs';
const read = (path: string) => readFileSync(new URL('../' + path, import.meta.url), 'utf8');

test('system-bindable IME with no requested permissions', () => {
  const manifest = read('app/src/main/AndroidManifest.xml');
  expect(manifest).toContain('android:exported="true"');
  expect(manifest).toContain('android.permission.BIND_INPUT_METHOD');
  expect(manifest).not.toContain('<uses-permission');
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
  expect((source.match(/super\.onGestureEnded\(overlay, e\);\s*overlay\.clear\(false\);/g) || []).length).toBe(2);
  expect(source).not.toContain('        setupNotification();');
  expect(source).not.toContain('vibrator.vibrate(');
});
test('separate package and preserved upstream gesture libraries', () => {
  expect(read('app/build.gradle.kts')).toContain('io.github.tmatz.hackers_unistroke_keyboard.nomad');
  for (const name of ['alphabet', 'number', 'special', 'control']) {
    expect(readFileSync(new URL('../app/src/main/res/raw/gestures_' + name, import.meta.url)).length).toBeGreaterThan(100);
  }
});
