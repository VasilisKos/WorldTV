package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The viewer's own TV channels and radio stations ("My channels" / "My stations"), added from a stream
 * link or imported from an .m3u / .pls playlist. Stored whole on the device, like groups.
 */
final class Customs {
    private static final int MAX_IMPORT = 2000;

    private final SharedPreferences prefs;
    private final LinkedHashMap<String, Channel> map = new LinkedHashMap<>();

    Customs(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONArray a = new JSONArray(prefs.getString("custom", "[]"));
            for (int i = 0; i < a.length(); i++) {
                try {
                    Channel c = Channel.fromJson(a.getJSONObject(i));
                    map.put(c.key(), c);
                } catch (JSONException ignored) {
                }
            }
        } catch (JSONException ignored) {
        }
    }

    List<Channel> list(boolean radio) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : map.values()) if (c.radio == radio) out.add(c);
        return out;
    }

    boolean contains(Channel c) {
        return c != null && map.containsKey(c.key());
    }

    void remove(Channel c) {
        map.remove(c.key());
        save();
    }

    /** Adds (or replaces, for the same link) and saves. */
    void addAll(List<Channel> list) {
        for (Channel c : list) map.put(c.key(), c);
        save();
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Channel c : map.values()) a.put(c.toJson());
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("custom", a.toString()).apply();
    }

    static boolean isLink(String link) {
        return link.matches("(?i)https?://\\S+");
    }

    static String streamId(String url) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder id = new StringBuilder("custom:");
            for (byte b : hash) {
                id.append(Character.forDigit((b & 255) >>> 4, 16));
                id.append(Character.forDigit(b & 15, 16));
            }
            return id.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static Channel make(boolean radio, String name, String url, String logo) {
        return make(radio, name, url, logo, null);
    }

    static Channel make(boolean radio, String name, String url, String logo, String group) {
        // The link identifies the entry, so adding the same link again just renames it.
        Channel c = new Channel(radio, streamId(url), name);
        c.logo = logo;
        c.tags = group != null && !group.isEmpty() ? group : hostName(url); // shown under the name
        c.sources.add(new Channel.Source(url, null, null, null, null, false));
        return c;
    }

    private static final Pattern LOGO = Pattern.compile("tvg-logo=\"([^\"]*)\"");
    private static final Pattern GROUP = Pattern.compile("group-title=\"([^\"]*)\"");
    private static final Pattern PLS_FILE = Pattern.compile("(?i)^File(\\d+)=(.+)$");
    private static final Pattern PLS_TITLE = Pattern.compile("(?i)^Title(\\d+)=(.+)$");

    /**
     * Turns a link into entries. An .m3u playlist (IPTV lists, radio playlists) or a .pls file becomes
     * one entry per stream inside; anything else, including HLS (.m3u8) streams, is a single entry.
     * Runs network I/O, so call it off the UI thread.
     */
    static List<Channel> resolve(boolean radio, String name, String url) throws IOException {
        List<Channel> out = new ArrayList<>();
        String lower = url.toLowerCase(Locale.ROOT);
        String path = lower.split("[?#]")[0];
        boolean maybeList = path.endsWith(".m3u") || path.endsWith(".pls") || path.endsWith(".txt");
        if (maybeList) {
            String body = Http.getString(url);
            List<Channel> parsed = parsePlaylist(radio, name, url, body);
            if (!parsed.isEmpty()) return parsed;
        }
        out.add(make(radio, name.isEmpty() ? hostName(url) : name, url, null));
        return out;
    }

    /**
     * "News ; Talk" → "News / Talk". Split and trimmed by hand: a regex such as \s*;\s* takes quadratic time on a
     * long run of spaces, and the playlist comes from anywhere.
     */
    static String groups(String value) {
        String[] parts = value.trim().split(";", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) sb.append(i > 0 ? Channel.BETWEEN : "").append(parts[i].trim());
        return sb.toString();
    }

    /** Parses M3U / PLS playlist text into channels (validating http/https schemes and capping at MAX_IMPORT). */
    static List<Channel> parsePlaylist(boolean radio, String name, String sourceUrl, String body) {
        List<Channel> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        if (body.contains("#EXT-X-")) {
            // Actually an HLS stream that happens to end in .m3u: play it as one.
            out.add(make(radio, name.isEmpty() ? hostName(sourceUrl) : name, sourceUrl, null));
            return out;
        }
        String title = null, logo = null, group = null;
        java.util.Map<String, String> plsTitles = new java.util.HashMap<>();
        List<String[]> pls = new ArrayList<>();
        for (String raw : body.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF")) {
                // #EXTINF:-1 tvg-logo="…" group-title="…",Channel name — the name follows the comma
                // after the last quoted attribute.
                Matcher lm = LOGO.matcher(line);
                logo = lm.find() && !lm.group(1).isEmpty() ? lm.group(1) : null;
                Matcher gm = GROUP.matcher(line);
                group = gm.find() && !gm.group(1).isEmpty() ? groups(gm.group(1)) : null;
                int q = line.lastIndexOf('"');
                int comma = line.indexOf(',', Math.max(q, 0));
                title = comma >= 0 ? line.substring(comma + 1).trim() : null;
                continue;
            }
            Matcher f = PLS_FILE.matcher(line);
            if (f.matches()) {
                String u = f.group(2).trim();
                String lu = u.toLowerCase(Locale.ROOT);
                if (lu.startsWith("http://") || lu.startsWith("https://")) {
                    pls.add(new String[]{f.group(1), u});
                }
                continue;
            }
            Matcher t = PLS_TITLE.matcher(line);
            if (t.matches()) {
                plsTitles.put(t.group(1), t.group(2).trim());
                continue;
            }
            if (line.startsWith("#")) continue;
            String ll = line.toLowerCase(Locale.ROOT);
            if (ll.startsWith("http://") || ll.startsWith("https://")) {
                String n = title != null && !title.isEmpty() ? title : hostName(line);
                out.add(make(radio, n, line, logo, group));
                title = null;
                logo = null;
                group = null;
                if (out.size() >= MAX_IMPORT) break;
            }
        }
        for (String[] p : pls) {
            if (out.size() >= MAX_IMPORT) break;
            String n = plsTitles.get(p[0]);
            out.add(make(radio, n != null && !n.isEmpty() ? n : hostName(p[1]), p[1], null));
        }
        // A playlist holding one stream (common for radio) takes the name the viewer typed.
        if (out.size() == 1 && !name.isEmpty()) {
            Channel only = out.get(0);
            out.set(0, make(radio, name, only.sources.get(0).url, only.logo, null));
        }
        return out;
    }

    static String hostName(String url) {
        try {
            String h = new URL(url).getHost();
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return url;
        }
    }
}
