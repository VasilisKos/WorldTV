package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.util.UnstableApi;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

/**
 * Owner (2026-12-17): when a radio station changes song, starts naming songs or stops, nothing on the screen moves:
 * not on the full-screen radio page, not in the info bar over it, not under the preview. A real station plays; the
 * songs are sent to the pane as its stream would send them.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class SongChangeTest {
    private static final String[] SONGS = {null, "Queen - Bohemian Rhapsody", null, "U2 - One", "宇多田ヒカル - First Love",
            "방탄소년단 - 봄날", "فيروز - نسم علينا الهوى",
            "Godspeed You! Black Emperor - Storm: Lift Yr. Skinny Fists, Like Antennas to Heaven… / Gathering Storm (live)"};

    // The clock check can pause a real station immediately, even while the directory is loading.
    private static void playStation(ActivityScenario<MainActivity> scenario) {
        Channel station = new Channel(true, "groovesalad", "SomaFM Groove Salad");
        station.sources.add(new Channel.Source("https://ice2.somafm.com/groovesalad-128-mp3", null, null, null, null, false));
        scenario.onActivity(a -> {
            Reach.call(a, "switchMode", true);
            Reach.call(a, "play", Collections.singletonList(station), 0, true);
        });
    }

    @org.junit.Before public void startOnMenu() {
        Reach.startOnTheMenu();
    }

    /**
     * Owner (2026-12-17): the radio page's minute shift against burn-in is too small and slow to notice: at most
     * 8 dp from its place, gliding for 3 seconds or more, and it still moves.
     */
    @Test
    public void burnInShiftIsSmallAndSlow() throws InterruptedException {
        Runnable restore = Reach.keep(Reach.prefs("worldtv"), "recents");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            playStation(scenario);
            assertTrue("the radio page never showed", Reach.waitFor(scenario, a -> ((android.view.View) Reach.field(a, "radioStageCard")).isShown()));
            float limit = Reach.read(scenario, a -> 8 * a.getResources().getDisplayMetrics().density + 0.5f);
            float most = 0;
            for (int step = 0; step < 6; step++) { // every place it goes to
                scenario.onActivity(a -> ((Runnable) Reach.field(a, "radioStageTick")).run());
                Thread.sleep(5000);
                float[] end = Reach.read(scenario, a -> {
                    android.view.View card = (android.view.View) Reach.field(a, "radioStageCard");
                    return new float[]{card.getTranslationX(), card.getTranslationY()};
                });
                assertTrue("the shift is more than 8 dp: " + end[0] + ", " + end[1], Math.abs(end[0]) <= limit && Math.abs(end[1]) <= limit);
                most = Math.max(most, Math.max(Math.abs(end[0]), Math.abs(end[1])));
            }
            assertTrue("the page never shifted", most > 1);
            scenario.onActivity(a -> assertTrue("the glide is quicker than 3 seconds",
                    ((android.view.View) Reach.field(a, "radioStageCard")).animate().getDuration() >= 3000));
            Reach.exitFullScreen(scenario);
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        } finally {
            restore.run();
        }
    }

    @Test
    public void pausedStationClockRunsOnlyWhileOnScreen() {
        Runnable restore = Reach.keep(Reach.prefs("worldtv"), "recents");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            playStation(scenario);
            scenario.onActivity(a -> {
                Reach.call(a, "togglePause", android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
                assertTrue("expected a paused station", (boolean) Reach.field(a, "paused"));
                assertTrue("clock never started", (boolean) Reach.field(a, "radioStageTickPending"));
            });
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.onActivity(a -> {
                TextView clock = (TextView) Reach.field(a, "radioStageClock");
                clock.setText("stale");
                Reach.set(a, "sleepEndAt", 1L);
                ((Runnable) Reach.field(a, "sleepTick")).run();
                assertEquals("background timer changed the clock", "stale", clock.getText().toString());
                assertEquals("background timer restarted the clock", false, Reach.field(a, "radioStageTickPending"));
            });
            scenario.moveToState(Lifecycle.State.RESUMED);
            scenario.onActivity(a -> {
                TextView clock = (TextView) Reach.field(a, "radioStageClock");
                assertTrue("clock didn't catch up", !"stale".contentEquals(clock.getText()));
                assertTrue("clock didn't restart", (boolean) Reach.field(a, "radioStageTickPending"));
            });
            Reach.exitFullScreen(scenario);
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        } finally {
            restore.run();
        }
    }

    @Test
    public void nothingMovesWhenTheSongChanges() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("no stations came", Reach.waitFor(scenario, a -> !((List<?>) Reach.field(a, "shown")).isEmpty()));
            scenario.onActivity(a -> Reach.call(a, "play", new ArrayList<>((List<?>) Reach.field(a, "shown")), 0, false));
            stays(scenario, "under the preview", "nowTrack", "nowName", "nowMeta", "hintsView");

            scenario.onActivity(a -> Reach.call(a, "enterFullscreen"));
            assertTrue("the radio page never showed", Reach.waitFor(scenario, a -> ((View) Reach.field(a, "radioStage")).isShown()));
            stays(scenario, "on the radio page", "radioStageTrack", "radioStageLogo", "radioStageName", "radioStageMeta", "radioStageClock");
            stays(scenario, "in the info bar", "radioStageTrack", "infoName", "infoMeta", "infoHint");
            // The bar lies over the page's bottom, clear of its last line, also when the page has shifted its 12 dp down.
            scenario.onActivity(a -> Reach.call(a, "showInfo"));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(a -> {
                View clock = (View) Reach.field(a, "radioStageClock"), name = (View) Reach.field(a, "infoName");
                int[] at = new int[2], bar = new int[2];
                clock.getLocationInWindow(at);
                name.getLocationInWindow(bar);
                float dp = a.getResources().getDisplayMetrics().density;
                float bottom = at[1] + clock.getHeight() - ((View) Reach.field(a, "radioStageCard")).getTranslationY() + 12 * dp;
                assertTrue("the clock ends at " + bottom + ", the info bar starts at " + bar[1], bottom <= bar[1]);
                // And about in the middle of the screen otherwise: at most twice as much room under it as over it.
                View logo = (View) Reach.field(a, "radioStageLogo"), page = (View) Reach.field(a, "radioStage");
                int[] top = new int[2];
                logo.getLocationInWindow(top);
                float over = top[1] - ((View) Reach.field(a, "radioStageCard")).getTranslationY(), under = page.getHeight() - bottom + 12 * dp;
                assertTrue("over it " + over + ", under it " + under, under <= 2 * over);
            });
        } finally {
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            }
        }
    }

    /** Where these views are is the same after each song, and the song's line shows it. */
    private static void stays(ActivityScenario<MainActivity> scenario, String where, String songLine, String... views) {
        String first = null;
        for (String song : SONGS) {
            String line = song == null ? "hidden" : "♪  " + song;
            for (int go = 0; go < 5; go++) { // again if the station named a song of its own in between
                scenario.onActivity(a -> {
                    if (Arrays.asList(views).contains("infoName")) Reach.call(a, "showInfo"); // it goes by itself after a while
                    Object pane = Reach.call(a, "active");
                    Reach.set(pane, "track", "before"); // so this one always counts as a change
                    Reach.call(pane, "onMediaMetadataChanged", new MediaMetadata.Builder().setTitle(song).build());
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                if (line.equals(Reach.read(scenario, a -> shown(a, songLine)))) break;
            }
            String at = Reach.read(scenario, a -> {
                assertEquals(where + ", the song", line, shown(a, songLine));
                StringBuilder b = new StringBuilder();
                for (String name : views) {
                    View v = (View) Reach.field(a, name);
                    int[] xy = new int[2];
                    v.getLocationInWindow(xy);
                    // The radio page shifts as a whole each minute, against burn-in: where things are within it counts.
                    View card = (View) Reach.field(a, "radioStageCard");
                    if (v.getParent() == card || v.getParent().getParent() == card) {
                        xy[0] -= Math.round(card.getTranslationX());
                        xy[1] -= Math.round(card.getTranslationY());
                    }
                    assertTrue(name + " should be laid out", v.getHeight() > 0);
                    b.append(name).append(' ').append(xy[0]).append(',').append(xy[1]).append(' ').append(v.getWidth()).append('x')
                            .append(v.getHeight()).append("; ");
                }
                return b.toString();
            });
            if (first == null) first = at;
            assertEquals(where + ", with the song " + song, first, at);
        }
    }

    private static String shown(MainActivity a, String songLine) {
        TextView line = (TextView) Reach.field(a, songLine);
        return line.isShown() ? line.getText().toString() : "hidden";
    }
}
