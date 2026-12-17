package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Getting about on the globe with the arrow keys, on the real map and with the real TV catalog. */
@RunWith(AndroidJUnit4.class)
public class GlobeHopsTest {

    private static final String[] ARROWS = {"▲", "▶", "▼", "◀"};

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** From every country, the opposite arrow undoes a hop, and undoes a longer way back step by step. */
    @Test
    public void theOppositeArrowGoesBack() throws Exception {
        List<String> codes = codesOnTheMap();
        Reach.onMain(() -> {
            GlobeView globe = globe(codes);
            int hops = 0;
            for (String from : codes) {
                for (int dir = 0; dir < 4; dir++) {
                    globe.selectCode(from, false);
                    if (!globe.move(dir)) continue;
                    hops++;
                    String there = globe.selected().code;
                    assertNotEquals(from + " " + ARROWS[dir] + " went nowhere", from, there);
                    assertTrue(globe.move((dir + 2) % 4));
                    assertEquals(from + " " + ARROWS[dir] + " " + there + " " + ARROWS[(dir + 2) % 4], from, globe.selected().code);
                }
            }
            assertTrue("only " + hops + " hops", hops > 3 * codes.size());

            globe.selectCode("PT", false);
            List<String> way = new ArrayList<>();
            int[] dirs = {1, 1, 0, 1};
            for (int dir : dirs) {
                way.add(globe.selected().code);
                assertTrue(globe.move(dir));
            }
            for (int i = dirs.length - 1; i >= 0; i--) {
                assertTrue(globe.move((dirs[i] + 2) % 4));
                assertEquals("step " + i + " of " + way, way.get(i), globe.selected().code);
            }
            return null;
        });
    }

    /** A country chosen from the list starts afresh: the arrows don't lead back to where the globe was before. */
    @Test
    public void choosingACountryForgetsTheWayThere() throws Exception {
        List<String> codes = codesOnTheMap();
        Reach.onMain(() -> {
            GlobeView globe = globe(codes);
            globe.selectCode("FR", false);
            assertTrue(globe.move(1));
            globe.selectCode("JP", false);
            assertTrue(globe.move(3));
            assertEquals("west of Japan", "KR", globe.selected().code);
            return null;
        });
    }

    /**
     * Every place with TV channels is on the globe, as are the small ones with only radio stations; and the arrows lead
     * to each of them from any other, with every country lit and with only those that have TV channels.
     */
    @Test
    public void theArrowsLeadToEveryPlaceWithChannels() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<String> codes = codesOnTheMap();
            List<String> withTv = new ArrayList<>();
            TreeSet<String> missing = Reach.read(scenario, a -> {
                TreeSet<String> m = new TreeSet<>();
                int countries = 0;
                withTv.clear();
                for (Group g : ((TvRepository) Reach.field(a, "tv")).data().countries) {
                    if (g.type != Group.COUNTRY) continue;
                    countries++;
                    String code = (String) Reach.call(a, "globeCode", g.id);
                    if (codes.contains(code)) withTv.add(code);
                    else m.add(code);
                }
                assertTrue("only " + countries + " countries", countries > 100);
                return m;
            });
            missing.remove("ZZ"); // channels of no one country
            assertEquals("TV countries the globe lacks", "[]", missing.toString());
            for (String code : new String[]{"GF", "GP", "MQ", "BQ", "RE", "YT", "GI", "CX", "CC"}) {
                assertTrue(code + " isn't on the globe", codes.contains(code));
            }
            assertEquals("no way to, with every country lit", "[]", unreached(codes).toString());
            assertEquals("no way to, with the TV countries lit", "[]", unreached(withTv).toString());
        }
    }

    /** Holding an arrow hops at a pace the eye can follow, not at the remote's; and a hop keeps the filter chips it doesn't change. */
    @Test
    public void aHeldArrowHopsCalmly() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> Reach.call(a, "showGlobe", "PT"));
            assertTrue("the globe never turned to Portugal", Reach.waitFor(scenario, a -> (boolean) Reach.call(a, "globeShowing")
                    && "PT".equals(code(a)), 60_000));
            try {
                View[] chips = new View[2];
                String[] flag = new String[1];
                scenario.onActivity(a -> {
                    LinearLayout row = (LinearLayout) Reach.field(a, "globeFilterRow");
                    chips[0] = row.getChildAt(0);
                    chips[1] = row.getChildAt(1);
                    flag[0] = ((TextView) chips[0]).getText().toString();
                });
                // Two seconds of a held ▶, as a remote repeats it: every 50 ms.
                List<String> seen = new ArrayList<>();
                scenario.onActivity(a -> {
                    long at = SystemClock.uptimeMillis();
                    for (int i = 0; i <= 40; i++) {
                        a.dispatchKeyEvent(new KeyEvent(at, at + i * 50L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, i));
                        if (seen.isEmpty() || !seen.get(seen.size() - 1).equals(code(a))) seen.add(code(a));
                    }
                    a.dispatchKeyEvent(new KeyEvent(at, at + 2000, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT, 0));
                });
                assertTrue("hops in two seconds: " + seen, seen.size() >= 6 && seen.size() <= 11);
                // Presses are never held back, however quick.
                String last = seen.get(seen.size() - 1), before = seen.get(seen.size() - 2);
                scenario.onActivity(a -> {
                    long at = SystemClock.uptimeMillis();
                    a.dispatchKeyEvent(new KeyEvent(at, at, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, 0));
                    a.dispatchKeyEvent(new KeyEvent(at, at + 10, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT, 0));
                    assertEquals("◀ from " + last, before, code(a));

                    LinearLayout row = (LinearLayout) Reach.field(a, "globeFilterRow");
                    assertNotEquals("the country's flag", flag[0], ((TextView) row.getChildAt(0)).getText().toString());
                    assertTrue(row.getChildAt(0).getContentDescription().toString().contains(((Group) Reach.call(a, "globeCountry")).name()));
                    assertSame("the country's chip was made again", chips[0], row.getChildAt(0));
                    assertSame("the category's chip was made again", chips[1], row.getChildAt(1));
                });
            } finally {
                scenario.onActivity(a -> Reach.call(a, "hideGlobe"));
            }
        }
    }

    /**
     * While the map loads for the globe in Stats, Stats stays, and a page opened meanwhile isn't covered by it; another
     * globe asked for meanwhile is the one that opens.
     */
    @Test
    public void theGlobeWaitsForItsMap() {
        Runnable restore = Reach.keepPlays();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> {
                for (Channel c : Reach.channels(a, c -> "US".equals(c.country), 2)) ((Stats) Reach.field(a, "stats")).add(c, null, null, 3_600_000L);
                Reach.call(a, "showStats");
            });
            scenario.onActivity(a -> {
                assertNotSame("the map is loaded already", true, ((GlobeView) Reach.field(a, "globe")).isLoaded());
                Reach.call(a, "showExploredGlobe");
                assertTrue("Stats went before the globe came", (boolean) Reach.call(a, "statsShowing"));
                assertEquals("the globe isn't Stats' yet", false, Reach.field(a, "globeFromStats"));
                Reach.call(a, "closeStats");
                Reach.call(a, "showSettings");
            });
            waitForMap(scenario);
            scenario.onActivity(a -> {
                assertTrue("Settings stays in front", (boolean) Reach.call(a, "settingsShowing") && !(boolean) Reach.call(a, "globeShowing"));
                assertEquals(false, Reach.field(a, "globeFromStats"));
                Reach.call(a, "hideSettings");

                // The map gone again: Stats' globe is asked for, then the menu's, then Stats' once more.
                Reach.set(Reach.field(a, "globe"), "loaded", false);
                Reach.call(a, "showStats");
                Reach.call(a, "showExploredGlobe");
                Reach.call(a, "closeStats");
                Reach.call(a, "showGlobe", "JP");
            });
            waitForMap(scenario);
            scenario.onActivity(a -> {
                assertTrue("the menu's globe opens", (boolean) Reach.call(a, "globeShowing") && !(boolean) Reach.field(a, "globeFromStats"));
                assertEquals("JP", code(a));
                Reach.call(a, "hideGlobe");

                Reach.set(Reach.field(a, "globe"), "loaded", false);
                Reach.call(a, "showGlobe", "JP");
                Reach.call(a, "showStats");
                Reach.call(a, "showExploredGlobe");
            });
            waitForMap(scenario);
            scenario.onActivity(a -> {
                assertTrue("Stats' globe opens, Stats under it gone", (boolean) Reach.call(a, "globeShowing")
                        && (boolean) Reach.field(a, "globeFromStats") && !(boolean) Reach.call(a, "statsShowing"));
                assertEquals("on the country at the top of its list", "US", code(a));
                Reach.call(a, "hideGlobe");
                assertTrue("back in Stats", (boolean) Reach.call(a, "statsShowing"));
                Reach.call(a, "closeStats");
            });
        } finally {
            restore.run();
        }
    }

    private static void waitForMap(ActivityScenario<MainActivity> scenario) {
        assertTrue("the map never loaded", Reach.waitFor(scenario, a -> !(boolean) Reach.field(a, "globeLoading"), 30_000));
    }

    /** The countries that no arrows lead to, starting from the first and choosing among these only. */
    private static TreeSet<String> unreached(List<String> codes) throws Exception {
        return Reach.onMain(() -> {
            GlobeView globe = globe(codes);
            TreeSet<String> left = new TreeSet<>(codes);
            List<String> at = new ArrayList<>(codes.subList(0, 1));
            left.remove(codes.get(0));
            for (int i = 0; i < at.size(); i++) {
                for (int dir = 0; dir < 4; dir++) {
                    globe.selectCode(at.get(i), false);
                    if (globe.move(dir) && left.remove(globe.selected().code)) at.add(globe.selected().code);
                }
            }
            return left;
        });
    }

    private static String code(MainActivity a) {
        GlobeView.Country c = ((GlobeView) Reach.field(a, "globe")).selected();
        return c == null ? null : c.code;
    }

    /** A globe of its own on which all these countries can be chosen. */
    private static GlobeView globe(List<String> codes) throws Exception {
        GlobeView globe = new GlobeView(InstrumentationRegistry.getInstrumentation().getTargetContext());
        globe.load();
        Map<String, Group> all = new HashMap<>();
        for (String code : codes) all.put(code, new Group(Group.COUNTRY, code, code, 0));
        globe.setGroups(all);
        return globe;
    }

    private static List<String> codesOnTheMap() {
        try (java.io.InputStream in = InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets().open("countries.json")) {
            JSONArray a = new JSONArray(new String(Util.readAll(in, 1 << 24), "UTF-8"));
            List<String> codes = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) codes.add(a.getJSONObject(i).getString("c"));
            return codes;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
