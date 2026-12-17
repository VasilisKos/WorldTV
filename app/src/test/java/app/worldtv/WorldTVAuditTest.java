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

    // ---- 4. BackupServer: page-only requests, CSRF protection, header limits, export/import ----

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
    public void companionWebsiteWorksOnlyWhileOpenAndBlocksOtherSites() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("set_lang", "es").putString("favorites", "[]").commit();
        AtomicBoolean restored = new AtomicBoolean(false);
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, () -> restored.set(true));
        int port = srv.start(0);
        String host = "Host: 127.0.0.1:" + port + "\r\n", page = host + "X-WorldTV-Page: 1\r\n";
        try {
            // 1. The page opens, also from the bare address
            assertTrue(sendRawHttp(port, "GET /worldtv HTTP/1.1\r\n" + host + "\r\n").startsWith("HTTP/1.1 200 OK"));
            assertTrue(sendRawHttp(port, "GET / HTTP/1.1\r\n" + host + "\r\n").contains("Location: /worldtv"));
            assertTrue(sendRawHttp(port, "GET /worldtv/status HTTP/1.1\r\n" + host + "\r\n").startsWith("HTTP/1.1 200 OK"));

            // 2. Without the page's header, or through a name that could be another site's -> 403
            assertTrue(sendRawHttp(port, "GET /worldtv/backup.json HTTP/1.1\r\n" + host + "\r\n").startsWith("HTTP/1.1 403"));
            assertTrue(sendRawHttp(port, "GET /worldtv/backup.json HTTP/1.1\r\nHost: evil.example:" + port
                    + "\r\nX-WorldTV-Page: 1\r\n\r\n").startsWith("HTTP/1.1 403"));

            // 3. From the page -> 200 with exported backup
            String r3 = sendRawHttp(port, "GET /worldtv/backup.json HTTP/1.1\r\n" + page + "\r\n");
            assertTrue(r3.startsWith("HTTP/1.1 200 OK"));
            assertTrue(r3.contains("\"set_lang\":\"es\""));

            String payload = "{\"app\":\"WorldTV\",\"version\":1,\"settings\":{\"set_lang\":\"fr\",\"evil_key\":\"x\"}}";
            byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);

            // 4. Cross-origin POST -> 403
            String r4 = sendRawHttp(port, "POST /worldtv/restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nOrigin: https://evil.example\r\nContent-Type: application/json\r\nX-WorldTV-Page: 1"
                    + "\r\nContent-Length: " + payloadBytes.length + "\r\n\r\n" + payload);
            assertTrue(r4.startsWith("HTTP/1.1 403 Forbidden"));
            assertFalse(restored.get());

            // 5. Simple-CORS text/plain POST -> 415
            String r5 = sendRawHttp(port, "POST /worldtv/restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nContent-Type: text/plain\r\nX-WorldTV-Page: 1"
                    + "\r\nContent-Length: " + payloadBytes.length + "\r\n\r\n" + payload);
            assertTrue(r5.startsWith("HTTP/1.1 415 Unsupported Media Type"));
            assertFalse(restored.get());

            // 6. Valid same-origin POST -> 200 and updates only set_* keys
            String r6 = sendRawHttp(port, "POST /worldtv/restore HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nOrigin: http://127.0.0.1:" + port + "\r\nContent-Type: application/json\r\nX-WorldTV-Page: 1"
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
        // 8. Closed: nothing listens there any more. (The JDK lets go of the port once the thread waiting in
        // accept() has woken up, which can take a moment on a busy machine.)
        String late = null;
        for (int i = 0; i < 50; i++) {
            try {
                late = sendRawHttp(port, "GET /worldtv HTTP/1.1\r\n" + host + "\r\n");
                Thread.sleep(100);
            } catch (java.net.ConnectException refused) {
                late = null;
                break;
            }
        }
        assertNull("the website still answered 5 s after it was stopped", late);
    }

    @Test
    public void downloadsAreNamedByTheDateWhereTheBrowserIs() {
        // toISOString() is the date in UTC: tomorrow's, on an evening in the Americas.
        assertFalse(CompanionPage.HTML.contains("toISOString"));
        assertTrue(CompanionPage.HTML.contains("'worldtv-backup-'+day()+'.json'"));
    }

    @Test
    public void diagnosticsNameChannelsButHideAddresses() throws Exception {
        assertEquals("Failed: (address) and Unable to resolve host \"(server)\" via (ip)",
                Diagnostics.redact("Failed: https://user:key@cdn.example/live?token=abc and Unable to resolve host \"cdn.example\" via 10.0.0.7:443"));
        assertEquals("java.net.ConnectException: Failed to connect to (server)",
                Diagnostics.redact("java.net.ConnectException: Failed to connect to cdn.example/203.0.113.9:8080"));

        File dir = java.nio.file.Files.createTempDirectory("wtv").toFile();
        Diagnostics.open(dir);
        Diagnostics.log("Loading https://cdn.example/secret.m3u8", "Example Channel");
        for (int i = 0; i < 12; i++) Diagnostics.saveCrash("main", new IllegalStateException("http://cdn.example/key" + i));
        assertEquals(10, Diagnostics.crashes().length); // 12 saved, the newest 10 kept
        for (int i = 0; i < 750 && sessionFiles(dir).length == 0; i++) Thread.sleep(20);

        MemoryPrefs prefs = new MemoryPrefs();
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, null);
        int port = srv.start(0);
        try {
            String page = " HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\nX-WorldTV-Page: 1\r\n";
            String plain = sendRawHttp(port, "GET /worldtv/diagnostics.txt" + page + "\r\n");
            assertTrue(plain.startsWith("HTTP/1.1 200"));
            assertTrue(plain.contains("Loading (address)"));
            assertTrue(plain.contains("IllegalStateException: (address)"));
            assertFalse(plain.contains("cdn.example"));
            assertTrue(plain.contains("[Example Channel]"));
            String named = sendRawHttp(port, "GET /worldtv/diagnostics.json" + page + "\r\n");
            assertTrue(named.contains("Example Channel"));
            assertFalse(named.contains("cdn.example"));

            assertTrue(sendRawHttp(port, "POST /worldtv/diagnostics/clear" + page
                    + "Origin: https://evil.example\r\n\r\n").startsWith("HTTP/1.1 403"));
            assertTrue(Diagnostics.crashes().length > 0);
            assertTrue(sendRawHttp(port, "POST /worldtv/diagnostics/clear" + page + "\r\n").startsWith("HTTP/1.1 200"));
            assertEquals(0, Diagnostics.crashes().length);
            assertEquals(0, sessionFiles(dir).length);
        } finally {
            srv.stop();
        }
    }

    private static File[] sessionFiles(File dir) {
        File[] f = dir.listFiles((d, n) -> n.startsWith("session-"));
        return f == null ? new File[0] : f;
    }

    @Test
    public void diagnosticsAreGroupedBySessionAndStaySmall() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("wtv").toFile();
        for (int i = 0; i < 25; i++) {
            Diagnostics.open(dir); // a new session, as when WorldTV starts
            Diagnostics.log("Session number " + i);
        }
        Diagnostics.saveCrash("main", new IllegalStateException("last one"));
        String last = "Session number 24";
        JSONObject d = Diagnostics.summary();
        for (int i = 0; i < 750 && !d.getJSONArray("sessions").toString().contains(last); i++) {
            Thread.sleep(20);
            d = Diagnostics.summary();
        }
        assertEquals(20, d.getJSONArray("sessions").length()); // 25 started, the newest 20 kept
        JSONObject newest = d.getJSONArray("sessions").getJSONObject(0);
        assertTrue(newest.getString("events").contains(last));
        assertEquals(1, newest.getJSONArray("crashes").length());
        assertEquals(0, d.getJSONArray("sessions").getJSONObject(1).getJSONArray("crashes").length());

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 40; i++) text.append("a long event ");
        for (int i = 0; i < 400; i++) Diagnostics.log(i + " " + text);
        for (int i = 0; i < 750 && !Diagnostics.summary().toString().contains("399 a long"); i++) Thread.sleep(20);
        assertTrue(Diagnostics.summary().toString().contains("399 a long"));
        File[] kept = sessionFiles(dir);
        assertEquals(20, kept.length);
        // 400 events of ~520 bytes are ~208 KB written; a session file stays near 64 KB.
        for (File f : kept) assertTrue(f.getName() + " is " + f.length(), f.length() < 65536 + 2048);
    }

    @Test
    public void mergedCatalogComesBackTheSame() throws Exception {
        File file = new File(java.nio.file.Files.createTempDirectory("wtv").toFile(), "catalog.bin");
        TvRepository.Catalog c = new TvRepository.Catalog();
        c.countries.put("FR", new String[]{"France", null});
        c.categoryNames.put("news", "News");
        Channel a = new Channel(false, "a.fr", "Côte TV");
        a.country = "FR";
        a.countryName = "France";
        a.categories = new String[]{"news"};
        a.languages = new String[]{"fr"};
        a.sources.add(new Channel.Source("https://one.example/a", null, "UA", "720p", "Nice", false));
        a.sources.add(new Channel.Source("https://two.example/a", "https://ref.example", null, null, null, true));
        c.all.add(a);
        TvRepository.write(c, file, "v1");

        TvRepository.Data d = TvRepository.arrange(TvRepository.read(file, "v1"));
        Channel b = d.all.get(0);
        assertEquals("tv:a.fr", b.key());
        assertEquals("cote tv", b.searchName());
        assertEquals("News", b.tags);
        assertEquals(a.toJson().put("tags", "News").toString(), b.toJson().toString());
        assertTrue(b.hasLanguage("fr"));
        assertEquals(1, d.byCountry.get("FR").size());
        assertEquals(1, d.byCategory.get("news").size());

        // Other downloads, or a file cut short, mean it has to be made again.
        for (String signature : new String[]{"v2", "v1"}) {
            if (signature.equals("v1")) {
                byte[] all = java.nio.file.Files.readAllBytes(file.toPath());
                java.nio.file.Files.write(file.toPath(), java.util.Arrays.copyOf(all, all.length - 6));
            }
            try {
                TvRepository.read(file, signature);
                fail("accepted " + signature);
            } catch (IOException expected) {
            }
        }
    }

    @Test
    public void favoritesBecomeAGroupAndGroupsAreKept() throws Exception {
        Channel tv = new Channel(false, "a", "A"), fm = new Channel(true, "b", "B");
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("favorites", new JSONArray().put(tv.toJson()).put(fm.toJson()).toString()).apply();
        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        assertEquals(1, g.list("Favorites", false).size());
        assertEquals(1, g.list("Favorites", true).size());
        assertFalse(prefs.contains("favorites"));

        assertTrue(g.add(" News "));
        assertFalse(g.add("news")); // the same name
        assertTrue(g.toggle("News", tv, -1));
        assertFalse(g.toggle("Favorites", tv, -1));
        assertTrue(g.contains(tv.key()));
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(tv, -1));
        assertEquals(java.util.Arrays.asList("News"), g.names(false));
        assertEquals(java.util.Arrays.asList("Favorites"), g.names(true));
        assertFalse(g.rename("News", "favorites"));
        assertTrue(g.rename("News", "NEWS"));

        // Through a backup, and from one made by an older version
        MemoryPrefs other = new MemoryPrefs();
        new BackupRestore(other, new Stats(other)).apply(BackupServer.exportBackup(prefs));
        ChannelGroups copy = new ChannelGroups(other, "Favorites");
        assertEquals(java.util.Arrays.asList("Favorites", "NEWS"), copy.names());
        assertEquals(tv.key(), copy.list("NEWS", false).get(0).key());
        new BackupRestore(other, new Stats(other)).apply(new JSONObject().put("app", "WorldTV")
                .put("favorites", new JSONArray().put(tv.toJson())).toString());
        assertEquals(java.util.Arrays.asList("Starred"), new ChannelGroups(other, "Starred").names());

        g.delete("NEWS");
        assertFalse(g.contains(tv.key()));
        g.clear();
        assertEquals(0, new ChannelGroups(prefs, "Favorites").size());
    }

    @Test
    public void websiteSettingsFollowTheAppsModel() throws Exception {
        SettingsModel m = new SettingsModel();
        String[] now = {"off"};
        int[] runs = {0, 0};
        m.section("🔎", "Browsing");
        m.heading("Lists");
        m.row("hideGeo", "Hide", () -> "About").choices(() -> java.util.Arrays.asList(new String[]{"on", "On"},
                new String[]{"off", "Off"}), () -> now[0], v -> now[0] = v);
        m.action("Clear", "Clear", () -> "", () -> "Clear  ›", () -> runs[0]++).clears(() -> now[0].equals("on"), () -> runs[1]++);
        JSONArray rows = m.json().getJSONObject(0).getJSONArray("rows");
        assertEquals("heading", rows.getJSONObject(0).getString("type"));
        assertEquals("off", rows.getJSONObject(1).getString("now"));
        assertEquals("Clear", rows.getJSONObject(2).getString("value"));
        assertFalse(m.run("Clear")); // nothing to clear
        assertFalse(m.set("hideGeo", "maybe"));
        assertFalse(m.set("other", "on"));
        assertFalse(m.run("hideGeo"));
        assertTrue(m.set("hideGeo", "on"));
        assertEquals("on", now[0]);
        assertTrue(m.run("Clear"));
        assertEquals(0, runs[0]); // the website asks by itself instead of wanting a second press
        assertEquals(1, runs[1]);
    }

    @Test
    public void websiteAddsChannelsOnlyForThePage() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, null);
        List<Channel> added = new java.util.ArrayList<>();
        srv.site = new BackupServer.Site() {
            public long revision() { return 7; }
            public String settings() { return "{}"; }
            public String stats() { return "{}"; }
            public String library() { return "[]"; }
            public boolean set(String id, String value) { return id.equals("a") && value.equals("b"); }
            public boolean run(String id) { return false; }
            public String channels() { return "{}"; }
            public int add(boolean radio, List<Channel> found) { added.addAll(found); return found.size(); }
            public boolean remove(String key) { return false; }
        };
        int port = srv.start(0);
        String base = "http://127.0.0.1:" + port + "/worldtv";
        try {
            for (String route : new String[]{"stats", "library"}) {
                String request = "GET /worldtv/" + route + ".json HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\nX-WorldTV-Page: 1\r\n\r\n";
                assertTrue(sendRawHttp(port, request).startsWith("HTTP/1.1 200 OK"));
            }
            assertEquals(403, post(base + "/channels/add", "{\"link\":\"https://a.example/x.m3u8\"}", false));
            assertEquals(0, added.size());
            assertEquals(200, post(base + "/channels/add", "{\"link\":\"https://a.example/x.m3u8\",\"name\":\"Mine\"}", true));
            assertEquals("Mine", added.get(0).name);
            assertEquals(200, post(base + "/channels/add", "{\"link\":\"file:///etc/hosts\"}", true));
            assertEquals(1, added.size());
            assertEquals(200, post(base + "/channels/add", new JSONObject().put("radio", true)
                    .put("playlist", "#EXTM3U\n#EXTINF:-1 group-title=\"News;Talk\",One\nhttps://a.example/1\nhttps://a.example/2").toString(), true));
            assertEquals(3, added.size());
            assertTrue(added.get(1).radio);
            assertEquals("News / Talk", added.get(1).tags);
            assertEquals(400, post(base + "/settings/set", "{}", true));
            assertEquals(200, post(base + "/settings/set", "{\"id\":\"a\",\"value\":\"b\"}", true));
        } finally {
            srv.stop();
        }
    }

    private static int post(String url, String json, boolean fromPage) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        if (fromPage) c.setRequestProperty("X-WorldTV-Page", "1");
        c.getOutputStream().write(json.getBytes("UTF-8"));
        try {
            return c.getResponseCode();
        } finally {
            c.disconnect();
        }
    }

    private static Channel channel(String id, String name, String... urls) {
        Channel c = new Channel(false, id, name);
        for (String url : urls) c.sources.add(new Channel.Source(url, null, null, null, null, false));
        return c;
    }

    @Test
    public void statsPlayAChannelAsItIsToday() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats st = new Stats(prefs);
        Channel before = channel("a", "A", "https://old.example/1");
        st.tried(before);
        st.add(before, null, null, 5 * 60_000);
        // The list was refreshed since: the channel moved. Playing it again keeps the new address.
        Channel after = channel("a", "A", "https://new.example/1");
        st.tried(after);
        st.add(after, null, null, 5 * 60_000);
        st.save();
        st = new Stats(prefs);
        List<Stats.Play> plays = st.plays(false, 0, 5);
        assertEquals(1, plays.size());
        assertEquals("https://new.example/1", st.channel(plays.get(0).entry).sources.get(0).url);

        // Chosen in Stats before it was played again: today's list wins over the saved copy.
        Channel saved = channel("b", "B", "https://old.example/b1", "https://old.example/b2").withStream("https://old.example/b2");
        Channel live = channel("b", "B", "https://new.example/b1", "https://old.example/b2");
        List<Channel> all = java.util.Arrays.asList(channel("x", "X", "https://x.example/"), live);
        Channel now = MainActivity.latest(saved, all);
        assertEquals("https://new.example/b1", now.sources.get(0).url);
        assertEquals(1, now.groupStream()); // still tied to the stream the row was about
        // That stream is gone: tied to none, so WorldTV asks which one.
        Channel moved = MainActivity.latest(saved, Collections.singletonList(channel("b", "B", "https://new.example/b1", "https://new.example/b2")));
        assertEquals(-1, moved.groupStream());
        assertEquals("https://new.example/b2", moved.sources.get(1).url);
        // No longer in the list: the saved copy is all there is.
        assertSame(saved, MainActivity.latest(saved, Collections.singletonList(channel("x", "X", "https://x.example/"))));
    }

    @Test
    public void multiViewCountsEveryPlayingPaneButTimeTunedInOnce() {
        Stats st = new Stats(new MemoryPrefs());
        Channel heardOne = channel("a", "A", "https://a.example/1"), mutedOne = channel("b", "B", "https://b.example/1", "https://b.example/2");
        PlayCounter heard = new PlayCounter(), muted = new PlayCounter();
        long start = 5_000_000;
        heard.record(st, start, heardOne, null, null, true);
        muted.record(st, start, mutedOne, "https://b.example/2", "B (2)", false);
        heard.record(st, start + 10 * 60_000, heardOne, null, null, true);
        muted.record(st, start + 10 * 60_000, null, null, null, false); // that pane stopped
        muted.record(st, start + 30 * 60_000, null, null, null, false); // nothing was playing there meanwhile
        assertEquals(10 * 60_000, st.msFor(heardOne.key()));
        assertEquals("the muted pane's channel counts too", 10 * 60_000, st.msFor(mutedOne.key()));
        assertEquals("ten minutes of two panes are ten minutes tuned in", 10 * 60_000, st.total(false));
        assertEquals(10 * 60_000, st.lastDays(1, false));
        boolean streamCounted = false;
        for (Stats.Play p : st.plays(false, 0, 10)) {
            streamCounted |= "https://b.example/2".equals(p.url) && p.ms == 10 * 60_000;
        }
        assertTrue("each stream counts by itself, in a muted pane too", streamCounted);

        heard.stop(); // leaving WorldTV: the time away isn't counted
        heard.record(st, start + 90 * 60_000, null, null, null, true);
        assertEquals(10 * 60_000, st.msFor(heardOne.key()));
    }

    @Test
    public void timeTunedInComesFromThePaneHeardOrElseTheFirstPlaying() {
        assertEquals(2, PlayCounter.totalFrom(new boolean[]{true, false, true, false}, 2));
        assertEquals("the heard pane is paused or loading", 1, PlayCounter.totalFrom(new boolean[]{false, true, true, false}, 0));
        assertEquals(-1, PlayCounter.totalFrom(new boolean[]{false, false, false, false}, 0));
    }

    @Test
    public void statsSavedInTheBackgroundNeverReplaceNewerOnes() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats st = new Stats(prefs);
        Channel c = channel("a", "A", "https://a.example/1");
        // The background thread is busy, so the first save is still waiting when the second one happens.
        java.util.concurrent.CountDownLatch busy = new java.util.concurrent.CountDownLatch(1);
        Stats.writer().execute(() -> {
            try {
                busy.await();
            } catch (InterruptedException ignored) {
            }
        });
        st.add(c, null, null, 5 * 60_000);
        st.saveSoon();
        assertNull("it was written on the caller's thread", prefs.getString("stats", null));
        st.add(c, null, null, 7 * 60_000);
        st.save(); // leaving WorldTV: written at once
        assertEquals(12 * 60_000, new Stats(prefs).total(false));
        busy.countDown();
        Stats.writer().submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS); // the waiting save has run
        assertEquals(12 * 60_000, new Stats(prefs).total(false));

        // By itself a background save does get written.
        st.add(c, null, null, 60_000);
        st.saveSoon();
        Stats.writer().submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(13 * 60_000, new Stats(prefs).total(false));

        // A restore drops a save that is still waiting, so it can't overwrite what was restored.
        java.util.concurrent.CountDownLatch busyAgain = new java.util.concurrent.CountDownLatch(1);
        Stats.writer().execute(() -> {
            try {
                busyAgain.await();
            } catch (InterruptedException ignored) {
            }
        });
        st.add(c, null, null, 60_000);
        st.saveSoon();
        assertTrue(st.beginRestore());
        prefs.edit().putString("stats", "{\"restored\":true}").commit();
        busyAgain.countDown();
        Stats.writer().submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("{\"restored\":true}", prefs.getString("stats", null));
    }

    @Test
    public void aPauseEndsOnTheStreamThatWasPlaying() {
        // Stream 0 was chosen, it broke, and backup 2 took over: play goes on with 2.
        assertEquals(2, MainActivity.streamAfterPause(false, 2, 0));
        assertEquals(0, MainActivity.streamAfterPause(false, 0, 0));
        // Every stream had failed: start over from the chosen one.
        assertEquals(0, MainActivity.streamAfterPause(true, 2, 0));
    }

    @Test
    public void onlyTheStreamThatFailedIsListed() {
        MemoryPrefs prefs = new MemoryPrefs();
        Channel c = new Channel(false, "a", "A");
        c.sources.add(new Channel.Source("https://x.example/1", null, null, "720p", "East", false));
        c.sources.add(new Channel.Source("https://x.example/2", null, null, "480p", "West", false));
        Stats st = new Stats(prefs);
        st.tried(c);
        st.streamFailed(c, 0, "East");
        st.worked(c, 1);
        assertFalse(st.recentlyFailed(c)); // the channel still plays
        assertTrue(st.streamFailing(c, 0));
        assertFalse(st.streamFailing(c, 1));
        st.save();
        st = new Stats(prefs);
        assertTrue(st.streamFailing(c, 0));
        assertEquals(1, st.failing(5).size());
        assertEquals("East", st.failing(5).get(0).stream.name);
        st.worked(c, 0);
        assertFalse(st.streamFailing(c, 0));
        assertEquals(2, st.failing(5).get(0).tries);

        // All of them: that is the channel, and not its streams as well
        st = new Stats(new MemoryPrefs());
        st.tried(c);
        st.streamFailed(c, 0, "East");
        st.streamFailed(c, 1, "West");
        st.failed(c);
        assertTrue(st.recentlyFailed(c));
        assertEquals(1, st.failing(5).size());
        assertTrue(st.failing(5).get(0).stream == null);
        // Each stays marked, also after a restart, until it plays.
        st.save();
        st.worked(c, 1);
        assertFalse(st.recentlyFailed(c));
        assertTrue(st.streamFailing(c, 0));
        assertFalse(st.streamFailing(c, 1));

        // One by one, on different visits: the channel counts as failed too, until one plays or it's forgotten
        st = new Stats(new MemoryPrefs());
        assertFalse(st.hasFailing());
        st.streamFailed(c, 0, "East");
        assertFalse(st.recentlyFailed(c));
        st.streamFailed(c, 1, "West");
        assertTrue(st.recentlyFailed(c));
        st.worked(c, 1);
        assertFalse(st.recentlyFailed(c));
        st.streamFailed(c, 1, "West");
        assertTrue(st.hasFailing());
        st.forgetFailing();
        assertFalse(st.recentlyFailed(c));
        assertFalse(st.hasFailing());
        assertEquals(2, st.failing(5).size()); // what failed most is still in Stats
        st.failed(c);
        assertTrue(st.recentlyFailed(c));
        st.forgetFailing();
        assertFalse(st.recentlyFailed(c));
    }

    @Test
    public void hiddenStreamsArentCountedOrOffered() {
        Channel c = new Channel(false, "a", "A");
        c.sources.add(new Channel.Source("https://x.example/1", null, null, "1080p", "East", false));
        c.sources.add(new Channel.Source("https://x.example/2", null, null, "720p", "West", false));
        c.sources.add(new Channel.Source("https://x.example/3", null, null, "480p", "North", false));
        assertEquals(java.util.Arrays.asList(0, 1, 2), c.streams(-1));
        java.util.Set<Integer> failed = new java.util.HashSet<>(java.util.Arrays.asList(0));
        try {
            Channel.hidden = (ch, stream) -> failed.contains(stream);
            assertEquals(java.util.Arrays.asList(1, 2), c.streams(-1));
            assertEquals("2 streams  ·  720p / 480p", c.meta());
            assertEquals("Stream 1 of 2", c.streamNumber(1));
            assertEquals(java.util.Arrays.asList(0, 1, 2), c.streams(0)); // it's playing after all
            failed.add(1);
            assertEquals("480p", c.meta()); // one left: nothing to count
            failed.add(2);
            assertEquals(java.util.Arrays.asList(0, 1, 2), c.streams(-1)); // none left: all of them, marked
        } finally {
            Channel.hidden = (ch, stream) -> false;
        }
    }

    private static String hints(String text) {
        StringBuilder b = new StringBuilder();
        for (String[] item : KeyHints.parse(text)) b.append('[').append(item[0]).append(']').append(item[1]);
        return b.toString();
    }

    @Test
    public void keyHintsTellKeysFromDescriptions() {
        assertEquals("[OK]open", hints("OK  ·  open"));
        assertEquals("[OK]open[BACK]close", hints("OK  open   ·   BACK  close"));
        assertEquals("[◀ ▶]switch tab[OK]select[BACK]go back", hints("◀ ▶  switch tab  ·  OK  select  ·  BACK  go back"));
        assertEquals("[▲ at the top]go to the filters", hints("▲ at the top  ·  go to the filters"));
        assertEquals("[null]Type a name, then ✓ on the keyboard", hints("Type a name, then ✓ on the keyboard"));
    }

    @Test
    public void updateCheckWorksFromTheReleasePage() throws Exception {
        UpdateRelease r = UpdateRelease.parse(UpdateRelease.fromPage("https://github.com/hcallen/WorldTV/releases/tag/v1.1.17"));
        assertEquals("1.1.17", r.version);
        assertEquals("https://github.com/hcallen/WorldTV/releases/download/v1.1.17/WorldTV.apk", r.apk);
        assertEquals("", r.notes);
        try {
            UpdateRelease.fromPage("https://github.com/hcallen/WorldTV/releases");
            org.junit.Assert.fail();
        } catch (org.json.JSONException expected) {
        }
    }

    @Test
    public void groupsRememberWhichStreamWasAdded() throws Exception {
        Channel c = new Channel(false, "a", "A");
        c.sources.add(new Channel.Source("https://x.example/1", null, null, "720p", "East", false));
        c.sources.add(new Channel.Source("https://x.example/2", null, null, "480p", null, false));
        MemoryPrefs prefs = new MemoryPrefs();
        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        g.add("News");
        g.add("Any");
        g.toggle("News", c, 1);
        g.toggle("Any", c, -1);
        g = new ChannelGroups(prefs, "Favorites");
        assertEquals(1, g.get("News", c, 1).groupStream());
        assertEquals("Stream 2 of 2  ·  A  ·  480p", g.list("News", false).get(0).meta()); // named like in the stream list
        assertEquals(-1, g.get("Any", c, -1).groupStream());
        assertEquals(-1, c.groupStream());
        assertEquals(-1, g.everything(false).get(0).groupStream());
        g.setStreams(key -> "https://gone.example/"); // not one of its streams
        assertEquals(-1, g.get("Any", c, -1).groupStream());
        g.setStreams(key -> "https://x.example/1"); // only where it isn't known yet
        assertEquals(0, new ChannelGroups(prefs, "Favorites").get("Any", c, 0).groupStream());
        assertEquals(1, g.get("News", c, 1).groupStream());
        Recents recents = new Recents(new MemoryPrefs());
        recents.add(g.get("News", c, 1));
        assertEquals("2 streams  ·  720p / 480p", recents.list(false, 5).get(0).meta());
    }

    /** Owner (2026-12-16): a group holds streams, not channels, and can hold several streams of one channel. */
    @Test
    public void aGroupHoldsStreamsSeveralOfAChannelEachByItself() throws Exception {
        Channel c = new Channel(false, "a", "A");
        c.sources.add(new Channel.Source("https://x.example/1", null, null, "720p", "East", false));
        c.sources.add(new Channel.Source("https://x.example/2", null, null, "480p", "West", false));
        c.sources.add(new Channel.Source("https://x.example/3", null, null, "480p", "North", false));
        Channel one = new Channel(false, "b", "B");
        one.sources.add(new Channel.Source("https://y.example/", null, null, "720p", null, false));
        MemoryPrefs prefs = new MemoryPrefs();
        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        g.add("News");
        assertTrue(g.toggle("News", c, 0));
        assertTrue(g.toggle("News", one, -1));
        assertTrue(g.toggle("News", c, 2)); // a second stream of the same channel: added, not taken out
        g = new ChannelGroups(prefs, "Favorites"); // as saved
        List<Channel> news = g.list("News", false);
        assertEquals(3, news.size());
        assertEquals(0, news.get(0).groupStream());
        assertEquals("b", news.get(1).id);
        assertEquals(2, news.get(2).groupStream()); // in the order added
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(c, 0));
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(c, 2));
        assertEquals(java.util.Collections.emptyList(), g.namesWith(c, 1)); // that stream isn't in it
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(one, -1));
        assertEquals("Stream 3 of 3  ·  North  ·  480p", g.get("News", c, 2).meta());
        // Taking one stream out leaves the other.
        assertFalse(g.toggle("News", c, 0));
        assertEquals(java.util.Collections.emptyList(), g.namesWith(c, 0));
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(c, 2));
        assertTrue(g.contains(c.key())); // the 📁 mark: a stream of it is in a group
        assertEquals(2, new ChannelGroups(prefs, "Favorites").list("News", false).size());
        assertFalse(g.toggle("News", c, 2));
        assertFalse(g.contains(c.key()));
        assertEquals(1, g.everything(false).size());

        // One added by an older version without its stream counts for each stream, and goes out as one.
        g.add("Old");
        assertTrue(g.toggle("Old", c, -1));
        assertEquals(java.util.Arrays.asList("Old"), g.namesWith(c, 1));
        assertFalse(g.toggle("Old", c, 1));
        assertEquals(java.util.Collections.emptyList(), g.namesWith(c, -1));
        // Tied to a stream later, it keeps its place, and isn't there twice when that stream is there already.
        assertTrue(g.toggle("Old", c, -1));
        assertTrue(g.toggle("Old", one, -1));
        assertEquals(1, g.setStream("Old", c.key(), "https://x.example/2").groupStream());
        assertEquals(java.util.Arrays.asList("a", "b"), idsOf(g.list("Old", false)));
        assertEquals(1, g.list("Old", false).get(0).groupStream());
        // Saved by an older version with the channel twice, untied and tied to stream 2: tying the first drops it.
        prefs.edit().putString("groups", new org.json.JSONArray().put(new org.json.JSONObject().put("name", "Twice")
                .put("channels", new org.json.JSONArray().put(c.toJsonWithStream())
                        .put(c.withStream("https://x.example/2").toJsonWithStream()))).toString()).commit();
        g = new ChannelGroups(prefs, "Favorites");
        assertEquals(2, g.list("Twice", false).size());
        assertEquals(1, g.setStream("Twice", c.key(), "https://x.example/2").groupStream());
        assertEquals(1, g.list("Twice", false).size());
    }

    private static List<String> idsOf(List<Channel> list) {
        List<String> out = new ArrayList<>();
        for (Channel c : list) out.add(c.id);
        return out;
    }

    @Test
    public void infoLineListsEveryQuality() {
        Channel c = new Channel(false, "x", "X");
        c.tags = "News, Business"; // as saved by older versions
        for (String q : new String[]{"480p", "1080p", null, "720p", "1080p"}) {
            c.sources.add(new Channel.Source("https://x.example/" + c.sources.size(), null, null, q, null, false));
        }
        assertEquals("1080p / 720p / 480p", c.qualities());
        assertEquals("News / Business  ·  5 streams  ·  1080p / 720p / 480p", c.meta());
        c.sources.add(new Channel.Source("https://x.example/y", null, null, "576p", "X West", false));
        assertEquals("News / Business  ·  X West", c.playbackDescription(5));
        assertEquals("News / Business  ·  X", c.playbackDescription(0)); // unnamed streams still say which one is on
        assertEquals("News / Business  ·  X", c.playbackDescription(1)); // the Stream N of M badge tells them apart, not a web address
        assertTrue(c.streamText(1).endsWith("x.example")); // the stream choices still show it
        Channel one = new Channel(false, "y", "Y");
        one.sources.add(new Channel.Source("https://y.example/", null, null, "720p", null, false));
        assertEquals("", one.playbackDescription(0)); // one stream: the title already names it
        assertEquals("News / Business  ·  Stream 1 of 6  ·  X  ·  480p", c.meta(0)); // while it plays: only that stream
        assertEquals("News / Business  ·  Stream 6 of 6  ·  X West  ·  576p", c.meta(5));
    }

    /** Owner (2026-12-16): with a country or category filter set, the rows don't repeat it. */
    @Test
    public void rowsLeaveOutTheCountryOrCategoryAFilterAlreadyNames() {
        Channel c = new Channel(false, "x", "X");
        c.country = "FR";
        c.countryName = "France";
        c.tags = "News / Business";
        c.sources.add(new Channel.Source("https://x.example/", null, null, "720p", null, false));
        String flag = Util.flag("FR") + " ";
        assertEquals(flag + "France  ·  News / Business  ·  720p", c.meta());
        assertEquals(flag + "France  ·  News / Business  ·  720p", c.meta(true, true));
        assertEquals("News / Business  ·  720p", c.meta(false, true));
        assertEquals(flag + "France  ·  720p", c.meta(true, false));
        assertEquals("720p", c.meta(false, false));
        // Tied to one of several streams (the Guide's rows, a group's): the same leaves out the same.
        c.sources.add(new Channel.Source("https://x.example/2", null, null, "1080p", "X 2", false));
        Channel tied = c.withStream("https://x.example/2");
        assertEquals(flag + "France  ·  News / Business  ·  Stream 2 of 2  ·  X 2  ·  1080p", tied.meta(true, true));
        assertEquals("Stream 2 of 2  ·  X 2  ·  1080p", tied.meta(false, false));
        assertEquals(flag + "France  ·  Stream 2 of 2  ·  X 2  ·  1080p", tied.meta(true, false));
    }

    @Test
    public void guidesShareSearchFirstMenuAndModeSpecificLabels() {
        List<Group> tv = new java.util.ArrayList<>(Group.menu(false)), radio = new java.util.ArrayList<>(Group.menu(true));
        assertEquals(Group.SEARCH, tv.get(0).type);
        // The program guide is TV's own (radio stations publish none), right above the globe.
        int guide = -1;
        for (int i = 0; i < tv.size(); i++) if (tv.get(i).type == Group.GUIDE) guide = i;
        assertEquals(Group.GLOBE, tv.get(guide + 1).type);
        assertEquals(Group.RECENT, tv.get(guide + 2).type);
        assertEquals(Group.GROUPS, tv.get(guide + 3).type); // owner: Groups right below Recent
        assertEquals(Group.CUSTOM, tv.get(guide + 4).type);
        // Radio has Popular worldwide (listener counts, which TV has none of), right above Stats (owner).
        int popular = -1;
        for (int i = 0; i < radio.size(); i++) if (radio.get(i).type == Group.POPULAR) popular = i;
        assertEquals(Group.CUSTOM, radio.get(popular - 1).type);
        assertEquals(Group.STATS, radio.get(popular + 1).type);
        for (Group g : tv) assertNotEquals(Group.POPULAR, g.type);
        for (Group g : radio) assertNotEquals(Group.GUIDE, g.type);
        tv.remove(guide);
        radio.remove(popular);
        assertEquals(tv.size(), radio.size());
        for (int i = 0; i < tv.size(); i++) {
            Group t = tv.get(i), r = radio.get(i);
            assertEquals(t.id, r.id);
            assertEquals(t.type, r.type);
            if (t.type == Group.CUSTOM || t.type == Group.REFRESH) assertNotEquals(t.label, r.label);
            else assertEquals(t.label, r.label);
        }
    }

    @Test
    public void countryRanksCombineRadioAndTvAndBreakTiesConsistently() throws Exception {
        Stats stats = new Stats(new MemoryPrefs());
        for (String code : new String[]{"US", "UK", "GB", "CA"}) {
            Channel c = new Channel(code.equals("GB"), code, "Demo");
            c.country = code;
            stats.add(c, null, null, Stats.MINUTE);
        }
        for (int year : new int[]{0, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}) {
            List<Map.Entry<String, Long>> ranked = stats.countriesBy(year, 0);
            assertEquals(3, ranked.size());
            assertEquals("GB", ranked.get(0).getKey());
            assertEquals(2 * Stats.MINUTE, ranked.get(0).getValue().longValue());
            assertEquals("CA", ranked.get(1).getKey());
            assertEquals("US", ranked.get(2).getKey());
        }
        assertEquals("GB", stats.summary(2026).getJSONArray("countries").getJSONArray(0).getString(0));
    }

    @Test
    public void companionSummarySeparatesStreamsAndOmitsAddresses() throws Exception {
        Stats stats = new Stats(new MemoryPrefs());
        Channel c = new Channel(false, "demo", "Demo");
        c.country = "US";
        stats.add(c, "https://x.example/east", "East", 4 * Stats.MINUTE);
        stats.add(c, "https://x.example/west", "West", 6 * Stats.MINUTE);
        stats.add(new Channel(true, "fm", "FM"), null, null, Stats.MINUTE);
        JSONObject data = stats.summary(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR));
        assertFalse(data.toString().contains("example"));
        assertEquals(2, data.getJSONObject("tv").getJSONArray("yearTop").length());
        assertEquals("Demo · West", data.getJSONObject("tv").getJSONArray("top").getJSONArray(0).getString(0));
        assertEquals(10 * Stats.MINUTE, data.getJSONArray("days").getJSONArray(13).getLong(0));
        assertEquals(Stats.MINUTE, data.getJSONObject("radio").getLong("week"));
        assertEquals(12, data.getJSONArray("months").length());
        assertEquals(1, data.getJSONArray("countries").length());
    }

    @Test
    public void statsRememberWhichStreamWasWatched() {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats stats = new Stats(prefs);
        Channel c = new Channel(false, "bbc", "BBC One");
        stats.add(c, "https://x.example/east", "East", 5 * Stats.MINUTE);
        stats.add(c, "https://x.example/west", "West", 9 * Stats.MINUTE);
        stats.add(c, "https://x.example/east", "East", 6 * Stats.MINUTE);
        stats.add(c, "https://x.example/north", "North", 1000); // flicked past
        stats.save();
        for (int year : new int[]{0, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}) {
            List<Stats.Play> plays = new Stats(prefs).plays(false, year, 5);
            assertEquals(2, plays.size()); // a row for each stream
            assertEquals("East", plays.get(0).stream.name);
            assertEquals("https://x.example/east", plays.get(0).url);
            assertEquals(11 * Stats.MINUTE, plays.get(0).ms);
            assertEquals("West", plays.get(1).stream.name);
        }
        stats = new Stats(prefs);
        stats.add(c, null, null, 4 * Stats.MINUTE); // from before streams were told apart
        assertEquals(3, stats.plays(false, 0, 5).size());
        assertTrue(stats.plays(false, 0, 5).get(2).stream == null);
        assertEquals(4 * Stats.MINUTE, stats.plays(false, 0, 5).get(2).ms);
        assertEquals(1, stats.count(false)); // still one channel
    }

    @Test
    public void setupsCanBeCopiedFromOlderTvsThatIndentTheirReply() throws Exception {
        // WorldTV 1.2.12 and older reply with the setup indented: bigger than what a TV takes as an upload.
        StringBuilder pad = new StringBuilder();
        while (pad.length() < 10 * 1024 * 1024) pad.append("\n        ");
        String body = "{\n  \"result\": \"done\",\n  \"backup\": {\n    \"app\": \"WorldTV\"," + pad + "\"custom\": \"[]\"\n  }\n}";
        assertTrue(body.length() > BackupServer.MAX_BODY_BYTES);
        try (java.net.ServerSocket older = new java.net.ServerSocket(0)) {
            Thread tv = new Thread(() -> {
                try (Socket s = older.accept()) {
                    java.io.InputStream in = s.getInputStream();
                    StringBuilder head = new StringBuilder();
                    while (!head.toString().endsWith("\r\n\r\n")) head.append((char) in.read());
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)content-length: *(\\d+)").matcher(head);
                    int left = m.find() ? Integer.parseInt(m.group(1)) : 0;
                    while (left-- > 0) in.read();
                    byte[] reply = body.getBytes(StandardCharsets.UTF_8);
                    OutputStream out = s.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + reply.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(reply);
                    out.flush();
                } catch (IOException ignored) {
                    // the test below reports what went wrong
                }
            });
            tv.start();
            TvSync.Call call = new TvSync.Call();
            assertEquals(TvSync.Result.DONE, call.send(peer(older.getLocalPort()), "Me", null));
            assertEquals("WorldTV", new JSONObject(call.backup).getString("app"));
            tv.join(10_000);
        }
    }

    @Test
    public void mostPlayedChannelsComeFirst() {
        Stats stats = new Stats(new MemoryPrefs());
        java.util.List<Channel> list = new java.util.ArrayList<>();
        for (String id : new String[]{"a", "b", "c", "d"}) list.add(new Channel(false, id, id));
        stats.add(list.get(1), null, null, 1000);
        stats.add(list.get(3), null, null, 5000);
        stats.mostPlayedFirst(list);
        StringBuilder order = new StringBuilder();
        for (Channel c : list) order.append(c.id);
        assertEquals("dbac", order.toString());
    }

    /** A TV that answers every question the same way; null leaves it unanswered. */
    private static BackupServer.SyncHost tv(String name, Boolean answer, AtomicBoolean dismissed) {
        return tv(name, answer, dismissed, Collections.emptyList());
    }

    private static BackupServer.SyncHost tv(String name, Boolean answer, AtomicBoolean dismissed, List<TvSync.Peer> peers) {
        return tv(name, answer, dismissed, peers, null);
    }

    /** @param onAsk run when the TV is asked to show a question */
    private static BackupServer.SyncHost tv(String name, Boolean answer, AtomicBoolean dismissed, List<TvSync.Peer> peers, Runnable onAsk) {
        return new BackupServer.SyncHost() {
            @Override public List<TvSync.Peer> findTvs() { return peers; }
            @Override public boolean prepareCopy() { return true; }
            @Override public String name() { return name; }
            @Override public String model() { return "Model"; }
            @Override public String version() { return "1.0"; }
            @Override public void ask(TvSync.Question q) {
                if (onAsk != null) onAsk.run();
                if (answer != null) q.settle(answer);
            }
            @Override public void dismiss(TvSync.Question q) { if (dismissed != null) dismissed.set(true); }
        };
    }

    private static TvSync.Peer peer(int port) {
        TvSync.Peer p = new TvSync.Peer();
        p.name = "Other";
        p.ip = "127.0.0.1";
        p.port = port;
        return p;
    }

    private static JSONObject browserSync(int port, String action, JSONObject data) throws Exception {
        String body = data.toString();
        String reply = sendRawHttp(port, "POST /worldtv/sync/" + action + " HTTP/1.1\r\nHost: 127.0.0.1:" + port
                + "\r\nX-WorldTV-Page: 1\r\nContent-Type: application/json\r\nContent-Length: "
                + body.getBytes(StandardCharsets.UTF_8).length + "\r\n\r\n" + body);
        assertTrue(reply.startsWith("HTTP/1.1 200 OK"));
        return new JSONObject(reply.substring(reply.indexOf("\n\n") + 2));
    }

    @Test
    public void companionCopiesOnlyAfterTheOtherTvApproves() throws Exception {
        for (boolean send : new boolean[]{true, false}) for (boolean allow : new boolean[]{true, false}) {
            MemoryPrefs a = new MemoryPrefs(), b = new MemoryPrefs();
            a.edit().putString("set_lang", "en").apply();
            b.edit().putString("set_lang", "fr").apply();
            AtomicBoolean reloaded = new AtomicBoolean();
            BackupServer other = new BackupServer(b, new BackupRestore(b, new Stats(b)), tv("Other", allow, null), null);
            TvSync.Peer peer = peer(other.start(0));
            peer.id = "other";
            BackupServer local = new BackupServer(a, new BackupRestore(a, new Stats(a)),
                    tv("Local", null, null, Collections.singletonList(peer)), () -> reloaded.set(true));
            try {
                int port = local.start(0);
                JSONObject request = new JSONObject().put("direction", send ? "send" : "copy").put("id", peer.id);
                assertEquals("missing", browserSync(port, "copy", request).getString("result"));
                assertEquals(1, browserSync(port, "find", new JSONObject()).getJSONArray("peers").length());
                JSONObject reply = browserSync(port, "copy", request);
                assertEquals(allow ? "done" : "declined", reply.getString("result"));
                assertFalse(reply.has("backup"));
                assertEquals(allow && !send ? "fr" : "en", a.getString("set_lang", ""));
                assertEquals(allow && send ? "en" : "fr", b.getString("set_lang", ""));
                assertEquals(allow && !send, reloaded.get());
            } finally {
                local.stop();
                other.stop();
            }
        }
    }

    @Test
    public void radioFiltersPersistPerCountryAndClear() {
        MemoryPrefs prefs = new MemoryPrefs();
        RadioBrowse filters = new RadioBrowse(prefs);
        filters.country("CA");
        filters.genre("jazz");
        filters.country("US");
        assertNull(filters.genre());
        filters.country("CA");
        RadioBrowse restored = new RadioBrowse(prefs);
        assertEquals("CA", restored.country());
        assertEquals("jazz", restored.genre());
        Channel music = new Channel(true, "j", "Café FM");
        music.genreMask = RadioGenres.classify("jazz");
        Channel news = new Channel(true, "n", "Cafe News");
        news.genreMask = RadioGenres.classify("news");
        assertEquals(Collections.singletonList(music), restored.query("cafe", "any").filter(java.util.Arrays.asList(music, news)));
        assertTrue(restored.query("news", "any").filter(Collections.singletonList(music)).isEmpty());
        // Genre counts: the same stations, country and search, with each genre in turn.
        RadioBrowse.Query inCanada = restored.query("cafe", "any");
        assertEquals("c:CA", inCanada.source()); // the genre and the search are applied on the device
        assertEquals(inCanada.source(), inCanada.withGenre("news").source());
        assertEquals(Collections.singletonList(news), inCanada.withGenre("news").filter(java.util.Arrays.asList(music, news)));
        assertEquals(2, inCanada.withGenre(null).filter(java.util.Arrays.asList(music, news)).size());
        restored.clear();
        assertEquals("s:cafe", restored.query("cafe", "any").source());
        assertEquals("l:fr", restored.query("", "fr").source());
        assertNull(new RadioBrowse(prefs).country());
        restored.country("CA");
        assertNull(restored.genre());
    }

    @Test
    public void syncNeedsAnAnswerOnTheOtherTv() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("set_lang", "es").putString("favorites", "[{\"id\":\"a\"}]").commit();
        AtomicBoolean restored = new AtomicBoolean(false);
        JSONObject mine = new JSONObject("{\"app\":\"WorldTV\",\"settings\":{\"set_lang\":\"fr\"},\"favorites\":[]}");

        BackupServer no = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), tv("Den", false, null),
                () -> restored.set(true));
        TvSync.Peer p = peer(no.start(0));
        try {
            assertEquals(TvSync.Result.DECLINED, new TvSync.Call().send(p, "Me", mine));
            TvSync.Call copy = new TvSync.Call();
            assertEquals(TvSync.Result.DECLINED, copy.send(p, "Me", null));
            assertNull(copy.backup);
            assertEquals("es", prefs.getString("set_lang", ""));
            assertFalse(restored.get());
            assertNull("finds itself", TvSync.probe("127.0.0.1", p.port));
        } finally {
            no.stop();
        }

        BackupServer yes = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), tv("Den", true, null),
                () -> restored.set(true));
        p = peer(yes.start(0));
        try {
            TvSync.Call copy = new TvSync.Call();
            assertEquals(TvSync.Result.DONE, copy.send(p, "Me", null));
            assertEquals("es", new JSONObject(copy.backup).getJSONObject("settings").getString("set_lang"));
            assertFalse(restored.get());
            assertEquals(TvSync.Result.FAILED, new TvSync.Call().send(p, "Me", new JSONObject("{\"app\":\"Else\"}")));
            assertEquals("es", prefs.getString("set_lang", ""));
            assertEquals(TvSync.Result.DONE, new TvSync.Call().send(p, "Me", mine));
            assertEquals("fr", prefs.getString("set_lang", ""));
            for (int i = 0; i < 50 && !restored.get(); i++) Thread.sleep(20);
            assertTrue(restored.get());
        } finally {
            yes.stop();
        }
    }

    @Test
    public void syncAsksOneQuestionAtATimeAndEndsWhenCancelled() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        AtomicBoolean dismissed = new AtomicBoolean(false);
        java.util.concurrent.CountDownLatch asked = new java.util.concurrent.CountDownLatch(1);
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)),
                tv("Den", null, dismissed, Collections.emptyList(), asked::countDown), null);
        TvSync.Peer p = peer(srv.start(0));
        try {
            TvSync.Call first = new TvSync.Call();
            Thread t = new Thread(() -> first.send(p, "Me", null));
            t.start();
            assertTrue("the first question never reached the TV", asked.await(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(TvSync.Result.BUSY, new TvSync.Call().send(p, "Me", null));
            assertFalse(dismissed.get());
            first.cancel();
            for (int i = 0; i < 100 && !dismissed.get(); i++) Thread.sleep(30);
            assertTrue(dismissed.get());
        } finally {
            srv.stop();
        }
    }

    @Test
    public void syncRejectsWebPages() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), tv("Den", true, null), null);
        int port = srv.start(0);
        try {
            String host = "Host: 127.0.0.1:" + port + "\r\n";
            assertTrue(sendRawHttp(port, "GET /worldtv/hello HTTP/1.1\r\n" + host + "\r\n").startsWith("HTTP/1.1 403"));
            String hello = sendRawHttp(port, "GET /worldtv/hello HTTP/1.1\r\n" + host + "X-WorldTV-Sync: 1\r\n\r\n");
            assertTrue(hello.startsWith("HTTP/1.1 200") && hello.contains("\"name\":\"Den\""));
            String post = "POST /worldtv/request HTTP/1.1\r\n" + host + "X-WorldTV-Sync: 1\r\nContent-Length: 2\r\n";
            assertTrue(sendRawHttp(port, post + "Content-Type: application/json\r\nOrigin: http://127.0.0.1:" + port
                    + "\r\n\r\n{}").startsWith("HTTP/1.1 403"));
            assertTrue(sendRawHttp(port, post + "Content-Type: text/plain\r\n\r\n{}").startsWith("HTTP/1.1 415"));
        } finally {
            srv.stop();
        }
    }

    /** Answers every request with the same reply: a stand-in for a faulty or hostile device on port 8765. */
    private static java.net.ServerSocket answering(String body) throws IOException {
        java.net.ServerSocket server = new java.net.ServerSocket(0, 8, java.net.InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    int length = 0;
                    for (String line; (line = in.readLine()) != null && !line.isEmpty(); ) {
                        if (line.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) length = Integer.parseInt(line.substring(15).trim());
                    }
                    for (int i = 0; i < length; i++) in.read();
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    OutputStream out = s.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + bytes.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                    out.write(bytes);
                    out.flush();
                } catch (IOException ignored) {
                    // closed, or the caller hung up
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return server;
    }

    @Test
    public void jsonNestedTooDeepIsRefusedInsteadOfClosingWorldTV() throws Exception {
        // Android's JSON parser calls itself once per "[": this many overflow the stack.
        String nested = "[".repeat(200_000);
        MemoryPrefs prefs = new MemoryPrefs();
        AtomicBoolean restored = new AtomicBoolean(false);
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), tv("Den", true, null), () -> restored.set(true));
        int port = srv.start(0);
        try {
            String host = "Host: 127.0.0.1:" + port + "\r\n", length = "Content-Type: application/json\r\nContent-Length: " + nested.length() + "\r\n\r\n";
            // From another TV, and from the website
            assertTrue(sendRawHttp(port, "POST /worldtv/offer HTTP/1.1\r\n" + host + "X-WorldTV-Sync: 1\r\n" + length + nested).startsWith("HTTP/1.1 400"));
            assertTrue(sendRawHttp(port, "POST /worldtv/restore HTTP/1.1\r\n" + host + "X-WorldTV-Page: 1\r\n" + length + nested).startsWith("HTTP/1.1 400"));
            assertFalse(restored.get());
            // and it still answers afterwards
            assertTrue(sendRawHttp(port, "GET /worldtv/hello HTTP/1.1\r\n" + host + "X-WorldTV-Sync: 1\r\n\r\n").startsWith("HTTP/1.1 200"));
        } finally {
            srv.stop();
        }

        // The other way round: a device that answers this TV with such a reply.
        try (java.net.ServerSocket other = answering(nested)) {
            assertEquals(TvSync.Result.FAILED, new TvSync.Call().send(peer(other.getLocalPort()), "Me", null));
        }
    }

    @Test
    public void syncCleansNamesAndKnowsHomeNetworkAddresses() throws Exception {
        assertEquals("Den 2", TvSync.cleanName(" Den\n\t2 ", "x"));
        assertEquals("x", TvSync.cleanName("\u0000", "x"));
        assertTrue(TvSync.isIpv4("192.168.1.20"));
        assertFalse(TvSync.isIpv4("192.168.1.256"));
        assertFalse(TvSync.isHomeNetwork(java.net.InetAddress.getByName("8.8.8.8"), "192.168.1.2"));
        assertTrue(TvSync.isHomeNetwork(java.net.InetAddress.getByName("192.168.1.20"), "192.168.1.2"));
        // A network with public addresses: only those next to this TV's own count.
        assertTrue(TvSync.isHomeNetwork(java.net.InetAddress.getByName("203.0.113.20"), "203.0.113.2"));
        assertFalse(TvSync.isHomeNetwork(java.net.InetAddress.getByName("203.0.114.20"), "203.0.113.2"));
        assertFalse(TvSync.isHomeNetwork(null, "203.0.113.2"));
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

        // Group titles: "a ; b" becomes "a / b", and a long run of spaces doesn't take quadratic time.
        assertEquals("News / Kids / Talk", Customs.groups(" News ; Kids;  Talk "));
        assertEquals("News", Customs.groups("News"));
        StringBuilder spaces = new StringBuilder("#EXTM3U\n#EXTINF:-1 group-title=\"x");
        for (int i = 0; i < 200_000; i++) spaces.append(' ');
        spaces.append("y\",Slow\nhttps://a.example/1\n");
        long t0 = System.nanoTime();
        List<Channel> slow = Customs.parsePlaylist(false, "", "https://example.com/list.m3u", spaces.toString());
        assertTrue("group title parsing took too long", System.nanoTime() - t0 < 2_000_000_000L);
        assertEquals(1, slow.size());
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

        assertEquals(1, new ChannelGroups(prefs, "Favorites").list("Favorites", false).size());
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
                int left = 1383; // the main pane takes 72% of 1921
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
        assertEquals(2001, new ChannelGroups(target, "Favorites").list("Favorites", false).size());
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
    public void statsWaitingToBeWrittenSurviveAFailedRestore() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats stats = new Stats(prefs);
        // The background thread is busy, so the stats saved just before the restore haven't been written yet.
        java.util.concurrent.CountDownLatch busy = new java.util.concurrent.CountDownLatch(1);
        Stats.writer().execute(() -> {
            try {
                busy.await();
            } catch (InterruptedException ignored) {
            }
        });
        stats.add(channel("a", "A", "https://a.example/1"), null, null, 5 * 60_000);
        stats.saveSoon();
        prefs.failCommit = true;
        try {
            new BackupRestore(prefs, stats).apply("{\"app\":\"WorldTV\",\"settings\":{}}");
            fail("Expected write failure");
        } catch (IOException expected) {
            // the restore failed, so what was there before stays
        }
        prefs.failCommit = false;
        busy.countDown();
        Stats.writer().submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS);
        stats.save(); // leaving WorldTV, with nothing played since
        assertEquals(5 * 60_000, new Stats(prefs).total(false));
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
        assertTrue(new ChannelGroups(prefs, "Favorites").contains(first.key()));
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
    public void logosThatFailedForNowAreTriedAgain() throws Exception {
        FailedImages failed = new FailedImages();
        assertFalse(failed.skip("a", 1_000));
        // No network when WorldTV opened: left alone for a minute, then asked for again.
        failed.add("a", false, 1_000);
        assertTrue(failed.skip("a", 1_001));
        assertTrue(failed.skip("a", 60_999));
        assertFalse(failed.skip("a", 61_000));
        assertFalse(failed.skip("a", 61_001)); // and no longer remembered as failed
        // Not a picture, or no such file: not asked for again.
        failed.add("b", true, 1_000);
        assertTrue(failed.skip("b", 1_000 + 24 * 3_600_000L));
        failed.clear();
        assertFalse(failed.skip("b", 2_000));
        // It doesn't grow without end.
        for (int i = 0; i < 1_000; i++) failed.add("u" + i, true, 0);
        int kept = 0;
        for (int i = 0; i < 1_000; i++) if (failed.skip("u" + i, 0)) kept++;
        assertTrue("kept " + kept, kept > 0 && kept <= 500);

        // Which failures are for good
        assertTrue(Http.isGone(new Http.Status(404)));
        assertTrue(Http.isGone(new Http.Status(410)));
        assertTrue(Http.isGone(new Http.Status(403)));
        assertFalse(Http.isGone(new Http.Status(503)));
        assertFalse(Http.isGone(new Http.Status(429)));
        assertFalse(Http.isGone(new Http.Status(408)));
        assertFalse(Http.isGone(new java.net.UnknownHostException("logos.example")));
        assertFalse(Http.isGone(new java.net.SocketTimeoutException()));
        assertTrue(Http.isGone(new java.net.MalformedURLException("no protocol")));
        try {
            Http.getBytes("https://[bad", 10);
            fail("fetched a malformed address");
        } catch (IOException e) {
            assertTrue(e.toString(), Http.isGone(e));
        }
    }

    @Test
    public void aSaveThatCantBeFinishedKeepsTheOldFile() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("wtv").toFile();
        File dest = new File(dir, "channels.json");
        Util.writeAtomically(dest, out -> out.write("first".getBytes(StandardCharsets.UTF_8)));
        try {
            Util.writeAtomically(dest, out -> {
                out.write("second".getBytes(StandardCharsets.UTF_8));
                // The half-written copy disappears before it can take the old one's place (cleared away meanwhile).
                for (File f : dir.listFiles((d, n) -> n.endsWith(".part"))) assertTrue(f.delete());
            });
            fail("a save that never happened was reported as saved");
        } catch (IOException expected) {
            // reported
        }
        assertEquals("first", new String(java.nio.file.Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
    }

    @Test
    public void filesAreReplacedOnlyByCompleteOnes() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("wtv").toFile();
        File dest = new File(new File(dir, "sub"), "list.json"); // its folder is made when needed
        Util.writeAtomically(dest, out -> out.write("first".getBytes(StandardCharsets.UTF_8)));
        assertEquals("first", new String(java.nio.file.Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
        try {
            Util.writeAtomically(dest, out -> {
                out.write("half of the sec".getBytes(StandardCharsets.UTF_8));
                throw new IOException("connection lost");
            });
            fail("a failed write was reported as saved");
        } catch (IOException expected) {
            assertEquals("connection lost", expected.getMessage());
        }
        assertEquals("first", new String(java.nio.file.Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
        assertArrayEquals(new String[]{"list.json"}, dest.getParentFile().list()); // nothing unfinished left behind
        Util.writeAtomically(dest, out -> out.write("second".getBytes(StandardCharsets.UTF_8)));
        assertEquals("second", new String(java.nio.file.Files.readAllBytes(dest.toPath()), StandardCharsets.UTF_8));
        assertArrayEquals(new String[]{"list.json"}, dest.getParentFile().list());

        // What a closed WorldTV left half-written is cleared away later; a download still running isn't.
        File old = new File(dir, "channels.json.123.part"), running = new File(dir, "radio.json.456.part"), kept = new File(dir, "channels.json");
        for (File f : new File[]{old, running, kept}) assertTrue(f.createNewFile());
        long now = 1_800_000_000_000L;
        assertTrue(old.setLastModified(now - 11 * 60_000) && running.setLastModified(now - 30_000) && kept.setLastModified(now - 3_600_000));
        Util.deleteUnfinished(dir, now);
        assertFalse(old.exists());
        assertTrue(running.exists());
        assertTrue(kept.exists());
    }

    @Test
    public void streamsAreReadOnlyUpToTheirLimit() throws Exception {
        byte[] ten = "0123456789".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(ten, Util.readAll(new java.io.ByteArrayInputStream(ten), 10));
        try {
            Util.readAll(new java.io.ByteArrayInputStream(ten), 9);
            fail("read past the limit");
        } catch (IOException expected) {
            // refused
        }
        assertArrayEquals("0123".getBytes(StandardCharsets.US_ASCII), Util.readStart(new java.io.ByteArrayInputStream(ten), 4));
        assertArrayEquals(ten, Util.readStart(new java.io.ByteArrayInputStream(ten), 50));
        // SHA-256("abc"), from the standard's own examples
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Util.sha256Hex("abc"));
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
        assertSame(countries.get("FR"), data.pickerSource("FR", "sports"));
        assertSame(categories.get("news"), data.pickerSource(null, "news"));
    }

    @Test
    public void cursorFollowsTheRowAcrossFoldersReorderingAndRemoval() {
        Channel a = new Channel(false, "one", "One"), b = new Channel(false, "two", "Two");
        List<Group> folders = Collections.singletonList(new Group(Group.COUNTRY, "FR", "France", 2));
        List<Channel> channels = java.util.Arrays.asList(a, b);
        ListCursor cursor = new ListCursor(folders, channels, 2);
        assertEquals(0, cursor.resolve(Collections.emptyList(), java.util.Arrays.asList(b, a)));
        assertEquals(1, cursor.resolve(folders, Collections.singletonList(a)));
        assertEquals(-1, cursor.resolve(Collections.emptyList(), Collections.emptyList()));
        ListCursor folder = new ListCursor(folders, channels, 0);
        assertEquals(1, folder.resolve(java.util.Arrays.asList(new Group(Group.CATEGORY, "FR", "Other", 1), folders.get(0)), channels));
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
    }

    private static java.util.Set<Integer> heights(Integer... h) {
        return new java.util.HashSet<>(java.util.Arrays.asList(h));
    }

    @Test
    public void multiViewLowersQualityWithinTheStream() {
        StreamOptions o = new StreamOptions();
        assertEquals(0, o.cap(0, heights(1080, 576)));              // one stream: no limit
        assertEquals(576, o.cap(576, heights()));                   // not loaded yet
        assertEquals(576, o.cap(576, heights(1080, 720, 480)));
        assertEquals(720, o.cap(576, heights(1080, 720, 240)));     // 240p is too low
        assertEquals(576, o.cap(576, heights(240)));                // but it's all there is
        assertTrue(StreamOptions.tallerThan(576, heights(1080, 480)));
        assertFalse(StreamOptions.tallerThan(576, heights(480, 360)));
        assertFalse(StreamOptions.tallerThan(576, heights(1080)));  // nothing else to fall back to
        o.uncapped = true;                                          // the lower level failed
        assertEquals(0, o.cap(576, heights(1080, 480)));
        o.tune("next");
        assertEquals(576, o.cap(576, heights(1080, 480)));
        o.height = 1080;                                            // chosen by hand
        assertEquals(0, o.cap(576, heights(1080, 480)));

        MultiLayout grid = new MultiLayout();
        assertEquals(729, MultiLayout.videoHeight(grid.rects(1920, 1080, 2)[1], 1920, 2));
        assertEquals(576, MultiLayout.videoHeight(grid.rects(1920, 1080, 4)[3], 1920, 4));
        grid.select(0);
        assertEquals(1050, MultiLayout.videoHeight(grid.rects(1920, 1080, 3)[0], 1920, 3), 5);
        assertEquals(408, MultiLayout.videoHeight(grid.rects(1920, 1080, 3)[1], 1920, 3), 5);
    }

    @Test
    public void multiViewLowersQualityOfStreamsListedByRateOnly() {
        // Pluto TV lists five levels by rate with no sizes, so a size limit let the top one through.
        java.util.Set<Integer> pluto = heights(640_930, 1_042_180, 1_577_180, 2_294_080, 3_321_280);
        StreamOptions o = new StreamOptions();
        o.tune("pluto");
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, pluto));   // no size seen yet: no limit
        assertTrue(o.saw(3_321_280, 684, 0));
        assertFalse(o.saw(3_321_280, 684, 4_000));                // nothing new
        assertFalse(o.saw(0, 684, 4_000));
        assertEquals(Integer.MAX_VALUE, o.rateCap(0, pluto));     // one stream: no limit
        assertEquals(2_294_080, o.rateCap(576, pluto));           // ≈568p
        assertEquals(1_042_180, o.rateCap(408, pluto));           // ≈383p
        assertEquals(1_042_180, o.rateCap(320, pluto));           // ≈300p is too low: the next one up
        assertEquals(3_321_280, o.rateCap(729, pluto));           // all fit

        // Focus view: the main pane is worth every level, the side panes a low one.
        MultiLayout focus = new MultiLayout();
        focus.select(0);
        int main = MultiLayout.videoHeight(focus.rects(1920, 1080, 4)[0], 1920, 4);
        int side = MultiLayout.videoHeight(focus.rects(1920, 1080, 4)[1], 1920, 4);
        assertEquals(3_321_280, o.rateCap(main, pluto));
        assertEquals(408, side, 2);
        assertEquals(1_042_180, o.rateCap(side, pluto));          // ≈383p

        // Ads come in other sizes at the same rate: a level keeps the size it shows most.
        assertFalse(o.saw(3_321_280, 1080, 60_000));              // an ad after a minute of 684p
        assertFalse(o.saw(3_321_280, 240, 75_000));
        assertFalse(o.saw(3_321_280, 684, 90_000));               // and back
        assertEquals(2_294_080, o.rateCap(576, pluto));
        assertEquals(2_294_080, o.rateCap(560, pluto));           // ≈568p
        assertFalse(o.saw(3_321_280, 720, 100_000));              // a new size that keeps playing
        assertTrue(o.saw(3_321_280, 684, 400_000));               // takes over after a while
        assertEquals(1_577_180, o.rateCap(560, pluto));           // 2.29 Mbps now looks like ≈598p

        // A level seen playing counts as it is: one step down when the guess was off, then no going back and forth.
        o.forgetSizes();
        assertTrue(o.saw(3_321_280, 684, 0));
        assertTrue(o.saw(2_294_080, 720, 4_000));
        assertEquals(1_577_180, o.rateCap(576, pluto));           // ≈597p: close enough to try
        assertTrue(o.saw(1_577_180, 640, 8_000));                 // taller than guessed
        assertEquals(1_042_180, o.rateCap(576, pluto));           // ≈520p
        assertTrue(o.saw(1_042_180, 432, 12_000));
        assertEquals(1_042_180, o.rateCap(576, pluto));
        assertFalse(o.saw(1_042_180, 432, 30_000));
        assertEquals(1_042_180, o.rateCap(576, pluto));
        assertEquals(640_930, o.rateCap(200, heights(640_930, 3_321_280))); // none fits: the smallest

        o.uncapped = true;                                        // the lower level failed
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, pluto));
        o.uncapped = false;
        o.quality(1_042_180, true);                               // chosen by hand
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, pluto));
        o.quality(0, false);
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, heights(3_321_280))); // nothing to choose from
        o.forgetSizes();                                          // another of the channel's streams
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, pluto));
        o.saw(3_321_280, 684, 0);
        o.tune("next");
        assertEquals(Integer.MAX_VALUE, o.rateCap(576, pluto));
    }

    @Test
    public void aLinkStillBeingReadIsDroppedWhenTheFormCloses() {
        FormState form = new FormState();
        form.open();
        int first = form.begin();
        assertTrue(first >= 0);
        assertTrue(form.busy());
        assertEquals(-1, form.begin()); // Save again while it reads: nothing new starts
        form.close();                    // BACK
        assertFalse(form.busy());
        assertFalse("a cancelled link was added", form.finish(first));
        // Opened again (for a group's name, say) while the old link was still being read
        form.open();
        int ticket = form.begin();
        form.close();
        form.open();
        assertFalse(form.finish(ticket));
        assertTrue(form.begin() >= 0); // the new form's own Save works
        // Nothing cancelled: the answer is used, once.
        FormState plain = new FormState();
        plain.open();
        int t = plain.begin();
        assertTrue(plain.finish(t));
        assertFalse(plain.busy());
        assertFalse(plain.finish(t));
    }

    @Test
    public void anUpdateThatFailsIsNeverTakenForInstalled() {
        assertTrue(Util.succeeds(() -> {}));
        assertFalse(Util.succeeds(() -> { throw new IOException(); }));      // no message
        assertFalse(Util.succeeds(() -> { throw new SecurityException("installs not allowed"); }));
        assertFalse(Util.succeeds(() -> { throw new IllegalStateException(); }));
    }

    @Test
    public void namesAreListedUnderTheirLetterAsListsSortThem() {
        assertEquals('O', LetterJump.letter("Österreich"));
        assertEquals('E', LetterJump.letter("état"));
        assertEquals('C', LetterJump.letter("Côte d'Ivoire"));
        assertEquals('B', LetterJump.letter("brazil"));
        // Leading signs don't count, as in the A–Z sort; every name starting with a digit is one stop, #.
        assertEquals('D', LetterJump.letter("_DEEJAY"));
        assertEquals('D', LetterJump.letter("- DJ"));
        assertEquals('#', LetterJump.letter(".977"));
        assertEquals('#', LetterJump.letter("1+1"));
        assertEquals('#', LetterJump.letter("24 Horas"));
        assertEquals('#', LetterJump.letter(""));
        assertEquals('#', LetterJump.letter(null));
        assertEquals('Ж', LetterJump.letter("жара"));
        // Where the menu language sorts a letter by itself, it is a stop of its own: Ñ in Spanish.
        assertEquals('N', LetterJump.letter("Ñandú"));
        try {
            I18n.set("es");
            assertEquals('Ñ', LetterJump.letter("Ñandú"));
            assertEquals('E', LetterJump.letter("état"));
        } finally {
            I18n.set("en");
        }
    }

    @Test
    public void listsSortByNameIgnoringAccentsAndLeadingSignsAndInOrderListsStayAsTheyAre() {
        List<Channel> list = new ArrayList<>();
        for (String n : new String[]{"Zulu", "_DEEJAY", "état", "Alpha", "Écho", "beta"}) list.add(new Channel(true, n, n));
        I18n.sortByName(list);
        List<String> names = new ArrayList<>();
        for (Channel c : list) names.add(c.name);
        assertEquals(Arrays.asList("Alpha", "beta", "_DEEJAY", "Écho", "état", "Zulu"), names);
        // Sorting a sorted list again keeps it (ties too, in their order).
        Channel same1 = new Channel(true, "s1", "Same"), same2 = new Channel(true, "s2", "same");
        List<Channel> again = new ArrayList<>(Arrays.asList(list.get(0), same2, same1, list.get(5)));
        List<Channel> before = new ArrayList<>(again);
        I18n.sortByName(again);
        assertEquals(before, again);
        // A list in reverse order is not taken for sorted.
        List<Channel> reverse = new ArrayList<>(list);
        Collections.reverse(reverse);
        I18n.sortByName(reverse);
        assertEquals(list, reverse);
    }

    private static LetterJump.Index letters(int folders, String... names) {
        return new LetterJump.Index(names.length, folders, i -> names[i]);
    }

    @Test
    public void holdingUpOrDownStepsAnAToZListLetterByLetterAndStopsAtTheEnds() {
        // A folder row above the channels, then # A A B B B C Z
        LetterJump.Index l = letters(1, "🇫🇷  France", "1+1", "Abc", "Alpha", "Beta", "Bravo", "Bulgar", "Charlie", "Zulu");
        assertEquals(1, l.step(0, 1));   // from the folder: the first letter (#)
        assertEquals(2, l.step(1, 1));   // # -> A
        assertEquals(4, l.step(2, 1));   // A -> B, from the first A
        assertEquals(4, l.step(3, 1));   // and from inside A
        assertEquals(7, l.step(5, 1));   // B -> C
        assertEquals(8, l.step(7, 1));   // C -> Z
        assertEquals(-1, l.step(8, 1));  // the end: no wrap
        assertEquals(4, l.step(6, -1));  // up from inside B: the start of B first
        assertEquals(2, l.step(4, -1));  // then the start of A
        assertEquals(1, l.step(2, -1));  // then #
        assertEquals(0, l.step(1, -1));  // then the top, the folder
        assertEquals(-1, l.step(0, -1)); // the top: no wrap
        assertEquals(-1, l.step(-1, 1));
        assertEquals(LetterJump.NONE, l.letter(0));
        assertEquals('B', l.letter(5));
        // The last letter steps on to the last row.
        LetterJump.Index tail = letters(0, "Alpha", "Zed", "Zero");
        assertEquals(1, tail.step(0, 1));
        assertEquals(2, tail.step(1, 1));
    }

    @Test
    public void letterJumpsGoAToZWhateverOrderTheListIsIn() {
        // Most played first: Zed, Bob, Ann, then the rest A–Z. Steps still go # A B C … Z.
        LetterJump.Index l = letters(0, "Zed", "Bob", "Ann", "Bill", "Carl", "9 News");
        assertArrayEquals(new char[]{'#', 'A', 'B', 'C', 'Z'}, l.letters);
        assertArrayEquals(new int[]{5, 2, 1, 4, 0}, l.first);
        assertEquals(1, l.step(2, 1));   // A -> the first B, above it
        assertEquals(4, l.step(3, 1));   // B -> C
        assertEquals(0, l.step(4, 1));   // C -> Z, the first row
        assertEquals(-1, l.step(0, 1));  // after Z: the end (the last row is #, back where the hold began)
        assertEquals(1, l.step(3, -1));  // up from a later B: the first B
        assertEquals(2, l.step(1, -1));  // from the first B: A
        assertEquals(5, l.step(2, -1));  // from A: #
        assertEquals(-1, l.step(5, -1)); // from #: the end (the top row is Z)

        // Holding a key through such a list always comes to an end, a letter at a time, never back and forth.
        for (String[] names : new String[][]{{"Carl", "Ann", "Bob"}, {"Zed", "Bob", "Ann", "Bill", "Carl", "9 News"},
                {"Bob", "Ann", "Bob", "Ann"}}) {
            LetterJump.Index list = letters(0, names);
            for (int start = 0; start < names.length; start++) {
                for (int dir : new int[]{1, -1}) {
                    int at = start, steps = 0;
                    StringBuilder path = new StringBuilder(String.valueOf(at));
                    for (int next = list.step(at, dir); next >= 0; next = list.step(at, dir)) {
                        at = next;
                        path.append(' ').append(at);
                        assertTrue(java.util.Arrays.toString(names) + " held " + dir + ": " + path, ++steps <= names.length);
                    }
                }
            }
        }

        // Digits come before every letter, Latin or not.
        assertArrayEquals(new char[]{'#', 'Ж'}, letters(0, "Жара", "1TV").letters);
    }

    @Test
    public void aHeldKeyMovesRowsForAMomentThenStepsALetterEveryQuarterSecond() {
        LetterJump hold = new LetterJump();
        assertEquals(LetterJump.MOVE, hold.key(1000, 1000, 0));   // a press moves a row
        assertEquals(LetterJump.MOVE, hold.key(1000, 1500, 1));   // the first repeats too
        assertEquals(LetterJump.MOVE, hold.key(1000, 1699, 5));
        assertEquals(LetterJump.STEP, hold.key(1000, 1700, 6));   // held 0.7 s: a letter
        assertEquals(LetterJump.WAIT, hold.key(1000, 1750, 7));   // repeats in between wait
        assertEquals(LetterJump.WAIT, hold.key(1000, 1949, 11));
        assertEquals(LetterJump.STEP, hold.key(1000, 1950, 12));  // a quarter second later: the next letter
        // A new press starts again with rows.
        assertEquals(LetterJump.MOVE, hold.key(5000, 5000, 0));
        assertEquals(LetterJump.MOVE, hold.key(5000, 5600, 3));
        assertEquals(LetterJump.STEP, hold.key(5000, 5710, 6));
    }

    @Test
    public void aListsLettersAreReadOnceAndEachStepIsQuick() {
        int n = 20000;
        String[] names = new String[n];
        for (int i = 0; i < n; i++) names[i] = (char) ('A' + i * 26 / n) + "Station " + i;
        int[] reads = {0};
        LetterJump.Index l = new LetterJump.Index(n, 0, i -> { reads[0]++; return names[i]; });
        assertEquals(n, reads[0]);
        assertEquals(26, l.letters.length);
        int at = 0, steps = 0;
        while ((at = l.step(at, 1)) >= 0) steps++;
        assertEquals(26, steps); // B … Z, then the last row
        assertEquals(n, reads[0]); // stepping never reads the names again
    }

    @Test
    public void categoriesAreNamedForTheListTheyFilter() {
        List<Group> tv = Collections.singletonList(new Group(Group.CATEGORY, "news", "📰  News", 0));
        assertEquals("Hits & top 40", MainActivity.categoryLabel("hits", true, tv));
        assertEquals("R&B & soul", MainActivity.categoryLabel("rnb", true, tv));
        // A TV list in the pop-up while radio is browsed (or the other way round) keeps its own names.
        assertEquals("📰  News", MainActivity.categoryLabel("news", false, tv));
        assertEquals("News", MainActivity.categoryLabel("news", true, tv)); // the radio genre of that name
        assertEquals("Hits", MainActivity.categoryLabel("hits", false, tv)); // not a TV category: its key
        assertEquals("Other", MainActivity.categoryLabel("", true, tv));
    }

    @Test
    public void radioCountryCountsMatchWhatChoosingThemShows() {
        assertEquals(2000, MainActivity.radioCountShown(null, "", 2000));
        assertEquals(2000, MainActivity.radioCountShown(null, "  ", 2000));
        assertEquals(0, MainActivity.radioCountShown("jazz", "", 2000)); // the genre kept for it shows fewer
        assertEquals(0, MainActivity.radioCountShown(null, "café", 2000)); // so does a search
    }

    @Test
    public void holdingLeftGoesBackOneScreenOnly() {
        int left = android.view.KeyEvent.KEYCODE_DPAD_LEFT, back = android.view.KeyEvent.KEYCODE_BACK;
        int down = android.view.KeyEvent.ACTION_DOWN, up = android.view.KeyEvent.ACTION_UP;
        assertTrue(MainActivity.backOneScreen(left, down, 0));
        assertFalse(MainActivity.backOneScreen(left, down, 1)); // held: the repeats do nothing
        assertFalse(MainActivity.backOneScreen(left, down, 5));
        assertFalse(MainActivity.backOneScreen(left, up, 0));
        assertTrue(MainActivity.backOneScreen(back, up, 0));
        assertFalse(MainActivity.backOneScreen(back, down, 0));
    }

    /** The texts the app passes to I18n.t / f / upper: each string that is an argument of its own (not one used inside an expression). */
    private static java.util.Set<String> menuTexts() throws IOException {
        java.util.Set<String> out = new java.util.TreeSet<>();
        java.util.regex.Matcher call = java.util.regex.Pattern.compile("I18n\\.(?:t|f|upper)\\(").matcher("");
        File[] files = new File("src/main/java/app/worldtv").listFiles((d, n) -> n.endsWith(".java") && !n.startsWith("I18n"));
        assertNotNull(files);
        assertTrue(files.length > 10);
        for (File f : files) {
            String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            call.reset(s);
            while (call.find()) {
                int depth = 1;
                for (int j = call.end(); depth > 0 && j < s.length(); j++) {
                    char c = s.charAt(j);
                    if (c == '"') {
                        int k = j + 1;
                        while (s.charAt(k) != '"') k += s.charAt(k) == '\\' ? 2 : 1;
                        // "device".equals(…) is a comparison, not a text shown
                        if (depth == 1 && !s.startsWith(".", k + 1)) out.add(unescape(s.substring(j + 1, k)));
                        j = k;
                    } else if (c == '(') depth++;
                    else if (c == ')') depth--;
                    else if (c == ',' && depth == 1) break; // the arguments that fill in a template
                }
            }
        }
        return out;
    }

    /** A Java string literal's text, as the program sees it. */
    private static String unescape(String literal) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if (c != '\\') {
                b.append(c);
                continue;
            }
            char e = literal.charAt(++i);
            if (e == 'n') b.append('\n');
            else if (e == 't') b.append('\t');
            else if (e == 'u') {
                b.append((char) Integer.parseInt(literal.substring(i + 1, i + 5), 16));
                i += 4;
            } else b.append(e);
        }
        return b.toString();
    }

    @Test
    public void everyMenuTextIsTranslated() throws Exception {
        java.util.Set<String> texts = menuTexts();
        assertTrue(texts.size() > 200);
        assertTrue(texts.contains("Previous station"));
        List<String> missing = new java.util.ArrayList<>();
        for (String t : texts) if (!I18n.translated(t)) missing.add(t);
        assertEquals("texts without a translation into every language", Collections.emptyList(), missing);
    }

    @Test
    public void burstsOfWorkRunOncePerInterval() {
        Throttle t = new Throttle(150);
        assertEquals(0, t.request(1_000));   // first: at once
        t.ran(1_000);
        assertEquals(100, t.request(1_050)); // soon after: at the end of the interval
        assertEquals(-1, t.request(1_060));  // more meanwhile: covered by the one waiting
        assertEquals(-1, t.request(1_149));
        t.ran(1_150);
        assertEquals(150, t.request(1_150));
        t.cancel();                           // the Guide closed: the wait is forgotten
        assertEquals(0, t.request(1_400));   // a quiet moment later: at once again
    }

    @Test
    public void languagesAreNamedInTheMenuLanguage() {
        try {
            I18n.set("en");
            assertEquals("English", MainActivity.languageName("en"));
            assertEquals("English", MainActivity.languageName("en-US"));
            assertEquals("German", MainActivity.languageName("de"));
            assertEquals("", MainActivity.languageName("und"));
            assertEquals("", MainActivity.languageName(null));
            I18n.set("fr");
            assertEquals("Allemand", MainActivity.languageName("de")); // capitalised, as a menu entry
        } finally {
            I18n.set("en");
        }
    }

    @Test
    public void streamsAreLabelledTheSameWhereverTheyAreListed() {
        Channel c = new Channel(false, "a", "A");
        c.sources.add(new Channel.Source("https://a.example/1", null, null, "720p", "East", false));
        c.sources.add(new Channel.Source("https://b.example/2", null, null, "480p", "West", true));
        assertEquals("Stream 1 of 2  ·  East  ·  720p", c.streamLabel(0));
        assertEquals("Stream 2 of 2  ·  West  ·  480p  ·  🔒 region-locked", c.streamLabel(1));
        assertEquals("Stream 2 of 2  ·  West  ·  480p  ·  🔒 region-locked", c.meta(1)); // no country or categories
        assertEquals("East  ·  720p", c.streamDescription(0));
        assertEquals("West  ·  480p  ·  🔒 region-locked", c.streamDescription(1));
        assertEquals("Stream 2 of 2  ·  West  ·  480p  ·  🔒 region-locked", c.streamLabel(5)); // past the end: the last
    }

    @Test
    public void theRadioClockTurnsWithTheMinute() {
        long minute = 1_800_000_000_000L - 1_800_000_000_000L % 60_000; // on a minute
        assertEquals(60_000, MainActivity.untilNextMinute(minute));
        assertEquals(15_000, MainActivity.untilNextMinute(minute + 45_000));
        assertEquals(60_500, MainActivity.untilNextMinute(minute + 59_500)); // too close: the one after
    }

    @Test
    public void countryListsCountWhatEachCountryWouldShow() {
        Channel a = new Channel(false, "a", "A"), b = new Channel(false, "b", "B"), c = new Channel(false, "c", "C");
        a.country = "FR";
        b.country = "FR";
        c.country = "US";
        TvRepository.Data data = new TvRepository.Data(java.util.Arrays.asList(a, b, c), new HashMap<>(), new HashMap<>(),
                java.util.Arrays.asList(new Group(Group.COUNTRY, "FR", "France", 2), new Group(Group.COUNTRY, "US", "USA", 1),
                        new Group(Group.COUNTRY, "DE", "Germany", 4)),
                Collections.emptyList());
        // Only the French ones match the other filters: the US and Germany have none, but Germany is the one chosen.
        List<String[]> items = MainActivity.countryItems(data, java.util.Arrays.asList(a, b), "DE");
        assertEquals(3, items.size());
        assertEquals("*", items.get(0)[0]);
        assertEquals("🌍  All countries  ·  2", items.get(0)[1]);
        assertEquals("France  ·  2", items.get(1)[1]);
        assertEquals("DE", items.get(2)[0]);
        assertEquals("Germany  ·  0", items.get(2)[1]);
    }

    @Test
    public void okIsAPressOrAHoldNeverBoth() {
        PressOrHold ok = new PressOrHold();
        // A quick press: down, up.
        assertEquals(PressOrHold.NOTHING, ok.key(true, 0, false));
        assertEquals(PressOrHold.PRESS, ok.key(false, 0, false));
        // Held: one repeat isn't a hold yet; the second is, once; letting go then does nothing.
        assertEquals(PressOrHold.NOTHING, ok.key(true, 0, false));
        assertEquals(PressOrHold.NOTHING, ok.key(true, 1, false));
        assertEquals(PressOrHold.HOLD, ok.key(true, 2, false));
        assertEquals(PressOrHold.NOTHING, ok.key(true, 3, false));
        assertEquals(PressOrHold.NOTHING, ok.key(false, 0, false));
        // A remote that marks the hold itself, on the first repeat.
        ok.key(true, 0, false);
        assertEquals(PressOrHold.HOLD, ok.key(true, 1, true));
        ok.key(false, 0, false);
        // OK let go here after it went down somewhere else (it opened this list): nothing.
        assertEquals(PressOrHold.NOTHING, ok.key(false, 0, false));
        assertEquals(PressOrHold.NOTHING, ok.key(true, 5, true)); // a hold that began elsewhere
        // The screen changed while it was down.
        ok.key(true, 0, false);
        ok.reset();
        assertEquals(PressOrHold.NOTHING, ok.key(false, 0, false));
    }

    @Test
    public void aPaneBuffersLessWhileOtherStreamsShareTheScreen() {
        PaneLoadControl c = new PaneLoadControl();
        androidx.media3.exoplayer.analytics.PlayerId id = androidx.media3.exoplayer.analytics.PlayerId.UNSET;
        c.onPrepared(id);
        c.onTracksSelected(loadParams(id, 0, false), new androidx.media3.exoplayer.source.TrackGroupArray(),
                new androidx.media3.exoplayer.trackselection.ExoTrackSelection[0]);
        // Alone, a stream buffers up to 50 s (media3's own default); with others on screen, 12 s.
        assertTrue(c.shouldContinueLoading(loadParams(id, 20_000_000, false)));
        c.multiView = true;
        assertFalse(c.shouldContinueLoading(loadParams(id, 20_000_000, false)));
        assertTrue(c.shouldContinueLoading(loadParams(id, 11_000_000, false)));
        // Multi-view panes start playing with 1.5 s buffered; a stream alone with 1 s (media3's default).
        assertFalse(c.shouldStartPlayback(loadParams(id, 1_200_000, false)));
        c.multiView = false;
        assertTrue(c.shouldStartPlayback(loadParams(id, 1_200_000, false)));
        assertTrue(c.shouldContinueLoading(loadParams(id, 20_000_000, false))); // back to one: buffers more again
        c.onReleased(id);
    }

    private static androidx.media3.exoplayer.LoadControl.Parameters loadParams(androidx.media3.exoplayer.analytics.PlayerId id,
            long bufferedUs, boolean rebuffering) {
        return new androidx.media3.exoplayer.LoadControl.Parameters(id, androidx.media3.common.Timeline.EMPTY,
                androidx.media3.exoplayer.LoadControl.EMPTY_MEDIA_PERIOD_ID, 0, bufferedUs, 1f, true, rebuffering,
                androidx.media3.common.C.TIME_UNSET, androidx.media3.common.C.TIME_UNSET);
    }

    @Test
    public void pagesMergeIntoTheSortedListInOrder() {
        List<Integer> sorted = new java.util.ArrayList<>(java.util.Arrays.asList(1, 4, 7, 10));
        assertEquals(java.util.Arrays.asList(0, 1, 4, 4, 5, 7, 10, 11),
                MainActivity.mergeSorted(sorted, java.util.Arrays.asList(0, 4, 5, 11), Integer::compare));
        // The list a pane plays from stays as it was: its rows still match the pane's place in it.
        assertEquals(java.util.Arrays.asList(1, 4, 7, 10), sorted);
        assertEquals(java.util.Arrays.asList(2, 3), MainActivity.mergeSorted(new java.util.ArrayList<>(), java.util.Arrays.asList(2, 3), Integer::compare));
        assertEquals(java.util.Arrays.asList(2, 3), MainActivity.mergeSorted(java.util.Arrays.asList(2, 3), new java.util.ArrayList<>(), Integer::compare));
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

    /** The stream played until t, then stalls: what the watch does about it in the next minute, and when. */
    private static long[] stallAfterPlaying(StallWatch w, long t) {
        w.ready();
        w.buffering(t);
        return tickUntilAction(w, t + 1_000, t + 60_000, false, 15_000);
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
        // The default 15 s: nothing arriving gives up after 12 s, a slow stream gets the full 15 s.
        assertEquals(15, MainActivity.DEFAULT_STALL_SECS);
        w.start(0);
        assertArrayEquals(new long[]{12_000, fail}, tickUntilAction(w, 1_000, 60_000, false, 15_000));
        w.start(0);
        assertArrayEquals(new long[]{15_000, fail}, tickUntilAction(w, 1_000, 60_000, true, 15_000));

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

    /** Owner (2026-12-16): never reload for ever, or the failed-stream handling would never come. */
    @Test
    public void aStreamThatKeepsStallingEveryMinuteFailsOverInTheEnd() {
        int fail = StallWatch.Step.FAIL.ordinal(), reload = StallWatch.Step.RELOAD.ordinal();
        StallWatch w = new StallWatch();
        w.start(0);
        w.ready();
        // Plays for about a minute after each reload, then stalls: one reload every 75 s, never 3 within 3 minutes.
        long t = 0;
        int reloads = 0;
        long[] act;
        while (true) {
            t += 60_000;
            act = stallAfterPlaying(w, t);
            assertNotEquals(-1, act[0]);
            t = act[0];
            if (act[1] != reload) break;
            reloads++;
            assertTrue("still reloading after " + t / 1000 + " s", t < 30 * 60_000);
        }
        assertEquals(fail, act[1]);
        assertEquals(StallWatch.MAX_RELOADS_LONG, reloads);
        assertTrue("failed over after " + t / 1000 + " s", t <= StallWatch.LONG_WINDOW_MS);

        // An occasional stall during a long watch, every 4 minutes, keeps being reloaded.
        w.start(0);
        w.ready();
        t = 0;
        for (int i = 0; i < 12; i++) {
            t += 240_000;
            act = stallAfterPlaying(w, t);
            assertEquals("stall " + i + " at " + t / 1000 + " s", reload, act[1]);
            t = act[0];
        }
    }

    @Test
    public void frozenPicturesAreReloaded() {
        StallWatch.Step wait = StallWatch.Step.WAIT, reload = StallWatch.Step.RELOAD, fail = StallWatch.Step.FAIL;
        StallWatch w = new StallWatch();
        w.start(0);
        w.ready();
        for (int t = 1; t <= 10; t++) assertEquals(wait, w.playing(t * 1_000, t * 25, t * 1_000));
        // The sound goes on but no more pictures come out.
        for (int t = 11; t <= 17; t++) assertEquals(wait, w.playing(t * 1_000, 250, t * 1_000));
        assertEquals(reload, w.playing(18_000, 250, 18_000));
        // It freezes again after each reload; when reloading doesn't help, the sound is left playing.
        int reloads = 0;
        for (int t = 19; t <= 120; t++) {
            StallWatch.Step step = w.playing(t * 1_000, 250, t * 1_000);
            assertNotEquals(fail, step);
            if (step == reload) reloads++;
        }
        assertEquals(StallWatch.MAX_RELOADS - 1, reloads);

        // A still image with sound, and radio, stand still on purpose.
        w.start(200_000);
        w.ready();
        for (int t = 200; t <= 260; t++) assertEquals(wait, w.playing(t * 1_000, 1, t * 1_000));
        w.start(300_000);
        w.ready();
        for (int t = 300; t <= 360; t++) assertEquals(wait, w.playing(t * 1_000, -1, t * 1_000));

        // Nothing moves at all: reloaded, then given up.
        w.start(400_000);
        w.ready();
        StallWatch.Step last = wait;
        for (int t = 400; t <= 460 && last != fail; t++) last = w.playing(t * 1_000, -1, 0);
        assertEquals(fail, last);

        // Not checked for a while (paused): no old time counts.
        w.start(500_000);
        w.ready();
        for (int t = 500; t <= 510; t++) w.playing(t * 1_000, (t - 500) * 25, t);
        assertEquals(wait, w.playing(600_000, 250, 510));
    }

    private static java.nio.ByteBuffer sample(int... bytes) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocateDirect(64);
        for (int v : bytes) b.put((byte) v);
        return b;
    }

    @Test
    public void picturesMarkedTwiceReachTheDecoderWhole() {
        // Start mark, SPS, PPS: the settings alone.
        java.nio.ByteBuffer settings = sample(0, 0, 0, 1, 9, 0x10, 0, 0, 0, 1, 0x67, 1, 2, 0, 0, 1, 0x68, 3);
        assertFalse(WholePictures.hasPicture(settings));
        assertEquals(18, settings.position());
        // Start mark, SEI, IDR: the picture. Also an ordinary one, and something unrecognizable.
        java.nio.ByteBuffer picture = sample(0, 0, 0, 1, 9, 0x10, 0, 0, 1, 6, 5, 0, 0, 1, 0x65, 7, 8);
        assertTrue(WholePictures.hasPicture(picture));
        assertTrue(WholePictures.hasPicture(sample(0, 0, 0, 1, 9, 0x30, 0, 0, 1, 0x41, 7)));
        assertTrue(WholePictures.hasPicture(sample(1, 2, 3)));

        byte[] first = new byte[settings.position()];
        settings.flip();
        settings.get(first);
        WholePictures.prepend(first, picture);
        java.nio.ByteBuffer whole = sample(0, 0, 0, 1, 9, 0x10, 0, 0, 0, 1, 0x67, 1, 2, 0, 0, 1, 0x68, 3,
                0, 0, 1, 6, 5, 0, 0, 1, 0x65, 7, 8);
        whole.flip();
        picture.flip();
        assertEquals(whole, picture);

        // No room: the picture stays as it was.
        java.nio.ByteBuffer tight = java.nio.ByteBuffer.allocate(8);
        tight.put(new byte[]{0, 0, 1, 0x65, 7, 8});
        WholePictures.prepend(first, tight);
        assertEquals(6, tight.position());
        assertEquals(0x65, tight.get(3));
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
    public void audioAndVideoCanNumberTheSameBreakDifferently() {
        PlaylistRepair repair = new PlaylistRepair();
        String first = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:100\n#EXT-X-DISCONTINUITY-SEQUENCE:5\n"
                + "#EXTINF:5,\na.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:5,\nb.ts\n";
        repair.repairTrack(first, "");
        repair.repairTrack(first.replace(":100", ":101"), "audio");
        String later = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:101\n#EXT-X-DISCONTINUITY-SEQUENCE:6\n#EXTINF:5,\nb.ts\n";
        assertTrue(repair.repairTrack(later, "").text.contains("DISCONTINUITY-SEQUENCE:6"));
        assertTrue(repair.repairTrack(later.replace(":101", ":102"), "audio").text.contains("DISCONTINUITY-SEQUENCE:6"));
    }

    @Test
    public void captionChoicesUseEqualStepsAndKeepOriginalDefaults() {
        MainActivity.CaptionChoice size = MainActivity.CaptionChoice.SIZE;
        assertEquals("100", size.def);
        assertEquals("100%", size.labels[size.index("unknown")]);
        assertEquals(5, size.values.length);
        for (int i = 0; i < size.values.length; i++) {
            assertEquals(50 + 25 * i, Integer.parseInt(size.values[i]));
            assertEquals(size.values[i] + "%", size.labels[i]);
        }
        MainActivity.CaptionChoice placement = MainActivity.CaptionChoice.POSITION;
        assertEquals("bottom", placement.def);
        assertEquals("Bottom", placement.labels[placement.index(null)]);
    }

    @Test
    public void programDescriptionKeepsInfoUpLongEnoughToRead() {
        assertEquals(0, MainActivity.readingMs(""));
        assertEquals(0, MainActivity.readingMs(null));
        // Title plus a typical two-sentence description: about 20 seconds.
        String citizenRuth = "Citizen Ruth  ·  In this outrageous satire, Laura Dern is Ruth Stoops, an irresponsible, care-free drug addict "
                + "pregnant for the fifth time, horrifying everyone around her. Soon, Ruth's at the forefront of a national debate, "
                + "when all she wants to do is party.";
        long ms = MainActivity.readingMs(citizenRuth);
        assertTrue(ms > 15_000 && ms < 25_000);
        StringBuilder longest = new StringBuilder();
        while (longest.length() < 512) longest.append("word ");
        assertEquals(30_000, MainActivity.readingMs(longest));
    }

    @Test
    public void programTitleAndDescriptionAreSeparateLines() {
        assertArrayEquals(new String[]{"Citizen Ruth", "An outrageous satire."},
                MainActivity.programLines(new Guide.Program(0, 1, "Citizen Ruth", "An outrageous satire.")));
        // Nothing on, or no description: neither line shows.
        assertArrayEquals(new String[]{"", ""}, MainActivity.programLines(null));
        assertArrayEquals(new String[]{"", ""}, MainActivity.programLines(new Guide.Program(0, 1, "News")));
    }

    @Test
    public void shortLiveWindowsStartInTheirMiddle() {
        // 111 TV: three segments (≈29 s) with a 14 s target, so three target durations don't fit.
        String shortWindow = "#EXTM3U\r\n#EXT-X-VERSION:3\r\n#EXT-X-TARGETDURATION:14\r\n#EXT-X-MEDIA-SEQUENCE:62613\r\n"
                + "#EXTINF:12.5,\r\na.ts\r\n#EXTINF:8.334,\r\nb.ts\r\n#EXTINF:8.333,\r\nc.ts\r\n";
        String fixed = startInside(shortWindow);
        assertTrue(fixed, fixed.startsWith("#EXTM3U\r\n#EXT-X-START:TIME-OFFSET=-14.584\n#EXT-X-VERSION:3"));
        assertEquals(fixed.replace("#EXT-X-START:TIME-OFFSET=-14.584\n", ""), shortWindow);
        assertSame(fixed, startInside(fixed)); // once is enough

        String longWindow = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n" + "#EXTINF:6.0,\ns.ts\n".repeat(5);
        assertSame(longWindow, startInside(longWindow)); // 24 s fit in 30 s
        assertTrue(startInside("#EXTM3U\n#EXT-X-TARGETDURATION:6\n" + "#EXTINF:6.0,\ns.ts\n".repeat(3))
                .contains("TIME-OFFSET=-9.000"));
        for (String told : new String[]{"#EXT-X-ENDLIST\n", "#EXT-X-START:TIME-OFFSET=-20\n",
                "#EXT-X-SERVER-CONTROL:HOLD-BACK=20\n"}) {
            String pl = shortWindow + told;
            assertSame(told, pl, startInside(pl));
        }
        assertNull(PlaylistRepair.repair("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n", new java.util.TreeMap<>())); // not a media playlist
        for (String broken : new String[]{"#EXTM3U\n#EXT-X-TARGETDURATION:x\n#EXTINF:6.0,\ns.ts\n",
                "#EXTM3U\n#EXT-X-TARGETDURATION:14\n#EXTINF:x,\ns.ts\n#EXTINF:6.0,\ns.ts\n"}) {
            assertSame(broken, startInside(broken));
        }
        // The stamps are taken out in the same pass, and the start still goes in.
        String stamped = "#EXTM3U\n#EXT-X-TARGETDURATION:14\n#EXT-X-PROGRAM-DATE-TIME:2026-01-01T00:00:00Z\n#EXTINF:10.0,\na.ts\n";
        assertEquals("#EXTM3U\n#EXT-X-START:TIME-OFFSET=-5.000\n#EXT-X-TARGETDURATION:14\n#EXTINF:10.0,\na.ts\n", startInside(stamped));
    }

    /** A media playlist as WorldTV hands it to the player. */
    private static String startInside(String playlist) {
        return PlaylistRepair.startInsideWindow(PlaylistRepair.repair(playlist, new java.util.TreeMap<>()));
    }

    @Test
    public void playlistsWithBlankLinesBeforeTheHeaderAreRead() throws Exception {
        // ExoPlayer's own parser skips these, so such a stream plays: it must not be turned away first.
        for (String text : new String[]{"\r\n#EXTM3U\n#EXTINF:6,\na.ts\n", "  \n\t#EXTM3U\n", "\uFEFF\n#EXTM3U\n"}) {
            byte[] playlist = text.getBytes(StandardCharsets.UTF_8);
            assertArrayEquals(playlist, PlaylistRepair.read(new java.io.ByteArrayInputStream(playlist)));
        }
        // Read a little at a time while it is all blank, up to a limit.
        byte[] lateHeader = (String.join("", Collections.nCopies(900, "\n")) + "#EXTM3U\n").getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(lateHeader, PlaylistRepair.read(new java.io.ByteArrayInputStream(lateHeader)));
        byte[] onlyBlank = (String.join("", Collections.nCopies(2000, " ")) + "#EXTM3U\n").getBytes(StandardCharsets.UTF_8);
        try {
            PlaylistRepair.read(new java.io.ByteArrayInputStream(onlyBlank));
            fail("read on through 2000 blanks");
        } catch (androidx.media3.common.ParserException expected) {
            // refused
        }
        byte[] notOne = "\n\n<html>#EXTM3U".getBytes(StandardCharsets.UTF_8);
        try {
            PlaylistRepair.read(new java.io.ByteArrayInputStream(notOne));
            fail("a web page was read as a playlist");
        } catch (androidx.media3.common.ParserException expected) {
            // refused
        }
    }

    @Test
    public void onlyPlaylistsAreReadWhole() throws Exception {
        byte[] playlist = "#EXTM3U\n#EXTINF:6,\na.ts\n".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(playlist, PlaylistRepair.read(new java.io.ByteArrayInputStream(playlist)));
        byte[] marked = ("\uFEFF" + "#EXTM3U\n").getBytes(StandardCharsets.UTF_8); // a byte-order mark first
        assertArrayEquals(marked, PlaylistRepair.read(new java.io.ByteArrayInputStream(marked)));

        // An address that is really an endless stream: given up after its first bytes.
        int[] taken = {0};
        java.io.InputStream endless = new java.io.InputStream() {
            @Override public int read() {
                taken[0]++;
                return 0x47; // the first byte of every MPEG-TS packet
            }
        };
        try {
            PlaylistRepair.read(endless);
            fail("an endless stream was read as a playlist");
        } catch (IOException expected) {
            assertTrue("read " + taken[0] + " bytes first", taken[0] <= 16);
        }
        for (String other : new String[]{"", "#EXT", "<html>"}) {
            try {
                PlaylistRepair.read(new java.io.ByteArrayInputStream(other.getBytes(StandardCharsets.UTF_8)));
                fail("accepted " + other);
            } catch (IOException expected) {
                // refused
            }
        }
        // A playlist that never ends is refused too, past 8 MB.
        java.io.InputStream neverEnding = new java.io.SequenceInputStream(new java.io.ByteArrayInputStream(playlist), new java.io.InputStream() {
            @Override public int read() {
                taken[0]++;
                return '\n';
            }
        });
        taken[0] = 0;
        try {
            PlaylistRepair.read(neverEnding);
            fail("a playlist without end was read");
        } catch (IOException expected) {
            assertTrue("read " + taken[0] + " bytes", taken[0] > 8_000_000 && taken[0] < 9_000_000);
        }
    }

    @Test
    public void paneSelectionKeepsToThePaneWithoutResettingThePlayer() {
        androidx.media3.common.Format p720 = new androidx.media3.common.Format.Builder().setHeight(720).setAverageBitrate(3_000_000).build();
        androidx.media3.common.Format rateOnly = new androidx.media3.common.Format.Builder().setAverageBitrate(3_321_280).build();
        androidx.media3.common.Format unknown = new androidx.media3.common.Format.Builder().build();
        assertTrue(PaneSelection.fits(p720, 0, Integer.MAX_VALUE));        // one stream: anything
        assertFalse(PaneSelection.fits(p720, 576, Integer.MAX_VALUE));
        assertTrue(PaneSelection.fits(p720, 720, Integer.MAX_VALUE));
        assertTrue(PaneSelection.fits(rateOnly, 576, Integer.MAX_VALUE)); // no size to judge by
        assertFalse(PaneSelection.fits(rateOnly, 576, 2_294_080));          // so by rate
        assertTrue(PaneSelection.fits(rateOnly, 576, 3_321_280));
        assertTrue(PaneSelection.fits(unknown, 576, 2_294_080));
    }

    @Test
    public void aPaneThatFindsNoVideoDecoderFreeDoesNotCountAgainstItsStream() {
        // As the Google TV Streamer refused a fifth decoder (its log), under media3's wrapper. 4001 is media3's
        // code for a decoder that couldn't start, 2004 a server's error answer.
        Throwable busy = new RuntimeException("Decoder init failed: c2.mtk.avc.decoder",
                new IllegalStateException("Failed to initialize c2.mtk.avc.decoder, error 0xfffffff4 (NO_MEMORY)"));
        assertTrue(MainActivity.noVideoDecoderFree(4001, "video/avc", busy));
        assertTrue(MainActivity.noVideoDecoderFree(4001, "video/hevc", busy));
        // Everything else still counts against the stream:
        assertFalse(MainActivity.noVideoDecoderFree(4001, "audio/mp4a-latm", busy)); // a sound decoder
        assertFalse(MainActivity.noVideoDecoderFree(4001, null, busy));              // not a renderer's
        assertFalse(MainActivity.noVideoDecoderFree(2004, "video/avc", busy));       // the server's answer
        assertFalse(MainActivity.noVideoDecoderFree(4001, "video/avc",               // no decoder can play it
                new RuntimeException("Decoder init failed: OMX.google.h264.decoder, profile not supported")));
        assertFalse(MainActivity.noVideoDecoderFree(4001, "video/avc", null));
    }

    @Test
    public void multiViewDecodesSoundOnlyForTheHeardPane() {
        assertTrue(MainActivity.decodesAudio(true, true));
        assertFalse(MainActivity.decodesAudio(false, true)); // muted panes leave their sound undecoded
        assertTrue(MainActivity.decodesAudio(false, false)); // one stream keeps its sound ready, even muted in preview
        assertTrue(MainActivity.decodesAudio(true, false));

        androidx.media3.common.TrackSelectionParameters start = new androidx.media3.common.TrackSelectionParameters.Builder()
                .setMaxVideoSize(Integer.MAX_VALUE, 576).setMaxVideoBitrate(2_000_000).build();
        assertSame(start, MainActivity.withAudio(start, true)); // nothing to change: no new selection
        androidx.media3.common.TrackSelectionParameters off = MainActivity.withAudio(start, false);
        assertTrue(off.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_AUDIO));
        assertEquals(576, off.maxVideoHeight); // the pane's quality limits stay
        assertEquals(2_000_000, off.maxVideoBitrate);
        assertSame(off, MainActivity.withAudio(off, false));
        assertEquals(start, MainActivity.withAudio(off, true));
    }

    @Test
    public void backClosesTheFullScreenInfoFirst() {
        assertTrue(MainActivity.backClosesInfo(false, true));
        assertFalse(MainActivity.backClosesInfo(false, false)); // then it goes back to the list
        assertFalse(MainActivity.backClosesInfo(true, false));
        assertFalse(MainActivity.backClosesInfo(true, true));
        // The key hints say so in every menu language.
        assertEquals("[OK or BACK]close", hints("OK or BACK  close"));
        try {
            for (String lang : new String[]{"es", "fr", "de", "pt", "it", "zh", "ja", "ko", "hi", "vi", "th", "id"}) {
                I18n.set(lang);
                assertNotEquals(lang, "OK or BACK  close", I18n.t("OK or BACK  close"));
                assertTrue(lang, hints(I18n.t("OK or BACK  close")).startsWith("[OK "));
                assertNotEquals(lang, "◀  list", I18n.t("◀  list"));
                assertTrue(lang, hints(I18n.t("◀  list")).startsWith("[◀]"));
            }
        } finally {
            I18n.set("en");
        }
    }

    @Test
    public void captionRepeatedAcrossSegmentsShowsOnce() {
        // Pluto repeats a cue that crosses into the next subtitle segment, so both are active at once.
        androidx.media3.common.text.Cue line = new androidx.media3.common.text.Cue.Builder().setText("I'm really constipated.").build();
        androidx.media3.common.text.Cue again = new androidx.media3.common.text.Cue.Builder().setText("I'm really constipated.").build();
        androidx.media3.common.text.Cue next = new androidx.media3.common.text.Cue.Builder().setText("You know what?").build();
        assertEquals("I'm really constipated.", MainActivity.joinCues(java.util.Arrays.asList(line, again)).toString());
        assertEquals("You know what?\nI'm really constipated.", MainActivity.joinCues(java.util.Arrays.asList(next, line, again)).toString());
        assertEquals("", MainActivity.joinCues(Collections.emptyList()).toString());
        // Copies that differ only in spacing or line breaks, and a line repeated within one cue, show once.
        androidx.media3.common.text.Cue wrapped = new androidx.media3.common.text.Cue.Builder().setText("We got about an hour\nand a half left.").build();
        androidx.media3.common.text.Cue rewrapped = new androidx.media3.common.text.Cue.Builder().setText("We got about an hour and a half left. ").build();
        assertEquals("We got about an hour\nand a half left.", MainActivity.joinCues(java.util.Arrays.asList(wrapped, rewrapped)).toString());
        androidx.media3.common.text.Cue twice = new androidx.media3.common.text.Cue.Builder().setText("I gotta go talk to Harlan.\nI gotta go talk to Harlan. ").build();
        assertEquals("I gotta go talk to Harlan.", MainActivity.joinCues(Collections.singletonList(twice)).toString());
    }

    @Test
    public void layoutChangesCannotTriggerCascadingQualityDrops() {
        StreamOptions first = new StreamOptions(), second = new StreamOptions();
        first.tracksChanged(1000);
        assertFalse(first.canAdapt(1100));
        assertTrue(second.canAdapt(1100));
        first.tracksChanged(6000);
        assertFalse(first.canAdapt(14000));
        assertTrue(first.canAdapt(18000));
        first.quality(1577180, true);
        assertFalse(first.canAdapt(25000));
    }

    @Test
    public void bitrateRecoveryStaysInItsPaneAndKeepsTheSizeLimit() {
        StreamOptions[] panes = {new StreamOptions(), new StreamOptions(), new StreamOptions(), new StreamOptions()};
        panes[1].quality(1577180, true);
        panes[2].quality(720, false);
        java.util.Set<Integer> sizes = heights(360, 480, 720, 1080);
        assertTrue(panes[0].rebuffer(3321280, heights(1577180, 2294080, 3321280)));
        assertEquals(576, panes[0].cap(576, sizes));
        assertEquals(0, panes[0].cap(0, sizes));
        assertEquals(2294080, panes[0].autoLimit);
        assertTrue(panes[0].releaseRateLimit());
        assertFalse(panes[0].releaseRateLimit());
        assertEquals(576, panes[0].cap(576, sizes));
        assertEquals(1577180, panes[1].bitrate);
        assertEquals(720, panes[2].height);
        assertEquals(Integer.MAX_VALUE, panes[3].autoLimit);
        assertEquals(480, panes[3].cap(480, sizes));
    }

    @Test
    public void automaticQualityRecoversAndRespectsManualChoices() {
        StreamOptions o = new StreamOptions();
        java.util.Set<Integer> rates = heights(640930, 1042180, 1577180, 2294080, 3321280);
        assertTrue(o.automatic());
        assertFalse(o.rebuffer(-1, rates));
        assertTrue(o.rebuffer(3321280, rates));
        assertEquals(2294080, o.autoLimit);
        assertTrue(o.rebuffer(2294080, rates));
        assertEquals(1577180, o.autoLimit);
        assertFalse(o.rebuffer(3321280, rates));
        assertFalse(o.playing(1000, true));
        assertFalse(o.playing(44000, false));
        assertFalse(o.playing(50000, true));
        assertFalse(o.playing(94999, true));
        assertTrue(o.playing(95000, true));
        assertEquals(Integer.MAX_VALUE, o.autoLimit);
        o.quality(2294080, true);
        assertFalse(o.rebuffer(2294080, rates));
        assertEquals(0, o.cap(480, heights(360, 720)));
        o.quality(720, false);
        assertFalse(o.rebuffer(2294080, rates));
        o.quality(0, true);
        assertTrue(o.automatic());
        assertFalse(o.rebuffer(640930, rates));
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
    public void radioCountriesAreKeptByHowManyStationsTheyHold() {
        java.util.Map<String, List<Integer>> m = RadioRepository.recentLists(10);
        m.put("lu", Collections.nCopies(2, 0));
        m.put("be", Collections.nCopies(3, 0));
        m.put("nl", Collections.nCopies(4, 0));
        assertEquals(3, m.size()); // 9 in all: many small countries fit
        m.get("lu");               // used again
        m.put("de", Collections.nCopies(6, 0)); // 15: the least recently used go until 10 fit
        assertEquals(new HashSet<>(java.util.Arrays.asList("lu", "de")), m.keySet());
        m.put("us", Collections.nCopies(50, 0)); // larger than the limit by itself: still kept, alone
        assertEquals(Collections.singleton("us"), m.keySet());
        m.put("us", Collections.nCopies(1, 0));  // loaded again, smaller
        m.put("mt", Collections.nCopies(1, 0));
        assertEquals(2, m.size());
    }

    @Test
    public void radioStationsShareRepeatedTextsAndLinksAreListedOnce() throws Exception {
        // Built at run time, so equal texts are separate objects, as they are when a reply is parsed.
        JSONArray reply = new JSONArray();
        for (int i = 0; i < 3; i++) {
            reply.put(new JSONObject().put("stationuuid", "id" + i).put("name", "Station " + i)
                    .put("url_resolved", "https://radio.example/" + (i == 2 ? 0 : i)) // the third repeats the first link
                    .put("countrycode", new String("FR")).put("country", new String("France"))
                    .put("tags", new String("jazz,swing")).put("languagecodes", new String("fr"))
                    .put("codec", new String("MP3")).put("bitrate", 128));
        }
        reply.put(new JSONObject().put("name", "No id or link"));
        List<Channel> list = RadioRepository.stations(reply, new HashSet<>(), new HashMap<>());
        assertEquals(2, list.size());
        Channel a = list.get(0), b = list.get(1);
        assertEquals("Station 0", a.name);
        assertEquals("Station 1", b.name);
        assertEquals("France", a.countryName);
        assertEquals("jazz / swing", a.tags);
        assertEquals("MP3 128 kbps", a.sources.get(0).quality);
        assertArrayEquals(new String[]{"fr"}, a.languages);
        assertSame(a.country, b.country);
        assertSame(a.countryName, b.countryName);
        assertSame(a.tags, b.tags);
        assertSame(a.sources.get(0).quality, b.sources.get(0).quality);
        assertSame(a.languages[0], b.languages[0]);
    }

    @Test
    public void groupNamesLeaveOutTheirFlag() {
        assertEquals("France", new Group(Group.COUNTRY, "FR", "🇫🇷  France", 3).name());
        assertEquals("Côte d'Ivoire", new Group(Group.COUNTRY, "CI", "🇨🇮  Côte d'Ivoire", 0).name());
        assertEquals("News", new Group(Group.CATEGORY, "news", "News", 0).name());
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

    @Test
    public void broadcastLanguageCanFollowTheDeviceOrTheMenus() {
        assertEquals("any", MainActivity.resolveBroadcastLang("any", "fr", "de"));
        assertEquals("fr", MainActivity.resolveBroadcastLang("device", "fr", "de"));
        assertEquals("de", MainActivity.resolveBroadcastLang("menu", "fr", "de"));
        assertEquals("he", MainActivity.resolveBroadcastLang("device", "iw", "en"));
        assertEquals("id", MainActivity.resolveBroadcastLang("menu", "en", "in"));
        assertEquals("ja", MainActivity.resolveBroadcastLang("ja", "en", "en"));
        assertEquals("any", MainActivity.resolveBroadcastLang("device", "", "en"));
    }

    @Test
    public void guideReadsXmltvTimesAndKeepsOnlyWhatIsNeeded() throws Exception {
        assertEquals(1797202800000L, Guide.time("20261213230000 +0000")); // 2026-12-13 23:00 UTC
        assertEquals(1797202800000L, Guide.time("20261214000000 +0100"));
        assertEquals(1797202800000L, Guide.time("20261213180000 -0500"));
        assertEquals(1797202800000L, Guide.time("20261213230000"));
        assertEquals(0, Guide.time("soon"));
        assertEquals(0, Guide.time(null));

        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv>"
                + "<channel id=\"a\"><display-name>A</display-name></channel>"
                + "<programme start=\"20261213220000 +0000\" stop=\"20261213230000 +0000\" channel=\"a\"><title lang=\"en\">Old &amp; gone</title></programme>"
                + "<programme start=\"20261214000000 +0000\" stop=\"20261214010000 +0000\" channel=\"a\"><title>Later</title><desc> </desc><desc> Plans &amp; places </desc><desc>Other</desc></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"a\"><title>Now &amp; then</title><title>Second title</title></programme>"
                + "<programme start=\"20261213233000 +0000\" stop=\"20261214003000 +0000\" channel=\"a\"><title>Overlapping</title></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"b\"><title>Not wanted</title></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"c\"><title> </title></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"c\"><title>No guide information available at this time.</title></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"a\"><title>No guide information available at this time</title></programme>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"newprefix-abc\"><desc>" + new String(new char[600]).replace('\0', 'x') + "</desc><title>Plex</title></programme>"
                + "</tv>";
        long t = 1797202800000L + 20 * 60_000L; // 23:20
        Map<String, Guide.Program[]> s = Guide.parseXmltv(new java.io.ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)),
                new HashSet<>(java.util.Arrays.asList("a", "c", "oldprefix-abc")), t, t + 24 * 3_600_000L);
        assertFalse(s.containsKey("b"));
        assertFalse(s.containsKey("c")); // no title
        assertEquals("Plex", s.get("oldprefix-abc")[0].title); // found by what follows the dash
        Guide.Program[] a = s.get("a");
        assertEquals(2, a.length); // the old one is before the window, the overlapping one is dropped
        assertEquals("Now & then", a[0].title);
        assertEquals("Later", a[1].title);
        assertEquals("Now & then", Guide.now(a, t).title);
        assertEquals("Later", Guide.next(a, t).title);
        assertNull(Guide.now(a, a[1].stop));
        assertNull(Guide.next(a, a[1].stop));
        assertNull(Guide.next(null, t));
        assertEquals("Later", Guide.next(a, a[0].start).title);
        assertEquals("Now & then", Guide.next(a, a[0].start - 1).title); // nothing on yet: the first one
        assertNull(Guide.now(null, t));

        File f = new File(java.nio.file.Files.createTempDirectory("wtv").toFile(), "g.bin");
        Guide.writeSchedule(s, f, "https://example.org/x.xml.gz", 24);
        Map<String, Guide.Program[]> back = Guide.readSchedule(f, "https://example.org/x.xml.gz", 12);
        assertEquals("Later", back.get("a")[1].title);
        assertEquals(512, back.get("oldprefix-abc")[0].description.length());
        assertTrue(back.get("oldprefix-abc")[0].description.endsWith("…"));
        assertEquals("Plans & places", a[1].description);
        assertEquals("", a[0].description);
        assertEquals(a[1].description, back.get("a")[1].description);
        assertEquals(a[0].stop, back.get("a")[0].stop);
        try {
            Guide.readSchedule(f, "https://example.org/other.xml", 24);
            fail("another file's programs");
        } catch (IOException expected) {
        }
        try {
            Guide.readSchedule(f, "https://example.org/x.xml.gz", 48);
            fail("kept for a shorter time than asked for now");
        } catch (IOException expected) {
        }
    }

    @Test
    public void guideCountsOnlyVerifiedListings() {
        Guide.Program[] p = {new Guide.Program(10, 20, "News"), new Guide.Program(30, 40, "Sports")};
        assertFalse(Guide.hasListings(null, 10));
        assertFalse(Guide.hasListings(new Guide.Program[0], 10));
        assertTrue(Guide.hasListings(p, 15));
        assertTrue(Guide.hasListings(p, 25));
        assertFalse(Guide.hasListings(p, 40));
        assertFalse(Guide.hasListings(p, 100));
    }

    @Test
    public void guideHighlightMovesProgramByProgram() {
        long h = 3_600_000L, t = 1797202800000L, now = t + h / 4, end = now + 24 * h; // t is on the hour
        Guide.Program[] p = {new Guide.Program(t - h, t, "Over"), new Guide.Program(t, t + h, "On"),
                new Guide.Program(t + h, t + 2 * h, "Next"), new Guide.Program(t + 3 * h, t + 4 * h, "After a gap")};
        long c = Guide.move(p, now, 1, now, end);
        assertEquals(t + h, c);
        c = Guide.move(p, c, 1, now, end);
        assertEquals(t + 3 * h, c); // over the gap
        assertEquals(c, Guide.move(p, c, 1, now, end)); // nothing further
        c = Guide.move(p, c, -1, now, end);
        assertEquals(t + h, c);
        c = Guide.move(p, c, -1, now, end);
        assertEquals(now, c); // what's on, never the past
        assertEquals(now, Guide.move(p, c, -1, now, end));
        assertEquals(t + h, Guide.move(p, t + 5 * h / 2, -1, now, end)); // from inside the gap
        assertEquals(t + 3 * h, Guide.move(p, t + 2 * h, 1, now, end));
        assertEquals(t + 3 * h, Guide.move(p, t + 4 * h, -1, now, end));
        assertEquals("After a gap", Guide.next(p, t + 2 * h).title);
        // No listings: half an hour at a time
        assertEquals(now + h / 2, Guide.move(null, now, 1, now, end));
        assertEquals(now, Guide.move(new Guide.Program[0], now, -1, now, end));
        assertEquals(end, Guide.move(null, end, 1, now, end));

        // The window stays on the half hour and moves only when the highlight would leave it
        assertEquals(t, Guide.window(0, now, now, 2 * h, 0));
        assertEquals(t, Guide.window(t, t + h, now, 2 * h, 0));
        assertEquals(t + 5 * h / 2, Guide.window(t, t + 3 * h, now, 2 * h, 0));
        assertEquals(t + h, Guide.window(t + 5 * h / 2, t + h, now, 2 * h, 0));
        assertEquals(t, Guide.window(t - h, now, now, 2 * h, 0));
    }

    @Test
    public void guideStartsOnTheClocksHalfHourInEveryTimeZone() {
        long m = 60_000, h = 60 * m;
        long nepal = 5 * h + 45 * m;                 // UTC+5:45
        long now = 1_000 * 24 * h + 10 * h + 7 * m;  // 10:07 UTC = 15:52 in Kathmandu
        long from = Guide.window(0, now, now, 2 * h, nepal);
        assertEquals(now - 22 * m, from);            // 15:30 there
        assertEquals(0, (from + nepal) % (30 * m));
        // The highlight moves three hours on: the window follows, still on that clock's half hours.
        long later = Guide.window(from, now + 3 * h, now, 2 * h, nepal);
        assertEquals(from + 2 * h + 30 * m, later);  // 18:00, half an hour before the highlight's 18:30
        // West of UTC, and with no offset at all
        long newfoundland = -(3 * h + 30 * m);       // 06:37 there
        assertEquals(now - 7 * m, Guide.window(0, now, now, 2 * h, newfoundland));
        long chatham = 12 * h + 45 * m;              // 22:52 there
        assertEquals(now - 22 * m, Guide.window(0, now, now, 2 * h, chatham));
        assertEquals(now - 7 * m, Guide.window(0, now, now, 2 * h, 0));
    }

    @Test
    public void guidePrefersReadyMadeFilesThatServeMostStreams() {
        Guide.Entry pluto = Guide.entry("A.us", "SD", "i.mjh.nz", "PlutoTV/us#123", null);
        assertEquals("https://raw.githubusercontent.com/matthuisman/i.mjh.nz/master/PlutoTV/us.xml.gz", pluto.file);
        assertEquals("123", pluto.id);
        Guide.Entry kanya = Guide.entry("A.us", "SD", "plex.tv", "5fd1", "https://epg.kanya.io/us/guide.xml.gz");
        assertEquals("A.us@SD", kanya.id);
        assertNull(Guide.entry("A.us", "SD", "tvtv.us", "x", null)); // a site to scrape: not used
        assertNull(Guide.entry(null, "SD", "i.mjh.nz", "PlutoTV/us#1", null));
        assertNull(Guide.entry("A.us", "SD", "i.mjh.nz", "../x#1", null));
        assertNull(Guide.entry("A.us", "SD", "i.mjh.nz", "PlutoTV/us#", null));
        assertEquals("", Guide.entry("A.us", null, "i.mjh.nz", "Plex/us#9", null).feed);

        List<Guide.Entry> all = new java.util.ArrayList<>();
        all.add(kanya);
        all.add(pluto);
        all.add(Guide.entry("A.us", "SD", "i.mjh.nz", "Plex/us#7", null));
        all.add(Guide.entry("B.us", "SD", "i.mjh.nz", "Plex/us#8", null));
        all.add(Guide.entry("A.us", "East", "i.mjh.nz", "Roku/all#e", null));
        all.add(Guide.entry("C.us", "SD", "plex.tv", "zz", "https://epg.kanya.io/us/guide.xml.gz"));
        Map<String, List<Guide.Ref>> index = Guide.arrange(all);
        StringBuilder sd = new StringBuilder();
        for (Guide.Ref r : index.get("A.us")) {
            if (r.feed.equals("SD")) sd.append(r.id).append(' ');
            else assertEquals("e", r.id);
        }
        // Plex/us serves two streams, PlutoTV one, kanya comes last; the others stand in when the first is empty.
        assertEquals("7 123 A.us@SD ", sd.toString());
        assertEquals("C.us@SD", index.get("C.us").get(0).id); // kanya when there is nothing else
    }
    /** Plays {@code seconds} of a 1 kHz tone at {@code rmsDb} (0 = silence) and returns the last output peak. */
    private static int playTone(VolumeLeveler l, double rmsDb, double seconds) {
        int rate = 48000, frames = 1024, peakOut = 0;
        double amp = rmsDb == 0 ? 0 : Math.sqrt(2) * Math.pow(10, rmsDb / 20) * 32767;
        for (int n = 0; n < seconds * rate / frames; n++) {
            java.nio.ByteBuffer in = java.nio.ByteBuffer.allocateDirect(frames * 4).order(java.nio.ByteOrder.nativeOrder());
            for (int f = 0; f < frames; f++) {
                short v = (short) Math.round(amp * Math.sin(2 * Math.PI * 1000 * (n * frames + f) / rate));
                in.putShort(v).putShort(v);
            }
            in.flip();
            l.queueInput(in);
            java.nio.ByteBuffer out = l.getOutput();
            peakOut = 0;
            while (out.hasRemaining()) peakOut = Math.max(peakOut, Math.abs(out.getShort()));
        }
        return peakOut;
    }

    private static VolumeLeveler leveler() throws Exception {
        VolumeLeveler l = new VolumeLeveler();
        l.configure(new androidx.media3.common.audio.AudioProcessor.AudioFormat(48000, 2, androidx.media3.common.C.ENCODING_PCM_16BIT));
        l.flush();
        return l;
    }

    @Test
    public void evenVolumeBringsQuietAndLoudChannelsTogether() throws Exception {
        VolumeLeveler.enabled = true;
        VolumeLeveler quiet = leveler();
        playTone(quiet, -29, 12);
        assertEquals(6, quiet.gainDb(), 0.5); // -29 brought up to the -23 target
        VolumeLeveler loud = leveler();
        playTone(loud, -10, 12);
        assertEquals(-13, loud.gainDb(), 0.5);
        VolumeLeveler whisper = leveler();
        playTone(whisper, -40, 15);
        assertEquals(10, whisper.gainDb(), 0.1); // turned up only so far
        // A pause doesn't turn the sound up.
        double before = quiet.gainDb();
        playTone(quiet, 0, 10);
        assertEquals(before, quiet.gainDb(), 0.01);
        // A quiet channel with full-scale peaks isn't turned up into clipping.
        VolumeLeveler peaks = leveler();
        playTone(peaks, -29, 6);
        int peak = playTone(peaks, -4, 0.05); // peaks at 0.89 of full scale; turned up 6 dB they would clip
        assertTrue("peak " + peak, peak <= 29300);
        // Off: back to the sound as sent.
        VolumeLeveler.enabled = false;
        try {
            playTone(loud, -10, 5);
            assertEquals(0, loud.gainDb(), 0.01);
        } finally {
            VolumeLeveler.enabled = false; // the default
        }
    }

    @Test
    public void lifetimeSurvivesTrimmingReloadAndClear() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats stats = new Stats(prefs);
        for (int i = 0; i < 350; i++) stats.add(new Channel(false, "demo" + i, "Demo"), null, null, Stats.MINUTE);
        Channel station = new Channel(true, "station", "Radio");
        stats.add(station, null, null, 5000);
        stats.save();
        assertEquals(300, new JSONObject(prefs.getString("stats", "")).getJSONArray("ch").length());
        assertEquals(350 * Stats.MINUTE, stats.total(false));
        // Simulate the daily records aging out, so only the independent totals can recover this time.
        JSONObject saved = new JSONObject(prefs.getString("stats", ""));
        saved.remove("days");
        prefs.edit().putString("stats", saved.toString()).apply();
        Stats restored = new Stats(prefs);
        assertEquals(350 * Stats.MINUTE, restored.total(false));
        assertEquals(5000, restored.total(true));
        restored.add(station, null, null, 1000);
        restored.save();
        assertEquals(6000, new Stats(prefs).total(true));
        restored.clear();
        assertTrue(new Stats(prefs).isEmpty());
    }

    @Test
    public void olderStatsUseBestSurvivingTotalPerModeWithoutDoubleCounting() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        Stats stats = new Stats(prefs);
        stats.add(new Channel(false, "a", "A"), null, null, 3000);
        stats.add(new Channel(true, "b", "B"), null, null, 5000);
        stats.save();
        JSONObject old = new JSONObject(prefs.getString("stats", ""));
        old.remove("lifetime");
        old.put("days", new JSONObject().put(Stats.day(new java.util.Date()), new JSONArray().put(4000).put(2000)));
        prefs.edit().putString("stats", old.toString()).apply();
        Stats loaded = new Stats(prefs);
        assertEquals(4000, loaded.total(false));
        assertEquals(5000, loaded.total(true));
        loaded.add(new Channel(false, "a", "A"), null, null, 1000);
        loaded.save();
        assertEquals(5000, new Stats(prefs).total(false));
    }

    @Test
    public void dayFollowsTimezoneChangesOnTheSameThread() {
        java.util.TimeZone original = java.util.TimeZone.getDefault();
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT+14"));
            assertEquals("1970-01-01", Stats.day(new java.util.Date(0)));
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT-10"));
            assertEquals("1969-12-31", Stats.day(new java.util.Date(0)));
        } finally {
            java.util.TimeZone.setDefault(original);
        }
    }

    @Test
    public void liveEdgeRetriesShareTheBudgetAndExpire() {
        StallWatch watch = new StallWatch();
        watch.start(0);
        assertEquals(-1, watch.retryAfterError(0));
        assertTrue(watch.retryLiveEdge(1));
        assertTrue(watch.retryLiveEdge(2));
        watch.ready();
        assertEquals(3 * StallWatch.RETRY_STEP_MS, watch.retryAfterError(3));
        assertFalse(watch.retryLiveEdge(4));
        assertEquals(-1, watch.retryAfterError(5));
        assertTrue(watch.retryLiveEdge(1 + StallWatch.RELOAD_WINDOW_MS));
        watch.start(2 + StallWatch.RELOAD_WINDOW_MS);
        assertTrue(watch.retryLiveEdge(3 + StallWatch.RELOAD_WINDOW_MS));
    }

    @Test
    public void levelerChangesFrameSizeOnlyOnFlush() throws Exception {
        VolumeLeveler.enabled = true;
        try {
            VolumeLeveler l = leveler();
            l.configure(new androidx.media3.common.audio.AudioProcessor.AudioFormat(48000, 6,
                    androidx.media3.common.C.ENCODING_PCM_16BIT));
            java.nio.ByteBuffer input = java.nio.ByteBuffer.allocateDirect(4096);
            l.queueInput(input);
            assertEquals(4096, l.getOutput().remaining());
            assertEquals(0, input.remaining());
            l.flush();
            input.rewind();
            l.queueInput(input);
            assertEquals(4092, l.getOutput().remaining());
            assertEquals(4, input.remaining());
        } finally {
            VolumeLeveler.enabled = false;
        }
    }

    @Test
    public void disabledLevelerCopiesOnlyWholeFramesWithoutChangingSamples() throws Exception {
        VolumeLeveler.enabled = false;
        VolumeLeveler l = leveler();
        java.nio.ByteBuffer input = java.nio.ByteBuffer.allocateDirect(12);
        for (int i = 0; i < 12; i++) input.put((byte) (i * 23));
        input.flip();
        input.position(2);
        l.queueInput(input);
        assertEquals(10, input.position());
        assertEquals(12, input.limit());
        java.nio.ByteBuffer output = l.getOutput();
        assertEquals(8, output.remaining());
        for (int i = 2; i < 10; i++) assertEquals(input.get(i), output.get());
        assertEquals(0, l.gainDb(), 0);
    }

    @Test
    public void genreTotalsMatchIndividualFiltersAfterSearch() {
        Channel mix = new Channel(true, "1", "Café mix");
        mix.genreMask = RadioGenres.classify("jazz,rock,news");
        Channel other = new Channel(true, "2", "Cafe unknown");
        Channel excluded = new Channel(true, "3", "Rock");
        excluded.genreMask = RadioGenres.classify("rock");
        List<Channel> stations = java.util.Arrays.asList(mix, other, excluded);
        RadioBrowse.Query q = new RadioBrowse.Query("CA", "jazz", "cafe", "any");
        List<Channel> all = q.withGenre(null).filter(stations);
        assertEquals(2, all.size());
        int[] counts = RadioGenres.count(all);
        int counted = 0;
        for (int i = 0; i < counts.length; i++) {
            String genre = RadioGenres.RADIO_GENRES[i][0];
            // Only "Café mix" has genres, one station in each of its three; "Rock" isn't in the search.
            int expected = genre.equals("jazz") || genre.equals("rock") || genre.equals("news") ? 1 : 0;
            assertEquals(genre, expected, counts[i]);
            assertEquals(genre, expected, q.withGenre(genre).filter(stations).size());
            counted += counts[i];
        }
        assertEquals(3, counted);
    }

    @Test
    public void theGuideLooksOnlyAtChannelsWithAGuideWorksThemOutOnceAndForgetsThemWhenClosed() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("guide").toFile();
        java.nio.file.Files.write(new File(dir, "guides.txt").toPath(),
                "Alpha.us\t\thttps://example.org/a.xml\tA\nCharlie.us\tEast\thttps://example.org/c.xml\tC\n".getBytes(StandardCharsets.UTF_8));
        Guide guide = new Guide(dir, ignored -> {});
        try {
            List<Channel> all = new ArrayList<>();
            for (String id : new String[]{"Alpha.us", "Bravo.us", "Charlie.us", "Delta.us"}) all.add(new Channel(false, id, id));
            assertTrue("no index yet: no channel has a guide", guide.withGuides(all).isEmpty());
            CountDownLatch read = new CountDownLatch(1);
            guide.loadIndex(read::countDown, e -> { throw new AssertionError(e); });
            assertTrue(read.await(5, TimeUnit.SECONDS));
            List<Channel> with = guide.withGuides(all);
            assertEquals(Arrays.asList(all.get(0), all.get(2)), with); // in the list's order
            assertSame("worked out again for the same list and index", with, guide.withGuides(all));
            List<Channel> other = new ArrayList<>(all.subList(1, 4));
            assertEquals(Collections.singletonList(all.get(2)), guide.withGuides(other)); // a new channel list
            with = guide.withGuides(all);
            guide.forgetChannels(); // the Guide closed
            List<Channel> again = guide.withGuides(all);
            assertNotSame("the list was kept after the Guide closed", with, again);
            assertEquals(with, again);
        } finally {
            guide.shutdown();
        }
    }

    @Test
    public void trimmedGuideCanLoadAgain() throws Exception {
        Guide guide = new Guide(null, ignored -> {});
        Guide.Ref ref = new Guide.Ref("", "file", "one");
        long now = System.currentTimeMillis();
        Guide.Program[] programs = {new Guide.Program(now, now + 60000, "Demo")};
        try {
            guide.put(ref.file, Collections.singletonMap(ref.id, programs), now, guide.aheadMs());
            assertTrue(guide.confirmed(ref, now));
            guide.clearSchedules();
            assertFalse(guide.confirmed(ref, now));
            assertTrue(guide.needsCheck(ref, now));
            guide.put(ref.file, Collections.singletonMap(ref.id, programs), now, guide.aheadMs());
            // A fresh schedule is answered from memory, without asking for the file again.
            // (The callback runs on Guide's own thread, so it is recorded here and checked on this one.)
            AtomicBoolean loadedAgain = new AtomicBoolean(false);
            assertSame(programs, guide.programs(ref, () -> loadedAgain.set(true)));
            for (int i = 0; i < 15 && !loadedAgain.get(); i++) Thread.sleep(20);
            assertFalse("a fresh schedule was fetched again", loadedAgain.get());
        } finally {
            guide.shutdown();
        }
    }

    @Test
    public void longPlaylistReusesOriginalAndKeepsContinuityAtTail() {
        StringBuilder b = new StringBuilder("#EXTM3U\n");
        for (int i = 0; i < 2000; i++) {
            if (i == 4) b.append("#EXT-X-DISCONTINUITY\n");
            b.append("#EXTINF:6,\n").append(i).append(".ts\n");
        }
        String original = b.toString();
        java.util.TreeMap<Long, Long> counts = new java.util.TreeMap<>();
        assertSame(original, PlaylistRepair.repair(original, counts).text);
        assertEquals(301, counts.size()); // the newest 300 segments and the one before them
        assertEquals(1699L, counts.firstKey().longValue());
        String next = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1999\n#EXTINF:6,\n1999.ts\n";
        assertTrue(PlaylistRepair.repair(next, counts).text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:1"));
    }
}
