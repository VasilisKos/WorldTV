package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Changing channel, with real channels, does no work it doesn't need: the companion website doesn't fetch its
 * settings again, the Guide isn't worked out again (nor twice on opening), and a stream from a group isn't written
 * down again.
 */
@RunWith(AndroidJUnit4.class)
public class QuietRefreshTest {

    /**
     * What each test changed in the stored settings (Recent above all), put back once WorldTV has closed: a channel
     * still starting, or skipping to the next, could write Recent again after an earlier restore.
     */
    private final List<Runnable> putBack = new ArrayList<>();

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @After
    public void restoreSettings() {
        for (int i = putBack.size() - 1; i >= 0; i--) putBack.get(i).run();
    }

    /** Recent and the groups show in the website's settings only as counts: reordering Recent changes neither. */
    @Test
    public void changingChannelLeavesTheWebsitesSettingsRevision() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            int port = Reach.websitePort(scenario);
            AtomicReference<List<Channel>> two = new AtomicReference<>();
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "recents"));
            AtomicInteger recentWrites = new AtomicInteger();
            SharedPreferences.OnSharedPreferenceChangeListener watch = (p, key) -> {
                if ("recents".equals(key)) recentWrites.incrementAndGet();
            };
            try {
                // Recent keeps only what really played (once it is ready), so each is waited for until it does.
                scenario.onActivity(a -> two.set(Reach.singleStreamChannels(a, 40)));
                Channel first = playUntilInRecent(scenario, two.get(), null);
                playUntilInRecent(scenario, two.get(), first); // both in Recent now
                // The update check at start changes the Check for updates row the website shows ("Check", then "Up
                // to date"): a real change, so it is let finish before the revision is read.
                Reach.waitForUpdateCheck(scenario);
                // The page fetches the settings when they change, as Recent just did: it notes what they show then.
                assertTrue(new JSONObject(page(port, "/settings.json", null)).has("sections"));
                String[] before = status(port);
                scenario.onActivity(a -> prefs.registerOnSharedPreferenceChangeListener(watch));
                // Back to the first: Recent is reordered, not longer.
                assertEquals(first.key(), playUntilInRecent(scenario, java.util.Collections.singletonList(first), null).key());
                String[] after = status(port);
                assertTrue("Recent should have been written: the test changes nothing otherwise", recentWrites.get() > 0);
                assertEquals("the settings revision moved for a channel change", before[0], after[0]);
                assertEquals("My channels didn't change either", before[1], after[1]);
            } finally {
                prefs.unregisterOnSharedPreferenceChangeListener(watch);
            }
        }
    }

    /** The ▶ moves to the channel tuned, without the Guide's rows being worked out again. */
    @Test
    public void zappingWithTheGuideOpenDoesNotFillItAgain() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.openGuide(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "recents"));
            int[] fills = new int[2];
            AtomicReference<Channel> tuned = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    List<Channel> rows = Reach.guideChannels(a);
                    ((ListView) Reach.field(a, "guideList")).setSelection(0); // row 1 in view
                    Reach.call(a, "play", rows, 0, false);
                    fills[0] = (int) Reach.field(a, "guideFillCount");
                    Reach.call(a, "play", rows, 1, false);
                    tuned.set(rows.get(1));
                    fills[1] = (int) Reach.field(a, "guideFillCount");
                });
                assertEquals("the Guide was filled again for a channel change", fills[0], fills[1]);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync(); // the rows are bound again
                SystemClock.sleep(500);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                AtomicReference<String> name = new AtomicReference<>();
                scenario.onActivity(a -> {
                    ListView list = (ListView) Reach.field(a, "guideList");
                    int child = 1 - list.getFirstVisiblePosition();
                    if (child >= 0 && child < list.getChildCount()) {
                        name.set(((TextView) Reach.field(list.getChildAt(child).getTag(), "name")).getText().toString());
                    }
                });
                assertEquals("the ▶ should be on the channel tuned", "▶  " + tuned.get().name, name.get());
            } finally {
                scenario.onActivity(a -> Reach.call(a, "hideGuide"));
            }
        }
    }

    /**
     * Opening the Guide fills it once: with its index already read and fresh, asking for the index again (as opening
     * does) changes nothing, so it doesn't fill the Guide a second time.
     */
    @Test
    public void openingTheGuideFillsItOnce() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.openGuide(scenario);
            // Settled: the guides of the rows on screen have all arrived (each fills it again, as it should).
            assertNotNull("the Guide never stopped filling", Reach.waitForQuiet(
                    () -> Reach.read(scenario, a -> (int) Reach.field(a, "guideFillCount")), 3_000, 300_000));
            int[] fills = new int[2];
            AtomicReference<java.util.concurrent.ExecutorService> work = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "hideGuide");
                    fills[0] = (int) Reach.field(a, "guideFillCount");
                    work.set((java.util.concurrent.ExecutorService) Reach.field(Reach.field(a, "guide"), "work"));
                    Reach.call(a, "showGuide");
                });
                // The index asked for on opening has been dealt with, and whatever it posted has run.
                work.get().submit(() -> { }).get(30, TimeUnit.SECONDS);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(400); // past the Guide's 150 ms between fills
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> fills[1] = (int) Reach.field(a, "guideFillCount"));
            } finally {
                scenario.onActivity(a -> Reach.call(a, "hideGuide"));
            }
            assertEquals("fills on opening the Guide", 1, fills[1] - fills[0]);
        }
    }

    /** The group's entry holds the stream: tuning it again from the group writes nothing. */
    @Test
    public void tuningAGroupStreamAgainWritesNothing() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            SharedPreferences state = Reach.prefs("worldtv_state"), prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(state, "streamChoices", "last"));
            putBack.add(Reach.keep(prefs, "recents"));
            AtomicReference<Channel> several = new AtomicReference<>(), other = new AtomicReference<>();
            scenario.onActivity(a -> {
                several.set(first(Reach.channels(a, c -> c.sources.size() >= 2 && Reach.unblocked(c), 1)));
                other.set(first(Reach.singleStreamChannels(a, 1)));
            });
            assertNotNull("no channel with two streams", several.get());
            assertNotNull("no channel with one stream", other.get());
            Channel tied = several.get().withStream(several.get().sources.get(1).url); // as a group holds it
            assertEquals(1, tied.groupStream());
            List<String> written = Collections.synchronizedList(new ArrayList<>());
            SharedPreferences.OnSharedPreferenceChangeListener watch = (p, key) -> written.add(key);
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "play", Collections.singletonList(tied), 0, false);
                    // Another channel's stream chosen since: the group's isn't the newest choice any more.
                    Reach.call(a, "rememberStream", other.get(), 0, true);
                    state.registerOnSharedPreferenceChangeListener(watch);
                    Reach.call(a, "play", Collections.singletonList(tied), 0, false); // from the group again
                    state.unregisterOnSharedPreferenceChangeListener(watch);
                    assertEquals("the stream played", 1, (int) Reach.field(Reach.call(a, "active"), "sourceIndex"));
                });
                assertEquals("worldtv_state was written", Collections.emptyList(), written);
            } finally {
                state.unregisterOnSharedPreferenceChangeListener(watch);
            }
        }
    }

    /**
     * The website itself, in a real web view: a part is fetched only when its revision moves (not for Recent
     * reordered, whose count is all the settings show, even as the first write since WorldTV started), drawn again
     * only when it changed, a change made on the page costs one fetch of the settings, and the "reconnecting" text
     * is left alone while the TV answers.
     */
    @Test
    public void theWebsiteFetchesAndDrawsOnlyWhatChanged() throws Exception {
        SharedPreferences prefs = Reach.prefs("worldtv");
        putBack.add(Reach.keep(prefs, "recents"));
        putBack.add(Reach.keep(prefs, "set_previewSound"));
        // Two TV channels in Recent, written before WorldTV starts again below: there, nothing has been written yet
        // when the page first loads, as when a TV is switched on.
        try (ActivityScenario<MainActivity> setup = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(setup);
            setup.onActivity(a -> {
                Recents r = (Recents) Reach.field(a, "recents");
                if (r.list(false, 2).size() < 2) for (Channel c : Reach.singleStreamChannels(a, 2)) r.add(c);
            });
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            int port = Reach.websitePort(scenario);
            AtomicReference<BackupServer> server = new AtomicReference<>();
            AtomicReference<BackupServer.Site> real = new AtomicReference<>();
            AtomicReference<WebView> web = new AtomicReference<>();
            AtomicReference<String> stream = new AtomicReference<>();
            CountingSite counting = new CountingSite();
            String key = null;
            scenario.onActivity(a -> {
                server.set((BackupServer) Reach.field(a, "backupServer"));
                real.set(server.get().site);
                counting.real = real.get();
                server.get().site = counting;
                stream.set(Reach.singleStreamChannels(a, 1).get(0).sources.get(0).url);
                WebView w = new WebView(a);
                w.getSettings().setJavaScriptEnabled(true);
                a.addContentView(w, new ViewGroup.LayoutParams(640, 480));
                w.loadUrl("http://127.0.0.1:" + port + "/worldtv");
                web.set(w);
            });
            try {
                // A channel of my own, so My channels has rows to keep.
                String added = page(port, "/channels/add", new JSONObject().put("link", stream.get()).put("name", "Quiet refresh test").toString());
                assertTrue(added, new JSONObject(added).getBoolean("ok"));
                assertTrue("the page never showed the channel added", Reach.waitUntil(() ->
                        js(scenario, web.get(), "document.getElementById('mine').textContent.includes('Quiet refresh test')").equals("true"), 30_000));
                key = keyOf(real.get().channels(), "Quiet refresh test");
                // The update check at start changes the Check for updates row the page shows: let it finish first.
                Reach.waitForUpdateCheck(scenario);
                assertTrue("the page never fetched the settings as they are", Reach.waitUntil(() -> js(scenario, web.get(),
                        "revision.settings").equals("\"" + real.get().revisions().settings() + "\""), 30_000));
                SystemClock.sleep(1_000);

                // Nothing changes: nothing is fetched again. Recent is reordered meanwhile (as playing a channel from
                // it does): its count, all the settings show of it, stays the same.
                int settings = counting.settings.get(), channels = counting.channels.get();
                scenario.onActivity(a -> {
                    Recents r = (Recents) Reach.field(a, "recents");
                    r.add(r.list(false, 2).get(1));
                });
                SystemClock.sleep(11_000); // two polls
                assertEquals("settings fetched with nothing changed", settings, counting.settings.get());
                assertEquals("My channels fetched with nothing changed", channels, counting.channels.get());

                // The reconnecting text is left alone while the TV answers.
                js(scenario, web.get(), "window.offtWrites=0;new MutationObserver(()=>window.offtWrites++)"
                        + ".observe(document.getElementById('offt'),{childList:true,characterData:true,subtree:true});1");
                SystemClock.sleep(2_000);
                assertEquals("the hidden reconnecting text was written", "0", js(scenario, web.get(), "window.offtWrites"));

                // My channels' revision moves without anything new: fetched, not drawn again (a focused Remove keeps focus).
                js(scenario, web.get(), "window.firstRow=document.getElementById('mine').firstChild;1");
                scenario.onActivity(a -> counting.real.revisions().stored("custom", -1, -1));
                assertTrue("My channels weren't fetched after their revision moved",
                        Reach.waitUntil(() -> counting.channels.get() > channels, 30_000));
                SystemClock.sleep(1_000);
                assertEquals("My channels were drawn again with nothing new", "true",
                        js(scenario, web.get(), "window.firstRow===document.getElementById('mine').firstChild"));
                assertEquals("settings fetched for My channels", settings, counting.settings.get());

                // A change on the page: its settings are fetched once, not again at the next poll.
                String now = js(scenario, web.get(), "(settings.flatMap(s=>s.rows).find(r=>r.id==='previewSound')||{}).now");
                assertTrue("no Sound in the preview row: " + now, now.equals("\"on\"") || now.equals("\"off\""));
                int before = counting.settings.get();
                js(scenario, web.get(), "window.changed=false;change('/settings/set',{id:'previewSound',value:"
                        + (now.equals("\"on\"") ? "'off'" : "'on'") + "}).then(()=>window.changed=true);1");
                assertTrue("the change never finished", Reach.waitUntil(() -> js(scenario, web.get(), "window.changed").equals("true"), 30_000));
                assertEquals("one fetch of the settings for the change", before + 1, counting.settings.get());
                SystemClock.sleep(7_000); // the next poll
                assertEquals("the settings were fetched again after the change", before + 1, counting.settings.get());
            } finally {
                if (key != null) real.get().remove(key);
                scenario.onActivity(a -> {
                    server.get().site = real.get();
                    WebView w = web.get();
                    if (w != null) {
                        ((ViewGroup) w.getParent()).removeView(w);
                        w.destroy();
                    }
                });
            }
        }
    }

    /** Counts what the website fetches, passing everything on to the app's own. */
    private static final class CountingSite implements BackupServer.Site {
        volatile BackupServer.Site real;
        final AtomicInteger settings = new AtomicInteger(), channels = new AtomicInteger();

        @Override public BackupServer.Revisions revisions() { return real.revisions(); }
        @Override public String settings() throws IOException { settings.incrementAndGet(); return real.settings(); }
        @Override public String stats() throws IOException { return real.stats(); }
        @Override public String library() throws IOException { return real.library(); }
        @Override public boolean set(String id, String value) throws IOException { return real.set(id, value); }
        @Override public boolean run(String id) throws IOException { return real.run(id); }
        @Override public String channels() throws IOException { channels.incrementAndGet(); return real.channels(); }
        @Override public int add(boolean radio, List<Channel> found) throws IOException { return real.add(radio, found); }
        @Override public boolean remove(String key) throws IOException { return real.remove(key); }
    }

    /**
     * Plays the first of {@code from} (other than {@code not}, and not first in Recent already) that really plays:
     * Recent records a channel once it does. @return that channel
     */
    private static Channel playUntilInRecent(ActivityScenario<MainActivity> scenario, List<Channel> from, Channel not) {
        for (int i = 0; i < from.size(); i++) {
            Channel c = from.get(i);
            String[] front = {null};
            scenario.onActivity(a -> front[0] = firstRecent(a));
            if (not != null && c.key().equals(not.key()) || c.key().equals(front[0])) continue;
            final int at = i;
            scenario.onActivity(a -> Reach.call(a, "play", from, at, false));
            if (Reach.waitFor(scenario, a -> c.key().equals(firstRecent(a)), 20_000)) return c;
        }
        throw new AssertionError("none of " + from.size() + " channels played");
    }

    /** The newest TV channel in Recent, or "". */
    private static String firstRecent(MainActivity a) {
        List<Channel> r = ((Recents) Reach.field(a, "recents")).list(false, 1);
        return r.isEmpty() ? "" : r.get(0).key();
    }

    private static Channel first(List<Channel> found) {
        return found.isEmpty() ? null : found.get(0);
    }

    /** What the page asks every few seconds: the settings and My channels revisions. */
    private static String[] status(int port) throws IOException {
        String[] both = page(port, "/status", null).split(" ");
        assertEquals("two revisions", 2, both.length);
        return both;
    }

    /** What the website answers the page at path: a GET, or with json a POST of it. */
    private static String page(int port, String path, String json) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/worldtv" + path).openConnection();
        c.setRequestProperty("X-WorldTV-Page", "1");
        if (json != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        }
        try (InputStream in = c.getInputStream()) {
            return new String(Util.readAll(in, 1_000_000), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private static String keyOf(String channels, String name) throws Exception {
        JSONObject d = new JSONObject(channels);
        for (String list : new String[]{"tv", "radio"}) {
            for (int i = 0; i < d.getJSONArray(list).length(); i++) {
                JSONObject c = d.getJSONArray(list).getJSONObject(i);
                if (c.getString("name").equals(name)) return c.getString("key");
            }
        }
        throw new AssertionError("not in My channels: " + name);
    }

    /** Runs a script in the page and returns its result as JSON text. */
    private static String js(ActivityScenario<MainActivity> scenario, WebView w, String script) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        scenario.onActivity(a -> w.evaluateJavascript(script, r -> {
            result.set(r);
            done.countDown();
        }));
        try {
            assertTrue("the page didn't answer", done.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
        return result.get();
    }
}
