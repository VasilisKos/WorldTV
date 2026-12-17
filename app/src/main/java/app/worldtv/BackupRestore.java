package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Shared by browser uploads and TV-to-TV restores. */
final class BackupRestore {
    private final SharedPreferences prefs;
    private final Stats stats;

    BackupRestore(SharedPreferences prefs, Stats stats) {
        this.prefs = prefs;
        this.stats = stats;
    }

    void apply(String raw) throws JSONException, IOException {
        JSONObject root = new JSONObject(raw);
        if (!"WorldTV".equals(root.optString("app"))) throw new JSONException("Not a WorldTV backup");
        Map<String, String> changes = new HashMap<>();
        if (root.has("settings")) {
            JSONObject settings = root.getJSONObject("settings");
            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith("set_")) changes.put(key, null);
            }
            for (Iterator<String> it = settings.keys(); it.hasNext(); ) {
                String key = it.next();
                if (!key.startsWith("set_")) continue;
                if (key.length() > 64 || !(settings.get(key) instanceof String)
                        || settings.getString(key).length() > 256) throw new JSONException("Invalid setting");
                changes.put(key, settings.getString(key));
            }
        }
        for (String key : new String[]{"groups", "favorites", "custom", "recents"}) {
            if (!root.has(key)) continue;
            org.json.JSONArray list = root.getJSONArray(key);
            if ("groups".equals(key)) ChannelGroups.validateBackup(list);
            else for (int i = 0; i < list.length(); i++) list.getJSONObject(i);
            changes.put(key, list.toString());
        }
        // Backups from older versions have favorites: they become a group when WorldTV reloads.
        if (root.has("groups")) changes.put("favorites", null);
        else if (root.has("favorites")) changes.put("groups", null);
        if (root.has("stats")) changes.put("stats", root.getJSONObject("stats").toString());
        else if (root.has("settings") && (root.has("groups") || root.has("favorites")) && root.has("custom") && root.has("recents")) {
            changes.put("stats", null);
        }

        if (!stats.beginRestore()) throw new IOException("Restore already in progress");
        boolean saved = false;
        try {
            Map<String, String> previous = new HashMap<>();
            for (String key : changes.keySet()) previous.put(key, prefs.getString(key, null));
            saved = edit(changes).commit();
            if (!saved) {
                // Android updates the in-memory map even when its disk write fails.
                edit(previous).apply();
                throw new IOException("Could not save backup");
            }
        } finally {
            if (!saved) stats.resumeSaving();
            // On success the recreated activity loads a fresh Stats instance.
        }
    }

    private SharedPreferences.Editor edit(Map<String, String> values) {
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (entry.getValue() == null) editor.remove(entry.getKey());
            else editor.putString(entry.getKey(), entry.getValue());
        }
        return editor;
    }
}
