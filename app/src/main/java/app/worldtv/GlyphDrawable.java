package app.worldtv;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * An emoji's icon (Icons) centred in its box, in place of a logo that is missing or can't be loaded (📺 for TV, 📻 for
 * radio), and the globe over the menu. Light, for a dark tile, the black of the player or the menu's blue.
 */
final class GlyphDrawable extends Drawable {
    /** Of the box's shorter side, how much the icon takes. */
    static final float SHARE = 0.6f;

    final String glyph;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int icon;
    private final float share;

    GlyphDrawable(String glyph) {
        this(glyph, SHARE);
    }

    /** @param share how much of the box's shorter side the icon takes */
    GlyphDrawable(String glyph, float share) {
        this.glyph = glyph;
        this.share = share;
        icon = Icons.find(glyph, 0);
        paint.setColor(Palette.TEXT);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        Icons.draw(canvas, paint, icon, b.exactCenterX(), b.exactCenterY(), Math.min(b.width(), b.height()) * share);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
