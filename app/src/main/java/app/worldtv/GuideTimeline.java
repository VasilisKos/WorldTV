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
    static final long HALF_HOUR = 30L * 60 * 1000;

    /** As in MainActivity. */
    private static final int PANEL = 0xFF161B22, PANEL2 = 0xFF243042, ACCENT = 0xFF3B82F6, TEXT = 0xFFE6EDF3, MUTED = 0xFF8B949E;

    private final boolean header;
    private final DateFormat clock;
    private final float dp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Date date = new Date();

    private Guide.Program[] programs;
    private String message = "";
    private long from, now, cursor;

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
        line.setStrokeWidth(3 * dp);
        line.setColor(ACCENT);
    }

    /** The programs, by start time; the message shows when there are none. */
    void programs(Guide.Program[] p, String message) {
        if (programs == p && this.message.equals(message)) return;
        programs = p;
        this.message = message;
        invalidate();
    }

    /** The time at the left edge, the time now, and the time whose program is highlighted in the selected row. */
    void times(long from, long now, long cursor) {
        if (this.from == from && this.now == now && this.cursor == cursor) return;
        this.from = from;
        this.now = now;
        this.cursor = cursor;
        invalidate();
    }

    private float x(long t) {
        return Math.max(0, Math.min(getWidth(), (t - from) / (float) SPAN * getWidth()));
    }

    private String clock(long t) {
        date.setTime(t);
        return clock.format(date);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (header) {
            drawNow(c);
            drawTimes(c);
        } else {
            drawPrograms(c);
        }
    }

    /** Below the words, which would be hard to read with a line through them. */
    private void drawNow(Canvas c) {
        if (now < from || now >= from + SPAN) return;
        fill.setColor(ACCENT);
        c.drawRect(x(now) - dp, 0, x(now) + dp, getHeight(), fill);
    }

    private void drawTimes(Canvas c) {
        float base = getHeight() / 2f - (small.ascent() + small.descent()) / 2;
        for (long t = from; t < from + SPAN; t += HALF_HOUR) c.drawText(clock(t), x(t) + 4 * dp, base, small);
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
        drawNow(c);
        if (drawn) {
            for (Guide.Program p : programs) {
                if (p.start >= from + SPAN) break;
                if (p.stop > from) drawWords(c, p);
            }
        } else {
            c.drawText(TextUtils.ellipsize(message, small, getWidth() - 16 * dp, TextUtils.TruncateAt.END).toString(), 8 * dp, getHeight() / 2f - (small.ascent() + small.descent()) / 2, small);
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
        float l = x(start) + 1.5f * dp, r = x(stop) - 3.5f * dp;
        if (r > l) c.drawRoundRect(l, 1.5f * dp, r, getHeight() - 1.5f * dp, 7 * dp, 7 * dp, line);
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
            fill.setColor(0x703B82F6);
            block(c, l, r, fill);
            c.restore();
        }
    }

    private void drawWords(Canvas c, Guide.Program p) {
        float l = x(p.start), r = x(p.stop) - 2 * dp;
        float room = r - l - 14 * dp;
        if (room < 14 * dp) return;
        float middle = getHeight() / 2f;
        c.drawText(TextUtils.ellipsize(p.title, title, room, TextUtils.TruncateAt.END).toString(), l + 8 * dp, middle - 2 * dp, title);
        c.drawText(TextUtils.ellipsize(clock(p.start) + "–" + clock(p.stop), small, room, TextUtils.TruncateAt.END).toString(),
                l + 8 * dp, middle + 14 * dp, small);
    }
}
