package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stream health in multi-view, with two real channels: one set of readings, for the highlighted stream, named,
 * in the chosen corner of the whole screen (not of a stream), and it moves on with the highlight.
 */
@RunWith(AndroidJUnit4.class)
public class HealthTileTest {

    @Test
    public void multiViewShowsOneTileForTheHighlightedStreamInTheScreensCorner() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the channel list never loaded",
                    Reach.waitFor(scenario, a -> ((TvRepository) Reach.field(a, "tv")).data() != null));
            AtomicReference<String> health = new AtomicReference<>(), corner = new AtomicReference<>();
            scenario.onActivity(a -> {
                SharedPreferences prefs = (SharedPreferences) Reach.field(a, "prefs");
                health.set(prefs.getString("set_health", null));
                corner.set(prefs.getString("set_healthCorner", null));
                prefs.edit().putString("set_health", "on").putString("set_healthCorner", "top-right").commit();
            });
            try {
                List<Channel> two = new ArrayList<>();
                scenario.onActivity(a -> {
                    // Channels with one stream each, so nothing asks which stream to play.
                    for (Channel c : ((TvRepository) Reach.field(a, "tv")).data().all) {
                        if (c.sources.size() == 1 && !c.sources.get(0).geoBlocked) two.add(c);
                        if (two.size() == 2) break;
                    }
                    Reach.call(a, "play", two, 0, true);
                    Reach.call(a, "addMultiViewStream", two, 1);
                });
                assertTrue("multi-view didn't start", Reach.waitFor(scenario, a -> (int) Reach.field(a, "splitCount") == 2
                        && ((View) Reach.field(a, "healthTile")).getWidth() > 0));

                List<String> seen = new ArrayList<>();
                scenario.onActivity(a -> {
                    View root = (View) Reach.field(a, "root");
                    List<TextView> tiles = new ArrayList<>();
                    tiles(root, tiles);
                    assertEquals("one set of readings on screen, not one a stream", 1, tiles.size());
                    TextView tile = tiles.get(0);
                    assertSame("the readings belong to the screen, not to a stream", root, tile.getParent());
                    // In the top-right corner of the screen: as close to its edges as to each other.
                    int right = root.getWidth() - tile.getRight();
                    assertTrue("not at the screen's right edge: " + right + " px away", right > 0 && right < root.getWidth() / 20);
                    assertTrue("not at the screen's top: " + tile.getTop() + " px down", tile.getTop() > 0 && tile.getTop() < root.getHeight() / 10);
                    assertSame("they are for the highlighted stream", Reach.call(a, "active"), Reach.field(a, "healthPane"));
                    seen.add(tile.getText().toString());

                    Reach.call(a, "showSplitBar");
                    Object before = Reach.call(a, "active");
                    for (int dir = 0; dir < 4 && Reach.call(a, "active") == before; dir++) Reach.call(a, "moveSplitFocus", dir);
                    assertNotEquals("the highlight didn't move", before, Reach.call(a, "active"));
                    assertSame("they move on with the highlight", Reach.call(a, "active"), Reach.field(a, "healthPane"));
                    seen.add(tile.getText().toString());
                });
                assertTrue(seen.get(0), seen.get(0).contains("\n" + two.get(0).name + "\n"));
                assertTrue(seen.get(1), seen.get(1).contains("\n" + two.get(1).name + "\n"));

                scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
                scenario.onActivity(a -> {
                    List<TextView> tiles = new ArrayList<>();
                    tiles((View) Reach.field(a, "root"), tiles);
                    assertEquals(1, tiles.size());
                    String text = tiles.get(0).getText().toString();
                    assertTrue("one stream: no name needed", !text.contains(two.get(0).name) && !text.contains(two.get(1).name));
                });
            } finally {
                scenario.onActivity(a -> {
                    SharedPreferences.Editor e = ((SharedPreferences) Reach.field(a, "prefs")).edit();
                    if (health.get() == null) e.remove("set_health"); else e.putString("set_health", health.get());
                    if (corner.get() == null) e.remove("set_healthCorner"); else e.putString("set_healthCorner", corner.get());
                    e.commit();
                });
            }
        }
    }

    /** Every Stream health tile showing under a view. */
    private static void tiles(View v, List<TextView> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith("Stream health ")) out.add((TextView) v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) tiles(((ViewGroup) v).getChildAt(i), out);
        }
    }
}
