package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Verifies the seven performance optimizations on pure JVM logic: Guide reverse file index and arrival tracking,
 * O(1)/O(N) Guide selection preservation, allocation-free radio genre counting, cached {@link Channel#meta()},
 * single-save batched {@link ChannelGroups#setStreams}, and {@link PendingImages#keep}.
 */
public class PerformanceOptimizationTest {

    @After
    public void resetGlobals() {
        Channel.hidden = Channel.NONE;
        I18n.set("en");
        I18n.catalogCountryNames(Collections.emptyMap());
    }

    @Test
    public void guideIndexesChannelsByFileAndTracksArrivedFiles() throws Exception {
        File dir = Fakes.tempDir();
        // Alpha appears in two feeds inside a.xml (must not be duplicated in channelsInFile) and also in b.xml.
        String indexText = "Alpha.us\tHD\thttps://example.org/a.xml\tA1\n"
                + "Alpha.us\tSD\thttps://example.org/a.xml\tA2\n"
                + "Alpha.us\tAlt\thttps://example.org/b.xml\tA3\n"
                + "Charlie.us\t\thttps://example.org/b.xml\tC1\n";
        Files.write(new File(dir, "guides.txt").toPath(), indexText.getBytes(StandardCharsets.UTF_8));
        Guide guide = new Guide(dir);
        try {
            Channel alpha = Fakes.channel("Alpha.us", "Alpha", "https://example.org/a.m3u8");
            Channel bravo = Fakes.channel("Bravo.us", "Bravo", "https://example.org/b.m3u8");
            Channel charlie = Fakes.channel("Charlie.us", "Charlie", "https://example.org/c.m3u8");
            List<Channel> all = Arrays.asList(alpha, bravo, charlie);

            CountDownLatch loaded = new CountDownLatch(1);
            guide.loadIndex(loaded::countDown, e -> { throw new AssertionError(e); });
            assertTrue(loaded.await(5, TimeUnit.SECONDS));

            assertEquals(Arrays.asList("https://example.org/a.xml", "https://example.org/b.xml"), guide.filesFor(all));
            assertEquals(Collections.singletonList(alpha), guide.channelsInFile(all, "https://example.org/a.xml"));
            assertEquals(Arrays.asList(alpha, charlie), guide.channelsInFile(all, "https://example.org/b.xml"));
            assertTrue(guide.channelsInFile(all, "https://example.org/missing.xml").isEmpty());

            long now = System.currentTimeMillis();
            assertTrue(guide.fileNeedsCheck("https://example.org/a.xml", now));
            guide.put("https://example.org/a.xml", Collections.emptyMap(), now, guide.aheadMs());
            assertFalse(guide.fileNeedsCheck("https://example.org/a.xml", now));

            // Requesting an uncached file records it in arrivedFiles once it finishes (even on network error).
            CountDownLatch arrived = new CountDownLatch(1);
            guide.requestFile("https://127.0.0.1:1/fail.xml", arrived::countDown);
            assertTrue(arrived.await(5, TimeUnit.SECONDS));
            assertEquals(Collections.singleton("https://127.0.0.1:1/fail.xml"), guide.drainArrivedFiles());
            assertTrue("drain must clear pending arrivals", guide.drainArrivedFiles().isEmpty());

            // While the Guide is closed nothing drains them: a file arriving again and again is held once.
            java.lang.reflect.Field failedAt = Guide.class.getDeclaredField("failedAt");
            failedAt.setAccessible(true);
            for (int i = 0; i < 3; i++) {
                ((java.util.Map<?, ?>) failedAt.get(guide)).clear(); // tried again, as after the retry wait
                CountDownLatch again = new CountDownLatch(1);
                guide.requestFile("https://127.0.0.1:1/fail.xml", again::countDown);
                assertTrue(again.await(5, TimeUnit.SECONDS));
            }
            java.lang.reflect.Field held = Guide.class.getDeclaredField("arrivedFiles");
            held.setAccessible(true);
            assertEquals("a file that arrived three times is held three times", 1, ((java.util.Collection<?>) held.get(guide)).size());
            guide.drainArrivedFiles();

            int beforeReset = guide.scheduleReset();
            guide.clearSchedules();
            assertTrue(guide.scheduleReset() > beforeReset);

            guide.forgetChannels();
            assertEquals(Arrays.asList("https://example.org/a.xml", "https://example.org/b.xml"), guide.filesFor(all));
        } finally {
            guide.shutdown();
        }
    }

    @Test
    public void preserveGuideSelectionHandlesSameSlotShiftRemovalAndLargeLists() {
        List<Channel> before = new ArrayList<>();
        for (int i = 0; i < 4000; i++) before.add(Fakes.channel("ch" + i, "Channel " + i, "https://example.org/" + i));

        // 1. O(1) same-slot fast path
        List<Channel> same = new ArrayList<>(before);
        assertEquals(1234, MainActivity.preserveGuideSelection(before, 1234, same, null));

        // 2. Shifted slot when channels are inserted above selection
        List<Channel> shifted = new ArrayList<>();
        shifted.add(Fakes.channel("new0", "AAA", "https://example.org/n0"));
        shifted.add(Fakes.channel("new1", "AAB", "https://example.org/n1"));
        shifted.addAll(before);
        assertEquals(1236, MainActivity.preserveGuideSelection(before, 1234, shifted, null));

        // 3. Selected channel and thousands after it filtered out -> finds next surviving channel in O(N)
        List<Channel> filtered = new ArrayList<>();
        for (int i = 0; i < 500; i++) filtered.add(Fakes.channel("other" + i, "Other " + i, "https://example.org/o" + i));
        filtered.add(before.get(3995));
        filtered.add(before.get(3999));
        long t0 = System.nanoTime();
        int landed = MainActivity.preserveGuideSelection(before, 100, filtered, null);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertEquals(500, landed);
        assertTrue("expected linear-time fallback, took " + elapsedMs + "ms", elapsedMs < 250);

        // 4. Empty before -> falls back to playing channel
        assertEquals(501, MainActivity.preserveGuideSelection(Collections.emptyList(), 0, filtered, before.get(3999)));

        // 5. Negative row clamps to 0; out-of-range row or empty list returns -1
        assertEquals(0, MainActivity.preserveGuideSelection(before, -1, same, null));
        assertEquals(-1, MainActivity.preserveGuideSelection(before, before.size(), same, null));
        assertEquals(-1, MainActivity.preserveGuideSelection(before, 0, Collections.emptyList(), null));
    }

    @Test
    public void nextGuideFileNeverSkipsFallbackFileWhenPreferredFileAppearsLater() throws Exception {
        File dir = Fakes.tempDir();
        // Guide.arrange sorts each channel's refs by file frequency: loaded (4) > f1 (3) > f0 (2).
        // Ch1 has [loaded, f0], Ch2 has [f1, f0].
        // So filesFor([Ch1, Ch2]) is [loaded, f0, f1] — f0 sits before Ch2's preferred f1!
        String loadedUrl = "https://example.org/loaded.xml";
        String f0Url = "https://example.org/f0.xml";
        String f1Url = "https://example.org/f1.xml";
        String indexText = "Ch1.us\t\t" + loadedUrl + "\tC1A\n"
                + "Other1.us\t\t" + loadedUrl + "\tO1\n"
                + "Other2.us\t\t" + loadedUrl + "\tO2\n"
                + "Other3.us\t\t" + loadedUrl + "\tO3\n"
                + "Ch1.us\t\t" + f0Url + "\tC1B\n"
                + "Ch2.us\t\t" + f0Url + "\tC2B\n"
                + "Ch2.us\t\t" + f1Url + "\tC2A\n"
                + "Other4.us\t\t" + f1Url + "\tO4\n"
                + "Other5.us\t\t" + f1Url + "\tO5\n";
        Files.write(new File(dir, "guides.txt").toPath(), indexText.getBytes(StandardCharsets.UTF_8));
        Guide guide = new Guide(dir);
        try {
            Channel ch1 = Fakes.channel("Ch1.us", "Ch1", "https://example.org/1.m3u8");
            Channel ch2 = Fakes.channel("Ch2.us", "Ch2", "https://example.org/2.m3u8");
            List<Channel> all = Arrays.asList(ch1, ch2);
            CountDownLatch loaded = new CountDownLatch(1);
            guide.loadIndex(loaded::countDown, e -> { throw new AssertionError(e); });
            assertTrue(loaded.await(5, TimeUnit.SECONDS));

            // Confirm ordering: loadedUrl, f0Url, f1Url (and Ch2 prefers f1Url over f0Url)
            assertEquals(Arrays.asList(loadedUrl, f0Url, f1Url), guide.filesFor(all));
            assertEquals(f1Url, guide.refs("Ch2.us").get(0).file);

            long now = System.currentTimeMillis();
            Guide.Program[] live = {new Guide.Program(now, now + 60_000, "Live")};
            guide.put(loadedUrl, Collections.singletonMap("C1A", live), now, guide.aheadMs());

            java.util.function.Function<Channel, Guide.Ref> nextCheckOf = c -> {
                for (Guide.Ref r : guide.refs(c.id)) {
                    if (guide.confirmed(r, now)) return null;
                    if (guide.needsCheck(r, now)) return r;
                }
                return null;
            };

            int[] cursor = {0};
            // First pick: Ch2's preferred file f1Url (even though cursor is at f0Url)
            assertEquals(f1Url, MainActivity.nextGuideFile(guide, all, cursor, nextCheckOf, now));

            // f1Url arrives with NO listings for Ch2 -> fallback f0Url MUST still be returned!
            guide.put(f1Url, Collections.emptyMap(), now, guide.aheadMs());
            assertEquals(f0Url, MainActivity.nextGuideFile(guide, all, cursor, nextCheckOf, now));

            // Once f0Url arrives too, no more files remain
            guide.put(f0Url, Collections.singletonMap("C2B", live), now, guide.aheadMs());
            assertNull(MainActivity.nextGuideFile(guide, all, cursor, nextCheckOf, now));
        } finally {
            guide.shutdown();
        }
    }

    @Test
    public void radioGenreCountIntoAndQueryMatchesAgreeWithFilterAndCount() {
        List<Channel> stations = new ArrayList<>();
        Channel a = new Channel(true, "a", "Jazz Café");
        a.tags = "jazz, chill";
        a.genreMask = RadioGenres.classify(a.tags);
        Channel b = new Channel(true, "b", "Classic Rock FM");
        b.tags = "rock, classic hits";
        b.genreMask = RadioGenres.classify(b.tags);
        Channel c = new Channel(true, "c", "Jazz News");
        c.tags = "jazz, news";
        c.genreMask = RadioGenres.classify(c.tags);
        stations.addAll(Arrays.asList(a, b, c));

        RadioBrowse.Query q = new RadioBrowse.Query("FR", null, "jazz", "any");
        int length = RadioGenres.RADIO_GENRES.length;
        int[] counted = RadioGenres.count(q.filter(stations));
        int[] actual = new int[length];
        int matched = 0;
        for (Channel s : stations) {
            if (q.matches(s)) {
                RadioGenres.countInto(actual, s);
                matched++;
            }
        }
        assertEquals(2, matched);
        for (int i = 0; i < length; i++) {
            String key = RadioGenres.RADIO_GENRES[i][0];
            int want = "jazz".equals(key) ? 2 : ("chill".equals(key) || "news".equals(key)) ? 1 : 0;
            assertEquals("explicit genre count " + key, want, actual[i]);
            assertEquals("count() of the filtered list " + key, want, counted[i]);
        }
    }

    @Test
    public void channelMetaCachesAcrossCallsAndInvalidatesOnEveryChange() {
        I18n.set("en");
        I18n.catalogCountryNames(Collections.singletonMap("US", "United States"));
        Channel c = new Channel(false, "demo.us", "Demo");
        c.country = "US";
        c.countryName = "US";
        c.tags = "News, Sports";
        c.sources.add(new Channel.Source("https://example.org/1.m3u8", null, null, "1080p", "East", false));
        c.sources.add(new Channel.Source("https://example.org/2.m3u8", null, null, "720p", "West", false));

        String first = c.meta();
        String second = c.meta();
        assertSame("unchanged channel meta should reuse cached String instance", first, second);
        assertTrue(first.contains("2 streams"));
        assertTrue(first.contains("1080p / 720p"));

        // In-place mutation of state captured by Channel.hidden invalidates cache
        Set<Integer> failed = new HashSet<>();
        Channel.hidden = (ch, stream) -> ch.key().equals(c.key()) && failed.contains(stream);
        assertSame("still no streams hidden -> cache valid", first, c.meta());
        failed.add(0);
        String afterHide = c.meta();
        assertNotSame(first, afterHide);
        assertFalse(afterHide.contains("2 streams"));
        assertTrue(afterHide.contains("720p"));
        assertSame("re-cached after hidden state stabilizes", afterHide, c.meta());

        // Group-tied stream caches and updates when hidden mask changes
        Channel tied = c.withStream("https://example.org/2.m3u8");
        String tiedHidden = tied.meta();
        assertSame(tiedHidden, tied.meta());
        assertTrue(tiedHidden.contains("Stream 1 of 1"));
        failed.clear();
        String tiedBoth = tied.meta();
        assertNotSame(tiedHidden, tiedBoth);
        assertTrue(tiedBoth.contains("Stream 2 of 2"));

        // Source addition invalidates
        String beforeAdd = c.meta();
        c.sources.add(new Channel.Source("https://example.org/3.m3u8", null, null, "480p", "Alt", false));
        String afterAdd = c.meta();
        assertNotSame(beforeAdd, afterAdd);
        assertTrue(afterAdd.contains("3 streams"));

        // Tag mutation invalidates
        c.tags = "Movies";
        String afterTag = c.meta();
        assertNotSame(afterAdd, afterTag);
        assertTrue(afterTag.contains("Movies"));

        // Catalog country name update invalidates
        I18n.catalogCountryNames(Collections.singletonMap("US", "USA"));
        String afterCatalog = c.meta();
        assertNotSame(afterTag, afterCatalog);
        assertTrue(afterCatalog.contains("USA"));

        // Menu language change invalidates
        I18n.set("es");
        String spanish = c.meta();
        assertNotSame(afterCatalog, spanish);
        assertSame(spanish, c.meta());
    }

    @Test
    public void setStreamsBatchesLegacyGroupMigrationIntoASingleSave() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        Channel c1 = Fakes.channel("c1", "One", "https://example.org/1a", "https://example.org/1b");
        Channel c2 = Fakes.channel("c2", "Two", "https://example.org/2a", "https://example.org/2b");
        Channel c3 = Fakes.channel("c3", "Three", "https://example.org/3a", "https://example.org/3b");
        Channel single = Fakes.channel("s1", "Single", "https://example.org/s1");

        // Legacy saved JSON with untied multi-stream entries across 2 groups, plus an untied + already-tied duplicate of c2.
        org.json.JSONArray stored = new org.json.JSONArray()
                .put(new org.json.JSONObject().put("name", "News").put("channels", new org.json.JSONArray()
                        .put(c1.toJsonWithStream())
                        .put(single.toJsonWithStream())
                        .put(c2.toJsonWithStream())
                        .put(c2.withStream("https://example.org/2b").toJsonWithStream())))
                .put(new org.json.JSONObject().put("name", "Sports").put("channels", new org.json.JSONArray()
                        .put(c3.toJsonWithStream())));
        prefs.edit().putString("groups", stored.toString()).commit();
        ChannelGroups groups = new ChannelGroups(prefs, "Favorites");

        Map<String, String> known = new HashMap<>();
        known.put(c1.key(), "https://example.org/1b");
        known.put(c2.key(), "https://example.org/2b");
        known.put(c3.key(), "https://example.org/3a");

        int writesBefore = prefs.writes;
        groups.setStreams(k -> known.getOrDefault(k, ""));
        assertEquals("expected all groups to migrate in one SharedPreferences write", 1, prefs.writes - writesBefore);

        // Order and deduplication preserved
        List<Channel> news = groups.list("News", false);
        assertEquals(3, news.size());
        assertEquals("c1", news.get(0).id);
        assertEquals(1, news.get(0).groupStream());
        assertEquals("s1", news.get(1).id);
        assertEquals("c2", news.get(2).id);
        assertEquals(1, news.get(2).groupStream());

        List<Channel> sports = groups.list("Sports", false);
        assertEquals(1, sports.size());
        assertEquals(0, sports.get(0).groupStream());

        // Reloading from prefs confirms persistence
        ChannelGroups reloaded = new ChannelGroups(prefs, "Favorites");
        assertEquals(1, reloaded.list("News", false).get(0).groupStream());
        assertEquals(1, reloaded.list("News", false).get(2).groupStream());
        assertEquals(0, reloaded.list("Sports", false).get(0).groupStream());

        // Steady state or unknown URLs must write nothing
        int writesAfter = prefs.writes;
        groups.setStreams(k -> known.getOrDefault(k, ""));
        assertEquals("already-migrated groups should write nothing", writesAfter, prefs.writes);
    }

    @Test
    public void pendingImagesKeepPreservesSubscriptionWithoutEmptyingQueue() {
        PendingImages<String> pending = new PendingImages<>();
        String key = "https://example.org/logo.png@96";

        assertTrue(pending.attach(key, "rowA", "📺", "https://example.org/fallbackA.png"));
        assertTrue("unchanged target stays attached", pending.keep(key, "rowA", "📺", "https://example.org/fallbackA.png"));
        assertTrue("queue never emptied so worker still starts", pending.start(key));

        // Second target on the same key keeps its own independent fallbackUrl.
        assertFalse("already in-flight key returns false on attach",
                pending.attach(key, "rowB", "📻", "https://example.org/fallbackB.png"));

        // Updating fallback option keeps the subscription in place
        assertTrue(pending.keep(key, "rowA", "📻", "https://example.org/fallbackA2.png"));
        assertFalse("different key is not kept", pending.keep("other@96", "rowA", "📺", null));
        assertFalse("unattached target is not kept", pending.keep(key, "rowC", "📺", null));

        Map<String, PendingImages.Options> finished = pending.finishWithOptions(key);
        assertEquals(2, finished.size());
        assertEquals("📻", finished.get("rowA").none);
        assertEquals("https://example.org/fallbackA2.png", finished.get("rowA").fallbackUrl);
        assertEquals("📻", finished.get("rowB").none);
        assertEquals("https://example.org/fallbackB.png", finished.get("rowB").fallbackUrl);

        assertFalse("after finish, keep returns false so retries can attach", pending.keep(key, "rowA", "📻", null));
        assertNull(pending.finishWithOptions(key));
    }

    @Test
    public void statsDataUsageTracksPersistsSummarizesAndClears() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        // Legacy 2-element days array loads cleanly with 0 bytes.
        int year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        int month = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1;
        String today = Stats.day(new java.util.Date());
        prefs.edit().putString("stats", "{\"days\":{\"" + today + "\":[60000,0]}}").commit();

        Stats stats = new Stats(prefs);
        assertEquals(0L, stats.totalBytes());
        stats.addBytes(false, 500_000L);
        stats.addBytes(true, 1_500_000L);
        stats.addBytes(false, -100L); // ignored
        assertEquals(500_000L, stats.totalBytes(false));
        assertEquals(1_500_000L, stats.totalBytes(true));
        assertEquals(2_000_000L, stats.totalBytes());
        assertEquals(2_000_000L, stats.lastDaysBytes(1));
        assertEquals(2_000_000L, stats.lastDaysBytes(7));
        assertEquals(2_000_000L, stats.monthBytes(year, month));
        assertEquals(2_000_000L, stats.yearBytes(year));
        assertEquals(500_000L, stats.yearBytes(year, false));
        assertEquals(1_500_000L, stats.yearBytes(year, true));

        org.json.JSONObject data = stats.summary(year).getJSONObject("data");
        // Written out as the app shows them: the website shows these strings as they are.
        assertEquals("2.0 MB", data.getString("today"));
        assertEquals("2.0 MB", data.getString("week"));
        assertEquals("2.0 MB", data.getString("month"));
        assertEquals("2.0 MB", data.getString("total"));
        assertEquals("2.0 MB", data.getString("year"));
        assertEquals("500 KB · 1.5 MB", data.getString("split"));

        // Persist and reload.
        stats.save();
        Stats reloaded = new Stats(prefs);
        assertEquals(2_000_000L, reloaded.totalBytes());
        assertEquals(500_000L, reloaded.lastDaysBytes(1, false));
        assertEquals(1_500_000L, reloaded.lastDaysBytes(1, true));

        // Lifetime totals survive even if older days are trimmed out.
        Fakes.MemoryPrefs trimmedPrefs = new Fakes.MemoryPrefs();
        trimmedPrefs.edit().putString("stats", "{\"lifetimeBytes\":[3000000000,1000000000]}").commit();
        Stats trimmed = new Stats(trimmedPrefs);
        assertEquals(4_000_000_000L, trimmed.totalBytes());

        // Formatting across decimal SI units (matching StreamHealth's Mbps/kbps).
        assertEquals("0 MB", Stats.formatBytes(0));
        assertEquals("500 KB", Stats.formatBytes(500_000L));
        assertEquals("1.5 MB", Stats.formatBytes(1_500_000L));
        assertEquals("250 MB", Stats.formatBytes(250_000_000L));
        assertEquals("2.50 GB", Stats.formatBytes(2_500_000_000L));

        // Clearing resets all data usage totals.
        reloaded.clear();
        assertEquals(0L, reloaded.totalBytes());
        assertEquals(0L, reloaded.lastDaysBytes(1));
        assertEquals(0L, new Stats(prefs).totalBytes());
    }

}
