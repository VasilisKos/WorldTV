package app.worldtv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

import java.util.ArrayList;
import java.util.List;

/**
 * The lines that say what the remote's keys do. Each key is drawn as a small keycap, so it can't be mistaken
 * for part of its description. Texts are written as "OK  open   ·   BACK  close" or "OK  ·  open".
 */
final class KeyHints {
    private static final int CAP = 0x2EFFFFFF, KEY = Palette.TEXT; // the key's name is as bright as a title

    private KeyHints() {
    }

    /** Each text on a line of its own. */
    static CharSequence lines(String... texts) {
        return build("\n", "  ", false, texts);
    }

    /** All in one row, wrapping between the keys where needed. */
    static CharSequence row(String... texts) {
        return build("  ", "  ", true, texts);
    }

    /** Every key on a line of its own, never broken inside: for a narrow card (the globe's). */
    static CharSequence stacked(String... texts) {
        return build("\n", "\n", true, texts);
    }

    /** @param betweenItems what goes between the keys of one text; @param whole keeps each description and remark on one line */
    private static CharSequence build(String between, String betweenItems, boolean whole, String... texts) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        for (String text : texts) {
            if (text == null || text.isEmpty()) continue;
            if (b.length() > 0) b.append(between);
            boolean first = true;
            for (String[] item : parse(text)) {
                if (!first) b.append(betweenItems);
                first = false;
                if (item[0] != null) {
                    int at = b.length();
                    b.append(item[0]);
                    b.setSpan(new Keycap(), at, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    b.append("  "); // the description stays with its key
                }
                b.append(whole ? item[1].replace(' ', '\u00A0') : item[1]);
            }
        }
        return b;
    }

    /** The {key, description} pairs in a text; the key is null for a plain remark. */
    static List<String[]> parse(String text) {
        List<String[]> out = new ArrayList<>();
        String[] parts = text.trim().split("\\s+·\\s+|\\s{3,}");
        for (int i = 0; i < parts.length; i++) {
            int gap = parts[i].indexOf("  ");
            if (gap > 0) out.add(new String[]{parts[i].substring(0, gap), parts[i].substring(gap).trim()});
            else if (i + 1 < parts.length && !parts[i + 1].contains("  ")) out.add(new String[]{parts[i], parts[++i]});
            else out.add(new String[]{null, parts[i]});
        }
        return out;
    }

    /**
     * A key's name drawn as a keycap. It keeps no settings of its own (box is scratch for each draw), so any two look
     * alike: equal, so a hint built again is seen as the same text (UiWrites) and not drawn anew.
     */
    static final class Keycap extends ReplacementSpan {
        private static final Rect GLYPH = new Rect();
        /** Filled in by each draw rather than made anew: keycaps are only drawn on the UI thread, as GLYPH is used. */
        private static final Paint.FontMetrics METRICS = new Paint.FontMetrics();
        private final RectF box = new RectF();

        @Override
        public boolean equals(Object o) {
            return o instanceof Keycap;
        }

        @Override
        public int hashCode() {
            return Keycap.class.hashCode();
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) {
                paint.getFontMetricsInt(fm);
                int room = Math.round(paint.getTextSize() * 0.16f);
                fm.ascent -= room;
                fm.top = Math.min(fm.top, fm.ascent);
                fm.descent += room;
                fm.bottom = Math.max(fm.bottom, fm.descent);
            }
            return Math.round(width(paint, text, start, end) + paint.getTextSize());
        }

        private float width(Paint paint, CharSequence text, int start, int end) {
            Typeface before = paint.getTypeface();
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            float width = paint.measureText(text, start, end);
            paint.setTypeface(before);
            return width;
        }

        private static float middle(Paint paint, String glyph) {
            paint.getTextBounds(glyph, 0, 1, GLYPH);
            return GLYPH.exactCenterY();
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            int color = paint.getColor();
            Typeface before = paint.getTypeface();
            float size = paint.getTextSize(), width = width(paint, text, start, end) + size;
            Paint.FontMetrics fm = METRICS;
            paint.getFontMetrics(fm);
            box.set(x, y + fm.ascent - size * 0.04f, x + width, y + fm.descent + size * 0.04f);
            paint.setColor(CAP);
            canvas.drawRoundRect(box, size * 0.35f, size * 0.35f, paint);
            paint.setColor(KEY);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            // Arrows come from another font, and would sit low: each is put in the middle of the cap.
            float at = x + size / 2, middle = box.centerY() - y;
            for (int from = start; from < end; ) {
                int to = from + 1;
                boolean arrow = ArrowText.isArrow(text.charAt(from));
                while (!arrow && to < end && !ArrowText.isArrow(text.charAt(to))) to++;
                float shift = arrow ? middle - middle(paint, String.valueOf(text.charAt(from))) : 0;
                canvas.drawText(text, from, to, at, y + shift, paint);
                at += paint.measureText(text, from, to);
                from = to;
            }
            paint.setTypeface(before);
            paint.setColor(color);
        }
    }
}
