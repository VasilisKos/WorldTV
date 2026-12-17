package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.BaseAdapter;
import android.widget.ImageView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A channel whose logo is missing or can't be loaded shows 📺 (📻 for a station) in its tile, not an empty tile.
 * The rows are the channel list's own, made by its adapter. Real logos from the catalog: Euronews English's chosen
 * one answers 403; another of its logos loads.
 */
@RunWith(AndroidJUnit4.class)
public class MissingLogoTest {
    private static final String GONE = "https://a.jsrdn.com/hls/22886/euronews/extras/1080_logo.png";

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void aMissingOrBrokenLogoShowsTheKindsEmoji() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // A station without a logo, a TV channel whose logo the server refuses, one whose logo loads.
            List<Channel> rows = Arrays.asList(channel(true, "No logo", null), channel(false, "Refused logo", GONE),
                    channel(false, "Logo", Reach.EURONEWS_LOGO));
            ImageView[] logos = new ImageView[rows.size()];
            scenario.onActivity(a -> {
                // The list's rows for these, bound by its adapter as it binds any (the list itself is left as it was).
                Object shown = Reach.field(a, "shown"), countries = Reach.field(a, "shownCountries");
                Reach.set(a, "shown", rows);
                Reach.set(a, "shownCountries", new ArrayList<Group>());
                try {
                    BaseAdapter adapter = (BaseAdapter) Reach.field(a, "channelAdapter");
                    for (int i = 0; i < rows.size(); i++) {
                        logos[i] = (ImageView) Reach.field(adapter.getView(i, null, Reach.channelList(a)).getTag(), "logo");
                    }
                } finally {
                    Reach.set(a, "shown", shown);
                    Reach.set(a, "shownCountries", countries);
                }
            });
            ImageView none = logos[0], gone = logos[1], works = logos[2];
            String station = MainActivity.kindIcon(true), tv = MainActivity.kindIcon(false);
            assertNotEquals("a station's mark and a TV channel's should differ", station, tv);
            assertEquals("a station with no logo at all", station, glyph(Reach.onMain(none::getDrawable)));
            Reach.waitUntil(() -> Reach.onMain(gone::getDrawable) != null && Reach.onMain(works::getDrawable) != null, 20_000);
            assertEquals("a TV channel's logo the server refuses", tv, glyph(Reach.onMain(gone::getDrawable)));
            assertTrue("a logo that loads shows itself: " + Reach.onMain(works::getDrawable),
                    Reach.onMain(works::getDrawable) instanceof BitmapDrawable);
        }
    }

    private static Channel channel(boolean radio, String name, String logo) {
        Channel c = new Channel(radio, "missing-logo-test." + name, name);
        c.sources.add(new Channel.Source("https://example.com/" + c.id + ".m3u8", null, null, null, null, false));
        c.logo = logo;
        return c;
    }

    private static String glyph(Drawable d) {
        return d instanceof GlyphDrawable ? ((GlyphDrawable) d).glyph : String.valueOf(d);
    }
}
