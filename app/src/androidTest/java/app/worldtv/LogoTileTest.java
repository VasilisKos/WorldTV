package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Logos too pale for the light tile, white (BBC Food, BBC Home & Garden) or coloured (BBC Drama, cyan), get a dark one
 * in the lists, so they show; other logos keep the light one, and a row reused for another channel goes back to it.
 * A logo's see-through margins are cut off, so it fills its tile. Real catalog logos.
 */
@RunWith(AndroidJUnit4.class)
public class LogoTileTest {
    private static final String BBC_FOOD = "https://i.imgur.com/kcmHcSx.png", BBC_HOME = "https://i.imgur.com/rC0pi1D.png",
            BBC_DRAMA = "https://i.imgur.com/HctHhLL.png",
            ONE_EDGE = "https://images.open-epg.com/x1761.png", // a small white logo in the middle of a large see-through picture
            EURONEWS = Reach.EURONEWS_LOGO, // dark letters on see-through
            // 102.7 KIIS FM: a pale grey FM, a magenta KIIS and a grey 102.7, on see-through (owner, 2026-12-17)
            KIIS = "https://i.iheart.com/v3/re/assets.brands/61d4a04fc786e58c38995162?ops=gravity(%22center%22),contain(360,360)&quality=80";

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void paleLogosGetADarkTileAndOthersTheLightOne() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // What matters: the tile contrasts with the logo, dark behind pale letters, light behind dark ones.
            assertTrue("BBC Food", Color.luminance(tileAfter(scenario, null, BBC_FOOD)) < 0.3f);
            assertTrue("BBC Home & Garden", Color.luminance(tileAfter(scenario, null, BBC_HOME)) < 0.3f);
            assertTrue("BBC Drama", Color.luminance(tileAfter(scenario, null, BBC_DRAMA)) < 0.3f);
            assertTrue("Euronews", Color.luminance(tileAfter(scenario, null, EURONEWS)) > 0.7f);
            assertEquals("KIIS FM: neither the light tile nor the dark one shows all its colours", Palette.LOGO_DEEP_BG,
                    tileAfter(scenario, null, KIIS));
            // A row reused for another channel: back to the light tile with a dark logo, at once while it downloads
            // (not in memory: forgotten first, so this is the reset before a download, not the one from memory).
            scenario.onActivity(a -> ((ImageLoader) Reach.field(a, "images")).clearCache());
            int[] loading = new int[1];
            int reused = tileAfter(scenario, BBC_FOOD, EURONEWS, loading, new ImageView[1]);
            assertTrue("reused, while its logo downloads", Color.luminance(loading[0]) > 0.7f);
            assertTrue("reused", Color.luminance(reused) > 0.7f);
        }
    }

    @Test
    public void seeThroughMarginsAreCutOff() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            ImageView[] logo = new ImageView[1];
            tileAfter(scenario, null, ONE_EDGE, new int[1], logo);
            scenario.onActivity(a -> {
                Bitmap shown = ((BitmapDrawable) logo[0].getDrawable()).getBitmap();
                int w = shown.getWidth(), h = shown.getHeight();
                assertTrue("something on the left", drawn(shown, 0, 0, 1, h));
                assertTrue("something on the right", drawn(shown, w - 1, 0, 1, h));
                assertTrue("something at the top", drawn(shown, 0, 0, w, 1));
                assertTrue("something at the bottom", drawn(shown, 0, h - 1, w, 1));
            });
        }
    }

    /** Whether any pixel in this part of the picture can be seen. */
    private static boolean drawn(Bitmap picture, int x, int y, int w, int h) {
        int[] px = new int[w * h];
        picture.getPixels(px, 0, w, x, y, w, h);
        for (int p : px) if (Color.alpha(p) > 0) return true;
        return false;
    }

    private static int tileAfter(ActivityScenario<MainActivity> scenario, String first, String url) {
        return tileAfter(scenario, first, url, new int[1], new ImageView[1]);
    }

    /**
     * A row's logo tile showing first (if any), then url: the tile's colour once the picture shows.
     * @param loading gets the tile's colour right after url was asked for, before its picture can have arrived
     * @param logo gets the row's logo
     */
    private static int tileAfter(ActivityScenario<MainActivity> scenario, String first, String url, int[] loading, ImageView[] logo) {
        scenario.onActivity(a -> logo[0] = (ImageView) Reach.call(a, "rowLogo"));
        for (String u : first == null ? new String[]{url} : new String[]{first, url}) {
            scenario.onActivity(a -> {
                ((ImageLoader) Reach.field(a, "images")).load(u, logo[0], ImageLoader.TILE_PX);
                loading[0] = ((GradientDrawable) logo[0].getBackground()).getColor().getDefaultColor();
            });
            assertTrue("the logo never loaded: " + u, Reach.waitFor(scenario, a -> logo[0].getDrawable() instanceof BitmapDrawable
                    && u.equals(String.valueOf(logo[0].getTag()).replaceAll("@\\d+$", "")), 20_000));
        }
        int[] colour = new int[1];
        scenario.onActivity(a -> colour[0] = ((GradientDrawable) logo[0].getBackground()).getColor().getDefaultColor());
        return colour[0];
    }
}
