package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A TV channel (from iptv-org) or a radio station (from radio-browser), with one or more stream URLs. */
public class Channel {

    public static class Source {
        public final String url, referrer, userAgent, quality, label;
        public final boolean geoBlocked;
        /** iptv-org's feed of the stream ("SD", "East"…), which its program guide is listed under; may be null. */
        public final String feed;

        public Source(String url, String referrer, String userAgent, String quality, String label, boolean geoBlocked) {
            this(url, referrer, userAgent, quality, label, geoBlocked, null);
        }

        public Source(String url, String referrer, String userAgent, String quality, String label, boolean geoBlocked,
                      String feed) {
            this.feed = feed;
            this.url = url;
            this.referrer = referrer;
            this.userAgent = userAgent;
            this.quality = quality;
            this.label = label;
            this.geoBlocked = geoBlocked;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("url", url);
            if (referrer != null) o.put("referrer", referrer);
            if (userAgent != null) o.put("userAgent", userAgent);
            if (quality != null) o.put("quality", quality);
            if (label != null) o.put("label", label);
            o.put("geo", geoBlocked);
            if (feed != null) o.put("feed", feed);
            return o;
        }

        static Source fromJson(JSONObject o) {
            return new Source(Util.opt(o, "url"), Util.optNull(o, "referrer"), Util.optNull(o, "userAgent"),
                    Util.optNull(o, "quality"), Util.optNull(o, "label"), o.optBoolean("geo"), Util.optNull(o, "feed"));
        }
    }

    public final boolean radio;
    public final String id;
    public final String name;
    private final String key;
    public String country = "";      // ISO code
    public String countryName = "";
    public String tags = "";         // category names (TV) or genre tags (radio), shortened for display
    int genreMask;                  // RadioGenres membership for directory stations
    public String logo;              // may be null
    public String[] categories = new String[0];
    public String[] languages = new String[0]; // canonical ISO 639-1 codes (e.g. "en", "es", "ja")
    public final List<Source> sources = new ArrayList<>();
    /** In a group: the address of the stream that was added, when there are several. */
    private String groupStream;

    /** The same channel, tied to one of its streams or (with null) to none. */
    Channel withStream(String url) {
        if (java.util.Objects.equals(url, groupStream)) return this;
        Channel c = new Channel(radio, id, name);
        c.country = country;
        c.countryName = countryName;
        c.tags = tags;
        c.genreMask = genreMask;
        c.logo = logo;
        c.categories = categories;
        c.languages = languages;
        c.sources.addAll(sources);
        c.groupStream = url;
        return c;
    }

    /** Which of its streams a group's channel is tied to, or -1. */
    int groupStream() {
        for (int i = 0; groupStream != null && sources.size() > 1 && i < sources.size(); i++) {
            if (groupStream.equals(sources.get(i).url)) return i;
        }
        return -1;
    }

    String groupStreamUrl() {
        return groupStream;
    }

    /** A stream's name and quality; with its site when another one has the same. */
    String streamText(int stream) {
        return nameAndQuality(stream) + site(stream);
    }

    /** "  ·  site" when another stream has the same name and quality, to tell them apart; else nothing. */
    private String site(int stream) {
        String text = nameAndQuality(stream);
        for (int i = 0; i < sources.size(); i++) {
            if (i == stream || !nameAndQuality(i).equals(text)) continue;
            String url = sources.get(stream).url, site = Customs.hostName(url);
            return site.equals(url) ? "" : KINDS + site;
        }
        return "";
    }

    /** A stream's name and quality, without its site: for where the stream number already says which. */
    String nameAndQuality(int stream) {
        Source s = sources.get(stream);
        String text = s.label == null || s.label.isEmpty() ? name : s.label;
        return s.quality == null || s.quality.isEmpty() ? text : text + KINDS + s.quality;
    }

    public Channel(boolean radio, String id, String name) {
        this.radio = radio;
        this.id = id;
        this.name = name;
        this.key = (radio ? "radio:" : "tv:") + id;
    }

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private String normalizedName;

    String searchName() {
        if (normalizedName == null) normalizedName = norm(name);
        return normalizedName;
    }

    /** Lower-cases and strips accents, so "cote" finds "Côte". A Greek ς counts as σ, as in "ΕΛΛΑΣ" typed for part of a word. */
    static String norm(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length() && ascii; i++) ascii = s.charAt(i) < 128;
        if (ascii) return s.toLowerCase(Locale.ROOT);
        return MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT).replace('ς', 'σ');
    }

    public String key() {
        return key;
    }

    public boolean allGeoBlocked() {
        if (sources.isEmpty()) return false;
        for (Source s : sources) if (!s.geoBlocked) return false;
        return true;
    }

    public boolean hasLanguage(String iso2) {
        if (iso2 == null || iso2.isEmpty()) return true;
        for (String l : languages) if (iso2.equalsIgnoreCase(l)) return true;
        return false;
    }

    /** Tells which of a channel's streams are left out, with Hide streams that failed on. */
    interface Hidden {
        boolean test(Channel c, int stream);
    }

    static final Hidden NONE = (c, stream) -> false;
    static volatile Hidden hidden = NONE;

    /** Cached {@link #meta()} line for list scrolling, validated cheaply against inputs that can change it. */
    private static final class MetaCache {
        final int i18n, sourceCount;
        final long hiddenMask;
        final String country, countryName, tags, value;

        MetaCache(int i18n, int sourceCount, long hiddenMask, String country, String countryName, String tags, String value) {
            this.i18n = i18n;
            this.sourceCount = sourceCount;
            this.hiddenMask = hiddenMask;
            this.country = country;
            this.countryName = countryName;
            this.tags = tags;
            this.value = value;
        }
    }

    private volatile MetaCache metaCache;

    /**
     * The streams to choose from and to count: without the ones that failed, when those are hidden. All of them
     * when nothing would be left.
     *
     * @param keep one that stays in any case, such as the one playing, or -1
     */
    List<Integer> streams(int keep) {
        List<Integer> all = new ArrayList<>(), left = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            all.add(i);
            if (sources.size() > 1 && hidden.test(this, i)) {
                if (i == keep) left.add(i);
            } else {
                left.add(i);
            }
        }
        return left.isEmpty() || left.size() == 1 && left.get(0) == keep && hidden.test(this, keep) ? all : left;
    }

    /** "Stream 2 of 5", among the ones to choose from. */
    String streamNumber(int stream) {
        List<Integer> streams = streams(stream);
        return I18n.f("Stream %d of %d", streams.indexOf(stream) + 1, streams.size());
    }

    /** Bitmask of hidden streams for channels with up to 64 streams; 0 when no streams can be hidden. */
    private long hiddenMask(Hidden h, int n) {
        if (n <= 1 || h == NONE) return 0L;
        long mask = 0L;
        for (int i = 0; i < n; i++) {
            if (h.test(this, i)) mask |= 1L << i;
        }
        return mask;
    }

    /** The line under the name in lists: what the channel has to offer, the same whatever filters are in use (owner). */
    public String meta() {
        int n = sources.size();
        Hidden h = hidden;
        boolean cacheable = n <= 64 || h == NONE;
        long mask = cacheable ? hiddenMask(h, n) : 0L;
        int i18n = I18n.version();
        if (cacheable) {
            MetaCache m = metaCache;
            if (m != null && m.i18n == i18n && m.sourceCount == n && m.hiddenMask == mask
                    && java.util.Objects.equals(m.country, country)
                    && java.util.Objects.equals(m.countryName, countryName)
                    && java.util.Objects.equals(m.tags, tags)) {
                return m.value;
            }
        }
        String value;
        int gs = groupStream();
        if (gs >= 0) {
            value = meta(gs);
        } else {
            StringBuilder sb = about();
            List<Integer> streams = streams(-1);
            if (streams.size() > 1) sep(sb).append(I18n.f("%d streams", streams.size()));
            String qualities = qualities(streams);
            if (!qualities.isEmpty()) sep(sb).append(qualities);
            boolean locked = !streams.isEmpty();
            for (int i : streams) locked &= sources.get(i).geoBlocked;
            value = locked(sb, locked);
        }
        if (cacheable) metaCache = new MetaCache(i18n, n, mask, country, countryName, tags, value);
        return value;
    }

    /** The line under the name while it plays: only what is true of the stream on screen. */
    String meta(int stream) {
        if (stream < 0 || stream >= sources.size()) return locked(about(), allGeoBlocked());
        Source s = sources.get(stream);
        StringBuilder sb = about();
        if (sources.size() > 1) return sep(sb).append(streamLabel(stream)).toString();
        if (s.label != null && !s.label.isEmpty() && !s.label.equals(name)) sep(sb).append(s.label);
        if (s.quality != null && !s.quality.isEmpty()) sep(sb).append(s.quality);
        return locked(sb, s.geoBlocked);
    }

    /**
     * The playback overlay already shows quality, source number and region restrictions in badges. With several
     * streams it always names the one on screen, as Switch stream does, even when that is the channel's own name.
     */
    String playbackDescription(int stream) {
        StringBuilder sb = about();
        if (stream >= 0 && stream < sources.size() && sources.size() > 1) {
            String label = sources.get(stream).label;
            sep(sb).append(label == null || label.isEmpty() ? name : label); // the badge shows its number
        } else if (stream >= 0 && stream < sources.size()) {
            String label = sources.get(stream).label;
            if (label != null && !label.isEmpty() && !label.equals(name)) sep(sb).append(label);
        }
        return sb.toString();
    }

    private StringBuilder about() {
        StringBuilder sb = new StringBuilder();
        if (!countryName.isEmpty()) sb.append(Util.flag(country)).append(' ').append(I18n.country(country, countryName));
        // Channels saved by older versions have commas between their categories.
        if (!tags.isEmpty()) sep(sb).append(tags.replace(", ", BETWEEN));
        return sb;
    }

    private static String locked(StringBuilder sb, boolean locked) {
        if (locked) sep(sb).append(lockedText());
        return sb.toString();
    }

    /** The mark of a stream that works only in some countries. */
    static String lockedText() {
        return "🔒 " + I18n.t("region-locked");
    }

    /**
     * A stream among the channel's others, as Switch stream shows it: "Stream 2 of 5  ·  West  ·  720p". The
     * number tells it apart, so its site is left out.
     */
    String streamLabel(int stream) {
        stream = Math.min(stream, sources.size() - 1);
        return locked(new StringBuilder(streamNumber(stream)).append(KINDS).append(nameAndQuality(stream)), sources.get(stream).geoBlocked);
    }

    /** What sets a stream apart from the channel's others: its title or edition, quality and, if need be, its site. */
    String streamDescription(int stream) {
        return locked(new StringBuilder(streamText(stream)), sources.get(stream).geoBlocked);
    }

    /** Between several values of one kind, such as categories. */
    static final String BETWEEN = " / ";

    /** Every quality its streams come in, best first: "1080p / 720p". */
    String qualities() {
        return qualities(streams(-1));
    }

    private String qualities(List<Integer> streams) {
        List<String> all = new ArrayList<>();
        for (int i : streams) {
            String quality = sources.get(i).quality;
            if (quality != null && !quality.isEmpty() && !all.contains(quality)) all.add(quality);
        }
        if (all.size() > 1) Collections.sort(all, (a, b) -> Integer.compare(lines(b), lines(a)));
        return String.join(BETWEEN, all);
    }

    /** "1080i" → 1080. */
    private static int lines(String quality) {
        int n = 0;
        for (int i = 0; i < quality.length() && Character.isDigit(quality.charAt(i)); i++) n = n * 10 + quality.charAt(i) - '0';
        return n;
    }

    /** Between different kinds of information ("News  ·  1080p"); values of one kind have {@link #BETWEEN}. */
    static final String KINDS = "  ·  ";

    /** The same where room is short: the readings in a corner of the picture, a count beside a title. */
    static final String KINDS_TIGHT = " · ";

    /** Ready for the next kind of information. */
    static StringBuilder sep(StringBuilder sb) {
        return sep(sb, KINDS);
    }

    static StringBuilder sep(StringBuilder sb, String between) {
        if (sb.length() > 0) sb.append(between);
        return sb;
    }

    /** With the stream it is tied to, as groups and multi-view keep it. */
    JSONObject toJsonWithStream() throws JSONException {
        return toJson().putOpt("stream", groupStream);
    }

    static Channel fromJsonWithStream(JSONObject o) throws JSONException {
        return fromJson(o).withStream(Util.optNull(o, "stream"));
    }

    /** A saved list of channels; entries that can't be read are left out. */
    static List<Channel> listFromJson(String json) {
        JSONArray a = Util.array(json);
        List<Channel> out = new ArrayList<>(a.length());
        for (int i = 0; i < a.length(); i++) {
            try {
                out.add(fromJson(a.getJSONObject(i)));
            } catch (JSONException ignored) {
            }
        }
        return out;
    }

    static String listToJson(Iterable<Channel> channels) {
        JSONArray a = new JSONArray();
        try {
            for (Channel c : channels) a.put(c.toJson());
        } catch (JSONException ignored) {
        }
        return a.toString();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("radio", radio);
        o.put("id", id);
        o.put("name", name);
        o.put("country", country);
        o.put("countryName", countryName);
        o.put("tags", tags);
        if (logo != null) o.put("logo", logo);
        if (languages.length > 0) {
            JSONArray la = new JSONArray();
            for (String l : languages) la.put(l);
            o.put("langs", la);
        }
        JSONArray a = new JSONArray();
        for (Source s : sources) a.put(s.toJson());
        o.put("sources", a);
        return o;
    }

    public static Channel fromJson(JSONObject o) throws JSONException {
        String id = Util.opt(o, "id");
        JSONArray a = o.optJSONArray("sources");
        if (id.startsWith("custom:") && id.indexOf(':', 7) >= 0 && a != null && a.length() > 0) {
            String url = Util.opt(a.getJSONObject(0), "url");
            if (!url.isEmpty()) id = Customs.streamId(url);
        }
        Channel c = new Channel(o.optBoolean("radio"), id, Util.opt(o, "name"));
        c.country = Util.opt(o, "country");
        c.countryName = Util.opt(o, "countryName");
        c.tags = Util.opt(o, "tags");
        if (!c.radio && !id.startsWith("custom:")) c.tags = I18n.savedCategories(c.tags); // your own channels have their own words
        c.logo = Util.optNull(o, "logo");
        JSONArray la = o.optJSONArray("langs");
        if (la != null && la.length() > 0) {
            c.languages = new String[la.length()];
            for (int i = 0; i < la.length(); i++) c.languages[i] = la.optString(i);
        }
        if (a != null) for (int i = 0; i < a.length(); i++) c.sources.add(Source.fromJson(a.getJSONObject(i)));
        return c;
    }
}
