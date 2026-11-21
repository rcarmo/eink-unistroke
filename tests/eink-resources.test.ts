// Static e-ink guard: keyboard and setup resources use only pure black, pure white or
// transparency, outline-only key states, no animation resources and no colour emoji.
import { describe, expect, test } from "bun:test";
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join } from "node:path";

const res = join(import.meta.dir, "..", "app", "src", "main", "res");
const files = (dir: string): string[] =>
  readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    return statSync(path).isDirectory() ? files(path) : [path];
  });
const xml = files(res).filter((f) => f.endsWith(".xml") && !/mipmap|nomad_icon|ic_launcher/.test(f));
const read = (f: string) => readFileSync(f, "utf8").replace(/<!--[\s\S]*?-->/g, "");

const allowed = new Set(["000", "fff", "000000", "ffffff", "ff000000", "ffffffff", "00000000", "00ffffff"]);

describe("e-ink resources", () => {
  test("only black, white or transparent colour literals", () => {
    const bad: string[] = [];
    for (const f of xml) {
      for (const m of read(f).matchAll(/#([0-9a-fA-F]{3,8})\b/g)) {
        if (!allowed.has(m[1].toLowerCase())) bad.push(`${f.slice(res.length + 1)}: #${m[1]}`);
      }
    }
    expect(bad).toEqual([]);
  });

  test("key states are outlines on white, never filled", () => {
    for (const name of ["button", "button_active", "button_locked", "keyboard_frame"]) {
      const body = read(join(res, "drawable", `${name}.xml`));
      expect(body).toContain("<stroke");
      for (const m of body.matchAll(/<solid android:color="([^"]+)"/g)) expect(m[1].toUpperCase()).toBe("#FFFFFFFF");
      expect(body).not.toMatch(/gradient|ripple|android:alpha/);
    }
    // Rounded corners on every outline.
    for (const name of ["button", "button_active", "button_locked", "keyboard_frame"]) {
      expect(read(join(res, "drawable", `${name}.xml`))).toMatch(/<corners android:radius="\d+dp"/);
    }
    // Cells inside groups draw no box of their own; groups share 1dp dividers.
    expect(read(join(res, "drawable", "key.xml"))).not.toContain("<stroke");
    const im = read(join(res, "layout", "input_method.xml"));
    const kb = read(join(res, "layout", "keyboard.xml"));
    // One rounded outline (the frame); the inside is a shared 1dp grid.
    expect(im.match(/android:background="@drawable\/keyboard_frame"/g)?.length).toBe(1);
    expect(im.match(/android:showDividers="middle"/g)?.length).toBe(5);
    expect(kb.match(/android:showDividers="middle"/g)?.length).toBe(4);
    expect(read(join(res, "drawable", "paper.xml"))).not.toContain("<stroke");
    for (const layout of [im, kb]) {
      for (const button of layout.match(/<Button[\s\S]*?\/>/g) ?? []) expect(button).toContain('android:background="@drawable/key"');
    }
    // Active = thicker outline, locked = double outline.
    expect(read(join(res, "drawable", "button_active.xml"))).toContain('android:width="3dp"');
    expect(read(join(res, "drawable", "button_locked.xml")).match(/<stroke/g)?.length).toBe(2);
  });

  test("no animations, ripples, Material button style or emoji glyphs", () => {
    expect(files(res).some((f) => /[\\/](anim|animator)[\\/]/.test(f))).toBe(false);
    for (const f of xml) {
      const body = read(f);
      expect(body).not.toContain("buttonStyleSmall");
      expect(body).not.toMatch(/ripple|selectableItemBackground/);
      expect(body).not.toMatch(/\uFE0F|[\u{1F300}-\u{1FAFF}]|[\u2B05-\u2B07]/u);
    }
    for (const styles of ["values/styles.xml", "values-v29/styles.xml"]) {
      const body = read(join(res, styles));
      expect(body).toContain('<item name="android:windowAnimationStyle">@null</item>');
      expect(body).toContain('<item name="android:stateListAnimator">@null</item>');
    }
  });

  test("ink is black and does not fade", () => {
    const layout = read(join(res, "layout", "input_method.xml"));
    expect(layout).not.toMatch(/fadeEnabled="true"/);
    for (const m of layout.matchAll(/android:(gestureColor|uncertainGestureColor|textColor)="([^"]+)"/g)) {
      expect(["#FF000000", "#000000", "@color/gesture_color", "@color/text_color"]).toContain(m[2]);
    }
  });

  test("floating keys are 80% of v8 and the width 64% of v8", () => {
    const dimen = (file: string, name: string) =>
      Number(read(join(res, file)).match(new RegExp(`name="${name}">([\\d.]+)dip<`))?.[1]);
    const v8: Record<string, [string, string, number][]> = {
      "values/dimens.xml": [["floating_max_width", "", 400], ["compact_button_width", "", 44], ["compact_button_height", "", 38], ["compact_handle_height", "", 28]],
      "values-sw600dp/dimens.xml": [["floating_max_width", "", 460], ["compact_button_width", "", 48], ["compact_button_height", "", 42]],
    };
    for (const [file, entries] of Object.entries(v8)) {
      // Rui later asked for floating to be another 20% narrower (width only).
      for (const [name, , old] of entries) {
        const scale = name === "floating_max_width" ? 0.8 * 0.8 : 0.8;
        expect(Math.abs(dimen(file, name) - old * scale)).toBeLessThanOrEqual(0.5);
      }
    }
  });

  test("ABC reminder and e-ink ink hold are wired", () => {
    const im = read(join(res, "layout", "input_method.xml"));
    expect(im).toContain('android:id="@+id/button_reminder"');
    expect(im).toContain("AlphabetReminderView");
    const java = join(import.meta.dir, "..", "app", "src", "main", "java", "io", "github", "tmatz", "hackers_unistroke_keyboard");
    const ink = readFileSync(join(java, "InkGestureView.java"), "utf8");
    expect(ink).toMatch(/INK_HOLD_MS = \d+/);
    expect(ink).toContain("postDelayed(releaseHeld, INK_HOLD_MS)");
    const reminder = readFileSync(join(java, "AlphabetReminderView.java"), "utf8");
    expect(reminder).toContain("R.raw.gestures_alphabet");
    expect(reminder).toContain("R.raw.gestures_special");
    expect(reminder).not.toMatch(/Style\.FILL\b/);
  });
});
