package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/**
 * Recently played TV channels and radio stations, newest first. Up to {@link #MAX} of each are stored;
 * the "Recently played" setting only limits how many are shown, so lowering it and raising it again
 * loses nothing. Stored whole, like groups, so they work before the channel lists load.
 */
final class Recents {
    /** The largest choice in Settings. */
    static final int MAX = 50;

    private final SharedPreferences prefs;
    private final List<Channel> list = new ArrayList<>();

    Recents(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONArray a = new JSONArray(prefs.getString("recents", "[]"));
            for (int i = 0; i < a.length(); i++) {
                try {
                    list.add(Channel.fromJson(a.getJSONObject(i)));
                } catch (JSONException ignored) {
                }
            }
        } catch (JSONException ignored) {
        }
    }

    /** Moves the channel to the front (adding it if new) and drops the oldest past {@link #MAX}. */
    void add(Channel c) {
        String key = c.key();
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).key().equals(key)) list.remove(i);
        list.add(0, c.withStream(null));
        int tv = 0, radio = 0;
        for (int i = 0; i < list.size(); i++) {
            int n = list.get(i).radio ? ++radio : ++tv;
            if (n > MAX) list.remove(i--);
        }
        save();
    }

    /** The newest {@code limit} entries for one mode. */
    List<Channel> list(boolean radio, int limit) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : list) if (c.radio == radio && out.size() < limit) out.add(c);
        return out;
    }

    /** How many entries are currently shown, TV and radio together. */
    int count(int limit) {
        return list(false, limit).size() + list(true, limit).size();
    }

    void clear() {
        list.clear();
        save();
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Channel c : list) a.put(c.toJson());
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("recents", a.toString()).apply();
    }
}
