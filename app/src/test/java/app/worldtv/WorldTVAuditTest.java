package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class WorldTVAuditTest {

    // ---- In-memory SharedPreferences fake for pure JVM unit tests ----

    private static final class MemoryPrefs implements SharedPreferences {
        boolean failCommit;
        private final Map<String, Object> data = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(data); }
        @Override public String getString(String key, String defValue) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) { return defValues; }
        @Override public int getInt(String key, int defValue) {
            Object v = data.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }
        @Override public long getLong(String key, long defValue) {
            Object v = data.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) {
            Object v = data.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = data.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }
        @Override public boolean contains(String key) { return data.containsKey(key); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> pending = new HashMap<>();
                private final Set<String> removed = new HashSet<>();
                private boolean cleared;

                @Override public Editor putString(String k, String v) { pending.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { pending.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { pending.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { pending.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { pending.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
                @Override public Editor remove(String k) { removed.add(k); pending.remove(k); return this; }
                @Override public Editor clear() { cleared = true; pending.clear(); return this; }
                @Override public boolean commit() { apply(); return !failCommit; }
                @Override public void apply() {
                    if (cleared) data.clear();
                    for (String r : removed) data.remove(r);
                    data.putAll(pending);
                }
            };
        }
    }

    // ---- 1. Version comparison & update URL allowlist ----

    @Test
    public void compareVersionsHandlesNormalAndHugeNumbers() {
        assertTrue(MainActivity.compareVersions("1.1.10", "1.1.9") > 0);
        assertEquals(0, MainActivity.compareVersions("1.1.13", "1.1.13"));
        assertTrue(MainActivity.compareVersions("20261210999999999999", "1.1.13") > 0);
        assertEquals(0, MainActivity.compareVersions(null, ""));
    }

    @Test
    public void updateUrlAllowlistEnforcesHttpsAndGitHubHosts() {
        assertTrue(UpdateRelease.isAllowedUpdateUrl("https://github.com/hcallen/WorldTV/releases/download/v1.1.14/WorldTV.apk"));
        assertTrue(UpdateRelease.isAllowedUpdateUrl("https://objects.githubusercontent.com/abc/WorldTV.apk"));
        assertTrue(UpdateRelease.isAllowedUpdateUrl("https://release-assets.githubusercontent.com/abc/WorldTV.apk"));
        assertFalse(UpdateRelease.isAllowedUpdateUrl("http://github.com/hcallen/WorldTV/releases/download/v1.1.14/WorldTV.apk"));
        assertFalse(UpdateRelease.isAllowedUpdateUrl("https://github.com.evil.example/WorldTV.apk"));
        assertFalse(UpdateRelease.isAllowedUpdateUrl("file:///sdcard/WorldTV.apk"));
        assertFalse(UpdateRelease.isAllowedUpdateUrl(null));
    }

    // ---- 2. Http scheme & HTTPS enforcement ----

    @Test
    public void httpRejectsNonHttpSchemeAndCleartextWhenHttpsRequired() {
        try {
            Http.open("file:///etc/hosts");
            fail("Expected IOException for file:// scheme");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsupported URL scheme"));
        }

        try {
            Http.openHttps("http://example.com/test.apk");
            fail("Expected IOException for http:// in openHttps");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("HTTPS required"));
        }
    }

    // ---- 3. Language code normalization (id / he) ----

    @Test
    public void isoLanguageMappingHandlesIndonesianAndHebrew() {
        assertEquals("id", TvRepository.toIso2Language("ind"));
        assertEquals("id", TvRepository.toIso2Language("in"));
        assertEquals("id", TvRepository.toIso2Language("id"));
        assertEquals("he", TvRepository.toIso2Language("heb"));
        assertEquals("he", TvRepository.toIso2Language("iw"));
        assertEquals("he", TvRepository.toIso2Language("he"));
        assertEquals("zh", TvRepository.toIso2Language("cmn"));
        assertEquals("fa", TvRepository.toIso2Language("fas"));

        assertEquals("id", RadioRepository.langNameToIso2("indonesian"));
        assertEquals("he", RadioRepository.langNameToIso2("hebrew"));
        assertEquals("fa", RadioRepository.langNameToIso2("farsi"));
    }

    // ---- 4. BackupServer PIN auth, CSRF protection, header limits, export/import ----

    private static String sendRawHttp(int port, String rawRequest) throws IOException {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(3000);
            OutputStream out = s.getOutputStream();
            out.write(rawRequest.getBytes(StandardCharsets.UTF_8));
            out.flush();
            BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }

    @Test
    public void backupServerEnforcesPinAndBlocksCsrf() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("set_lang", "es").putString("favorites", "[]").commit();
        AtomicBoolean restored = new AtomicBoolean(false);
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), () -> restored.set(true));
        int port = srv.start();
        try {
            String pin = srv.pin();
            assertEquals(6, pin.length());

            // 1. Missing PIN -> 403
            String r1 = sendRawHttp(port, "GET /backup.json HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\n\r\n");
            assertTrue(r1.startsWith("HTTP/1.1 403 Forbidden"));

            // 2. Wrong PIN -> 403
            String r2 = sendRawHttp(port, "GET /backup.json?pin=000000 HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\n\r\n");
            if (!"000000".equals(pin)) assertTrue(r2.startsWith("HTTP/1.1 403 Forbidden"));

            // 3. Valid PIN -> 200 with exported backup
            String r3 = sendRawHttp(port, "GET /backup.json?pin=" + pin + " HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\n\r\n");
            assertTrue(r3.startsWith("HTTP/1.1 200 OK"));
            assertTrue(r3.contains("\"set_lang\": \"es\""));

            String payload = "{\"app\":\"WorldTV\",\"version\":1,\"settings\":{\"set_lang\":\"fr\",\"evil_key\":\"x\"}}";
            byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);

            // 4. Cross-origin POST -> 403
            String r4 = sendRawHttp(port, "POST /restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nOrigin: https://evil.example\r\nContent-Type: application/json\r\nX-WorldTV-Pin: " + pin
                    + "\r\nContent-Length: " + payloadBytes.length + "\r\n\r\n" + payload);
            assertTrue(r4.startsWith("HTTP/1.1 403 Forbidden"));
            assertFalse(restored.get());

            // 5. Simple-CORS text/plain POST -> 415
            String r5 = sendRawHttp(port, "POST /restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nContent-Type: text/plain\r\nX-WorldTV-Pin: " + pin
                    + "\r\nContent-Length: " + payloadBytes.length + "\r\n\r\n" + payload);
            assertTrue(r5.startsWith("HTTP/1.1 415 Unsupported Media Type"));
            assertFalse(restored.get());

            // 6. Valid same-origin POST with PIN -> 200 and updates only set_* keys
            String r6 = sendRawHttp(port, "POST /restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nOrigin: http://127.0.0.1:" + port + "\r\nContent-Type: application/json\r\nX-WorldTV-Pin: " + pin
                    + "\r\nContent-Length: " + payloadBytes.length + "\r\n\r\n" + payload);
            assertTrue(r6.startsWith("HTTP/1.1 200 OK"));
            assertTrue(restored.get());
            assertEquals("fr", prefs.getString("set_lang", ""));
            assertNull(prefs.getString("evil_key", null));

            // 7. Too many headers -> 431
            StringBuilder spam = new StringBuilder("GET / HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\n");
            for (int i = 0; i < 70; i++) spam.append("X-H").append(i).append(": val\r\n");
            spam.append("\r\n");
            String r7 = sendRawHttp(port, spam.toString());
            assertTrue(r7.startsWith("HTTP/1.1 431"));
        } finally {
            srv.stop();
        }
    }

    @Test
    public void backupUrlBuilderSupportsIpPinShortcuts() throws IOException {
        assertEquals("http://192.168.1.50:8765/backup.json?pin=123456",
                BackupServer.buildTvBackupUrl("192.168.1.50 123456"));
        assertEquals("http://192.168.1.50:9000/backup.json?pin=654321",
                BackupServer.buildTvBackupUrl("192.168.1.50:9000/?pin=654321"));
        assertEquals("http://192.168.1.50:8765/backup.json?pin=111222",
                BackupServer.buildTvBackupUrl("http://192.168.1.50:8765/?pin=111222"));
    }

    @Test
    public void backupExportAndImportTolerateCorruptEntries() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit()
                .putString("set_lang", "de")
                .putString("favorites", "NOT_JSON")
                .putString("recents", "[{\"id\":\"a\"}]")
                .commit();
        JSONObject exported = new JSONObject(BackupServer.exportBackup(prefs));
        assertEquals("WorldTV", exported.getString("app"));
        assertEquals("de", exported.getJSONObject("settings").getString("set_lang"));
        assertEquals(0, exported.getJSONArray("favorites").length());
        assertEquals(1, exported.getJSONArray("recents").length());

        // Reject arbitrary non-WorldTV JSON
        try {
            new BackupRestore(prefs, new Stats(prefs)).apply("{\"settings\":{\"set_lang\":\"xx\"}}");
            fail("Expected JSONException for non-WorldTV backup");
        } catch (JSONException expected) {
        }
    }

    // ---- 5. Customs M3U / PLS parser security & bounds ----

    @Test
    public void customsPlaylistValidatesSchemesAndCapsPls() {
        String pls = "[playlist]\n"
                + "File1=file:///etc/passwd\n"
                + "Title1=Bad Local\n"
                + "File2=javascript:alert(1)\n"
                + "Title2=Bad JS\n"
                + "File3=https://stream.example.com/live.mp3\n"
                + "Title3=Good Radio\n";
        List<Channel> parsed = Customs.parsePlaylist(true, "", "https://example.com/list.pls", pls);
        assertEquals(1, parsed.size());
        assertEquals("Good Radio", parsed.get(0).name);
        assertEquals("https://stream.example.com/live.mp3", parsed.get(0).sources.get(0).url);

        // HLS masquerading as .m3u returns single stream
        String hls = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=1000000\nseg.m3u8\n";
        List<Channel> hlsOut = Customs.parsePlaylist(false, "My HLS", "https://example.com/live.m3u", hls);
        assertEquals(1, hlsOut.size());
        assertEquals("https://example.com/live.m3u", hlsOut.get(0).sources.get(0).url);

        // PLS cap at 2000
        StringBuilder hugePls = new StringBuilder("[playlist]\n");
        for (int i = 1; i <= 2100; i++) {
            hugePls.append("File").append(i).append("=https://s.example.com/").append(i).append(".mp3\n");
        }
        List<Channel> capped = Customs.parsePlaylist(true, "", "https://example.com/huge.pls", hugePls.toString());
        assertEquals(2000, capped.size());
    }

    // ---- 6. Corrupted JSON resilience in Favorites, Recents, Stats ----

    @Test
    public void storageClassesSkipCorruptItemsInsteadOfDroppingAll() {
        MemoryPrefs prefs = new MemoryPrefs();
        String mixed = "[\"corrupt_string\",{\"radio\":false,\"id\":\"ok1\",\"name\":\"Good TV\",\"sources\":[{\"url\":\"https://a.example/1.m3u8\"}]}]";
        prefs.edit()
                .putString("favorites", mixed)
                .putString("recents", mixed)
                .putString("custom", mixed)
                .putString("stats", "{\"ch\":[\"bad\",{\"k\":\"tv:ok1\",\"n\":\"Good TV\",\"c\":\"US\",\"r\":false,\"ms\":120000}],\"days\":{\"bad\":\"oops\",\"2026-12-10\":[60000,0]}}")
                .commit();

        assertEquals(1, new Favorites(prefs).size());
        assertEquals(1, new Recents(prefs).list(false, 10).size());
        assertEquals(1, new Customs(prefs).list(false).size());
        Stats st = new Stats(prefs);
        assertEquals(120000L, st.msFor("tv:ok1"));
        assertEquals(60000L, st.dayTotal("2026-12-10"));
    }

    @Test
    public void focusLayoutSupportsEveryMainPaneAndRemoteNavigation() {
        MultiLayout layout = new MultiLayout();
        for (int n = 2; n <= 4; n++) {
            for (int main = 0; main < n; main++) {
                layout.select(main);
                int[][] tiles = layout.rects(1921, 1081, n);
                int left = Math.round(1921 * .72f);
                assertArrayEquals(new int[]{0, 0, left, 1081}, tiles[main]);
                int pane = layout.move(n, main, 1);
                int y = 0;
                for (int row = 0; row < n - 1; row++) {
                    assertTrue(layout.isSide(pane));
                    assertEquals(left, tiles[pane][0]);
                    assertEquals(y, tiles[pane][1]);
                    assertEquals(1921 - left, tiles[pane][2]);
                    y += tiles[pane][3];
                    assertEquals(main, layout.move(n, pane, 3));
                    assertEquals(pane, layout.move(n, main, 1));
                    int next = layout.move(n, pane, 2);
                    if (row < n - 2) assertEquals(pane, layout.move(n, next, 0));
                    pane = next;
                }
                assertEquals(1081, y);
            }
        }
        layout.remove(1);
        assertEquals(0, layout.rects(1920, 1080, 3)[2][0]);
        layout.remove(2);
        assertEquals(0, layout.rects(1920, 1080, 2)[0][0]);
        layout.select(-1);
        assertArrayEquals(new int[]{480, 540, 960, 540}, layout.rects(1920, 1080, 3)[2]);
        assertEquals(3, layout.move(4, 1, 2));
    }

    @Test
    public void staleRadioCallbacksCannotResumePlayback() {
        RandomPlayback pick = new RandomPlayback();
        pick.begin();
        int old = pick.token();
        pick.cancel();
        assertFalse(pick.accepts(old));
        pick.begin();
        assertFalse(pick.accepts(old));
        int current = pick.token();
        assertTrue(pick.accepts(current));
        assertTrue(pick.retry());
        assertFalse(pick.accepts(current));
    }

    @Test
    public void largeBackupReplacesSettingsAndBlocksStaleStats() throws Exception {
        MemoryPrefs source = new MemoryPrefs(), target = new MemoryPrefs();
        JSONArray channels = new JSONArray();
        for (int i = 0; i < 2001; i++) channels.put(new JSONObject().put("id", "channel" + i));
        source.edit().putString("custom", channels.toString()).putString("favorites", channels.toString())
                .putString("set_multiFocus", "on").putString("stats", "{\"days\":{}}").apply();
        target.edit().putString("set_lang", "fr").putString("other", "keep").apply();
        Stats old = new Stats(target);
        old.tried(new Channel(false, "a", "A"));
        new BackupRestore(target, old).apply(BackupServer.exportBackup(source));
        old.save();
        assertEquals("{\"days\":{}}", target.getString("stats", ""));
        assertFalse(target.contains("set_lang"));
        assertEquals("on", target.getString("set_multiFocus", ""));
        assertEquals("keep", target.getString("other", ""));
        assertEquals(2001, new Customs(target).list(false).size());
        assertEquals(2001, new Favorites(target).size());
    }

    @Test
    public void failedRestoreRollsBackAndResumesStats() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("set_lang", "fr").apply();
        prefs.failCommit = true;
        Stats stats = new Stats(prefs);
        try {
            new BackupRestore(prefs, stats).apply("{\"app\":\"WorldTV\",\"settings\":{}}");
            fail("Expected write failure");
        } catch (IOException expected) {
            assertEquals("fr", prefs.getString("set_lang", ""));
        }
        stats.tried(new Channel(false, "a", "A"));
        stats.save();
        assertTrue(prefs.contains("stats"));
    }

    @Test
    public void legacyCustomIdsMigrateAcrossCollectionsAndStats() throws Exception {
        String a = "https://example.org/Aa", b = "https://example.org/BB";
        assertEquals(a.hashCode(), b.hashCode());
        Channel first = Customs.make(false, "First", a, null);
        Channel second = Customs.make(false, "Second", b, null);
        assertNotEquals(first.key(), second.key());
        String id = "custom:" + Integer.toHexString(a.hashCode()) + ":" + a.length();
        JSONObject legacy = first.toJson().put("id", id);
        String list = new JSONArray().put(legacy).toString();
        JSONObject entry = new JSONObject().put("k", "tv:" + id).put("ms", 123).put("j", legacy.toString());
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("custom", list).putString("favorites", list).putString("recents", list)
                .putString("stats", new JSONObject().put("ch", new JSONArray().put(entry)).toString()).apply();
        Customs customs = new Customs(prefs);
        customs.addAll(Collections.singletonList(second));
        assertEquals(2, customs.list(false).size());
        assertTrue(new Favorites(prefs).contains(first.key()));
        assertEquals(first.key(), new Recents(prefs).list(false, 1).get(0).key());
        assertEquals(123, new Stats(prefs).msFor(first.key()));
    }

    @Test
    public void recycledLogoTargetsShareWorkAndSkipAbandonedRequests() {
        PendingImages<String> pending = new PendingImages<>();
        assertTrue(pending.attach("logo", "preview"));
        assertFalse(pending.attach("logo", "fullscreen"));
        assertTrue(pending.start("logo"));
        pending.detach("logo", "preview");
        assertEquals(Collections.singleton("fullscreen"), pending.finish("logo"));
        assertTrue(pending.attach("next", "row"));
        pending.detach("next", "row");
        assertFalse(pending.start("next"));
        assertTrue(pending.attach("next", "row"));
    }

    @Test
    public void radioGenreMatchingKeepsMultipleGenresAndOther() {
        assertTrue(RadioGenres.RADIO_GENRES.length <= Integer.SIZE);
        for (String[] genre : RadioGenres.RADIO_GENRES) {
            for (int i = 2; i < genre.length; i++) {
                assertFalse(genre[i].contains(","));
                assertTrue(RadioGenres.matches(RadioGenres.classify(genre[i]), genre[0]));
            }
        }
        int mask = RadioGenres.classify("Local, Indie Rock, TOP 40, ROCK, podcast");
        assertTrue(RadioGenres.matches(mask, "rock"));
        assertTrue(RadioGenres.matches(mask, "hits"));
        assertTrue(RadioGenres.matches(mask, "talk"));
        assertFalse(RadioGenres.matches(mask, ""));
        assertTrue(RadioGenres.matches(RadioGenres.classify("ro,ck"), ""));
    }

    @Test
    public void indexedPickerPreservesCountsAndAccentedSearch() {
        Channel a = new Channel(false, "a", "Télé Côte");
        Channel b = new Channel(false, "b", "Sports");
        a.country = "FR";
        b.country = "US";
        a.categories = new String[]{"sports", "news"};
        b.categories = new String[]{"sports"};
        List<Channel> all = java.util.Arrays.asList(a, b);
        Map<String, List<Channel>> countries = new HashMap<>(), categories = new HashMap<>();
        countries.put("FR", Collections.singletonList(a));
        countries.put("US", Collections.singletonList(b));
        categories.put("sports", all);
        categories.put("news", Collections.singletonList(a));
        TvRepository.Data data = new TvRepository.Data(all, countries, categories,
                java.util.Arrays.asList(new Group(Group.COUNTRY, "FR", "France", 1),
                        new Group(Group.COUNTRY, "US", "USA", 1)),
                java.util.Arrays.asList(new Group(Group.CATEGORY, "sports", "Sports", 2),
                        new Group(Group.CATEGORY, "news", "News", 1)));
        assertEquals("tele cote", a.searchName());
        assertSame(a.searchName(), a.searchName());
        assertSame(countries.get("FR"), data.pickerSource("FR", null));
        assertSame(categories.get("news"), data.pickerSource(null, "news"));
        assertEquals(2, data.filterOptions(true, null).get(1).count);
        assertEquals(1, data.filterOptions(true, "FR").get(1).count);
        assertEquals(2, data.filterOptions(true, "US").size());
        assertEquals("FR", data.filterOptions(false, "news").get(1).id);
        assertEquals(2, data.filterOptions(false, "news").size());
    }

    @Test
    public void releaseNotesComeFromTheSameReleaseAsTheApk() throws Exception {
        String apk = "https://github.com/hcallen/WorldTV/releases/download/v1.1.14/WorldTV.apk";
        JSONObject release = new JSONObject().put("tag_name", "v1.1.14")
                .put("body", "  New layouts\r\n\r\n• Grid\r\n• Focus\n")
                .put("assets", new JSONArray()
                        .put(new JSONObject().put("name", "Other.apk").put("browser_download_url", apk))
                        .put(new JSONObject().put("name", "WorldTV.apk").put("browser_download_url", apk)));
        UpdateRelease result = UpdateRelease.parse(release);
        assertEquals("1.1.14", result.version);
        assertEquals(apk, result.apk);
        assertEquals("New layouts\n\n• Grid\n• Focus", result.notes);
        assertEquals("", UpdateRelease.parse(release.put("body", JSONObject.NULL)).notes);
        assertEquals("", UpdateRelease.parse(release.put("body", " \n ")).notes);
        release.remove("body");
        assertEquals("", UpdateRelease.parse(release).notes);
    }

    @Test
    public void notesAloneCannotMakeAnUpdateInstallable() throws Exception {
        JSONObject release = new JSONObject().put("body", "Release notes");
        assertNull(UpdateRelease.parse(release));
        release.put("tag_name", "v1.1.15");
        assertNull(UpdateRelease.parse(release).apk);
        release.put("assets", new JSONArray().put(new JSONObject().put("name", "WorldTV.apk")
                .put("browser_download_url", "https://example.org/WorldTV.apk")));
        assertNull(UpdateRelease.parse(release).apk);
    }

    @Test
    public void addStreamOnlyOffersPlayableTvChannelsOutsideTheCurrentPanes() {
        Channel a = Customs.make(false, "First", "https://example.org/1", null);
        Channel b = Customs.make(false, "Second", "https://example.org/2", null);
        Set<String> playing = new HashSet<>();
        playing.add(a.key());
        assertTrue(MainActivity.canAddStream(b, playing));
        assertFalse(MainActivity.canAddStream(Customs.make(false, "Renamed", a.sources.get(0).url, null), playing));
        assertFalse(MainActivity.canAddStream(Customs.make(true, "Radio", "https://example.org/r", null), playing));
        assertFalse(MainActivity.canAddStream(new Channel(false, "missing", "No sources"), playing));
        playing.add(b.key());
        assertFalse(MainActivity.canAddStream(b, playing));
    }

    @Test
    public void streamHealthReportsOnlyKnownReadings() {
        assertEquals("1920×1080 · 50 fps · 4.20 Mbps", StreamHealth.video(1920, 1080, 50f, 4_200_000));
        assertEquals("1280×720", StreamHealth.video(1280, 720, -1f, -1));
        assertEquals("", StreamHealth.video(-1, -1, -1f, -1));
        assertEquals("mp4a.40.2 · 48 kHz · 2 ch · 128 kbps", StreamHealth.audio("mp4a.40.2", 48000, 2, 128_000));
        assertEquals("44.1 kHz", StreamHealth.audio(null, 44100, -1, -1));
        assertEquals("avc", StreamHealth.codec(null, "video/avc"));
        assertEquals("avc1.64001f", StreamHealth.codec("avc1.64001f", "video/avc"));
        assertEquals("", StreamHealth.codec("", null));
    }

    @Test
    public void streamHealthStateFollowsThePlayer() {
        int idle = androidx.media3.common.Player.STATE_IDLE, buffering = androidx.media3.common.Player.STATE_BUFFERING,
                ready = androidx.media3.common.Player.STATE_READY, ended = androidx.media3.common.Player.STATE_ENDED;
        assertEquals(StreamHealth.State.ERROR, StreamHealth.state(true, ready, true, true, false));
        assertEquals(StreamHealth.State.ENDED, StreamHealth.state(false, ended, true, false, false));
        assertEquals(StreamHealth.State.PAUSED, StreamHealth.state(false, idle, true, false, true));
        assertEquals(StreamHealth.State.PAUSED, StreamHealth.state(false, ready, false, false, false));
        assertEquals(StreamHealth.State.BUFFERING, StreamHealth.state(false, buffering, true, false, false));
        assertEquals(StreamHealth.State.PLAYING, StreamHealth.state(false, ready, true, true, false));
        assertEquals(StreamHealth.State.LOADING, StreamHealth.state(false, idle, true, false, false));
    }

    @Test
    public void bufferingTimeSkipsGapsWhileHidden() {
        StreamHealth h = new StreamHealth();
        assertEquals(0, h.track(StreamHealth.State.BUFFERING, 1000));
        assertEquals(1000, h.track(StreamHealth.State.BUFFERING, 2000));
        assertEquals(2000, h.track(StreamHealth.State.PLAYING, 3000));
        assertEquals(2000, h.track(StreamHealth.State.PLAYING, 4000));
        h.track(StreamHealth.State.BUFFERING, 5000);
        h.suspend(); // hidden: the time until it shows again isn't counted
        assertEquals(2000, h.track(StreamHealth.State.BUFFERING, 60_000));
        assertEquals(2000, h.track(StreamHealth.State.BUFFERING, 70_000)); // too far apart to count
        assertEquals(3000, h.track(StreamHealth.State.PLAYING, 71_000));
    }

    @Test
    public void streamHealthCornersCycleAndFallBack() {
        assertEquals(StreamHealth.DEFAULT_CORNER, StreamHealth.corner("middle"));
        assertEquals("bottom-left", StreamHealth.nextCorner("top-right"));
        assertEquals("top-left", StreamHealth.nextCorner("bottom-right"));
        assertEquals(android.view.Gravity.BOTTOM | android.view.Gravity.START, StreamHealth.gravity("bottom-left"));
    }

    @Test
    public void streamOptionsResetOnlyForADifferentStream() {
        StreamOptions o = new StreamOptions();
        assertTrue(o.tune("a"));
        o.toggleCaptions(false);
        o.height = 720;
        assertFalse(o.tune("a"));
        assertTrue(o.captions(false));
        assertEquals(720, o.height);
        assertTrue(o.tune("b"));
        assertFalse(o.captions(false));
        assertEquals(0, o.height);
        assertTrue(o.limitAuto(3));
        assertFalse(o.limitAuto(2));
    }

    @Test
    public void pagesMergeIntoTheSortedListInOrder() {
        List<Integer> sorted = new java.util.ArrayList<>(java.util.Arrays.asList(1, 4, 7, 10));
        MainActivity.mergeSorted(sorted, java.util.Arrays.asList(0, 4, 5, 11), Integer::compare);
        assertEquals(java.util.Arrays.asList(0, 1, 4, 4, 5, 7, 10, 11), sorted);
        List<Integer> empty = new java.util.ArrayList<>();
        MainActivity.mergeSorted(empty, java.util.Arrays.asList(2, 3), Integer::compare);
        assertEquals(java.util.Arrays.asList(2, 3), empty);
    }

    @Test
    public void recentSearchesKeepTheNewestWithoutDuplicates() {
        List<String> list = MainActivity.addRecentSearch(new java.util.ArrayList<>(), " news ", 3);
        list = MainActivity.addRecentSearch(list, "sport", 3);
        list = MainActivity.addRecentSearch(list, "NEWS", 3);
        assertEquals(java.util.Arrays.asList("NEWS", "sport"), list);
        list = MainActivity.addRecentSearch(list, "a", 3);
        list = MainActivity.addRecentSearch(list, "b", 3);
        assertEquals(java.util.Arrays.asList("b", "a", "NEWS"), list);
        assertEquals(list, MainActivity.addRecentSearch(list, "  ", 3));
    }

    @Test
    public void countryAliasesMatchInBothSearches() {
        for (String q : new String[]{"us", "usa", "u.s.a.", "u.s.", "america", "united states"}) {
            assertTrue(q, I18n.countryMatches("US", "United States", Channel.norm(q)));
        }
        for (String q : new String[]{"uk", "gb", "gbr", "britain", "england"}) {
            assertTrue(q, I18n.countryMatches("UK", "United Kingdom", Channel.norm(q)));
        }
        assertTrue(I18n.countryMatches("DE", "Germany", Channel.norm("deutschland")));
        assertTrue(I18n.countryMatches("JP", "Japan", Channel.norm("jpn")));
        assertFalse(I18n.countryMatches("US", "United States", Channel.norm("germany")));
        assertFalse(I18n.countryMatches("US", "United States", ""));
    }

    @Test
    public void multiViewRandomKeepsPickerFiltersAndFillsTheRestFromSettings() {
        assertArrayEquals(new String[]{"JP", "sports"}, MainActivity.randomScope("JP", null, "US", "sports"));
        assertArrayEquals(new String[]{"US", "news"}, MainActivity.randomScope(null, "news", "US", "sports"));
        assertArrayEquals(new String[]{"JP", "news"}, MainActivity.randomScope("JP", "news", "US", "sports"));
        assertArrayEquals(new String[]{null, null}, MainActivity.randomScope(null, null, null, null));
    }

    /** Checks once a second, as the app does, until the watch acts; returns when and what. */
    private static long[] tickUntilAction(StallWatch w, long from, long to, boolean growing, long capMs) {
        for (long t = from; t <= to; t += 1_000) {
            StallWatch.Step step = w.check(t, growing ? t : 0, capMs);
            if (step != StallWatch.Step.WAIT) return new long[]{t, step.ordinal()};
        }
        return new long[]{-1, StallWatch.Step.WAIT.ordinal()};
    }

    @Test
    public void stalledStreamsGiveUpEarlyAndReloadOnceAfterPlaying() {
        int fail = StallWatch.Step.FAIL.ordinal(), reload = StallWatch.Step.RELOAD.ordinal();
        StallWatch w = new StallWatch();
        // Nothing arrives: gives up after 12.5 s, not the full 25 s.
        w.start(0);
        assertArrayEquals(new long[]{13_000, fail}, tickUntilAction(w, 1_000, 60_000, false, 25_000));
        // Data keeps arriving: waits up to the chosen limit.
        w.start(0);
        assertArrayEquals(new long[]{25_000, fail}, tickUntilAction(w, 1_000, 60_000, true, 25_000));
        // A short limit wins over the quiet check.
        w.start(0);
        assertArrayEquals(new long[]{10_000, fail}, tickUntilAction(w, 1_000, 60_000, false, 10_000));

        // A stream that played and then stalls is reloaded three times, then given up.
        w.start(0);
        w.ready();
        w.buffering(100_000);
        assertArrayEquals(new long[]{113_000, reload}, tickUntilAction(w, 101_000, 200_000, false, 25_000));
        assertArrayEquals(new long[]{126_000, reload}, tickUntilAction(w, 114_000, 200_000, false, 25_000));
        assertArrayEquals(new long[]{139_000, reload}, tickUntilAction(w, 127_000, 200_000, false, 25_000));
        assertArrayEquals(new long[]{152_000, fail}, tickUntilAction(w, 140_000, 200_000, false, 25_000));

        // Left buffering when the player stopped: buffering again later starts a fresh wait.
        w.start(0);
        w.check(1_000, 0, 25_000);
        w.buffering(500_000);
        assertArrayEquals(new long[]{513_000, fail}, tickUntilAction(w, 501_000, 600_000, false, 25_000));
        // Not buffering: nothing to do.
        w.ready();
        assertArrayEquals(new long[]{-1, StallWatch.Step.WAIT.ordinal()}, tickUntilAction(w, 601_000, 700_000, false, 10_000));
    }

    @Test
    public void brokenStreamsThatPlayedAreReloadedBeforeGivingUp() {
        StallWatch w = new StallWatch();
        // A stream that never played fails over at once.
        w.start(0);
        assertEquals(-1, w.retryAfterError(5_000));
        // One that played (e.g. its live playlist stopped updating) is reloaded after 2, 4 and 6 s.
        w.ready();
        assertEquals(2_000, w.retryAfterError(10_000));
        assertEquals(4_000, w.retryAfterError(40_000));
        assertEquals(6_000, w.retryAfterError(70_000));
        assertEquals(-1, w.retryAfterError(100_000));
        // The budget refills as old reloads leave the 3-minute window.
        assertEquals(6_000, w.retryAfterError(190_000));
        // A new stream starts with a full budget, once it has played.
        w.start(200_000);
        assertEquals(-1, w.retryAfterError(201_000));
        w.ready();
        assertEquals(2_000, w.retryAfterError(202_000));
    }

    @Test
    public void liveFeedsStuckLongAgoAreNotReloaded() {
        long now = 1_765_000_000_000L;
        assertFalse(MainActivity.frozenLive(now - 30_000, now));                // a normal short stall
        assertFalse(MainActivity.frozenLive(now - 14L * 3_600_000, now));      // an encoder clock hours off
        assertTrue(MainActivity.frozenLive(now - 25L * 3_600_000, now));
        assertTrue(MainActivity.frozenLive(now - 366L * 24 * 3_600_000, now)); // frozen a year ago
    }

    @Test
    public void liveDelayStaysReadableWhenFarBehind() {
        assertEquals("4.5 s", StreamHealth.delay(4_500));
        assertEquals("5 min", StreamHealth.delay(5 * 60_000 + 10_000));
        assertEquals("3 h", StreamHealth.delay(3 * 3_600_000L));
        assertEquals("366 d", StreamHealth.delay(366L * 86_400_000));
        assertEquals("0.0 s", StreamHealth.delay(-5));
    }

    @Test
    public void playlistStampsAreRemovedAndTheNewestSegmentIsDated() {
        String pl = "#EXTM3U\n#EXT-X-TARGETDURATION:9\n#EXT-X-MEDIA-SEQUENCE:7\n"
                + "#EXTINF:6.0,\na.ts\n#EXT-X-PROGRAM-DATE-TIME:2026-12-13T15:39:26.869Z\r\n#EXTINF:5.5,\nb.ts\n"
                + "#EXT-X-DISCONTINUITY\n#EXT-X-PROGRAM-DATE-TIME:2026-12-13T15:50:00Z\n#EXTINF:0.8,\nc.ts";
        PlaylistRepair.Repaired r = PlaylistRepair.repair(pl, new java.util.TreeMap<>());
        assertEquals("#EXTM3U\n#EXT-X-TARGETDURATION:9\n#EXT-X-MEDIA-SEQUENCE:7\n"
                + "#EXTINF:6.0,\na.ts\n#EXTINF:5.5,\nb.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:0.8,\nc.ts", r.text);
        assertEquals("2026-12-13T15:39:26.869Z", r.stamp);   // the first stamp dates the segment after it
        assertEquals(6.0, r.secondsBefore, 1e-9);
        assertEquals(12.3, r.secondsTotal, 1e-9);
        // Multivariant playlists are left alone.
        assertNull(PlaylistRepair.repair("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n", new java.util.TreeMap<>()));
    }

    @Test
    public void discontinuityCountsStayTheSameForEachSegment() {
        java.util.TreeMap<Long, Long> counts = new java.util.TreeMap<>();
        // Segments 100-102, then a new program from 103: counts 5, 5, 5, 6.
        String first = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:100\n#EXT-X-DISCONTINUITY-SEQUENCE:5\n"
                + "#EXTINF:6,\na.ts\n#EXTINF:6,\nb.ts\n#EXTINF:6,\nc.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:6,\nd.ts\n";
        assertTrue(PlaylistRepair.repair(first, counts).text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:5\n"));
        // The next refresh claims 7 for the same segments (seen on a live feed); 101 is still 5.
        String next = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:101\n#EXT-X-DISCONTINUITY-SEQUENCE:7\n"
                + "#EXTINF:6,\nb.ts\n#EXTINF:6,\nc.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:6,\nd.ts\n#EXTINF:6,\ne.ts\n";
        PlaylistRepair.Repaired r = PlaylistRepair.repair(next, counts);
        assertTrue(r.text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:5\n"));
        assertFalse(r.text.contains(":7"));
        assertEquals(Long.valueOf(6), counts.get(104L));
        // Once the first program has left the window, the count is the second program's: 6.
        String later = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:103\n#EXT-X-DISCONTINUITY-SEQUENCE:4\n"
                + "#EXTINF:6,\nd.ts\n#EXTINF:6,\ne.ts\n#EXTINF:6,\nf.ts\n";
        assertTrue(PlaylistRepair.repair(later, counts).text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:6\n"));
        // A playlist without the header gets one when the remembered count isn't 0.
        String bare = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:104\n#EXTINF:6,\ne.ts\n";
        assertTrue(PlaylistRepair.repair(bare, counts).text.startsWith("#EXTM3U\n#EXT-X-DISCONTINUITY-SEQUENCE:6\n"));
        // A restarted stream (numbering far back) starts afresh with the server's count.
        String restarted = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXT-X-DISCONTINUITY-SEQUENCE:0\n#EXTINF:6,\nz.ts\n";
        counts.put(1000L, 50L);
        assertTrue(PlaylistRepair.repair(restarted, counts).text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:0\n"));
    }


    @Test
    public void radioListCachesKeepOnlyTheMostRecentlyUsed() {
        java.util.Map<String, Integer> m = RadioRepository.recent(3);
        m.put("us", 1);
        m.put("fr", 2);
        m.put("de", 3);
        m.get("us");            // used again, so it stays
        m.put("jp", 4);         // the least recently used, fr, goes
        assertEquals(3, m.size());
        assertTrue(m.containsKey("us"));
        assertFalse(m.containsKey("fr"));
    }
}
