package app.worldtv;

import android.content.Context;
import android.graphics.Rect;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

/**
 * A TextView whose key triangles (▲ ▼ ◀ ▶) and arrows (← → ↑ ↓) line up with the words around them. They come
 * from a symbol font with other vertical metrics, so on some TVs they sit low or high; each one is moved to the
 * middle of the x-height.
 */
final class ArrowText extends TextView {
    ArrowText(Context context) {
        super(context);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(align(text), type);
    }

    static boolean isArrow(char c) {
        return c >= '←' && c <= '↓' || c == '▲' || c == '▶' || c == '▼' || c == '◀';
    }

    static CharSequence align(CharSequence text) {
        if (text == null) return null;
        SpannableString out = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!isArrow(c)) continue;
            // A glyph drawn by a span of its own already places itself.
            if (text instanceof Spanned && ((Spanned) text).getSpans(i, i + 1, ReplacementSpan.class).length > 0) continue;
            if (out == null) out = new SpannableString(text);
            out.setSpan(new Raise(c), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out == null ? text : out;
    }

    /** Moves one arrow so its middle meets the middle of an "x" in the same paint. */
    private static final class Raise extends MetricAffectingSpan {
        private static final Rect ARROW = new Rect(), X = new Rect();
        private final String glyph;

        Raise(char c) {
            glyph = String.valueOf(c);
        }

        @Override
        public void updateDrawState(TextPaint p) {
            shift(p);
        }

        @Override
        public void updateMeasureState(TextPaint p) {
            shift(p);
        }

        private void shift(TextPaint p) {
            p.getTextBounds(glyph, 0, 1, ARROW);
            p.getTextBounds("x", 0, 1, X);
            if (ARROW.isEmpty() || X.isEmpty()) return;
            p.baselineShift += Math.round(X.exactCenterY() - ARROW.exactCenterY());
        }
    }
}
