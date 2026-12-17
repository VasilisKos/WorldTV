package app.worldtv;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

/**
 * The globe's info panel never covers the country it picks: the country is centred, and zoomed to fit, in the part of
 * the globe the panel leaves free (with the larger type the panel takes the top left ~44% of the screen, and Finland,
 * Lithuania and the United States used to end up under it). Real countries from the real TV catalog.
 */
@RunWith(AndroidJUnit4.class)
public class GlobeCoverTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void theChosenCountryIsDrawnBesideTheInfoPanel() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> Reach.call(a, "showGlobe", "FI"));
            assertTrue("the globe never turned to Finland", Reach.waitFor(scenario, a -> {
                Object g = Reach.call(a, "globeCountry");
                return (boolean) Reach.call(a, "globeShowing") && g != null && ((Group) g).id.equals("FI");
            }, 60_000));
            try {
                checkBeside(scenario, "globeCard");
                // Opened from Stats, the list of countries you've tuned in to stands down the left side instead.
                scenario.onActivity(a -> {
                    ((View) Reach.field(a, "globeCard")).setVisibility(View.GONE);
                    ((View) Reach.field(a, "exploredPanel")).setVisibility(View.VISIBLE);
                });
                checkBeside(scenario, "exploredPanel");
            } finally {
                scenario.onActivity(a -> {
                    ((View) Reach.field(a, "exploredPanel")).setVisibility(View.GONE);
                    ((View) Reach.field(a, "globeCard")).setVisibility(View.VISIBLE);
                });
                scenario.onActivity(a -> Reach.call(a, "hideGlobe"));
            }
        }
    }

    /** Turns to Finland, Lithuania and the United States, and checks each is drawn clear of panelField. */
    private static void checkBeside(ActivityScenario<MainActivity> scenario, String panelField) {
        for (String code : new String[]{"FI", "LT", "US"}) {
            scenario.onActivity(a -> ((GlobeView) Reach.field(a, "globe")).selectCode(code, true));
            // Settled: the turn has ended and the panel (whose chips follow the country) has been laid out.
            String settled = Reach.waitForQuiet(() -> Reach.read(scenario, a -> {
                GlobeView globe = (GlobeView) Reach.field(a, "globe");
                GlobeView.Country c = globe.selected();
                float[] at = globe.selectedOnScreen();
                View panel = (View) Reach.field(a, panelField);
                return c == null || at == null ? null
                        : c.code + Arrays.toString(at) + new Rect(panel.getLeft(), panel.getTop(), panel.getRight(), panel.getBottom());
            }), 1000, 10_000);
            assertNotNull(code + ": the globe never settled", settled);
            scenario.onActivity(a -> {
                GlobeView globe = (GlobeView) Reach.field(a, "globe");
                View panel = (View) Reach.field(a, panelField);
                assertTrue(code + " is the one chosen", globe.selected().code.equals(code));
                assertTrue(panelField + " shows", panel.isShown() && panel.getWidth() > 0);
                // The panel and the globe share a parent: its bounds in the globe's pixels.
                Rect covered = new Rect(panel.getLeft() - globe.getLeft(), panel.getTop() - globe.getTop(),
                        panel.getRight() - globe.getLeft(), panel.getBottom() - globe.getTop());
                float[] at = globe.selectedOnScreen();
                float x = at[0], y = at[1], fit = at[3];
                String where = panelField + ": " + code + " drawn at " + Arrays.toString(at) + ", panel " + covered;
                assertTrue(where + ": on the near side", at[2] > 0);
                assertTrue(where + ": its centre is on screen", x >= 0 && x <= globe.getWidth() && y >= 0 && y <= globe.getHeight());
                assertTrue(where + ": its centre is under the panel", !covered.contains((int) x, (int) y));
                // The circle it's zoomed to fill stays clear of the panel too, so the whole country shows.
                float dx = Math.max(Math.max(covered.left - x, 0), x - covered.right);
                float dy = Math.max(Math.max(covered.top - y, 0), y - covered.bottom);
                assertTrue(where + ": the country reaches under the panel", Math.hypot(dx, dy) >= fit);
                if (code.equals("US")) { // zoomed out all the way: the globe itself stays beside the panel, on screen
                    float cx = at[4], r = at[6];
                    assertTrue(where + ": the globe runs off the screen or under the panel",
                            cx + r <= globe.getWidth() + 1 && cx - r >= covered.right - 1);
                }
            });
        }
    }
}
