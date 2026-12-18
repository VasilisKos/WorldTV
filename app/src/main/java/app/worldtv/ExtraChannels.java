package app.worldtv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Channels from two more public lists, Free-TV/IPTV's playlist and Famelack's, that iptv-org has no stream for
 * (owner, 2026-12-17). A channel joins the catalog only when none of its streams and not its name in its country is
 * there already, and only with streams WorldTV can play: not YouTube or Twitch pages, radio, or Free-TV's on-demand
 * groups. What iptv-org left out on purpose stays out: a channel taken down at its owner's request (iptv-org's
 * blocklist), one for adults, or one that has closed.
 */
final class ExtraChannels {
    static final String FREE_TV = "freetv.m3u8", FAMELACK = "famelack.json";
    static final String FREE_TV_URL = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8";
    static final String FAMELACK_URL = "https://raw.githubusercontent.com/famelack/famelack-data/main/tv/categories/all.json";

    /** Where a list is published: its own place, or beside the others when they come from elsewhere (a test server). */
    static String url(String from, String name) {
        if (!from.equals(TvRepository.API)) return from + name;
        return name.equals(FREE_TV) ? FREE_TV_URL : FAMELACK_URL;
    }

    /** One channel as a list names it. */
    static final class Entry {
        /** iptv-org's id for it (Free-TV gives one), the list's own (Famelack), or null */
        String id, ownId, name, country, logo, category;
        /** the list's group for it (Free-TV's are countries, "News"…), or null */
        String group;
        final List<String> urls = new ArrayList<>();
        String[] languages;
        boolean geo;
    }

    private final Map<String, Channel> streamed;
    private final Function<String, Channel> known;
    private final Map<String, String> countryCodes = new HashMap<>();
    private final Set<String> urls = new HashSet<>();
    /** The catalog's channels by country, and their {@link #nameKey}s, worked out only for a country a list names. */
    private final Map<String, List<Channel>> byCountry = new HashMap<>();
    private final Map<String, Set<String>> names = new HashMap<>();
    /** The channels added so far, by {@link #nameKey}: another entry for one of them adds its streams there. */
    private final Map<String, Channel> added = new HashMap<>();
    /** iptv-org's channels that are left out, by id and by {@link #nameKey}. */
    private final Set<String> refusedIds = new HashSet<>(), refusedNames = new HashSet<>();

    /**
     * @param streamed  iptv-org's channels with streams, by id
     * @param known     makes the channel iptv-org knows by an id but has no stream for, or null for an id it doesn't know
     * @param countries iptv-org's countries: code → name, flag
     */
    ExtraChannels(Map<String, Channel> streamed, Function<String, Channel> known, Map<String, String[]> countries) {
        this.streamed = streamed;
        this.known = known;
        for (Map.Entry<String, String[]> e : countries.entrySet()) {
            if (e.getValue()[0] != null) countryCodes.put(e.getValue()[0].toLowerCase(Locale.ROOT), e.getKey());
        }
        for (Channel c : streamed.values()) {
            for (Channel.Source s : c.sources) urls.add(urlKey(s.url));
            List<Channel> l = byCountry.get(c.country);
            if (l == null) byCountry.put(c.country, l = new ArrayList<>());
            l.add(c);
        }
    }

    /**
     * Leaves out a channel iptv-org leaves out, under its id and, with a country, under each of its names: a list
     * may name it without iptv-org's id.
     */
    void refuse(String id, String country, String... names) {
        refusedIds.add(id);
        if (country != null) for (String n : names) if (n != null) refusedNames.add(nameKey(country, n));
    }

    private Set<String> names(String country) {
        Set<String> s = names.get(country);
        if (s == null) {
            s = new HashSet<>();
            List<Channel> l = byCountry.get(country);
            if (l != null) for (Channel c : l) s.add(nameKey(c));
            names.put(country, s);
        }
        return s;
    }

    /** iptv-org's code for the entry's country, from its code or else its group's name ("Italy"). */
    private String countryOf(Entry e) {
        String code = country(e.country);
        if (!code.equals(TvRepository.UNSORTED) || e.group == null) return code;
        String byName = countryCodes.get(e.group.trim().toLowerCase(Locale.ROOT));
        return byName != null ? byName : code;
    }

    /**
     * The channel made for an entry, or null when the catalog has it already or WorldTV can't play any of its
     * streams. What it adds is remembered, so the same channel from the next list isn't added twice.
     */
    Channel add(Entry e, String prefix) {
        List<String> playable = new ArrayList<>();
        for (String u : e.urls) {
            if (!playable(u)) continue;
            if (urls.contains(urlKey(u))) return null; // a stream the catalog has: so it has the channel
            playable.add(u);
        }
        if (playable.isEmpty() || e.name == null || e.name.trim().isEmpty()) return null;
        if (e.id != null && (streamed.containsKey(e.id) || refusedIds.contains(e.id))) return null;
        Channel c = e.id != null ? known.apply(e.id) : null;
        if (c == null) {
            String name = e.name.trim(), country = countryOf(e);
            // Famelack's own id, or the name in its country: one name can be a channel in several countries.
            c = new Channel(false, prefix + (e.ownId != null ? e.ownId : country + ":" + name), name);
            c.country = country;
            c.categories = e.category != null ? new String[]{e.category} : new String[0];
            if (e.languages != null && e.languages.length > 0) c.languages = e.languages;
        }
        if (c.logo == null) c.logo = logo(e.logo);
        String key = nameKey(c.country, c.name);
        if (refusedNames.contains(key) || !c.name.equals(e.name.trim()) && refusedNames.contains(nameKey(c.country, e.name))) {
            return null;
        }
        Channel same = added.get(key);
        if (same != null) { // another of its streams
            addStreams(same, playable, e.geo);
            return null;
        }
        if (!names(c.country).add(key)) return null; // iptv-org has it
        addStreams(c, playable, e.geo);
        added.put(key, c);
        return c;
    }

    private void addStreams(Channel c, List<String> playable, boolean geo) {
        for (String u : playable) {
            addSource(c, new Channel.Source(u, null, null, null, null, geo));
            urls.add(urlKey(u));
        }
    }

    /** Adds a stream to a channel: one blocked outside its country goes after the others, so another is tried first. */
    static void addSource(Channel c, Channel.Source s) {
        if (s.geoBlocked) c.sources.add(s);
        else {
            int i = 0;
            while (i < c.sources.size() && !c.sources.get(i).geoBlocked) i++;
            c.sources.add(i, s);
        }
    }

    // ------------------------------------------------------------------ Free-TV/IPTV's playlist

    /** Free-TV's marks after a name: Ⓢ not in HD, Ⓖ blocked outside its country, Ⓨ YouTube. */
    private static final Pattern MARKS = Pattern.compile("[\u24B6-\u24CF]");

    /** The playlist's channels, in its order; its on-demand groups ("VOD Italy") are left out. */
    static List<Entry> freeTv(Reader in) throws IOException {
        List<Entry> out = new ArrayList<>();
        BufferedReader r = new BufferedReader(in);
        Entry e = null;
        for (String line; (line = r.readLine()) != null; ) {
            line = line.trim();
            if (line.startsWith("#EXTINF")) {
                Map<String, String> a = Customs.extinfAttributes(line);
                String group = a.containsKey("group-title") ? a.get("group-title") : "";
                if (group.regionMatches(true, 0, "VOD", 0, 3)) { // on demand, not live
                    e = null;
                    continue;
                }
                e = new Entry();
                String name = Customs.extinfTitle(line);
                if (name == null) name = "";
                e.geo = name.indexOf('\u24BC') >= 0; // Ⓖ
                e.name = MARKS.matcher(name).replaceAll("").trim();
                String id = a.get("tvg-id");
                e.id = id != null ? id.replaceFirst("@.*$", "") : null;
                e.country = a.get("tvg-country");
                e.logo = a.get("tvg-logo");
                e.group = group;
                e.category = category(group);
            } else if (e != null && !line.isEmpty() && !line.startsWith("#")) {
                e.urls.add(line);
                out.add(e);
                e = null;
            }
        }
        return out;
    }

    /** iptv-org's category for one of Free-TV's groups that isn't a country ("News", "Documentaries (EN)"). */
    static String category(String group) {
        String g = group.toLowerCase(Locale.ROOT);
        if (g.startsWith("news")) return "news";
        if (g.startsWith("business")) return "business";
        if (g.startsWith("documentar")) return "documentary";
        if (g.startsWith("kids") || g.startsWith("children")) return "kids";
        if (g.startsWith("music")) return "music";
        if (g.startsWith("sport")) return "sports";
        if (g.startsWith("movie")) return "movies";
        if (g.startsWith("religio")) return "religious";
        if (g.startsWith("weather")) return "weather";
        return null;
    }

    // ------------------------------------------------------------------ keys

    /** iptv-org's country code for a list's ("gb" and "GB" are its "UK"); none goes with the unsorted channels. */
    static String country(String code) {
        if (code == null || code.trim().length() != 2) return TvRepository.UNSORTED;
        String c = code.trim().toUpperCase(Locale.ROOT);
        return c.equals("GB") ? "UK" : c;
    }

    /** A stream's address without its scheme, query or ending slash: the same stream however it is written. */
    static String urlKey(String url) {
        String u = url.trim();
        int from = u.indexOf("://");
        from = from > 0 && from < 12 ? from + 3 : 0;
        int to = u.length(), query = -1;
        for (int i = from; i < to; i++) {
            char ch = u.charAt(i);
            if (ch == '#') to = i;
            else if (ch == '?' && query < 0) query = i;
        }
        if (query >= to) query = -1;
        int path = query < 0 ? to : query;
        while (path > from && u.charAt(path - 1) == '/') path--;
        String key = u.substring(from, path).toLowerCase(Locale.ROOT);
        // A media file's query only says who asks (a token); elsewhere it can name the channel (stream.php?ch=…).
        if (query < 0 || mediaFile(key)) return key;
        return key + u.substring(query, to).toLowerCase(Locale.ROOT);
    }

    /** Files a player opens by themselves, whatever query asks for them. */
    private static final String[] MEDIA_FILES = {".m3u8", ".m3u", ".mpd", ".ts", ".mp4", ".flv", ".mkv"};

    private static boolean mediaFile(String path) {
        return endsIn(path, MEDIA_FILES);
    }

    /** Whether a path (lower case) ends in one of these. */
    private static boolean endsIn(String path, String[] ends) {
        for (String end : ends) if (path.endsWith(end)) return true;
        return false;
    }

    /** Words that say how a channel is sent, not which it is ("HD", "TV", "1080p"). */
    private static final String[] NOISE = {"hd", "fhd", "uhd", "sd", "4k", "tv", "channel", "live"};

    /**
     * A channel's name in its country, the same however a list writes it ("RTÉ One HD", "Rte One"): its words in
     * lower case without accents ({@link Channel#norm}), brackets or {@link #NOISE}.
     */
    static String nameKey(String country, String name) {
        return key(country, Channel.norm(name), name);
    }

    /** The same for a channel in the catalog, from the name it is searched by (worked out once, and kept). */
    private static String nameKey(Channel c) {
        return key(c.country, c.searchName(), c.name);
    }

    private static String key(String country, String n, String name) {
        StringBuilder key = new StringBuilder(country.length() + 1 + n.length()).append(country).append(':');
        int start = key.length(), word = -1;
        char closing = 0;
        for (int i = 0; i <= n.length(); i++) {
            char ch = i < n.length() ? n.charAt(i) : ' ';
            if (closing != 0) { // inside brackets: left out
                if (ch == closing) closing = 0;
                continue;
            }
            if (ch >= 'a' && ch <= 'z' || ch >= '0' && ch <= '9' || ch >= 128 && Character.isLetterOrDigit(ch)) {
                if (word < 0) word = key.length();
                key.append(ch);
                continue;
            }
            if (word >= 0 && noise(key, word)) key.setLength(word);
            word = -1;
            if (ch == '(') closing = ')';
            else if (ch == '[') closing = ']';
        }
        if (key.length() == start) key.append(name.trim().toLowerCase(Locale.ROOT));
        return key.toString();
    }

    /** The word at the end of the key, from {@code at}, is {@link #NOISE} or a resolution ("720p", "1080p"). */
    private static boolean noise(StringBuilder key, int at) {
        int n = key.length() - at;
        for (String w : NOISE) {
            if (w.length() == n && key.indexOf(w, at) == at) return true;
        }
        if (n < 4 || n > 5 || key.charAt(key.length() - 1) != 'p') return false;
        for (int i = at; i < key.length() - 1; i++) if (!Character.isDigit(key.charAt(i))) return false;
        return true;
    }

    /** A logo Android can show: not an SVG drawing (a ".svg.png" picture made from one is fine). */
    static String logo(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        String u = url.trim();
        int end = u.length();
        for (int i = 0; i < end; i++) if (u.charAt(i) == '?' || u.charAt(i) == '#') end = i;
        return u.regionMatches(true, end - 4, ".svg", 0, 4) ? null : u;
    }

    private static final String[] VIDEO_SITES = {"youtube.com", "youtube-nocookie.com", "youtu.be", "twitch.tv"};
    /** Hosts that send radio, not TV: Free-TV lists some radio stations among its channels (Radio has them already). */
    private static final String[] RADIO_HOSTS = {"sharp-stream.com", "streamtheworld.com", "broadcasting.news", "zeno.fm",
            "radio.co", "radiojar.com", "shoutcast.com", "icecast.org"};
    /** Hosts whose streams only Apple's players can unlock (FairPlay). */
    private static final String[] PROTECTED_HOSTS = {"live.rte.ie"};
    private static final String[] AUDIO_FILES = {".mp3", ".aac", ".aacp", ".oga", ".opus", ".m4a", ".flac", ".wma"};

    /** A TV stream WorldTV's player can open: a web address, not a YouTube or Twitch page, radio, or locked to Apple's. */
    static boolean playable(String url) {
        String u = url.trim().toLowerCase(Locale.ROOT);
        int from = u.startsWith("http://") ? 7 : u.startsWith("https://") ? 8 : -1;
        if (from < 0) return false;
        int to = from;
        while (to < u.length() && "/?#:".indexOf(u.charAt(to)) < 0) to++;
        String host = u.substring(from, to);
        if (onSite(host, VIDEO_SITES) || onSite(host, RADIO_HOSTS) || onSite(host, PROTECTED_HOSTS)) return false;
        int end = to;
        while (end < u.length() && u.charAt(end) != '?' && u.charAt(end) != '#') end++;
        String path = u.substring(to, end);
        return !endsIn(path, AUDIO_FILES);
    }

    private static boolean onSite(String host, String[] sites) {
        for (String site : sites) {
            if (host.equals(site) || host.endsWith("." + site)) return true;
        }
        return false;
    }
}
