package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;

/**
 * A station without a logo shows 📻 in the preview while it plays, as the lists show it, not a black box (a radio
 * stream has no picture to cover it). A real logo-less station from the radio directory: France musique La Jazz hifi.
 */
@RunWith(AndroidJUnit4.class)
public class RadioPreviewLogoTest {
    private Runnable putBack;

    @Before
    public void keepPlays() {
        Reach.startOnTheMenu();
        putBack = Reach.keepPlays();
    }

    @After
    public void putBackPlays() {
        putBack.run();
    }

    @Test
    public void aStationWithoutALogoShowsTheRadioEmojiInThePreview() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            RadioRepository radio = Reach.read(scenario, a -> (RadioRepository) Reach.field(a, "radio"));
            Channel station = null;
            for (Channel c : radio.search("La Jazz hifi", added -> true)) {
                if (c.radio && c.logo == null && c.name.toLowerCase(java.util.Locale.ROOT).contains("france musique")) station = c;
            }
            assertNotNull("France musique La Jazz hifi, without a logo, is no longer in the radio directory", station);
            List<Channel> list = Collections.singletonList(station);
            scenario.onActivity(a -> Reach.call(a, "play", list, 0, false)); // in the preview, as OK on its row does
            try {
                String radioIcon = MainActivity.kindIcon(true);
                // Still there after the stream has had time to start: nothing hides it, as a picture would.
                assertTrue("the preview never showed " + radioIcon + " for the station", Reach.waitFor(scenario,
                        a -> radioIcon.equals(shownGlyph(a)), 10_000));
                android.os.SystemClock.sleep(6000);
                scenario.onActivity(a -> {
                    Object pane = Reach.call(a, "active");
                    // Playing, not given up on (a failed stream also shows the emoji, faded).
                    assertTrue("the station didn't play", !(boolean) Reach.field(pane, "failed") && (boolean) Reach.call(pane, "running"));
                    assertEquals("the station's preview after 6 s", radioIcon, shownGlyph(a));
                    ImageView logo = (ImageView) Reach.field(Reach.call(a, "active"), "logo");
                    assertTrue("the emoji is drawn at a size you can see", logo.getWidth() > 0 && logo.getHeight() > 0);
                });
            } finally {
                scenario.onActivity(a -> Reach.call(Reach.call(a, "active"), "release"));
            }
        }
    }

    /** The emoji the active pane's logo shows, if it shows one, else what it shows. */
    private static String shownGlyph(MainActivity a) {
        Object pane = Reach.call(a, "active");
        ImageView logo = (ImageView) Reach.field(pane, "logo");
        if (!logo.isShown()) return "hidden";
        Drawable d = logo.getDrawable();
        return d instanceof GlyphDrawable ? ((GlyphDrawable) d).glyph : String.valueOf(d);
    }
}
