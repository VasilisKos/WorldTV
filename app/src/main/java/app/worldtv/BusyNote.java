package app.worldtv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A little pop-up at the bottom that says what is being updated, for as long as it takes. It never takes the
 * highlight, and stays away in full screen. Used on the UI thread only.
 */
final class BusyNote extends LinearLayout {
    /** Work that is over sooner doesn't show at all. */
    private static final long SHOW_AFTER = 400;
    /** It stays this long after the last of the work, so one file after another doesn't make it blink. */
    private static final long HIDE_AFTER = 600;

    private final Map<String, String> jobs = new LinkedHashMap<>(); // what is going on → its text, the newest last
    private final TextView label;
    private final Runnable show = this::fadeIn, hide = this::fadeOut;
    private boolean allowed = true, up;

    BusyNote(Context c, int color) {
        super(c);
        float dp = getResources().getDisplayMetrics().density;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Math.round(14 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));
        GradientDrawable back = new GradientDrawable();
        back.setColor(color);
        back.setCornerRadius(18 * dp);
        setBackground(back);
        setOutlineProvider(null);
        setTranslationZ(dp); // above the pages that come to the front
        ProgressBar spinner = new ProgressBar(c);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        LayoutParams sp = new LayoutParams(Math.round(16 * dp), Math.round(16 * dp));
        sp.setMarginEnd(Math.round(10 * dp));
        addView(spinner, sp);
        label = new TextView(c);
        label.setTextColor(Color.WHITE);
        label.setTextSize(14);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setSingleLine(true);
        addView(label);
        setVisibility(GONE);
    }

    void start(String job, String text) {
        jobs.remove(job);
        jobs.put(job, text);
        update();
    }

    void done(String job) {
        if (jobs.remove(job) != null) update();
    }

    /** Not over what is being watched. */
    void allow(boolean on) {
        if (allowed == on) return;
        allowed = on;
        if (!on) {
            removeCallbacks(show);
            removeCallbacks(hide);
            animate().cancel();
            up = false;
            setVisibility(GONE);
        }
        update();
    }

    private void update() {
        String newest = null;
        for (String text : jobs.values()) newest = text;
        if (newest != null && !newest.contentEquals(label.getText())) label.setText(newest);
        boolean wanted = allowed && !jobs.isEmpty();
        removeCallbacks(wanted ? hide : show);
        if (wanted == up) return;
        Runnable change = wanted ? show : hide;
        removeCallbacks(change);
        postDelayed(change, wanted ? SHOW_AFTER : HIDE_AFTER);
    }

    private void fadeIn() {
        up = true;
        animate().cancel();
        setAlpha(0);
        setVisibility(VISIBLE);
        animate().alpha(1).setDuration(150).withEndAction(null).start();
    }

    private void fadeOut() {
        up = false;
        animate().alpha(0).setDuration(250).withEndAction(() -> setVisibility(View.GONE)).start();
    }
}
