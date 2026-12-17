package app.worldtv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.text.DateFormat;
import java.util.Date;

/**
 * One channel's programs on the Guide's time line, or (as a header) the times above them. Drawn in one go:
 * a view for every program would be far too many for a TV to scroll smoothly.
 */
final class GuideTimeline extends View {
    /** How much time is on screen. */
    static final long SPAN = 2L * 60 * 60 * 1000;

    private static final int PANEL = Palette.PANEL, PANEL2 = Palette.PANEL2, ACCENT = Palette.ACCENT,
            TEXT = Palette.TEXT, MUTED = Palette.MUTED,
            /** What has already been shown of the program on now. */
            SHOWN = Palette.alpha(ACCENT, 0x70);

    private final boolean header;
    private final DateFormat clock;
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Date date = new Date();

    private Guide.Program[] programs;
    private String message = "";
    private long from, now, cursor;
    /** The times last drawn: a new time is drawn only when it looks different (see {@link #times}). */
    private long shownFrom = Long.MIN_VALUE, shownNow, shownCursor;
    /** Each program's title and times, shortened to fit its block: worked out again only when its room changes. */
    private final GuideDrawing titles = new GuideDrawing(), periods = new GuideDrawing(), gap = new GuideDrawing(),
            times = new GuideDrawing();
    private final GuideDrawing.Fit fitTitle = (i, room) -> fit(programs[i].title, title, room),
            fitPeriod = (i, room) -> fit(clock(programs[i].start) + "–" + clock(programs[i].stop), small, room),
            fitGap = (i, room) -> fit(message, small, room);

    GuideTimeline(Context context, boolean header, DateFormat clock) {
        super(context);
        this.header = header;
        this.clock = clock;
        dp = getResources().getDisplayMetrics().density;
        float sp = getResources().getDisplayMetrics().scaledDensity;
        title.setColor(TEXT);
        title.setTextSize(14 * sp);
        small.setColor(MUTED);
        small.setTextSize(11 * sp);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * dp); // as thin as every highlight's ring
        line.setColor(ACCENT);
    }

    /** The programs, by start time; the message shows when there are none. */
    void programs(Guide.Program[] p, String message) {
        if (programs == p && this.message.equals(message)) return;
        if (programs != p) {
            titles.forget();
            periods.forget();
        }
        programs = p;
        this.message = message;
        invalidate();
    }

    /**
     * The time at the left edge, the time now, and the time whose program is highlighted in the selected row.
     * Drawn again only when that looks different: the time moves on with every refresh, mostly by less than a pixel.
     */
    void times(long from, long now, long cursor) {
        if (this.from == from && this.now == now && this.cursor == cursor) return;
        this.from = from;
        this.now = now;
        this.cursor = cursor;
        if (from != shownFrom || GuideDrawing.nowMoved(programs, from, SPAN, getWidth(), shownNow, now)
                || GuideDrawing.cursorMoved(programs, shownCursor, cursor)) {
            invalidate();
        }
    }

    private float x(long t) {
        return GuideDrawing.x(from, SPAN, getWidth(), t);
    }

    private static String fit(String text, TextPaint paint, float room) {
        return TextUtils.ellipsize(text, paint, room, TextUtils.TruncateAt.END).toString();
    }

    private String clock(long t) {
        date.setTime(t);
        return clock.format(date);
    }

    @Override
    protected void onDraw(Canvas c) {
        shownFrom = from;
        shownNow = now;
        shownCursor = cursor;
        if (header) {
            drawNow(c, getHeight() / 2f + (small.descent() - small.ascent()) / 2); // under the times, not through them
            drawTimes(c);
        } else {
            drawPrograms(c);
        }
    }

    /** Below the words, which would be hard to read with a line through them. */
    private void drawNow(Canvas c, float top) {
        if (now < from || now >= from + SPAN) return;
        fill.setColor(ACCENT);
        c.drawRect(x(now) - dp, top, x(now) + dp, getHeight(), fill);
    }

    private void drawTimes(Canvas c) {
        float base = getHeight() / 2f - (small.ascent() + small.descent()) / 2;
        String[] labels = times.labels(from, (int) (SPAN / Guide.HALF_HOUR), Guide.HALF_HOUR, this::clock);
        for (int i = 0; i < labels.length; i++) c.drawText(labels[i], x(from + i * Guide.HALF_HOUR) + 4 * dp, base, small);
    }

    private void drawPrograms(Canvas c) {
        boolean drawn = false;
        if (programs != null) {
            for (Guide.Program p : programs) {
                if (p.stop <= from) continue;
                if (p.start >= from + SPAN) break;
                drawBlock(c, p);
                drawn = true;
            }
        }
        if (!drawn) {
            fill.setColor(PANEL);
            block(c, 0, getWidth() - 2 * dp, fill);
        }
        drawNow(c, 0);
        if (drawn) {
            for (int i = 0; i < programs.length; i++) {
                Guide.Program p = programs[i];
                if (p.start >= from + SPAN) break;
                if (p.stop > from) drawWords(c, i);
            }
        } else {
            c.drawText(gap.fitted(message, 1, 0, getWidth() - 16 * dp, fitGap), 8 * dp, getHeight() / 2f - (small.ascent() + small.descent()) / 2, small);
        }
        if (!isSelected()) return;
        long start = from, stop = from + SPAN;
        if (drawn) {
            Guide.Program at = Guide.now(programs, cursor);
            if (at != null) {
                start = at.start;
                stop = at.stop;
            } else { // nothing listed then: the gap
                for (Guide.Program p : programs) {
                    if (p.stop <= cursor) start = Math.max(start, p.stop);
                    else if (p.start > cursor) stop = Math.min(stop, p.start);
                }
            }
        }
        float l = x(start) + dp, r = x(stop) - 3 * dp; // the ring's middle, half its width inside the block
        if (r > l) c.drawRoundRect(l, dp, r, getHeight() - dp, 7 * dp, 7 * dp, line);
    }

    private void block(Canvas c, float l, float r, Paint p) {
        c.drawRoundRect(l, 0, r, getHeight(), 8 * dp, 8 * dp, p);
    }

    /** A block as wide as the program is long; what has already been shown of it is filled in. */
    private void drawBlock(Canvas c, Guide.Program p) {
        float l = x(p.start), r = x(p.stop) - 2 * dp;
        if (r - l < dp) return;
        boolean on = p.start <= now && p.stop > now;
        fill.setColor(on ? PANEL2 : PANEL);
        block(c, l, r, fill);
        if (on && x(now) > l) {
            c.save();
            c.clipRect(l, 0, x(now), getHeight());
            fill.setColor(SHOWN);
            block(c, l, r, fill);
            c.restore();
        }
    }

    private void drawWords(Canvas c, int i) {
        Guide.Program p = programs[i];
        float l = x(p.start), r = x(p.stop) - 2 * dp;
        float room = r - l - 14 * dp;
        if (room < 14 * dp) return;
        float middle = getHeight() / 2f;
        c.drawText(titles.fitted(programs, programs.length, i, room, fitTitle), l + 8 * dp, middle - 2 * dp, title);
        c.drawText(periods.fitted(programs, programs.length, i, room, fitPeriod), l + 8 * dp, middle + 14 * dp, small);
    }
}
