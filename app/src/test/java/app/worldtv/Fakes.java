package app.worldtv;

import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** What the unit tests share: stand-ins for Android's parts, made-up channels, files and waiting. */
final class Fakes {
    private Fakes() {
    }

    /** SharedPreferences kept in memory, for pure JVM unit tests. */
    static final class MemoryPrefs implements SharedPreferences {
        boolean failCommit;
        int writes;
        private final Map<String, Object> data = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(data); }
        @Override public String getString(String key, String defValue) {
            Object v = data.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) { return defValues; }
        @Override public int getInt(String key, int defValue) {
            Object v = data.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }
        @Override public long getLong(String key, long defValue) {
            Object v = data.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) {
            Object v = data.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = data.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }
        @Override public boolean contains(String key) { return data.containsKey(key); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> pending = new HashMap<>();
                private final Set<String> removed = new HashSet<>();
                private boolean cleared;

                @Override public Editor putString(String k, String v) { pending.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { pending.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { pending.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { pending.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { pending.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
                @Override public Editor remove(String k) { removed.add(k); pending.remove(k); return this; }
                @Override public Editor clear() { cleared = true; pending.clear(); return this; }
                @Override public boolean commit() { apply(); return !failCommit; }
                @Override public void apply() {
                    writes++;
                    if (cleared) data.clear();
                    for (String r : removed) data.remove(r);
                    data.putAll(pending);
                }
            };
        }
    }

    /** A made-up TV channel with a stream at each url (no referrer, agent, quality or label; not geo-blocked). */
    static Channel channel(String id, String name, String... urls) {
        Channel c = new Channel(false, id, name);
        for (String url : urls) c.sources.add(new Channel.Source(url, null, null, null, null, false));
        return c;
    }

    /** A new, empty folder of its own. */
    static File tempDir() throws IOException {
        return Files.createTempDirectory("worldtv-test").toFile();
    }

    /** A file's text (UTF-8). */
    static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    /**
     * Looks every 20 ms, up to ms, until it is there: for what another thread does. @return whether it got there
     * (looked at once more as time runs out)
     */
    static boolean waitUntil(BooleanSupplier there, long ms) throws InterruptedException {
        long until = System.nanoTime() + ms * 1_000_000;
        while (true) {
            if (there.getAsBoolean()) return true;
            if (System.nanoTime() - until >= 0) return false;
            Thread.sleep(20);
        }
    }
}
