package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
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

    /** Where lists are kept between starts (see {@link #saved}); null to keep them in memory only. */
    private final File dir;
    private final String[] hosts;

    RadioRepository() {
        this(null);
    }

    RadioRepository(File dir) {
        this(dir, HOSTS);
    }

    /** @param hosts the directory's servers, tried in turn */
    RadioRepository(File dir, String... hosts) {
        this.dir = dir;
        this.hosts = hosts;
    }

    /** The countries as the directory names them (as kept on disk), and as the menu names them (named()). */
    private volatile List<Group> directoryCountries, countries;
    /** The TV catalog's country names that countries were named with: named again once those arrive. */
    private Map<String, String> namedWith;
    private volatile List<Channel> popular;
    // Station lists are kept for the countries and languages used most recently, not all of them: the cache
    // otherwise lives for a day. A country can hold a few dozen stations or many thousands, so countries are
    // limited by their stations in all.
    static final int MAX_COUNTRY_STATIONS = 20_000;
    private final Map<String, List<Channel>> byCountry = recentLists(MAX_COUNTRY_STATIONS);
    private final Map<String, List<Channel>> byLanguage = recent(8);

    /** A map that keeps the lists used most recently, {@code max} items in all; the newest list always stays. */
    static <V> Map<String, List<V>> recentLists(int max) {
        return Collections.synchronizedMap(new java.util.LinkedHashMap<String, List<V>>(16, 0.75f, true) {
            @Override
            public List<V> put(String key, List<V> list) {
                List<V> before = super.put(key, list);
                int total = 0;
                for (List<V> l : values()) total += l.size();
                // Oldest use first; the one just added is last.
                for (java.util.Iterator<Map.Entry<String, List<V>>> it = entrySet().iterator(); total > max && size() > 1; ) {
                    total -= it.next().getValue().size();
                    it.remove();
                }
                return before;
            }
        });
    }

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
    /**
     * When each list in memory was downloaded (by its key on disk, see {@link #saved}): each is due by itself, so
     * one list due doesn't make the others be read again.
     */
    private final Map<String, Long> fetched = new java.util.concurrent.ConcurrentHashMap<>();
    /** What time it is, for how old the lists are; tests set their own. */
    java.util.function.LongSupplier clock = System::currentTimeMillis;

    /** How long downloaded station lists are kept before being fetched again (Settings, Refresh lists). */
    void setMaxAge(long ms) {
        maxAgeMs = ms;
    }

    /**
     * Whether the list kept in memory under this key is younger than the refresh interval. Once it isn't, the next
     * request reads it from disk while that is still fresh, or downloads it afresh.
     */
    private boolean fresh(String key) {
        Long at = fetched.get(key);
        return at != null && clock.getAsLong() - at <= maxAgeMs;
    }

    /** The countries in memory, named as the menu names them now; null until loaded, or when due. */
    List<Group> cachedCountries() {
        List<Group> found = directoryCountries;
        return found != null && fresh(COUNTRIES) ? named(found) : null;
    }

    /**
     * The countries named in the menu language here, not on disk: that can change before the next start. In English
     * they take the TV catalog's names, so they are named again once those arrive (the TV list may load later).
     */
    private synchronized List<Group> named(List<Group> found) {
        Map<String, String> names = I18n.catalogNames();
        if (found == directoryCountries && countries != null && (names == namedWith || names.equals(namedWith))) {
            namedWith = names;
            return countries;
        }
        List<Group> out = new ArrayList<>(found.size());
        for (Group g : found) out.add(new Group(Group.COUNTRY, g.id, Util.flag(g.id) + "  " + I18n.country(g.id, g.label), g.count));
        Collections.sort(out, (x, y) -> I18n.compare(x.name(), y.name()));
        directoryCountries = found;
        namedWith = names;
        countries = out;
        return out;
    }

    private synchronized void forget() {
        directoryCountries = null;
        countries = null;
        popular = null;
        byCountry.clear();
        byLanguage.clear();
        fetched.clear();
    }

    /** Settings, Refresh lists now: everything is downloaded afresh, also what was kept on disk. */
    synchronized void clear() {
        forget();
        File[] kept = dir != null ? dir.listFiles((d, name) -> name.endsWith(".bin")) : null;
        if (kept != null) for (File f : kept) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    List<Group> countries() throws IOException {
        List<Group> c = cachedCountries();
        if (c != null) return c;
        List<Group> found = saved(COUNTRIES, in -> {
            List<Group> l = new ArrayList<>();
            for (int n = in.readInt(); n > 0; n--) l.add(new Group(Group.COUNTRY, in.readUTF(), in.readUTF(), in.readInt()));
            return l;
        });
        if (found == null) {
            List<Group> downloaded = found = fetchCountries();
            save(COUNTRIES, !downloaded.isEmpty(), out -> {
                out.writeInt(downloaded.size());
                for (Group g : downloaded) {
                    out.writeUTF(g.id);
                    out.writeUTF(g.label);
                    out.writeInt(g.count);
                }
            });
        }
        return named(found);
    }

    /** The countries with stations, labelled with the directory's own (English) names. */
    private List<Group> fetchCountries() throws IOException {
        try {
            JSONArray a = new JSONArray(get("/json/countries?hidebroken=true"));
            List<Group> out = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String code = Util.opt(o, "iso_3166_1");
                int count = o.optInt("stationcount");
                String name = Util.opt(o, "name").trim();
                if (code.length() != 2 || count <= 0 || name.isEmpty()) continue;
                out.add(new Group(Group.COUNTRY, code, name, count));
            }
            return out;
        } catch (JSONException e) {
            throw new IOException("Bad response from radio directory");
        }
    }

    // ------------------------------------------------------------------ lists kept between starts

    private static final String COUNTRIES = "countries";
    private static final int SAVED_FORMAT = 1;
    /**
     * Station lists kept on disk: the ones used most recently, as many as this and in all no more than
     * {@link #MAX_SAVED_BYTES} (a large country's list takes a few MB); the newest always stays.
     */
    static final int MAX_SAVED_LISTS = 6;
    static final long MAX_SAVED_BYTES = 16L * 1024 * 1024;
    private static final String LIST = "list-";

    private File file(String key) {
        return new File(dir, (key.equals(COUNTRIES) ? key : LIST + key.replaceAll("[^A-Za-z0-9]", "_")) + ".bin");
    }

    /**
     * A list kept on disk by an earlier start (or this one) while it is younger than the Refresh lists setting;
     * null when there is none, or it is due. Restarts (a new menu language, a sync or a restore) don't download
     * what was just downloaded.
     */
    private <T> T saved(String key, DataFile.Parser<T> parser) {
        if (dir == null) return null;
        File f = file(key);
        long now = clock.getAsLong();
        long[] at = new long[1];
        try {
            T t = DataFile.read(f, SAVED_FORMAT, key, in -> {
                at[0] = in.readLong();
                long age = now - at[0];
                if (age < 0 || age >= maxAgeMs) throw new IOException("Due"); // not read any further
                return parser.read(in);
            });
            fetched.put(key, at[0]); // due when it is due on disk, not a refresh interval from now
            //noinspection ResultOfMethodCallIgnored: the time of its last use, for {@link #prune}
            f.setLastModified(now);
            return t;
        } catch (IOException missingOrDue) {
            return null;
        }
    }

    /**
     * Notes a list just downloaded, and keeps it for the next starts (when {@code keep}: not an empty one); one that
     * can't be kept is downloaded again then.
     */
    private void save(String key, boolean keep, DataFile.Body body) {
        long now = clock.getAsLong();
        fetched.put(key, now);
        if (dir == null || !keep) return;
        try {
            File f = file(key);
            DataFile.write(f, SAVED_FORMAT, key, out -> {
                out.writeLong(now);
                body.write(out);
            });
            //noinspection ResultOfMethodCallIgnored: the time of its last use, for {@link #prune}, as in saved()
            f.setLastModified(now);
        } catch (IOException e) {
            Diagnostics.log("A radio list couldn't be kept: " + e);
        }
        prune(now);
    }

    /** Drops the station lists used least recently beyond the limits, and writes a closed WorldTV left unfinished. */
    private static final Object PRUNING = new Object(); // not this: the screen asks for what is in memory

    private void prune(long now) {
        synchronized (PRUNING) {
            Util.trim(dir, f -> f.getName().startsWith(LIST) && f.getName().endsWith(".bin"),
                    MAX_SAVED_LISTS, MAX_SAVED_BYTES, MAX_SAVED_BYTES, now);
        }
    }

    private List<Channel> savedStations(String key) {
        return saved(key, in -> {
            Map<String, String> same = new HashMap<>(); // one copy of texts that repeat
            List<Channel> l = new ArrayList<>();
            for (int n = in.readInt(); n > 0; n--) {
                Channel c = DataFile.getChannel(in, true, same);
                c.tags = DataFile.get(in, same);
                c.genreMask = in.readInt();
                l.add(c);
            }
            return l;
        });
    }

    private void saveStations(String key, List<Channel> l) {
        save(key, !l.isEmpty(), out -> {
            out.writeInt(l.size());
            for (Channel c : l) {
                DataFile.putChannel(out, c);
                DataFile.put(out, c.tags);
                out.writeInt(c.genreMask);
            }
        });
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
        String key = "country-" + code;
        List<Channel> l = fresh(key) ? byCountry.get(code) : null;
        if (l == null && (l = savedStations(key)) != null) byCountry.put(code, l);
        if (l != null) {
            listener.onPage(l);
            return l;
        }
        l = allPages("/json/stations/bycountrycodeexact/" + code + "?" + FILTER, listener);
        byCountry.put(code, l);
        saveStations(key, l);
        return l;
    }

    List<Channel> popular() throws IOException {
        List<Channel> l = fresh("popular") ? popular : null;
        if (l == null) l = savedStations("popular");
        if (l == null) saveStations("popular", l = stations("/json/stations/search?" + FILTER + "&limit=300"));
        popular = l;
        return l;
    }

    /** Popular stations worldwide in a broadcast language (ISO 639-1 code). Cached by language code. */
    List<Channel> byLanguage(String iso2) throws IOException {
        String key = iso2.toLowerCase(java.util.Locale.ROOT);
        List<Channel> cached = fresh("language-" + key) ? byLanguage.get(key) : null;
        if (cached == null) cached = savedStations("language-" + key);
        if (cached != null) {
            byLanguage.put(key, cached);
            return cached;
        }
        String english = new java.util.Locale(key).getDisplayLanguage(java.util.Locale.ENGLISH)
                .toLowerCase(java.util.Locale.ROOT);
        List<Channel> out = stations("/json/stations/search?language=" + URLEncoder.encode(english, "UTF-8")
                + "&" + FILTER + "&limit=200");
        byLanguage.put(key, out);
        saveStations("language-" + key, out);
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
        Map<String, String> same = new java.util.HashMap<>();
        for (int offset = 0; ; offset += PAGE) {
            JSONArray a = fetchArray(path + "&offset=" + offset + "&limit=" + PAGE);
            List<Channel> added = stations(a, seen, same);
            out.addAll(added);
            if (!listener.onPage(added)) throw new IOException("Cancelled");
            if (a.length() < PAGE) return out;
        }
    }

    private List<Channel> stations(String path) throws IOException {
        return stations(fetchArray(path), new HashSet<>(), new java.util.HashMap<>());
    }

    /**
     * The stations of one reply that weren't seen before (the directory lists some links more than once).
     *
     * @param same texts already read: thousands of stations repeat the same country, tags and sound quality,
     *             and share one copy of each
     */
    static List<Channel> stations(JSONArray a, Set<String> seen, Map<String, String> same) {
        List<Channel> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            Channel c = station(a.optJSONObject(i), same);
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

    private static Channel station(JSONObject o, Map<String, String> same) {
        if (o == null) return null;
        String uuid = Util.opt(o, "stationuuid");
        String name = Util.opt(o, "name").trim();
        String url = Util.opt(o, "url_resolved");
        if (url.isEmpty()) url = Util.opt(o, "url");
        if (uuid.isEmpty() || name.isEmpty() || url.isEmpty()) return null;
        Channel c = new Channel(true, uuid, name);
        c.country = DataFile.same(same, Util.opt(o, "countrycode"));
        c.countryName = DataFile.same(same, Util.opt(o, "country"));
        c.logo = Util.optNull(o, "favicon");
        StringBuilder tags = new StringBuilder();
        int n = 0;
        String rawTags = Util.opt(o, "tags");
        for (String t : rawTags.split(",")) {
            t = t.trim();
            if (t.isEmpty()) continue;
            if (tags.length() > 0) tags.append(Channel.BETWEEN);
            tags.append(t);
            if (++n == 2) break;
        }
        c.tags = DataFile.same(same, tags.toString());
        c.genreMask = RadioGenres.classify(rawTags);
        Set<String> langs = new java.util.LinkedHashSet<>();
        for (String lc : Util.opt(o, "languagecodes").split(",")) {
            String iso2 = TvRepository.toIso2Language(lc);
            if (iso2 != null) langs.add(DataFile.same(same, iso2));
        }
        if (langs.isEmpty()) {
            for (String ln : Util.opt(o, "language").split(",")) {
                String iso2 = langNameToIso2(ln);
                if (iso2 != null) langs.add(DataFile.same(same, iso2));
            }
        }
        if (!langs.isEmpty()) c.languages = langs.toArray(new String[0]);
        int bitrate = o.optInt("bitrate");
        String codec = Util.opt(o, "codec");
        String quality = bitrate > 0 ? (codec.isEmpty() ? "" : codec + " ") + bitrate + " kbps" : null;
        c.sources.add(new Channel.Source(url, null, null, DataFile.same(same, quality), null, false));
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
        for (int i = 0; i < hosts.length; i++) {
            int h = (hostIndex + i) % hosts.length;
            try {
                String s = Http.getString(hosts[h] + path);
                hostIndex = h;
                return s;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("Radio directory unreachable");
    }
}
