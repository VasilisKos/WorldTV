package app.worldtv;

import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.view.View;

/** A single foreground moves between panes without resizing their video surfaces. */
final class SplitOutline {
    private static final long HOLD_MS = 2500, FADE_MS = 700;
    private final Handler ui;
    private final GradientDrawable border = new GradientDrawable();
    private final ValueAnimator fade = ValueAnimator.ofInt(255, 0);
    private final Runnable startFade = fade::start;
    private View pane;

    SplitOutline(Handler ui, int width, int color) {
        this.ui = ui;
        border.setColor(android.graphics.Color.TRANSPARENT);
        border.setStroke(width, color);
        fade.setDuration(FADE_MS);
        fade.addUpdateListener(animation -> border.setAlpha((Integer) animation.getAnimatedValue()));
    }

    boolean visible() {
        return pane != null && border.getAlpha() > 0;
    }

    void show(View target) {
        ui.removeCallbacks(startFade);
        fade.cancel();
        if (pane != target) {
            if (pane != null) pane.setForeground(null);
            pane = target;
            pane.setForeground(border);
        }
        border.setAlpha(255);
        ui.postDelayed(startFade, HOLD_MS);
    }

    void clear() {
        ui.removeCallbacks(startFade);
        fade.cancel();
        if (pane != null) pane.setForeground(null);
        pane = null;
    }
}
