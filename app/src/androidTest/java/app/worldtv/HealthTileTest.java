package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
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
    /** Puts back what playing real channels changed (Recent, Stats, the last channel), once the activity has closed. */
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
    public void multiViewShowsOneTileForTheHighlightedStreamInTheScreensCorner() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            AtomicReference<Runnable> restore = new AtomicReference<>();
            scenario.onActivity(a -> {
                SharedPreferences prefs = (SharedPreferences) Reach.field(a, "prefs");
                restore.set(Reach.keep(prefs, "set_health", "set_healthCorner"));
                prefs.edit().putString("set_health", "on").putString("set_healthCorner", "top-right").commit();
            });
            try {
                List<Channel> two = Reach.playFullScreen(scenario, 2); // one stream each, so nothing asks which to play
                scenario.onActivity(a -> Reach.call(a, "addMultiViewStream", two, 1));
                assertTrue("multi-view didn't start", Reach.waitFor(scenario, a -> (int) Reach.field(a, "splitCount") == 2
                        && ((View) Reach.field(a, "healthTile")).getWidth() > 0));

                int[] dims = new int[4];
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
                    dims[0] = tile.getWidth();
                    dims[1] = tile.getHeight();
                    seen.add(tile.getText().toString());

                    Reach.call(a, "showSplitBar");
                    Object before = Reach.call(a, "active");
                    for (int dir = 0; dir < 4 && Reach.call(a, "active") == before; dir++) Reach.call(a, "moveSplitFocus", dir);
                    assertNotEquals("the highlight didn't move", before, Reach.call(a, "active"));
                    assertSame("they move on with the highlight", Reach.call(a, "active"), Reach.field(a, "healthPane"));
                    seen.add(tile.getText().toString());
                });
                // Wait for layout to settle after switching active panes and verify tile dimensions stay steady.
                assertTrue("health tile layout never settled", Reach.waitFor(scenario, a -> !((View) Reach.field(a, "healthTile")).isLayoutRequested()));
                scenario.onActivity(a -> {
                    View tile = (View) Reach.field(a, "healthTile");
                    dims[2] = tile.getWidth();
                    dims[3] = tile.getHeight();
                });
                assertEquals("stream health width must stay steady when toggling multi-view pane", dims[0], dims[2]);
                assertEquals("stream health height must stay steady when toggling multi-view pane", dims[1], dims[3]);
                assertTrue(seen.get(0), seen.get(0).contains("\n" + two.get(0).name + "\n"));
                assertTrue(seen.get(1), seen.get(1).contains("\n" + two.get(1).name + "\n"));

                scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
                assertTrue("single-stream health tile should reset minLines to 0", Reach.waitFor(scenario, a ->
                        ((TextView) Reach.field(a, "healthTile")).getMinLines() == 0));
                scenario.onActivity(a -> {
                    List<TextView> tiles = new ArrayList<>();
                    tiles((View) Reach.field(a, "root"), tiles);
                    assertEquals(1, tiles.size());
                    String text = tiles.get(0).getText().toString();
                    assertTrue("one stream: no name needed", !text.contains(two.get(0).name) && !text.contains(two.get(1).name));
                });
            } finally {
                scenario.onActivity(a -> restore.get().run());
            }
        }
    }

    /** The options and the channel pop-up cover the right side: readings there show across from them, then go back. */
    @Test
    public void readingsStepAsideForThePanelOnTheRight() {
        Runnable restore = Reach.keep(Reach.prefs("worldtv"), "set_health", "set_healthCorner");
        Reach.prefs("worldtv").edit().putString("set_health", "on").putString("set_healthCorner", "top-right").commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.playFullScreen(scenario, 1);
            for (String[] panel : new String[][]{{"showQuickMenu", "hideQuickMenu"}, {"showSplitPicker", "hideSplitPicker"}}) {
                assertTrue("the readings never showed on the right", Reach.waitFor(scenario, a -> middle(a) > 0.5f));
                scenario.onActivity(a -> {
                    if (panel[0].equals("showSplitPicker")) Reach.call(a, panel[0], false);
                    else Reach.call(a, panel[0]);
                });
                assertTrue(panel[0] + ": they should show on the left", Reach.waitFor(scenario, a -> middle(a) > 0 && middle(a) < 0.35f));
                scenario.onActivity(a -> Reach.call(a, panel[1]));
            }
            assertTrue("and go back", Reach.waitFor(scenario, a -> middle(a) > 0.5f));
            Reach.exitFullScreen(scenario);
        } finally {
            restore.run();
        }
    }

    /** Where the readings' middle is across the screen, from 0 to 1; 0 while they aren't showing. */
    private static float middle(MainActivity a) {
        View tile = (View) Reach.field(a, "healthTile"), root = (View) Reach.field(a, "root");
        if (!tile.isShown() || tile.isLayoutRequested() || tile.getWidth() == 0) return 0;
        return (tile.getLeft() + tile.getRight()) / 2f / root.getWidth();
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
