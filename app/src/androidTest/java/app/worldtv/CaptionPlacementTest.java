package app.worldtv;

import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.TextView;

import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.common.collect.ImmutableList;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Captions in multi-view, with two real channels side by side: larger than in step with the pane's width, and in
 * the black band under each picture (each half is as tall as the screen, its 16:9 picture far shorter), not at the
 * foot of the screen and not over the picture.
 */
@RunWith(AndroidJUnit4.class)
public class CaptionPlacementTest {
    private Runnable putBack;

    @Before
    public void keepPlays() {
        putBack = Reach.keepPlays();
    }

    @After
    public void putBackPlays() {
        putBack.run();
    }

    @Test
    public void sideBySideCaptionsAreReadableAndSitJustUnderTheirPicture() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Runnable restore = twoStreamsWithCaptions(scenario, "bottom");
            try {
                scenario.onActivity(a -> {
                    float sp = a.getResources().getDisplayMetrics().scaledDensity;
                    int i = 0;
                    for (Object pane : panes(a)) {
                        View box = (View) Reach.field(pane, "box"), surface = (View) Reach.field(pane, "surface");
                        TextView captions = (TextView) Reach.field(pane, "captions");
                        String which = "stream " + (++i) + ": ";
                        // Half the screen wide: in step with the width the text would be 13 sp.
                        assertTrue(which + "captions too small: " + captions.getTextSize() / sp + " sp", captions.getTextSize() >= 17.5f * sp);
                        float top = captions.getTop() + captions.getTranslationY(), bottom = top + captions.getHeight();
                        assertTrue(which + "captions over the picture: top " + top + ", picture ends " + surface.getBottom(), top >= surface.getBottom());
                        float below = bottom - surface.getBottom(), band = box.getHeight() - surface.getBottom();
                        assertTrue(which + "captions not near the picture: " + below + " px under it in a " + band + " px band",
                                below <= band * 0.7f);
                    }
                    // With the multi-view keys up, the captions stay clear of them.
                    Reach.call(a, "showSplitBar");
                    View bar = (View) Reach.field(a, "splitBar");
                    assertTrue("the keys didn't show", bar.isShown());
                });
                assertTrue("the keys never laid out", Reach.waitFor(scenario, a -> ((View) Reach.field(a, "splitBar")).getHeight() > 0));
                scenario.onActivity(a -> {
                    Reach.call(a, "liftCaptions");
                    int[] at = new int[2];
                    ((View) Reach.field(a, "splitBar")).getLocationInWindow(at);
                    for (Object pane : panes(a)) {
                        TextView captions = (TextView) Reach.field(pane, "captions");
                        int[] c = new int[2];
                        captions.getLocationInWindow(c); // includes the lift
                        assertTrue("captions under the keys: end " + (c[1] + captions.getHeight()) + ", keys start " + at[1],
                                c[1] + captions.getHeight() <= at[1]);
                    }
                });
                scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
            } finally {
                restore.run();
            }
        }
    }

    /** Owner: captions moved to the top or the middle look right in multi-view too. */
    @Test
    public void topCaptionsSitJustAboveTheirPictureAndClearOfTheStreamsName() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Runnable restore = twoStreamsWithCaptions(scenario, "top");
            try {
                scenario.onActivity(a -> {
                    int i = 0;
                    for (Object pane : panes(a)) {
                        View surface = (View) Reach.field(pane, "surface");
                        TextView captions = (TextView) Reach.field(pane, "captions");
                        String which = "stream " + (++i) + ": ";
                        float top = captions.getTop() + captions.getTranslationY(), bottom = top + captions.getHeight();
                        assertTrue(which + "captions over the picture: end " + bottom + ", picture starts " + surface.getTop(), bottom <= surface.getTop());
                        float above = surface.getTop() - top, band = surface.getTop();
                        assertTrue(which + "captions not near the picture: " + above + " px over it in a " + band + " px band", above <= band * 0.7f);
                    }
                    Reach.call(a, "showSplitBar"); // the streams' names show at their top left
                });
                assertTrue("the names never laid out", Reach.waitFor(scenario, a -> {
                    for (Object pane : panes(a)) {
                        View name = (View) Reach.field(pane, "badge");
                        if (name.getVisibility() != View.VISIBLE || name.getHeight() == 0 || name.isLayoutRequested()) return false;
                    }
                    return true;
                }));
                scenario.onActivity(a -> {
                    Reach.call(a, "liftCaptions");
                    for (Object pane : panes(a)) {
                        View name = (View) Reach.field(pane, "badge");
                        TextView captions = (TextView) Reach.field(pane, "captions");
                        float top = captions.getTop() + captions.getTranslationY();
                        assertTrue("captions under the stream's name: start " + top + ", name ends " + name.getBottom(), top >= name.getBottom());
                    }
                });
                scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
            } finally {
                restore.run();
            }
        }
    }

    @Test
    public void middleCaptionsSitInTheMiddleOfTheirPicture() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Runnable restore = twoStreamsWithCaptions(scenario, "center");
            try {
                scenario.onActivity(a -> {
                    int i = 0;
                    for (Object pane : panes(a)) {
                        View surface = (View) Reach.field(pane, "surface");
                        TextView captions = (TextView) Reach.field(pane, "captions");
                        float middle = captions.getTop() + captions.getTranslationY() + captions.getHeight() / 2f;
                        float pictureMiddle = (surface.getTop() + surface.getBottom()) / 2f;
                        assertTrue("stream " + (++i) + ": captions' middle " + middle + ", picture's " + pictureMiddle,
                                Math.abs(middle - pictureMiddle) <= surface.getHeight() * 0.05f);
                    }
                });
                scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
            } finally {
                restore.run();
            }
        }
    }

    /**
     * Two real channels side by side, both pictures fitted (shorter than their half of the screen), the multi-view
     * names and keys hidden, and two lines of captions showing in each at {@code position}.
     * @return what puts the caption settings back
     */
    private static Runnable twoStreamsWithCaptions(ActivityScenario<MainActivity> scenario, String position) {
        Reach.tv(scenario);
        AtomicReference<Runnable> restore = new AtomicReference<>();
        scenario.onActivity(a -> {
            SharedPreferences prefs = (SharedPreferences) Reach.field(a, "prefs");
            restore.set(Reach.keep(prefs, "set_captions", "set_captionSize", "set_captionPosition"));
            prefs.edit().putString("set_captions", "on").putString("set_captionSize", "100")
                    .putString("set_captionPosition", position).commit();
        });
        List<Channel> two = Reach.playFullScreen(scenario, 2);
        scenario.onActivity(a -> {
            Reach.call(a, "addMultiViewStream", two, 1);
            Reach.call(a, "applyCaptions");
            Reach.call(a, "applyCaptionStyle");
        });
        assertTrue("the two pictures never showed", Reach.waitFor(scenario, a -> {
            if ((int) Reach.field(a, "splitCount") != 2) return false;
            for (Object pane : panes(a)) {
                View box = (View) Reach.field(pane, "box"), surface = (View) Reach.field(pane, "surface");
                if (surface.getHeight() <= 0 || surface.getHeight() >= box.getHeight() * 0.8f) return false;
            }
            return true;
        }, 60_000));
        scenario.onActivity(a -> {
            Reach.call(a, "hideSplitHud"); // where the captions sit themselves, not moved for the names or keys
            for (Object pane : panes(a)) {
                Cue cue = new Cue.Builder().setText("Two lines of captions, long enough to need\nmore than one line").build();
                Reach.call(pane, "onCues", new CueGroup(ImmutableList.of(cue), 0));
            }
        });
        assertTrue("the captions never showed", Reach.waitFor(scenario, a -> {
            for (Object pane : panes(a)) {
                TextView captions = (TextView) Reach.field(pane, "captions");
                if (captions.getVisibility() != View.VISIBLE || captions.getHeight() == 0 || captions.isLayoutRequested()) return false;
            }
            return true;
        }));
        return () -> scenario.onActivity(a -> restore.get().run());
    }

    private static Object[] panes(MainActivity a) {
        Object[] all = (Object[]) Reach.field(a, "panes");
        int n = (int) Reach.field(a, "splitCount");
        Object[] shown = new Object[n];
        System.arraycopy(all, 0, shown, 0, n);
        return shown;
    }
}
