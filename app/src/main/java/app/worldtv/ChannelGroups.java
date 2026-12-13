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
 * URLs) so groups work even before the channel list loads. A channel with several streams is tied to the one that
 * was added, because streams can have different content.
 */
final class ChannelGroups {
    private static final class Entry {
        String name;
        final LinkedHashMap<String, Channel> channels = new LinkedHashMap<>();
    }

    private final SharedPreferences prefs;
    private final List<Entry> all = new ArrayList<>();
    private final Set<String> keys = new HashSet<>(); // of every channel in a group

    /** @param favoritesName what the group with the favorites of older versions is called */
    ChannelGroups(SharedPreferences prefs, String favoritesName) {
        this.prefs = prefs;
        if (prefs.contains("groups")) {
            JSONArray a = array(prefs.getString("groups", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                String name = o == null ? "" : o.optString("name").trim();
                if (name.isEmpty() || find(name) != null) continue;
                read(create(name), o.optJSONArray("channels"));
            }
        } else {
            JSONArray favorites = array(prefs.getString("favorites", "[]"));
            if (favorites.length() > 0) {
                read(create(favoritesName), favorites);
                save();
            }
        }
        index();
    }

    private static JSONArray array(String json) {
        try {
            return new JSONArray(json);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static void read(Entry e, JSONArray channels) {
        for (int i = 0; channels != null && i < channels.length(); i++) {
            try {
                JSONObject o = channels.getJSONObject(i);
                Channel c = Channel.fromJson(o).withStream(Util.optNull(o, "stream"));
                e.channels.put(c.key(), c);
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
        for (Entry e : all) keys.addAll(e.channels.keySet());
    }

    /** Whether the channel is in any group. */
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

    List<String> namesWith(String key) {
        List<String> out = new ArrayList<>();
        for (Entry e : all) if (e.channels.containsKey(key)) out.add(e.name);
        return out;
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

    /** The channel as it is in the group, or null. */
    Channel get(String name, String key) {
        Entry e = find(name);
        return e == null ? null : e.channels.get(key);
    }

    /**
     * @param stream which of the channel's streams to add, or -1 when it has only one
     * @return true if the channel is now in the group
     */
    boolean toggle(String name, Channel c, int stream) {
        Entry e = find(name);
        if (e == null) return false;
        boolean added = e.channels.remove(c.key()) == null;
        if (added) e.channels.put(c.key(), c.withStream(stream < 0 || c.sources.size() < 2 ? null : c.sources.get(stream).url));
        index();
        save();
        return added;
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
        e.channels.put(key, tied); // keeps its place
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
                for (Channel c : e.channels.values()) {
                    JSONObject o = c.toJson();
                    if (c.groupStreamUrl() != null) o.put("stream", c.groupStreamUrl());
                    channels.put(o);
                }
                a.put(new JSONObject().put("name", e.name).put("channels", channels));
            }
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("groups", a.toString()).remove("favorites").apply();
    }
}
