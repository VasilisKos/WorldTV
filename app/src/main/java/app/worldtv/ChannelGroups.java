package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Named groups of channels and stations; one can be in several. Channels are stored whole (name, logo, stream
 * URLs) so groups work even before the channel list loads. What is added is a stream: a channel with several is
 * tied to the one that was added, because streams can have different content, and several of its streams can be
 * in one group, each an entry of its own (owner, 2026-12-16).
 */
final class ChannelGroups {
    private static final class Entry {
        String name;
        /** By {@link #entryKey}: the channel, and the stream it is tied to. */
        final LinkedHashMap<String, Channel> channels = new LinkedHashMap<>();
    }

    /** An entry's key: the channel's, and the address of the stream it is tied to, if any. */
    static String entryKey(Channel c) {
        return c.groupStream() < 0 ? c.key() : c.key() + "\n" + c.groupStreamUrl();
    }

    /** The key of this stream of the channel (-1, or a channel with one stream: the channel). */
    private static String entryKey(Channel c, int stream) {
        return stream < 0 || stream >= c.sources.size() || c.sources.size() < 2 ? c.key()
                : c.key() + "\n" + c.sources.get(stream).url;
    }

    private final SharedPreferences prefs;
    private final List<Entry> all = new ArrayList<>();
    private final Set<String> keys = new HashSet<>(); // of every channel in a group

    /** @param favoritesName what the group with the favorites of older versions is called */
    ChannelGroups(SharedPreferences prefs, String favoritesName) {
        this.prefs = prefs;
        if (prefs.contains("groups")) {
            JSONArray a = Util.array(prefs.getString("groups", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                String name = o == null ? "" : o.optString("name").trim();
                if (name.isEmpty() || find(name) != null) continue;
                read(create(name), o.optJSONArray("channels"));
            }
        } else {
            JSONArray favorites = Util.array(prefs.getString("favorites", "[]"));
            if (favorites.length() > 0) {
                read(create(favoritesName), favorites);
                save();
            }
        }
        index();
    }

    // Local reads salvage what they can. A restore must reject damaged data before replacing good groups.
    static void validateBackup(JSONArray groups) throws JSONException {
        Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < groups.length(); i++) {
            JSONObject group = groups.getJSONObject(i);
            Object raw = group.get("name");
            String name = raw instanceof String ? ((String) raw).trim() : "";
            if (name.isEmpty() || !names.add(name)) throw new JSONException("Invalid group name");
            JSONArray channels = group.getJSONArray("channels");
            Set<String> entries = new HashSet<>();
            for (int j = 0; j < channels.length(); j++) {
                JSONObject item = channels.getJSONObject(j);
                requireText(item, "id");
                requireText(item, "name");
                JSONArray sources = item.getJSONArray("sources");
                // Migrated favorites can have an empty source list. Validate every stream present.
                for (int k = 0; k < sources.length(); k++) requireText(sources.getJSONObject(k), "url");
                Channel c = Channel.fromJsonWithStream(item);
                if (!entries.add(entryKey(c))) throw new JSONException("Duplicate group entry");
            }
        }
    }

    private static void requireText(JSONObject item, String key) throws JSONException {
        Object value = item.get(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty())
            throw new JSONException("Missing group channel " + key);
    }

    private static void read(Entry e, JSONArray channels) {
        for (int i = 0; channels != null && i < channels.length(); i++) {
            try {
                Channel c = Channel.fromJsonWithStream(channels.getJSONObject(i));
                e.channels.put(entryKey(c), c);
            } catch (JSONException ignored) {
            }
        }
    }

    private Entry create(String name) {
        Entry e = new Entry();
        e.name = name;
        all.add(e);
        return e;
    }

    private Entry find(String name) {
        for (Entry e : all) if (e.name.equalsIgnoreCase(name)) return e;
        return null;
    }

    private void index() {
        keys.clear();
        for (Entry e : all) for (Channel c : e.channels.values()) keys.add(c.key());
    }

    /** Whether the channel (any of its streams) is in any group. */
    boolean contains(String key) {
        return keys.contains(key);
    }

    int size() {
        return all.size();
    }

    List<String> names() {
        List<String> out = new ArrayList<>();
        for (Entry e : all) out.add(e.name);
        return out;
    }

    /** The groups with channels (or stations) in them, and the empty ones. */
    List<String> names(boolean radio) {
        List<String> out = new ArrayList<>();
        for (Entry e : all) {
            if (e.channels.isEmpty()) out.add(e.name);
            for (Channel c : e.channels.values()) {
                if (c.radio == radio) {
                    out.add(e.name);
                    break;
                }
            }
        }
        return out;
    }

    /** The groups this stream of the channel is in (stream -1: a channel with one stream). */
    List<String> namesWith(Channel c, int stream) {
        List<String> out = new ArrayList<>();
        for (Entry e : all) if (find(e, c, stream) != null) out.add(e.name);
        return out;
    }

    /** The entry of this stream, or one an older version added without saying which stream. */
    private static Channel find(Entry e, Channel c, int stream) {
        Channel tied = e.channels.get(entryKey(c, stream));
        return tied != null ? tied : e.channels.get(c.key());
    }

    List<Channel> list(String name, boolean radio) {
        Entry e = name == null ? null : find(name);
        return e == null ? new ArrayList<>() : list(e, radio);
    }

    private static List<Channel> list(Entry e, boolean radio) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : e.channels.values()) if (c.radio == radio) out.add(c);
        return out;
    }

    /** Every channel (or station) in a group, once. */
    List<Channel> everything(boolean radio) {
        LinkedHashMap<String, Channel> out = new LinkedHashMap<>();
        for (Entry e : all) for (Channel c : list(e, radio)) out.put(c.key(), c.withStream(null));
        return new ArrayList<>(out.values());
    }

    /** @return false when there is one with this name already, or the name is empty */
    boolean add(String name) {
        String n = name.trim();
        if (n.isEmpty() || find(n) != null) return false;
        create(n);
        save();
        return true;
    }

    boolean rename(String from, String to) {
        Entry e = find(from), other = find(to.trim());
        if (e == null || to.trim().isEmpty() || (other != null && other != e)) return false;
        e.name = to.trim();
        save();
        return true;
    }

    /** This stream of the channel as it is in the group, or null. */
    Channel get(String name, Channel c, int stream) {
        Entry e = find(name);
        return e == null ? null : find(e, c, stream);
    }

    /**
     * Adds this stream of the channel to the group, or takes it out; its other streams stay as they are.
     *
     * @param stream which of the channel's streams, or -1 when it has only one
     * @return true if the stream is now in the group
     */
    boolean toggle(String name, Channel c, int stream) {
        Entry e = find(name);
        if (e == null) return false;
        Channel there = find(e, c, stream);
        if (there != null) {
            e.channels.remove(entryKey(there));
        } else {
            Channel tied = c.withStream(stream < 0 || c.sources.size() < 2 ? null : c.sources.get(stream).url);
            e.channels.put(entryKey(tied), tied);
        }
        index();
        save();
        return there == null;
    }

    /**
     * Ties a channel that was added without saying which of its streams (by an older version) to one.
     *
     * @return the channel as it is in the group now, or null if it isn't there
     */
    Channel setStream(String name, String key, String url) {
        Entry e = find(name);
        Channel c = e == null ? null : e.channels.get(key);
        if (c == null) return null;
        Channel tied = c.withStream(url);
        if (tied.groupStream() < 0) return c;
        String tiedKey = entryKey(tied);
        // In its place: the map is built again with the new key where the old one was (and once, if that stream
        // was in the group by itself already).
        LinkedHashMap<String, Channel> next = new LinkedHashMap<>();
        for (java.util.Map.Entry<String, Channel> x : e.channels.entrySet()) {
            if (x.getKey().equals(key)) next.put(tiedKey, tied);
            else next.put(x.getKey(), x.getValue());
        }
        e.channels.clear();
        e.channels.putAll(next);
        save();
        return tied;
    }

    /** The same for every such channel whose stream is known from before. */
    void setStreams(java.util.function.Function<String, String> known) {
        for (Entry e : all) {
            for (Channel c : new ArrayList<>(e.channels.values())) {
                if (c.sources.size() < 2 || c.groupStream() >= 0) continue;
                String url = known.apply(c.key());
                if (!url.isEmpty()) setStream(e.name, c.key(), url);
            }
        }
    }

    void delete(String name) {
        all.remove(find(name));
        index();
        save();
    }

    void clear() {
        all.clear();
        index();
        save();
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Entry e : all) {
                JSONArray channels = new JSONArray();
                for (Channel c : e.channels.values()) channels.put(c.toJsonWithStream());
                a.put(new JSONObject().put("name", e.name).put("channels", channels));
            }
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("groups", a.toString()).remove("favorites").apply();
    }
}
