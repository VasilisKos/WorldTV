package app.worldtv;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.*;

/** Lists, indexes and failures are not read, downloaded or worked out again when nothing changed. */
public class ReloadTest {
    private ServerSocket server;
    private String base;
    /** Path → its reply: body, ETag, Last-Modified (either may be null). */
    private final Map<String, String[]> routes = new ConcurrentHashMap<>();
    /** Path → how many full (200) replies and "not modified" (304) replies it got. */
    private final Map<String, AtomicInteger> full = new ConcurrentHashMap<>(), notModified = new ConcurrentHashMap<>();
    /** Path → the conditional headers of its last request ("If-None-Match|If-Modified-Since"). */
    private final Map<String, String> asked = new ConcurrentHashMap<>();
    /** Path → how many requests of any kind (HEAD too) it got, served or not. */
    private final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();

    /** Refresh lists' interval, as the app had it: tests that change it get it back. */
    private final long maxAgeMs = TvRepository.maxAgeMs;

    @Before
    public void start() throws IOException {
        server = TestServer.start(this::answer);
        base = "http://127.0.0.1:" + server.getLocalPort();
    }

    @After
    public void stop() throws IOException {
        TvRepository.maxAgeMs = maxAgeMs;
        server.close();
    }

    /** A request that names the ETag (or, without one, the Last-Modified) it would get gets 304, like GitHub Pages. */
    private byte[] answer(TestServer.Request r) {
        String path = r.path.contains("?") ? r.path.substring(0, r.path.indexOf('?')) : r.path;
        hits.computeIfAbsent(path, k -> new AtomicInteger()).incrementAndGet();
        String[] reply = routes.get(path);
        if (reply == null) return TestServer.reply(404, "", "");
        String body = reply[0], etag = reply[1], modified = reply[2];
        String inm = r.headers.get("if-none-match"), ims = r.headers.get("if-modified-since");
        asked.put(path, inm + "|" + ims);
        String headers = (etag != null ? "ETag: " + etag + "\r\n" : "") + (modified != null ? "Last-Modified: " + modified + "\r\n" : "");
        boolean same = etag != null ? etag.equals(inm) : modified != null && modified.equals(ims);
        (same ? notModified : full).computeIfAbsent(path, k -> new AtomicInteger()).incrementAndGet();
        return TestServer.reply(same ? 304 : 200, headers + "Content-Type: application/json\r\n", same ? "" : body);
    }

    /** Serves {body, ETag, Last-Modified} at a path; the array can be changed later. */
    private void serve(String path, String[] reply) {
        routes.put(path, reply);
    }

    private static int count(Map<String, AtomicInteger> m, String path) {
        AtomicInteger n = m.get(path);
        return n == null ? 0 : n.get();
    }

    // ------------------------------------------------------------------ radio lists on disk

    private static final String COUNTRIES = "[{\"name\":\"Germany\",\"iso_3166_1\":\"DE\",\"stationcount\":2},"
            + "{\"name\":\"Nowhere\",\"iso_3166_1\":\"XX\",\"stationcount\":0},"
            + "{\"name\":\"France\",\"iso_3166_1\":\"FR\",\"stationcount\":5}]";

    private static String station(String uuid, String name, String tags) {
        return "{\"stationuuid\":\"" + uuid + "\",\"name\":\"" + name + "\",\"url_resolved\":\"http://s.example/" + uuid
                + "\",\"countrycode\":\"DE\",\"country\":\"Germany\",\"tags\":\"" + tags + "\",\"languagecodes\":\"deu\","
                + "\"bitrate\":128,\"codec\":\"MP3\",\"favicon\":\"http://s.example/" + uuid + ".png\"}";
    }

    /** The station directory read from here, kept in dir, refreshed every refreshMs; on now's clock if given. */
    private RadioRepository radio(File dir, long refreshMs, AtomicLong now) {
        RadioRepository r = new RadioRepository(dir, base);
        if (now != null) r.clock = now::get;
        r.setMaxAge(refreshMs);
        return r;
    }

    private void serveRadio(String... countries) {
        serve("/json/countries", new String[]{COUNTRIES, null, null});
        for (String code : countries) {
            serve("/json/stations/bycountrycodeexact/" + code, new String[]{"[" + station(code + "1", "Eins " + code, "pop,rock,news")
                    + "," + station(code + "2", "Zwei " + code, "jazz") + "]", null, null});
        }
    }

    private static String describe(List<Channel> l) throws Exception {
        StringBuilder b = new StringBuilder();
        for (Channel c : l) b.append(c.toJson()).append(" mask=").append(c.genreMask).append(" radio=").append(c.radio).append('\n');
        return b.toString();
    }

    private static String describeGroups(List<Group> l) {
        StringBuilder b = new StringBuilder();
        for (Group g : l) b.append(g.type).append(' ').append(g.id).append(' ').append(g.label).append(' ').append(g.count).append('\n');
        return b.toString();
    }

    @Test
    public void radioListsAreReadFromDiskWhileFreshAndDownloadedWhenDue() throws Exception {
        serveRadio("DE");
        File dir = Fakes.tempDir();
        String countriesPath = "/json/countries", dePath = "/json/stations/bycountrycodeexact/DE";

        RadioRepository first = radio(dir, 60 * 60_000, null);
        List<Group> countries = first.countries();
        List<Channel> de = first.byCountry("DE", added -> true);
        assertEquals(1, count(full, countriesPath));
        assertEquals(1, count(full, dePath));
        Set<String> ids = new HashSet<>();
        for (Group g : countries) ids.add(g.id);
        assertEquals("one without stations is left out", new HashSet<>(Arrays.asList("DE", "FR")), ids);
        assertEquals(2, de.size());

        // A restart (new menu language, a sync or a restore): nothing is downloaded again.
        RadioRepository restarted = radio(dir, 60 * 60_000, null);
        assertEquals(describeGroups(countries), describeGroups(restarted.countries()));
        List<List<Channel>> pages = new ArrayList<>();
        List<Channel> again = restarted.byCountry("DE", added -> pages.add(added));
        assertEquals(describe(de), describe(again));
        assertEquals("the kept list is shown in one go", 1, pages.size());
        assertEquals(1, count(full, countriesPath));
        assertEquals(1, count(full, dePath));
        assertEquals("the station keeps what was worked out from its tags", "pop" + Channel.BETWEEN + "rock",
                again.get(0).tags);
        assertNotEquals("and its genres", 0, again.get(0).genreMask);

        // Older than Refresh lists: downloaded afresh.
        Thread.sleep(20);
        RadioRepository due = radio(dir, 10, null);
        due.countries();
        due.byCountry("DE", added -> true);
        assertEquals(2, count(full, countriesPath));
        assertEquals(2, count(full, dePath));

        // Refresh lists now: what was kept goes too.
        RadioRepository cleared = radio(dir, 60 * 60_000, null);
        cleared.clear();
        cleared.countries();
        assertEquals(3, count(full, countriesPath));
    }

    @Test
    public void radioListsInMemoryExpireWhenTheOldestFromDiskIsDue() throws Exception {
        serveRadio("DE");
        File dir = Fakes.tempDir();
        AtomicLong now = new AtomicLong(System.currentTimeMillis());
        RadioRepository first = radio(dir, 60 * 60_000, now);
        first.countries();
        now.addAndGet(600);
        // Read back 600 ms after it was fetched: with a 1 s interval it is due 400 ms from now, not in 1 s.
        RadioRepository next = radio(dir, 1000, now);
        next.countries();
        assertEquals(1, count(full, "/json/countries"));
        now.addAndGet(399);
        next.countries();
        assertEquals("not due yet", 1, count(full, "/json/countries"));
        now.addAndGet(2); // 1001 ms after it was fetched, 401 ms after it was read
        next.countries();
        assertEquals(2, count(full, "/json/countries"));
    }

    @Test
    public void oneRadioListDueLeavesTheOthersAsTheyAre() throws Exception {
        serveRadio("DE");
        String countriesPath = "/json/countries", dePath = "/json/stations/bycountrycodeexact/DE";
        AtomicLong now = new AtomicLong(System.currentTimeMillis());
        RadioRepository r = new RadioRepository(Fakes.tempDir(), base);
        r.clock = now::get;
        r.setMaxAge(1000);
        r.countries();
        now.addAndGet(600);
        List<Channel> de = r.byCountry("DE", added -> true);
        now.addAndGet(401); // the countries are 1001 ms old, due; Germany's stations 401 ms
        r.countries();
        assertEquals("the countries are downloaded again", 2, count(full, countriesPath));
        assertSame("Germany's stations stay in memory, not read from disk again", de, r.byCountry("DE", added -> true));
        assertEquals(1, count(full, dePath));
        now.addAndGet(600); // 1001 ms old: due as well
        assertNotSame(de, r.byCountry("DE", added -> true));
        assertEquals(2, count(full, dePath));
    }

    @Test
    public void radioCountriesTakeTheTvListsNamesAlsoWhenTheyArriveLater() throws Exception {
        serve("/json/countries", new String[]{"[{\"name\":\"Hong Kong\",\"iso_3166_1\":\"HK\",\"stationcount\":3}]", null, null});
        String android = I18n.countryEnglish("HK"); // "Hong Kong SAR China"; iptv-org's TV list says "Hong Kong"
        assertNotEquals("Hong Kong", android);
        try {
            I18n.catalogCountryNames(java.util.Collections.emptyMap()); // the TV list isn't read yet
            RadioRepository r = new RadioRepository(Fakes.tempDir(), base);
            List<Group> before = r.countries();
            assertEquals(Util.flag("HK") + "  " + android, before.get(0).label);
            assertSame("named once while the names stay", before, r.cachedCountries());

            I18n.catalogCountryNames(new java.util.HashMap<>(java.util.Map.of("HK", "Hong Kong"))); // the TV list arrives
            List<Group> after = r.cachedCountries();
            assertEquals("as the TV list names it", Util.flag("HK") + "  Hong Kong", after.get(0).label);
            assertSame(after, r.countries());
            I18n.catalogCountryNames(new java.util.HashMap<>(java.util.Map.of("HK", "Hong Kong"))); // read again, the same names
            assertSame("the same names: not named again", after, r.cachedCountries());
            assertEquals("downloaded once", 1, count(full, "/json/countries"));
        } finally {
            I18n.catalogCountryNames(java.util.Collections.emptyMap());
        }
    }

    @Test
    public void onlyTheStationListsUsedLastStayOnDisk() throws Exception {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RadioRepository.MAX_SAVED_LISTS + 2; i++) codes.add("C" + (char) ('A' + i));
        serveRadio(codes.toArray(new String[0]));
        File dir = Fakes.tempDir();
        AtomicLong now = new AtomicLong(System.currentTimeMillis());
        RadioRepository r = radio(dir, 60 * 60_000, now);
        for (String code : codes) {
            r.byCountry(code, added -> true);
            now.addAndGet(1000); // apart in time, so the last use is clear
        }
        Set<String> kept = new HashSet<>();
        // The newest first: reading one back doesn't drop another, downloading one again does.
        for (int i = codes.size() - 1; i >= 0; i--) {
            String code = codes.get(i);
            RadioRepository fresh = radio(dir, 60 * 60_000, now); // memory empty: reads disk when it can
            int before = count(full, "/json/stations/bycountrycodeexact/" + code);
            fresh.byCountry(code, added -> true);
            if (count(full, "/json/stations/bycountrycodeexact/" + code) == before) kept.add(code);
            now.addAndGet(1000);
        }
        assertEquals(new HashSet<>(codes.subList(2, codes.size())), kept);
    }

    // ------------------------------------------------------------------ conditional downloads

    @Test
    public void unchangedListsKeepTheirFilesSignatureAndMergedCatalog() throws Exception {
        String[] names = TvRepository.FILES;
        for (String n : names) serve("/api/" + n, new String[]{"[]", "\"" + n + "-v1\"", null});
        File dir = Fakes.tempDir();
        for (String n : names) assertTrue(Http.download(base + "/api/" + n, new File(dir, n), true));
        File catalog = new File(dir, "catalog.bin");
        TvRepository.write(new TvRepository.Catalog(), catalog, TvRepository.signature(dir));
        long old = System.currentTimeMillis() - 2L * 24 * 60 * 60_000;
        for (File f : dir.listFiles()) assertTrue(f.setLastModified(old));
        byte[] catalogBytes = Files.readAllBytes(catalog.toPath());

        TvRepository.maxAgeMs = 24L * 60 * 60_000;
        assertTrue(TvRepository.due(dir));
        String before = TvRepository.signature(dir);
        new TvRepository().refresh(dir, base + "/api/");
        for (String n : names) {
            assertEquals(n, 1, count(full, "/api/" + n));
            assertEquals(n, 1, count(notModified, "/api/" + n));
            assertEquals(n + " untouched", old, new File(dir, n).lastModified());
        }
        assertEquals("a 304 is no new content", before, TvRepository.signature(dir));
        assertEquals("the catalog isn't merged again", old, catalog.lastModified());
        assertArrayEquals(catalogBytes, Files.readAllBytes(catalog.toPath()));
        assertFalse("checked just now", TvRepository.due(dir));
    }

    @Test
    public void missingBlocklistDefersBothListsAndTheirRefreshUntilRetry() throws Exception {
        File dir = Fakes.tempDir();
        for (String name : TvRepository.FILES) {
            if (!name.equals("blocklist.json") && !name.equals(ExtraChannels.FREE_TV) && !name.equals(ExtraChannels.FAMELACK))
                Files.write(new File(dir, name).toPath(), "[]".getBytes(StandardCharsets.UTF_8));
        }
        new TvRepository().refresh(dir, base + "/api/");
        assertEquals(1, count(hits, "/api/blocklist.json"));
        assertEquals(0, count(hits, "/api/" + ExtraChannels.FREE_TV));
        assertEquals(0, count(hits, "/api/" + ExtraChannels.FAMELACK));
        assertFalse(TvRepository.due(dir));
        assertTrue(new File(dir, "blocklist.json.tried").delete());
        assertTrue(TvRepository.due(dir));
    }

    @Test
    public void bothExtraDownloadsStartBeforeEitherFinishes() throws Exception {
        CountDownLatch started = new CountDownLatch(2);
        AtomicInteger overlapped = new AtomicInteger();
        try (ServerSocket concurrent = TestServer.start(r -> {
            if (r.path.equals("/" + ExtraChannels.FREE_TV) || r.path.equals("/" + ExtraChannels.FAMELACK)) {
                started.countDown();
                try {
                    if (started.await(3, TimeUnit.SECONDS)) overlapped.incrementAndGet();
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
            return TestServer.reply(200, "", "[]");
        }, task -> new Thread(task).start())) {
            base = "http://127.0.0.1:" + concurrent.getLocalPort();
            File dir = Fakes.tempDir();
            try {
                new TvRepository().refresh(dir, base + "/");
            } catch (IOException ignored) {
                // Android JSON reader unavailable here. Both files must already be saved.
            }
            assertEquals(2, overlapped.get());
            assertEquals(2, new File(dir, ExtraChannels.FREE_TV).length());
            assertEquals(2, new File(dir, ExtraChannels.FAMELACK).length());
        }
    }

    @Test
    public void unusableExtrasNeverScanTheBaseCatalog() {
        Map<String, Channel> untouched = new HashMap<String, Channel>() {
            @Override public java.util.Collection<Channel> values() {
                throw new AssertionError("indexed the base catalog");
            }
        };
        for (boolean readable : new boolean[]{true, false}) {
            List<ExtraChannels.Entry> entries = readable ? Collections.emptyList()
                    : Collections.singletonList(new ExtraChannels.Entry());
            assertTrue(TvRepository.mergeExtras(readable, entries, Collections.emptyList(), untouched, id -> null,
                    Collections.emptyMap(), Collections.emptyMap(), Collections.emptySet()).isEmpty());
        }
    }

    @Test
    public void aListThatOnlyAddsChannelsAndCantBeHadWaitsForTheNextRefresh() throws Exception {
        for (String n : TvRepository.FILES) if (!n.equals(ExtraChannels.FAMELACK)) serve("/api/" + n, new String[]{"[]", "\"" + n + "\"", null});
        File dir = Fakes.tempDir();
        TvRepository.maxAgeMs = 24L * 60 * 60_000;
        refreshIgnoringTheMerge(dir);
        assertEquals("asked for", 1, count(hits, "/api/" + ExtraChannels.FAMELACK));
        assertFalse("its list isn't there", new File(dir, ExtraChannels.FAMELACK).exists());
        // (In unit tests the merge itself fails, so other lists are due: only this one counts here.)
        assertTrue("not due again at the next start", TvRepository.fresh(new File(dir, ExtraChannels.FAMELACK)));
        refreshIgnoringTheMerge(dir);
        assertEquals("not asked for again before the Refresh lists interval", 1, count(hits, "/api/" + ExtraChannels.FAMELACK));

        // A list the catalog can't do without is asked for again at the next start.
        assertTrue(new File(dir, "channels.json").delete());
        routes.remove("/api/channels.json");
        refreshIgnoringTheMerge(dir);
        assertFalse(TvRepository.fresh(new File(dir, "channels.json")));
    }

    /** Unit tests have no Android JSON reader to merge with: what counts here is what was downloaded. */
    private void refreshIgnoringTheMerge(File dir) {
        try {
            new TvRepository().refresh(dir, base + "/api/");
        } catch (IOException ignored) {
            // merged on the device
        }
    }

    @Test
    public void conditionalDownloadsFollowTheServer() throws Exception {
        File dir = Fakes.tempDir();
        // ETag: unchanged → 304; changed → the new content and, next time, the new ETag.
        String[] tagged = {"one", "\"a\"", null};
        serve("/tagged", tagged);
        File f = new File(dir, "tagged.json");
        assertTrue(Http.download(base + "/tagged", f, true));
        assertEquals("null|null", asked.get("/tagged"));
        assertFalse(Http.download(base + "/tagged", f, true));
        assertEquals("\"a\"|null", asked.get("/tagged"));
        tagged[0] = "two";
        tagged[1] = "\"b\"";
        assertTrue(Http.download(base + "/tagged", f, true));
        assertEquals("two", Fakes.read(f));
        assertFalse(Http.download(base + "/tagged", f, true));
        assertEquals("\"b\"|null", asked.get("/tagged"));
        assertEquals(2, count(notModified, "/tagged"));

        // Last-Modified only.
        String date = "Wed, 16 Dec 2026 10:00:00 GMT";
        serve("/dated", new String[]{"dated", null, date});
        File d = new File(dir, "dated.json");
        assertTrue(Http.download(base + "/dated", d, true));
        assertFalse(Http.download(base + "/dated", d, true));
        assertEquals("null|" + date, asked.get("/dated"));

        // Neither: downloaded each time, as before.
        serve("/plain", new String[]{"plain", null, null});
        File p = new File(dir, "plain.json");
        assertTrue(Http.download(base + "/plain", p, true));
        assertTrue(Http.download(base + "/plain", p, true));
        assertEquals("null|null", asked.get("/plain"));
        assertEquals(2, count(full, "/plain"));
        assertEquals("plain", Fakes.read(p));

        // Without the file, its old validators are not sent: a 304 would leave nothing.
        assertTrue(f.delete());
        assertTrue(Http.download(base + "/tagged", f, true));
        assertEquals("null|null", asked.get("/tagged"));
        assertEquals("two", Fakes.read(f));
    }

    @Test
    public void refreshChannelListDownloadsInFullAndRepairsADamagedList() throws Exception {
        String good = "[{\"code\":\"DE\",\"name\":\"Germany\"}]";
        serve("/api/countries.json", new String[]{good, "\"c1\"", null});
        File dir = Fakes.tempDir();
        File f = new File(dir, "countries.json");
        assertTrue(Http.download(base + "/api/countries.json", f, true));
        String damaged = "[{\"code\":\"D";
        Files.write(f.toPath(), damaged.getBytes(StandardCharsets.UTF_8)); // what identifies the good copy is still kept
        // Asked only for something newer, the server says "not modified" and the damage stays.
        assertFalse(Http.download(base + "/api/countries.json", f, true));
        assertEquals(damaged, Fakes.read(f));

        TvRepository.fetch(base + "/api/", "countries.json", dir, true, m -> { });
        assertEquals("asked for in full", "null|null", asked.get("/api/countries.json"));
        assertEquals(good, Fakes.read(f));
        assertEquals(2, count(full, "/api/countries.json"));
        // What identifies the new copy is kept: next time it is asked for only when it changed.
        assertFalse(Http.download(base + "/api/countries.json", f, true));
        assertEquals("\"c1\"|null", asked.get("/api/countries.json"));
    }

    @Test
    public void aListThatCantBeReadIsDownloadedInFullTheNextTime() throws Exception {
        String[] names = TvRepository.FILES;
        for (String n : names) serve("/api/" + n, new String[]{"[]", "\"" + n + "\"", null});
        File dir = Fakes.tempDir();
        for (String n : names) assertTrue(Http.download(base + "/api/" + n, new File(dir, n), true));
        File countries = new File(dir, "countries.json");
        Files.write(countries.toPath(), "[{\"code\":".getBytes(StandardCharsets.UTF_8)); // damaged on disk, still fresh

        TvRepository.maxAgeMs = 24L * 60 * 60_000;
        try {
            new TvRepository().load(dir, base + "/api/", false, m -> { });
            fail("a damaged list was merged");
        } catch (IOException expected) {
            // the channel list can't be shown
        }
        assertTrue("due at once", TvRepository.due(dir));
        try {
            new TvRepository().load(dir, base + "/api/", false, m -> { });
        } catch (IOException ignored) {
            // Unit tests have no Android JSON reader to merge with: what counts is what was downloaded.
        }
        assertEquals("asked for in full, not found unchanged", "null|null", asked.get("/api/countries.json"));
        assertEquals("[]", Fakes.read(countries));
        assertEquals(2, count(full, "/api/countries.json"));
        assertEquals(0, count(notModified, "/api/countries.json"));
    }

    @Test
    public void checkedAtIsTheLaterOfTheDownloadAndTheLastCheck() throws Exception {
        File dir = Fakes.tempDir();
        File f = new File(dir, "x.json");
        assertEquals(0, Http.checkedAt(f));
        Files.write(f.toPath(), "x".getBytes(StandardCharsets.UTF_8));
        long old = System.currentTimeMillis() - 3L * 24 * 60 * 60_000;
        assertTrue(f.setLastModified(old));
        assertEquals(old, Http.checkedAt(f));
        long before = System.currentTimeMillis() - 1000;
        Http.keep(f, new String[]{"\"e\"", null});
        assertTrue(Http.checkedAt(f) >= before);
        assertEquals("the file keeps the time of its content", old, f.lastModified());
    }

    /**
     * The server says a file is unchanged: its time of check moves on, but what identifies it isn't written again
     * (the same file, not a new one put in its place); when the "not modified" brings something new, it is.
     */
    @Test
    public void anUnchangedFileOnlyNotesTheTimeOfTheCheck() throws Exception {
        String[] tagged = {"one", "\"a\"", null};
        serve("/tagged", tagged);
        File dir = Fakes.tempDir();
        File f = new File(dir, "tagged.json");
        assertTrue(Http.download(base + "/tagged", f, true));
        File meta = new File(dir, "tagged.json.etag");
        String text = Fakes.read(meta);
        assertTrue(text.contains("\"a\""));
        Object same = fileKey(meta);
        long old = System.currentTimeMillis() - 3L * 24 * 60 * 60_000;
        assertTrue(f.setLastModified(old));
        assertTrue(meta.setLastModified(old));
        assertEquals(old, Http.checkedAt(f));

        long before = System.currentTimeMillis() - 1000;
        assertFalse(Http.download(base + "/tagged", f, true));
        assertEquals(1, count(notModified, "/tagged"));
        assertTrue("the check is noted", Http.checkedAt(f) >= before);
        assertEquals(old, f.lastModified());
        assertEquals(text, Fakes.read(meta));
        assertEquals("not written again", same, fileKey(meta));

        // The "not modified" adds a Last-Modified it hadn't sent before: that is kept.
        String date = "Wed, 16 Dec 2026 10:00:00 GMT";
        tagged[2] = date;
        assertFalse(Http.download(base + "/tagged", f, true));
        assertEquals("\"a\"\n" + date + "\n", Fakes.read(meta));
        assertEquals("one", Fakes.read(f));
    }

    private static Object fileKey(File f) throws IOException {
        Object key = Files.readAttributes(f.toPath(), java.nio.file.attribute.BasicFileAttributes.class).fileKey();
        assertNotNull("this file system tells files apart", key);
        return key;
    }

    // ------------------------------------------------------------------ the guide index

    /** A guide index of one entry, written in dir as the Guide keeps it. */
    private static File guideIndex(File dir) throws IOException {
        File index = new File(dir, "guides.txt");
        Files.write(index.toPath(), ("A.us\tSD\thttps://g.example/a.xml\tA.us@SD\n").getBytes(StandardCharsets.UTF_8));
        return index;
    }

    @Test
    public void guideIndexRecentlyFoundUnchangedIsNotAskedForAgain() throws Exception {
        File dir = Fakes.tempDir();
        File index = guideIndex(dir);
        long old = System.currentTimeMillis() - 30L * 24 * 60 * 60_000;
        assertTrue(index.setLastModified(old));
        Http.keep(index, new String[]{"\"g\"", null}); // the server said "not modified" just now

        Guide g = new Guide(dir);
        g.loadIndex(base + "/guides.json", true);
        assertTrue(g.hasIndex());
        assertEquals("fresh: not asked again", 0, count(hits, "/guides.json"));

        // Without that check the index is due, and asked for (the server hasn't got it: the one read stays).
        for (File f : dir.listFiles()) assertTrue(f.setLastModified(old));
        Guide due = new Guide(dir);
        due.loadIndex(base + "/guides.json", true);
        assertTrue(due.hasIndex());
        assertTrue("due: asked for", count(hits, "/guides.json") > 0);
        g.shutdown();
        due.shutdown();
    }

    /**
     * Opening the Guide asks for the index (Guide.loadIndex with what to do once it is there): read from disk the
     * first time, the Guide is filled with it; asked again while it is fresh, nothing changed, so nothing is filled.
     */
    @Test
    public void guideIndexAskedForAgainWhileFreshFillsNothing() throws Exception {
        File dir = Fakes.tempDir();
        File index = guideIndex(dir);
        Http.keep(index, new String[]{"\"g\"", null}); // checked just now: fresh, never asked for over the network

        Guide g = new Guide(dir);
        AtomicInteger filled = new AtomicInteger(), failed = new AtomicInteger();
        g.loadIndex(filled::incrementAndGet, e -> failed.incrementAndGet());
        drain(g);
        assertTrue(g.hasIndex());
        assertEquals("the index read from disk fills the Guide", 1, filled.get());
        g.loadIndex(filled::incrementAndGet, e -> failed.incrementAndGet());
        drain(g);
        assertEquals("the same index asked for again fills nothing", 1, filled.get());
        assertEquals(0, failed.get());
        g.shutdown();
    }

    /**
     * Two ask for the index before there is one (the info bar, then the Guide opened meanwhile): the second, queued
     * behind the first that read it, is told of it as well, or the Guide would wait for it for good.
     */
    @Test
    public void guideIndexAskedForTwiceBeforeItIsReadTellsBoth() throws Exception {
        File dir = Fakes.tempDir();
        File index = guideIndex(dir);
        Http.keep(index, new String[]{"\"g\"", null}); // fresh: read from disk, never asked for over the network

        Guide g = new Guide(dir);
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1);
        work(g).execute(() -> {
            try {
                hold.await(); // the guide's thread is busy until both have asked
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        AtomicInteger info = new AtomicInteger(), guide = new AtomicInteger(), failed = new AtomicInteger();
        g.loadIndex(info::incrementAndGet, e -> failed.incrementAndGet());
        g.loadIndex(guide::incrementAndGet, e -> failed.incrementAndGet());
        assertFalse("read before the test let it", g.hasIndex());
        hold.countDown();
        drain(g);
        assertTrue(g.hasIndex());
        assertEquals("the first to ask is told", 1, info.get());
        assertEquals("the second, which asked before there was an index, is told too", 1, guide.get());
        assertEquals(0, failed.get());
        g.shutdown();
    }

    /** Waits for what the guide's thread was given so far. */
    private static void drain(Guide g) throws Exception {
        work(g).submit(() -> { }).get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** The guide's own thread. */
    private static java.util.concurrent.ExecutorService work(Guide g) throws Exception {
        java.lang.reflect.Field work = Guide.class.getDeclaredField("work");
        work.setAccessible(true);
        return (java.util.concurrent.ExecutorService) work.get(g);
    }

    /**
     * The index left out a file that is gone. The server's index is asked for only when it changed all the same,
     * and while it stays the same only the files left out are checked again: one that is back joins the index.
     */
    @Test
    public void guideIndexUnchangedChecksOnlyTheFilesLeftOut() throws Exception {
        serve("/guides.json", new String[]{"[]", "\"g\"", null});
        serve("/epg/there.xml", new String[]{"<tv/>", null, null}); // "/epg/gone.xml" answers 404 for now
        File dir = Fakes.tempDir();
        File index = new File(dir, "guides.txt");
        Guide.Entry there = new Guide.Entry("A.us", "SD", base + "/epg/there.xml", "A.us@SD");
        Guide.Entry gone = new Guide.Entry("B.us", "SD", base + "/epg/gone.xml", "B.us@SD");

        // Downloaded in full, as Guide.loadIndex does (Android's JSON reader isn't there in unit tests: the
        // entries stand for what it read).
        List<Guide.Entry> kept = Http.getIfChanged(base + "/guides.json", true, index, true,
                in -> Guide.keepIndex(new ArrayList<>(Arrays.asList(there, gone)), index));
        assertEquals(Arrays.asList(there), kept);
        assertEquals(1, count(full, "/guides.json"));
        assertEquals(1, count(hits, "/epg/there.xml"));
        assertEquals(1, count(hits, "/epg/gone.xml"));
        String onDisk = Fakes.read(index);

        // Due again: the index is asked for only when it changed, and only the file left out is checked.
        long old = System.currentTimeMillis() - 30L * 24 * 60 * 60_000;
        for (File f : dir.listFiles()) assertTrue(f.setLastModified(old));
        Guide g = new Guide(dir);
        g.loadIndex(base + "/guides.json", true);
        assertEquals("\"g\"|null", asked.get("/guides.json"));
        assertEquals(1, count(notModified, "/guides.json"));
        assertEquals(1, count(full, "/guides.json"));
        assertEquals("not checked again", 1, count(hits, "/epg/there.xml"));
        assertEquals(2, count(hits, "/epg/gone.xml"));
        assertEquals(1, g.refs("A.us").size());
        assertTrue(g.refs("B.us").isEmpty());
        assertEquals(onDisk, Fakes.read(index));
        assertEquals("nothing came back: not written again", old, index.lastModified());

        // The file is back: it joins the index, kept on disk too.
        serve("/epg/gone.xml", new String[]{"<tv/>", null, null});
        for (File f : dir.listFiles()) assertTrue(f.setLastModified(old));
        g.loadIndex(base + "/guides.json", true);
        assertEquals(2, count(notModified, "/guides.json"));
        assertEquals(1, count(full, "/guides.json"));
        assertEquals(1, count(hits, "/epg/there.xml"));
        assertEquals(3, count(hits, "/epg/gone.xml"));
        assertEquals(1, g.refs("B.us").size());
        assertEquals(base + "/epg/gone.xml", g.refs("B.us").get(0).file);
        Guide fromDisk = new Guide(dir);
        fromDisk.loadIndex(base + "/guides.json", true); // just checked: read from disk only
        assertEquals(2, count(notModified, "/guides.json"));
        assertEquals(1, fromDisk.refs("A.us").size());
        assertEquals(1, fromDisk.refs("B.us").size());

        // Nothing left out any more: nothing is checked.
        for (File f : dir.listFiles()) assertTrue(f.setLastModified(old));
        g.loadIndex(base + "/guides.json", true);
        assertEquals(3, count(notModified, "/guides.json"));
        assertEquals(1, count(hits, "/epg/there.xml"));
        assertEquals(3, count(hits, "/epg/gone.xml"));
        g.shutdown();
        fromDisk.shutdown();
    }

    @Test
    public void guideFileIdsAreWorkedOutOnceWithTheIndex() {
        List<Guide.Entry> all = new ArrayList<>();
        all.add(Guide.entry("A.us", "SD", "i.mjh.nz", "PlutoTV/us#123", null));
        all.add(Guide.entry("A.us", "SD", "i.mjh.nz", "Plex/us#7", null));
        all.add(Guide.entry("B.us", "SD", "i.mjh.nz", "Plex/us#8", null));
        all.add(Guide.entry("B.us", "East", "i.mjh.nz", "Plex/us#8", null)); // the same id twice in a file
        all.add(Guide.entry("A.us", "East", "i.mjh.nz", "Roku/all#e", null));
        all.add(Guide.entry("C.us", "SD", "plex.tv", "zz", "https://epg.kanya.io/us/guide.xml.gz"));
        all.add(Guide.entry("D.us", null, "plex.tv", "zz", "https://epg.kanya.io/us/guide.xml.gz"));
        Guide.Index index = Guide.arrange(all);

        // What load(file) used to collect by going through every stream's guides.
        Map<String, Set<String>> scanned = new HashMap<>();
        for (List<Guide.Ref> refs : index.byChannel.values()) {
            for (Guide.Ref r : refs) scanned.computeIfAbsent(r.file, k -> new HashSet<>()).add(r.id);
        }
        Map<String, Set<String>> kept = new HashMap<>();
        for (Map.Entry<String, String[]> e : index.idsByFile.entrySet()) {
            kept.put(e.getKey(), new HashSet<>(Arrays.asList(e.getValue())));
            assertEquals("each id once", kept.get(e.getKey()).size(), e.getValue().length);
        }
        assertEquals(scanned, kept);
        assertEquals(new HashSet<>(Arrays.asList("7", "8")),
                kept.get("https://raw.githubusercontent.com/matthuisman/i.mjh.nz/master/Plex/us.xml.gz"));
        assertEquals(new HashSet<>(Arrays.asList("C.us@SD", "D.us")), kept.get("https://epg.kanya.io/us/guide.xml.gz"));
        assertEquals(4, kept.size());
    }

    // ------------------------------------------------------------------ failures

    @Test
    public void hiddenChangesCountEveryChangeToWhatIsFailing() {
        Stats stats = new Stats(new Fakes.MemoryPrefs());
        Channel c = Fakes.channel("a.us", "A", "https://one.example/a", "https://two.example/a");
        Channel single = Fakes.channel("b.us", "B", "https://one.example/b");
        assertEquals(0, stats.hiddenChanges());
        stats.tried(c);
        stats.worked(c, 0);
        assertEquals("playing what wasn't failing changes nothing", 0, stats.hiddenChanges());
        stats.streamFailed(c, 1, "Two");
        assertEquals(1, stats.hiddenChanges());
        stats.streamFailed(single, 0, "B"); // nothing noted for a channel without other streams
        assertEquals(1, stats.hiddenChanges());
        stats.failed(c);
        assertEquals(2, stats.hiddenChanges());
        stats.failed(single);
        assertEquals(3, stats.hiddenChanges());
        stats.worked(c, 0); // the channel's streak ends: it is shown again
        assertEquals(4, stats.hiddenChanges());
        assertFalse(stats.recentlyFailed(c));
        stats.worked(c, 0); // already working
        assertEquals(4, stats.hiddenChanges());
        stats.worked(c, 1); // the stream that failed works again
        assertEquals(5, stats.hiddenChanges());
        assertFalse(stats.streamFailing(c, 1));
        stats.worked(c, 1); // and plays once more
        assertEquals(5, stats.hiddenChanges());
        stats.forgetFailing(); // B still failed
        assertEquals(6, stats.hiddenChanges());
        assertFalse(stats.recentlyFailed(single));
        stats.forgetFailing(); // nothing left to forget
        assertEquals(6, stats.hiddenChanges());
        stats.clear();
        assertEquals(7, stats.hiddenChanges());
    }
}
