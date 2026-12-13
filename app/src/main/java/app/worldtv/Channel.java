package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.List;

/** A TV channel (from iptv-org) or a radio station (from radio-browser), with one or more stream URLs. */
public class Channel {

    public static class Source {
        public final String url, referrer, userAgent, quality, label;
        public final boolean geoBlocked;

        public Source(String url, String referrer, String userAgent, String quality, String label, boolean geoBlocked) {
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
            return o;
        }

        static Source fromJson(JSONObject o) {
            return new Source(Util.opt(o, "url"), Util.optNull(o, "referrer"), Util.optNull(o, "userAgent"),
                    Util.optNull(o, "quality"), Util.optNull(o, "label"), o.optBoolean("geo"));
        }
    }

    public final boolean radio;
    public final String id;
    public final String name;
    public String country = "";      // ISO code
    public String countryName = "";
    public String tags = "";         // category names (TV) or genre tags (radio), shortened for display
    int genreMask;                  // RadioGenres membership for directory stations
    public String logo;              // may be null
    public String[] categories = new String[0];
    public String[] languages = new String[0]; // canonical ISO 639-1 codes (e.g. "en", "es", "ja")
    public final List<Source> sources = new ArrayList<>();

    public Channel(boolean radio, String id, String name) {
        this.radio = radio;
        this.id = id;
        this.name = name;
    }

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private String normalizedName;

    String searchName() {
        if (normalizedName == null) normalizedName = norm(name);
        return normalizedName;
    }

    /** Lower-cases and strips accents, so "cote" finds "Côte". */
    static String norm(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length() && ascii; i++) ascii = s.charAt(i) < 128;
        if (ascii) return s.toLowerCase(Locale.ROOT);
        return MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
    }

    public String key() {
        return (radio ? "radio:" : "tv:") + id;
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

    public String meta() {
        StringBuilder sb = new StringBuilder();
        if (!countryName.isEmpty()) sb.append(Util.flag(country)).append(' ').append(I18n.country(country, countryName));
        if (!tags.isEmpty()) sep(sb).append(tags);
        if (!sources.isEmpty() && sources.get(0).quality != null) sep(sb).append(sources.get(0).quality);
        if (allGeoBlocked()) sep(sb).append("🔒 ").append(I18n.t("region-locked"));
        return sb.toString();
    }

    private static StringBuilder sep(StringBuilder sb) {
        if (sb.length() > 0) sb.append("  ·  ");
        return sb;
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
