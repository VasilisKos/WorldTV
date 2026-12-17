package app.worldtv;

import android.os.Parcel;
import android.text.ParcelableSpan;
import android.text.Spanned;
import android.widget.TextView;

import java.util.Arrays;

/**
 * Writes to views that skip what is already on screen. Setting the same text again re-measures and redraws the
 * view for nothing, and starts a scrolling title over from the beginning. Used on the UI thread only.
 */
final class UiWrites {
    /**
     * A span a view adds to its text by itself (ArrowText's icons and arrow alignment): not part of what was asked for, so
     * it doesn't count when the shown text is compared with a new one.
     */
    interface Decoration {
    }

    private UiWrites() {
    }

    /** Shows s unless the view already shows the same text with the same styling. @return whether it was set */
    static boolean setIfChanged(TextView t, CharSequence s) {
        if (same(t.getText(), s)) return false;
        t.setText(s);
        return true;
    }

    /**
     * Whether wanted would look the same as shown: the same characters and, for styled text, the same spans
     * (kind, place, flags and settings) besides the view's own Decorations. A span is the same as another when
     * equals() says so or, for the framework's spans (which don't override equals), when both write the same
     * settings. Any other span counts as a change unless it is the very same object. Null is empty, as in setText.
     * (A framework span that keeps more than it saves, such as a TypefaceSpan made from a Typeface, would need
     * comparing by itself; WorldTV uses none.)
     */
    static boolean same(CharSequence shown, CharSequence wanted) {
        if (shown == null) shown = "";
        if (wanted == null) wanted = "";
        if (shown == wanted) return true;
        int n = shown.length();
        if (n != wanted.length()) return false;
        for (int i = 0; i < n; i++) if (shown.charAt(i) != wanted.charAt(i)) return false;
        Object[] a = spans(shown), b = spans(wanted);
        if (a.length != b.length) return false;
        boolean[] used = new boolean[a.length];
        for (Object want : b) {
            int match = -1;
            for (int i = 0; i < a.length && match < 0; i++) {
                if (!used[i] && sameSpan((Spanned) shown, a[i], (Spanned) wanted, want)) match = i;
            }
            if (match < 0) return false;
            used[match] = true;
        }
        return true;
    }

    private static final Object[] NONE = new Object[0];

    /** The text's spans, without the view's own Decorations. */
    private static Object[] spans(CharSequence text) {
        if (!(text instanceof Spanned)) return NONE;
        Object[] all = ((Spanned) text).getSpans(0, text.length(), Object.class);
        if (all == null) return NONE;
        int kept = 0;
        for (Object s : all) if (!(s instanceof Decoration)) all[kept++] = s;
        return kept == all.length ? all : Arrays.copyOf(all, kept);
    }

    private static boolean sameSpan(Spanned in, Object span, Spanned otherIn, Object other) {
        if (span.getClass() != other.getClass()) return false;
        if (in.getSpanStart(span) != otherIn.getSpanStart(other) || in.getSpanEnd(span) != otherIn.getSpanEnd(other)
                || in.getSpanFlags(span) != otherIn.getSpanFlags(other)) return false;
        return span.equals(other) || span instanceof ParcelableSpan && sameSettings((ParcelableSpan) span, (ParcelableSpan) other);
    }

    /** Whether two framework spans of one kind hold the same settings (colour, style…), as they would be saved. */
    private static boolean sameSettings(ParcelableSpan a, ParcelableSpan b) {
        Parcel pa = Parcel.obtain(), pb = Parcel.obtain();
        try {
            a.writeToParcel(pa, 0);
            b.writeToParcel(pb, 0);
            return Arrays.equals(pa.marshall(), pb.marshall());
        } finally {
            pa.recycle();
            pb.recycle();
        }
    }
}
