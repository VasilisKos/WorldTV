package app.worldtv;

import java.util.ArrayList;
import java.util.List;

/** A styled text for tests: Android's own Spanned classes aren't available on the JVM. */
final class FakeSpanned implements android.text.Spanned {
    static final int EXCLUSIVE = 33, INCLUSIVE = 18; // Spanned.SPAN_EXCLUSIVE_EXCLUSIVE, SPAN_INCLUSIVE_INCLUSIVE

    private final String text;
    private final List<Object[]> spans = new ArrayList<>(); // {span, start, end, flags}

    FakeSpanned(String text) {
        this.text = text;
    }

    FakeSpanned span(Object span, int start, int end, int flags) {
        spans.add(new Object[]{span, start, end, flags});
        return this;
    }

    private Object[] entry(Object span) {
        for (Object[] e : spans) if (e[0] == span) return e;
        return null;
    }

    @SuppressWarnings("unchecked")
    @Override public <T> T[] getSpans(int start, int end, Class<T> kind) {
        List<Object> out = new ArrayList<>();
        for (Object[] e : spans) {
            if (kind.isInstance(e[0]) && (int) e[1] <= end && (int) e[2] >= start) out.add(e[0]);
        }
        return out.toArray((T[]) java.lang.reflect.Array.newInstance(kind, out.size()));
    }
    @Override public int getSpanStart(Object span) { Object[] e = entry(span); return e == null ? -1 : (int) e[1]; }
    @Override public int getSpanEnd(Object span) { Object[] e = entry(span); return e == null ? -1 : (int) e[2]; }
    @Override public int getSpanFlags(Object span) { Object[] e = entry(span); return e == null ? 0 : (int) e[3]; }
    @Override public int nextSpanTransition(int start, int limit, Class kind) { return limit; }
    @Override public int length() { return text.length(); }
    @Override public char charAt(int index) { return text.charAt(index); }
    @Override public CharSequence subSequence(int start, int end) { return text.subSequence(start, end); }
    @Override public String toString() { return text; }
}
