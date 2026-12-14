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
    public void companionWebsiteWorksOnlyWhileOpenAndBlocksOtherSites() throws Exception {
        MemoryPrefs prefs = new MemoryPrefs();
        prefs.edit().putString("set_lang", "es").putString("favorites", "[]").commit();
        AtomicBoolean restored = new AtomicBoolean(false);
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, () -> restored.set(true));
        int port = srv.start();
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
            assertTrue(r3.contains("\"set_lang\": \"es\""));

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
        assertTrue(Diagnostics.crashes().length <= Diagnostics.KEEP_CRASHES);
        for (int i = 0; i < 100 && sessionFiles(dir).length == 0; i++) Thread.sleep(20);

        MemoryPrefs prefs = new MemoryPrefs();
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, null);
        int port = srv.start();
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
        for (int i = 0; i < Diagnostics.KEEP_SESSIONS + 5; i++) {
            Diagnostics.open(dir); // a new session, as when WorldTV starts
            Diagnostics.log("Session number " + i);
        }
        Diagnostics.saveCrash("main", new IllegalStateException("last one"));
        String last = "Session number " + (Diagnostics.KEEP_SESSIONS + 4);
        JSONObject d = Diagnostics.summary();
        for (int i = 0; i < 200 && !d.getJSONArray("sessions").toString().contains(last); i++) {
            Thread.sleep(20);
            d = Diagnostics.summary();
        }
        assertEquals(Diagnostics.KEEP_SESSIONS, d.getJSONArray("sessions").length());
        JSONObject newest = d.getJSONArray("sessions").getJSONObject(0);
        assertTrue(newest.getString("events").contains(last));
        assertEquals(1, newest.getJSONArray("crashes").length());
        assertEquals(0, d.getJSONArray("sessions").getJSONObject(1).getJSONArray("crashes").length());

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 40; i++) text.append("a long event ");
        for (int i = 0; i < 400; i++) Diagnostics.log(i + " " + text);
        for (int i = 0; i < 300 && !Diagnostics.summary().toString().contains("399 a long"); i++) Thread.sleep(20);
        assertTrue(Diagnostics.summary().toString().contains("399 a long"));
        for (File f : sessionFiles(dir)) assertTrue(f.length() < Diagnostics.MAX_SESSION_BYTES + 2048);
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
        assertEquals(java.util.Arrays.asList("News"), g.namesWith(tv.key()));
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
        int port = srv.start();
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
        assertEquals(1, g.get("News", c.key()).groupStream());
        assertEquals("Stream 2 of 2  ·  A  ·  480p", g.list("News", false).get(0).meta()); // named like in the stream list
        assertEquals(-1, g.get("Any", c.key()).groupStream());
        assertEquals(-1, c.groupStream());
        assertEquals(-1, g.everything(false).get(0).groupStream());
        g.setStreams(key -> "https://gone.example/"); // not one of its streams
        assertEquals(-1, g.get("Any", c.key()).groupStream());
        g.setStreams(key -> "https://x.example/1"); // only where it isn't known yet
        assertEquals(0, new ChannelGroups(prefs, "Favorites").get("Any", c.key()).groupStream());
        assertEquals(1, g.get("News", c.key()).groupStream());
        Recents recents = new Recents(new MemoryPrefs());
        recents.add(g.get("News", c.key()));
        assertEquals("2 streams  ·  720p / 480p", recents.list(false, 5).get(0).meta());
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

    @Test
    public void guidesShareSearchFirstMenuAndModeSpecificLabels() {
        List<Group> tv = new java.util.ArrayList<>(Group.menu(false)), radio = Group.menu(true);
        assertEquals(Group.SEARCH, tv.get(0).type);
        // The program guide is TV's own (radio stations publish none), right above the globe.
        int guide = -1;
        for (int i = 0; i < tv.size(); i++) if (tv.get(i).type == Group.GUIDE) guide = i;
        assertEquals(Group.GLOBE, tv.get(guide + 1).type);
        assertEquals(Group.RECENT, tv.get(guide + 2).type);
        assertEquals(Group.GROUPS, tv.get(guide + 3).type); // owner: Groups right below Recent
        assertEquals(Group.CUSTOM, tv.get(guide + 4).type);
        tv.remove(guide);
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
        return new BackupServer.SyncHost() {
            @Override public List<TvSync.Peer> findTvs() { return peers; }
            @Override public boolean prepareCopy() { return true; }
            @Override public String name() { return name; }
            @Override public String model() { return "Model"; }
            @Override public String version() { return "1.0"; }
            @Override public void ask(TvSync.Question q) { if (answer != null) q.settle(answer); }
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
            TvSync.Peer peer = peer(other.start());
            peer.id = "other";
            BackupServer local = new BackupServer(a, new BackupRestore(a, new Stats(a)),
                    tv("Local", null, null, Collections.singletonList(peer)), () -> reloaded.set(true));
            try {
                int port = local.start();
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
        TvSync.Peer p = peer(no.start());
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
        p = peer(yes.start());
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
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), tv("Den", null, dismissed), null);
        TvSync.Peer p = peer(srv.start());
        try {
            TvSync.Call first = new TvSync.Call();
            Thread t = new Thread(() -> first.send(p, "Me", null));
            t.start();
            Thread.sleep(700);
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
        int port = srv.start();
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
        assertEquals("Den 2", TvSync.cleanName(" Den\n\t2 ", "x"));
        assertEquals("x", TvSync.cleanName("\u0000", "x"));
        assertTrue(TvSync.isIpv4("192.168.1.20"));
        assertFalse(TvSync.isIpv4("192.168.1.256"));
        assertFalse(TvSync.isHomeNetwork(java.net.InetAddress.getByName("8.8.8.8"), "192.168.1.2"));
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
        String fixed = PlaylistRepair.startInsideWindow(shortWindow);
        assertTrue(fixed, fixed.startsWith("#EXTM3U\r\n#EXT-X-START:TIME-OFFSET=-14.584\n#EXT-X-VERSION:3"));
        assertEquals(fixed.replace("#EXT-X-START:TIME-OFFSET=-14.584\n", ""), shortWindow);
        assertSame(fixed, PlaylistRepair.startInsideWindow(fixed)); // once is enough

        String longWindow = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n" + "#EXTINF:6.0,\ns.ts\n".repeat(5);
        assertSame(longWindow, PlaylistRepair.startInsideWindow(longWindow)); // 24 s fit in 30 s
        assertTrue(PlaylistRepair.startInsideWindow("#EXTM3U\n#EXT-X-TARGETDURATION:6\n" + "#EXTINF:6.0,\ns.ts\n".repeat(3))
                .contains("TIME-OFFSET=-9.000"));
        for (String told : new String[]{"#EXT-X-ENDLIST\n", "#EXT-X-START:TIME-OFFSET=-20\n",
                "#EXT-X-SERVER-CONTROL:HOLD-BACK=20\n"}) {
            String pl = shortWindow + told;
            assertSame(told, pl, PlaylistRepair.startInsideWindow(pl));
        }
        String master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n";
        assertSame(master, PlaylistRepair.startInsideWindow(master));
        String broken = "#EXTM3U\n#EXT-X-TARGETDURATION:x\n#EXTINF:6.0,\ns.ts\n";
        assertSame(broken, PlaylistRepair.startInsideWindow(broken));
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
        assertEquals(1 / 3f, Guide.now(a, t).progress(t), 0.001);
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
        assertEquals(t, Guide.window(0, now, now, 2 * h));
        assertEquals(t, Guide.window(t, t + h, now, 2 * h));
        assertEquals(t + 5 * h / 2, Guide.window(t, t + 3 * h, now, 2 * h));
        assertEquals(t + h, Guide.window(t + 5 * h / 2, t + h, now, 2 * h));
        assertEquals(t, Guide.window(t - h, now, now, 2 * h));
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
        assertEquals(VolumeLeveler.MAX_BOOST_DB, whisper.gainDb(), 0.1); // turned up only so far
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
        for (int i = 0; i < counts.length; i++) {
            assertEquals(q.withGenre(RadioGenres.RADIO_GENRES[i][0]).filter(stations).size(), counts[i]);
        }
    }

    @Test
    public void trimmedGuideCanLoadAgain() {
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
            assertSame(programs, guide.programs(ref, () -> fail()));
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
        assertEquals(PlaylistRepair.KEEP + 1, counts.size());
        assertEquals(1999L - PlaylistRepair.KEEP, counts.firstKey().longValue());
        String next = "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1999\n#EXTINF:6,\n1999.ts\n";
        assertTrue(PlaylistRepair.repair(next, counts).text.contains("#EXT-X-DISCONTINUITY-SEQUENCE:1"));
    }
}
