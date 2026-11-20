package io.github.tmatz.hackers_unistroke_keyboard;

import android.content.Context;
import android.gesture.Gesture;
import android.gesture.GestureLibraries;
import android.gesture.GestureLibrary;
import android.gesture.GestureStroke;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reminder strip: draws one of the recogniser's own templates for each letter, digit
 * and control stroke, so it always matches what is recognised. For each character it
 * picks the most typical variant (the medoid after normalising position, scale and
 * point count). Black outlines only: the label in its own strip, the stroke below it
 * and an open circle where the stroke starts. No grid lines.
 */
public class AlphabetReminderView extends View {
    static final class Glyph {
        final String label;
        final List<float[]> strokes;
        Glyph(String label, List<float[]> strokes) { this.label = label; this.strokes = strokes; }
    }

    static final int LETTERS = 1;
    static final int SYMBOLS = 2;
    private final List<Glyph> letters = new ArrayList<>();
    private final List<Glyph> symbols = new ArrayList<>();
    private List<Glyph> glyphs = letters;
    private int page = LETTERS;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF bounds = new RectF();
    private final float density;
    private boolean loaded;

    public AlphabetReminderView(Context context) { this(context, null); }

    public AlphabetReminderView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        ink.setColor(Color.BLACK);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        text.setColor(Color.BLACK);
        text.setTextAlign(Paint.Align.LEFT);
        setContentDescription(context.getString(R.string.reminder_description));
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        add(letters, R.raw.gestures_alphabet, null);
        add(letters, R.raw.gestures_number, null);
        add(letters, R.raw.gestures_control, new String[][] {
                {"space", "spc"}, {"del", "BS"}, {"shift_left", "shift"}, {"ctrl_left", "ctrl"},
                {"dpad_left", "←"}, {"dpad_right", "→"}, {"dpad_up", "↑"}, {"dpad_down", "↓"}});
        // Special-character mode (entered by tapping the writing area) recognises only these.
        add(symbols, R.raw.gestures_special, new String[][] {
                {"@", "@"}, {"#", "#"}, {"$", "$"}, {"%", "%"}, {"&", "&"}, {"star", "*"},
                {"plus", "+"}, {"minus", "-"}, {"equals", "="}, {"_", "_"}, {"slash", "/"},
                {"backslash", "\\"}, {"|", "|"}, {"~", "~"}, {"^", "^"}, {"grave", "`"},
                {"'", "'"}, {"\"", "\""}, {"!", "!"}, {"?", "?"}, {":", ":"}, {"semicolon", ";"},
                {"comma", ","}, {"(", "("}, {")", ")"}, {"left_bracket", "["}, {"right_bracket", "]"},
                {"{", "{"}, {"}", "}"}, {"<", "<"}, {">", ">"}, {"tab", "tab"}, {"escape", "esc"},
                {"del", "BS"}, {"move_home", "home"}, {"move_end", "end"}});
    }

    /** LETTERS (a–z, 0–9, controls) or SYMBOLS (special-character mode). */
    void setPage(int page) {
        load();
        int next = page == SYMBOLS ? SYMBOLS : LETTERS;
        if (next == this.page) return;
        this.page = next;
        glyphs = next == SYMBOLS ? symbols : letters;
        invalidate(); // same size on both pages: no relayout
    }

    int page() { return page; }

    private void add(List<Glyph> glyphs, int raw, String[][] labels) {
        GestureLibrary library = GestureLibraries.fromRawResource(getContext(), raw);
        if (!library.load()) return;
        List<String> names = new ArrayList<>(library.getGestureEntries());
        if (labels == null) Collections.sort(names);
        else {
            names.clear();
            for (String[] pair : labels) names.add(pair[0]);
        }
        for (String name : names) {
            ArrayList<Gesture> variants = library.getGestures(name);
            if (variants == null || variants.isEmpty()) continue;
            List<float[]> strokes = new ArrayList<>();
            for (GestureStroke stroke : variants.get(typical(variants)).getStrokes()) strokes.add(stroke.points);
            String label = name;
            if (labels != null) for (String[] pair : labels) if (pair[0].equals(name)) label = pair[1];
            glyphs.add(new Glyph(label, strokes));
        }
    }

    /** Index of the variant with the least total distance to the others. */
    static int typical(List<Gesture> variants) {
        int n = variants.size();
        if (n <= 2) return 0;
        float[][] shapes = new float[n][];
        for (int i = 0; i < n; i++) shapes[i] = normalised(variants.get(i));
        int best = 0;
        double bestCost = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double cost = 0;
            for (int j = 0; j < n; j++) {
                if (i == j) continue;
                for (int k = 0; k < shapes[i].length; k++) {
                    double d = shapes[i][k] - shapes[j][k];
                    cost += d * d;
                }
            }
            if (cost < bestCost) { bestCost = cost; best = i; }
        }
        return best;
    }

    /** First stroke resampled to 32 points in a unit box (direction kept). */
    static float[] normalised(Gesture gesture) {
        final int samples = 32;
        float[] out = new float[samples * 2];
        if (gesture.getStrokesCount() == 0) return out;
        float[] p = gesture.getStrokes().get(0).points;
        int count = p.length / 2;
        if (count == 0) return out;
        float[] cumulative = new float[count];
        for (int i = 1; i < count; i++) {
            cumulative[i] = cumulative[i - 1] + (float) Math.hypot(p[2 * i] - p[2 * i - 2], p[2 * i + 1] - p[2 * i - 1]);
        }
        float total = cumulative[count - 1];
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            minX = Math.min(minX, p[2 * i]); maxX = Math.max(maxX, p[2 * i]);
            minY = Math.min(minY, p[2 * i + 1]); maxY = Math.max(maxY, p[2 * i + 1]);
        }
        float scale = Math.max(1e-3f, Math.max(maxX - minX, maxY - minY));
        int seg = 0;
        for (int s = 0; s < samples; s++) {
            float target = total * s / (samples - 1);
            while (seg < count - 2 && cumulative[seg + 1] < target) seg++;
            int next = Math.min(count - 1, seg + 1);
            float span = cumulative[next] - cumulative[seg];
            float t = span <= 0 ? 0 : (target - cumulative[seg]) / span;
            float x = p[2 * seg] + (p[2 * next] - p[2 * seg]) * t;
            float y = p[2 * seg + 1] + (p[2 * next + 1] - p[2 * seg + 1]) * t;
            out[2 * s] = (x - minX) / scale;
            out[2 * s + 1] = (y - minY) / scale;
        }
        return out;
    }

    int glyphCount() { load(); return glyphs.size(); }

    String label(int i) { load(); return glyphs.get(i).label; }

    /** Both pages share one grid size, so switching never moves the writing areas. */
    private int cellCount() { load(); return Math.max(letters.size(), symbols.size()); }

    private int columns(int width) {
        int min = Math.round(40 * density);
        return Math.max(1, Math.min(cellCount(), width / Math.max(1, min)));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int cols = columns(width - getPaddingLeft() - getPaddingRight());
        int rows = (cellCount() + cols - 1) / cols;
        float cell = (width - getPaddingLeft() - getPaddingRight()) / (float) cols;
        int height = Math.round(rows * cell * 1.05f) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, resolveSize(height, heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        load();
        int innerW = getWidth() - getPaddingLeft() - getPaddingRight();
        int cols = columns(innerW);
        int rows = (cellCount() + cols - 1) / cols;
        float cw = innerW / (float) cols;
        float ch = (getHeight() - getPaddingTop() - getPaddingBottom()) / (float) Math.max(1, rows);
        text.setTextSize(Math.max(9 * density, Math.min(11 * density, ch * 0.24f)));
        ink.setStrokeWidth(Math.max(1.5f * density, cw / 24f));
        float radius = Math.max(2.5f * density, cw / 11f);
        float labelStrip = text.getTextSize() + 2 * density;
        for (int i = 0; i < glyphs.size(); i++) {
            Glyph glyph = glyphs.get(i);
            float left = getPaddingLeft() + (i % cols) * cw;
            float top = getPaddingTop() + (i / cols) * ch;
            canvas.drawText(glyph.label, left + 3 * density, top + text.getTextSize(), text);
            // Stroke box: below the label strip, inset so start circles stay inside.
            float pad = radius + 2 * density;
            float boxLeft = left + pad, boxTop = top + labelStrip + radius;
            float boxW = cw - 2 * pad, boxH = ch - labelStrip - radius - pad;
            if (boxW <= 0 || boxH <= 0) continue;
            bounds.setEmpty();
            boolean first = true;
            for (float[] points : glyph.strokes) {
                for (int p = 0; p + 1 < points.length; p += 2) {
                    if (first) { bounds.set(points[p], points[p + 1], points[p], points[p + 1]); first = false; }
                    else bounds.union(points[p], points[p + 1]);
                }
            }
            if (first) continue;
            float scale = Math.min(boxW / Math.max(1f, bounds.width()), boxH / Math.max(1f, bounds.height()));
            float ox = boxLeft + (boxW - bounds.width() * scale) / 2f;
            float oy = boxTop + (boxH - bounds.height() * scale) / 2f;
            for (float[] points : glyph.strokes) {
                if (points.length < 2) continue;
                path.reset();
                float sx = ox + (points[0] - bounds.left) * scale, sy = oy + (points[1] - bounds.top) * scale;
                path.moveTo(sx, sy);
                for (int p = 2; p + 1 < points.length; p += 2) {
                    path.lineTo(ox + (points[p] - bounds.left) * scale, oy + (points[p + 1] - bounds.top) * scale);
                }
                canvas.drawPath(path, ink);
                canvas.drawCircle(sx, sy, radius, ink); // open circle marks where to start
            }
        }
    }
}
