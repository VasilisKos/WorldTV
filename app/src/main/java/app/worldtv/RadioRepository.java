package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Internet radio from the free, community-run radio-browser.info directory. */
final class RadioRepository {
    private static final String[] HOSTS = {
            "https://all.api.radio-browser.info",
            "https://de1.api.radio-browser.info",
            "https://fi1.api.radio-browser.info",
            "https://de2.api.radio-browser.info",
    };
    private static final String FILTER = "hidebroken=true&order=clickcount&reverse=true";

    private volatile List<Group> countries;
    private volatile List<Channel> popular;
    // Station lists are kept for the countries, genres and languages used most recently, not all of them:
    // one country can hold thousands of stations, and the cache otherwise lives for a day.
    private final Map<String, List<Channel>> byCountry = recent(12);
    private final Map<String, List<Channel>> byGenre = recent(16);
    private final Map<String, List<Channel>> byLanguage = recent(8);

    /** A map that keeps only the {@code max} entries used most recently. */
    static <V> Map<String, V> recent(int max) {
        return Collections.synchronizedMap(new java.util.LinkedHashMap<String, V>(max + 1, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > max;
            }
        });
    }
    private volatile int hostIndex = 0;
    private volatile long maxAgeMs = 24L * 60 * 60 * 1000;
    private volatile long cachedSince;

    /** How long downloaded station lists are kept before being fetched again (Settings, Refresh lists). */
    void setMaxAge(long ms) {
        maxAgeMs = ms;
    }

    /** Drops everything once it is older than the refresh interval, so the next request downloads afresh. */
    private synchronized void expire() {
        long now = System.currentTimeMillis();
        if (cachedSince == 0) cachedSince = now;
        else if (now - cachedSince > maxAgeMs) clear();
    }

    List<Group> cachedCountries() {
        expire();
        return countries;
    }

    synchronized void clear() {
        countries = null;
        popular = null;
        byCountry.clear();
        byGenre.clear();
        byLanguage.clear();
        cachedSince = System.currentTimeMillis();
    }

    List<Group> countries() throws IOException {
        expire();
        List<Group> c = countries;
        if (c != null) return c;
        try {
            JSONArray a = new JSONArray(get("/json/countries?hidebroken=true"));
            List<Group> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String code = Util.opt(o, "iso_3166_1");
                int count = o.optInt("stationcount");
                if (code.length() != 2 || count <= 0 || Util.opt(o, "name").trim().isEmpty()) continue;
                out.add(new Group(Group.COUNTRY, code, Util.flag(code) + "  " + I18n.country(code, Util.opt(o, "name")), count));
            }
            Collections.sort(out, (x, y) -> I18n.compare(afterFlag(x.label), afterFlag(y.label)));
            countries = out;
            return out;
        } catch (JSONException e) {
            throw new IOException("Bad response from radio directory");
        }
    }

    private static String afterFlag(String label) {
        int i = label.indexOf("  ");
        return i >= 0 ? label.substring(i + 2) : label;
    }

    /**
     * Receives each page of stations as it arrives (only the new ones), so long lists show quickly.
     * Returns false to stop fetching, e.g. when the user has already moved on.
     */
    interface PageListener {
        boolean onPage(List<Channel> added);
    }

    private static final int PAGE = 2000;

    /** Every station in a country, fetched in pages. Cached once complete. */
    List<Channel> byCountry(String code, PageListener listener) throws IOException {
        expire();
        List<Channel> l = byCountry.get(code);
        if (l != null) {
            listener.onPage(l);
            return l;
        }
        l = allPages("/json/stations/bycountrycodeexact/" + code + "?" + FILTER, listener);
        byCountry.put(code, l);
        return l;
    }

    List<Channel> popular() throws IOException {
        expire();
        List<Channel> l = popular;
        if (l != null) return l;
        l = stations("/json/stations/search?" + FILTER + "&limit=300");
        popular = l;
        return l;
    }

    /** Popular stations worldwide matching a radio genre's tags. Cached by genre key. */
    List<Channel> byGenre(String key, String[] tags) throws IOException {
        expire();
        List<Channel> cached = byGenre.get(key);
        if (cached != null) return cached;
        List<Channel> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String tag : tags) {
            List<Channel> found = stations("/json/stations/search?tag=" + URLEncoder.encode(tag, "UTF-8")
                    + "&" + FILTER + "&limit=200");
            for (Channel c : found) {
                if (seen.add(c.sources.get(0).url)) out.add(c);
            }
            if (out.size() >= 60) break;
        }
        byGenre.put(key, out);
        return out;
    }

    /** Popular stations worldwide in a broadcast language (ISO 639-1 code). Cached by language code. */
    List<Channel> byLanguage(String iso2) throws IOException {
        expire();
        String key = iso2.toLowerCase(java.util.Locale.ROOT);
        List<Channel> cached = byLanguage.get(key);
        if (cached != null) return cached;
        String english = new java.util.Locale(key).getDisplayLanguage(java.util.Locale.ENGLISH)
                .toLowerCase(java.util.Locale.ROOT);
        List<Channel> out = stations("/json/stations/search?language=" + URLEncoder.encode(english, "UTF-8")
                + "&" + FILTER + "&limit=200");
        byLanguage.put(key, out);
        return out;
    }

    /** Every station whose name matches, fetched in pages. */
    List<Channel> search(String q, PageListener listener) throws IOException {
        return allPages("/json/stations/search?name=" + URLEncoder.encode(q, "UTF-8") + "&" + FILTER, listener);
    }

    /** Fetches a station query page by page until the directory runs out, reporting each page. */
    private List<Channel> allPages(String path, PageListener listener) throws IOException {
        List<Channel> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int offset = 0; ; offset += PAGE) {
            JSONArray a = fetchArray(path + "&offset=" + offset + "&limit=" + PAGE);
            List<Channel> added = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                Channel c = station(a.optJSONObject(i));
                if (c != null && seen.add(c.sources.get(0).url)) added.add(c);
            }
            out.addAll(added);
            if (!listener.onPage(added)) throw new IOException("Cancelled");
            if (a.length() < PAGE) return out;
        }
    }

    private List<Channel> stations(String path) throws IOException {
        JSONArray a = fetchArray(path);
        List<Channel> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            Channel c = station(a.optJSONObject(i));
            if (c != null && seen.add(c.sources.get(0).url)) out.add(c);
        }
        return out;
    }

    private JSONArray fetchArray(String path) throws IOException {
        try {
            return new JSONArray(get(path));
        } catch (JSONException e) {
            throw new IOException("Bad response from radio directory");
        }
    }

    private static Channel station(JSONObject o) {
        if (o == null) return null;
        String uuid = Util.opt(o, "stationuuid");
        String name = Util.opt(o, "name").trim();
        String url = Util.opt(o, "url_resolved");
        if (url.isEmpty()) url = Util.opt(o, "url");
        if (uuid.isEmpty() || name.isEmpty() || url.isEmpty()) return null;
        Channel c = new Channel(true, uuid, name);
        c.country = Util.opt(o, "countrycode");
        c.countryName = Util.opt(o, "country");
        c.logo = Util.optNull(o, "favicon");
        StringBuilder tags = new StringBuilder();
        int n = 0;
        String rawTags = Util.opt(o, "tags");
        for (String t : rawTags.split(",")) {
            t = t.trim();
            if (t.isEmpty()) continue;
            if (tags.length() > 0) tags.append(", ");
            tags.append(t);
            if (++n == 2) break;
        }
        c.tags = tags.toString();
        c.genreMask = RadioGenres.classify(rawTags);
        Set<String> langs = new java.util.LinkedHashSet<>();
        for (String lc : Util.opt(o, "languagecodes").split(",")) {
            String iso2 = TvRepository.toIso2Language(lc);
            if (iso2 != null) langs.add(iso2);
        }
        if (langs.isEmpty()) {
            for (String ln : Util.opt(o, "language").split(",")) {
                String iso2 = langNameToIso2(ln);
                if (iso2 != null) langs.add(iso2);
            }
        }
        if (!langs.isEmpty()) c.languages = langs.toArray(new String[0]);
        int bitrate = o.optInt("bitrate");
        String codec = Util.opt(o, "codec");
        String quality = bitrate > 0 ? (codec.isEmpty() ? "" : codec + " ") + bitrate + " kbps" : null;
        c.sources.add(new Channel.Source(url, null, null, quality, null, false));
        return c;
    }

    private static volatile Map<String, String> langNameMap;

    static String langNameToIso2(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase(java.util.Locale.ROOT);
        if (n.isEmpty()) return null;
        Map<String, String> m = langNameMap;
        if (m == null) {
            m = new HashMap<>(256);
            for (String iso2 : java.util.Locale.getISOLanguages()) {
                String norm = TvRepository.normalizeIso2(iso2);
                String en = new java.util.Locale(norm).getDisplayLanguage(java.util.Locale.ENGLISH)
                        .toLowerCase(java.util.Locale.ROOT);
                if (!en.isEmpty()) m.put(en, norm);
            }
            m.put("mandarin", "zh");
            m.put("cantonese", "zh");
            m.put("farsi", "fa");
            m.put("indonesian", "id");
            m.put("hebrew", "he");
            langNameMap = m;
        }
        return m.get(n);
    }

    private String get(String path) throws IOException {
        IOException last = null;
        for (int i = 0; i < HOSTS.length; i++) {
            int h = (hostIndex + i) % HOSTS.length;
            try {
                String s = Http.getString(HOSTS[h] + path);
                hostIndex = h;
                return s;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("Radio directory unreachable");
    }
}
