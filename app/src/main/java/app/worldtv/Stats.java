package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Time spent playing each channel and station, kept only on this device: a total per channel or
 * station (and per year, for the yearly recap), per-day totals for TV and for radio (about a year),
 * and how often each stream was tried and failed.
 */
final class Stats {
    static final class Entry {
        final String key, name, country;
        final boolean radio;
        long ms;
        String json;                                      // the channel itself, so Stats can play it
        final Map<Integer, Long> years = new HashMap<>(); // year → ms
        int tries, fails, failStreak;                     // plays started, gave up, gave up in a row
        long lastFail;                                    // when it last gave up (wall clock)

        Entry(String key, String name, String country, boolean radio, long ms) {
            this.key = key;
            this.name = name;
            this.country = country;
            this.radio = radio;
            this.ms = ms;
        }

        long yearMs(int year) {
            Long v = years.get(year);
            return v == null ? 0 : v;
        }
    }

    /** One minute: shorter plays don't count as having watched or listened. */
    static final long MINUTE = 60_000;
    /** A stream that failed the last time it was tried stays hidden (when that's turned on) for a week. */
    static final long HIDE_FAILED_FOR = 7L * 24 * 3600 * 1000;

    private static final int MAX_ENTRIES = 300;
    private static final int KEEP_DAYS = 400; // a full year for the recap, plus a little

    private final SharedPreferences prefs;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    /** "yyyy-MM-dd" → {TV ms, radio ms}. */
    private final Map<String, long[]> days = new HashMap<>();
    private boolean dirty;

    Stats(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONObject o = new JSONObject(prefs.getString("stats", "{}"));
            JSONArray a = o.optJSONArray("ch");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    try {
                        JSONObject e = a.getJSONObject(i);
                        String key = e.getString("k");
                        if ((key.startsWith("tv:custom:") || key.startsWith("radio:custom:")) && e.has("j")) {
                            try {
                                key = Channel.fromJson(new JSONObject(e.getString("j"))).key();
                            } catch (JSONException ignored) {
                                // Keep historical totals even when the stream snapshot is unreadable.
                            }
                        }
                        Entry en = new Entry(key, e.optString("n"), e.optString("c"),
                                e.optBoolean("r"), e.optLong("ms"));
                        en.json = e.optString("j", null);
                        JSONObject y = e.optJSONObject("y");
                        if (y != null) {
                            for (Iterator<String> it = y.keys(); it.hasNext(); ) {
                                String yr = it.next();
                                try {
                                    en.years.put(Integer.parseInt(yr), y.optLong(yr));
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                        en.tries = e.optInt("t");
                        en.fails = e.optInt("f");
                        en.failStreak = e.optInt("fs");
                        en.lastFail = e.optLong("lf");
                        entries.put(en.key, en);
                    } catch (JSONException ignored) {
                    }
                }
            }
            JSONObject d = o.optJSONObject("days");
            if (d != null) {
                for (Iterator<String> it = d.keys(); it.hasNext(); ) {
                    try {
                        String day = it.next();
                        JSONArray v = d.getJSONArray(day);
                        days.put(day, new long[]{v.optLong(0), v.optLong(1)});
                    } catch (JSONException ignored) {
                    }
                }
            }
        } catch (JSONException ignored) {
        }
    }

    private static final ThreadLocal<SimpleDateFormat> DAY_FMT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        }
    };

    static String day(Date d) {
        return DAY_FMT.get().format(d);
    }

    private static int thisYear() {
        return Calendar.getInstance().get(Calendar.YEAR);
    }

    private Entry entry(Channel c) {
        Entry e = entries.get(c.key());
        if (e == null) {
            e = new Entry(c.key(), c.name, c.country, c.radio, 0);
            entries.put(e.key, e);
        }
        if (e.json == null) {
            try {
                e.json = c.toJson().toString();
            } catch (JSONException ignored) {
            }
        }
        return e;
    }

    void add(Channel c, long ms) {
        if (c == null || ms <= 0) return;
        Entry e = entry(c);
        e.ms += ms;
        int y = thisYear();
        e.years.put(y, e.yearMs(y) + ms);
        String today = day(new Date());
        long[] t = days.get(today);
        if (t == null) days.put(today, t = new long[2]);
        t[c.radio ? 1 : 0] += ms;
        dirty = true;
    }

    /** A play was started. */
    void tried(Channel c) {
        if (c == null) return;
        entry(c).tries++;
        dirty = true;
    }

    /** The stream started playing: it's working again. */
    void worked(Channel c) {
        if (c == null) return;
        Entry e = entries.get(c.key());
        if (e != null && e.failStreak > 0) {
            e.failStreak = 0;
            dirty = true;
        }
    }

    /** Every stream for the channel failed. */
    void failed(Channel c) {
        if (c == null) return;
        Entry e = entry(c);
        e.fails++;
        e.failStreak++;
        e.lastFail = System.currentTimeMillis();
        dirty = true;
    }

    /** Failed the last time it was tried, within the last week. */
    boolean recentlyFailed(String key) {
        Entry e = entries.get(key);
        return e != null && e.failStreak > 0 && System.currentTimeMillis() - e.lastFail < HIDE_FAILED_FOR;
    }

    /** The channel or station as it was last played, or null for entries recorded before this was kept. */
    Channel channel(Entry e) {
        if (e.json == null) return null;
        try {
            return Channel.fromJson(new JSONObject(e.json));
        } catch (JSONException ex) {
            return null;
        }
    }

    long msFor(String key) {
        Entry e = entries.get(key);
        return e == null ? 0 : e.ms;
    }

    boolean isEmpty() {
        for (Entry e : entries.values()) if (e.ms > 0) return false;
        return true;
    }

    long total(boolean radio) {
        long sum = 0;
        for (Entry e : entries.values()) if (e.radio == radio) sum += e.ms;
        return sum;
    }

    private long[] dayTotals(Calendar cal) {
        long[] t = days.get(day(cal.getTime()));
        return t == null ? new long[2] : t;
    }

    /** Time over the last {@code n} days, today included. */
    long lastDays(int n, boolean radio) {
        Calendar cal = Calendar.getInstance();
        long sum = 0;
        for (int i = 0; i < n; i++) {
            sum += dayTotals(cal)[radio ? 1 : 0];
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return sum;
    }

    /** {TV, radio} for each of the last {@code n} days, oldest first, ending today. */
    List<long[]> dailySeries(int n) {
        List<long[]> out = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -(n - 1));
        for (int i = 0; i < n; i++) {
            long[] t = dayTotals(cal);
            out.add(new long[]{t[0], t[1]});
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    private boolean active(Calendar cal) {
        long[] t = dayTotals(cal);
        return t[0] + t[1] >= MINUTE;
    }

    /** Days in a row with at least a minute, ending today (or yesterday, if today hasn't started yet). */
    int currentStreak() {
        Calendar cal = Calendar.getInstance();
        if (!active(cal)) cal.add(Calendar.DAY_OF_YEAR, -1);
        int n = 0;
        while (n < KEEP_DAYS && active(cal)) {
            n++;
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return n;
    }

    /** Longest run of active days kept, or within one year when {@code year} > 0. */
    int longestStreak(int year) {
        TreeSet<String> active = new TreeSet<>();
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            if (d.getValue()[0] + d.getValue()[1] < MINUTE) continue;
            if (year > 0 && !d.getKey().startsWith(year + "-")) continue;
            active.add(d.getKey());
        }
        int best = 0, run = 0;
        String prev = null;
        Calendar cal = Calendar.getInstance();
        for (String d : active) {
            boolean follows = false;
            if (prev != null) {
                try {
                    Date parsed = DAY_FMT.get().parse(prev);
                    if (parsed != null) {
                        cal.setTime(parsed);
                        cal.add(Calendar.DAY_OF_YEAR, 1);
                        follows = day(cal.getTime()).equals(d);
                    }
                } catch (java.text.ParseException ignored) {
                }
            }
            run = follows ? run + 1 : 1;
            best = Math.max(best, run);
            prev = d;
        }
        return best;
    }

    /** Average time on active days over the last {@code n} days. */
    long averagePerActiveDay(int n) {
        Calendar cal = Calendar.getInstance();
        long sum = 0;
        int active = 0;
        for (int i = 0; i < n; i++) {
            long[] t = dayTotals(cal);
            if (t[0] + t[1] >= MINUTE) {
                sum += t[0] + t[1];
                active++;
            }
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return active == 0 ? 0 : sum / active;
    }

    int count(boolean radio) {
        int n = 0;
        for (Entry e : entries.values()) if (e.radio == radio && e.ms >= MINUTE) n++;
        return n;
    }

    List<Entry> top(boolean radio, int n) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) if (e.radio == radio && e.ms >= MINUTE) out.add(e);
        Collections.sort(out, (a, b) -> Long.compare(b.ms, a.ms));
        return out.size() > n ? out.subList(0, n) : out;
    }

    List<Entry> topForYear(boolean radio, int year, int n) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) if (e.radio == radio && e.yearMs(year) >= MINUTE) out.add(e);
        Collections.sort(out, (a, b) -> Long.compare(b.yearMs(year), a.yearMs(year)));
        return out.size() > n ? out.subList(0, n) : out;
    }

    /** Country code → time, TV and radio together, largest first. */
    List<Map.Entry<String, Long>> topCountries(int n) {
        return countriesBy(0, n);
    }

    /** Country codes with at least a minute, largest first; {@code year} > 0 counts only that year. */
    List<Map.Entry<String, Long>> countriesBy(int year, int n) {
        Map<String, Long> m = new HashMap<>();
        for (Entry e : entries.values()) {
            if (e.country == null || e.country.length() != 2) continue;
            long v = year > 0 ? e.yearMs(year) : e.ms;
            Long sum = m.get(e.country);
            m.put(e.country, (sum == null ? 0 : sum) + v);
        }
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        for (Map.Entry<String, Long> x : m.entrySet()) if (x.getValue() >= MINUTE) out.add(x);
        Collections.sort(out, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        return n > 0 && out.size() > n ? out.subList(0, n) : out;
    }

    /** Streams that failed at least once, most failures first. */
    List<Entry> failing(int n) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) if (e.fails > 0) out.add(e);
        Collections.sort(out, (a, b) -> a.fails != b.fails ? Integer.compare(b.fails, a.fails)
                : Long.compare(b.lastFail, a.lastFail));
        return out.size() > n ? out.subList(0, n) : out;
    }

    // ---- the year ----

    long yearTotal(int year, boolean radio) {
        long sum = 0;
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            if (d.getKey().startsWith(year + "-")) sum += d.getValue()[radio ? 1 : 0];
        }
        return sum;
    }

    int activeDays(int year) {
        int n = 0;
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            if (d.getKey().startsWith(year + "-") && d.getValue()[0] + d.getValue()[1] >= MINUTE) n++;
        }
        return n;
    }

    /** {TV, radio} for each month of the year. */
    List<long[]> monthlySeries(int year) {
        List<long[]> out = new ArrayList<>();
        for (int m = 0; m < 12; m++) out.add(new long[2]);
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            String k = d.getKey();
            if (!k.startsWith(year + "-")) continue;
            try {
                int m = Integer.parseInt(k.substring(5, 7)) - 1;
                out.get(m)[0] += d.getValue()[0];
                out.get(m)[1] += d.getValue()[1];
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }

    /** The busiest day of the year as "yyyy-MM-dd", or null. */
    String busiestDay(int year) {
        String best = null;
        long bestMs = 0;
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            long t = d.getValue()[0] + d.getValue()[1];
            if (d.getKey().startsWith(year + "-") && t > bestMs) {
                best = d.getKey();
                bestMs = t;
            }
        }
        return best;
    }

    long dayTotal(String day) {
        long[] t = days.get(day);
        return t == null ? 0 : t[0] + t[1];
    }

    private static long keepScore(Entry e) {
        return e.ms + (e.failStreak > 0 ? 1 : 0);
    }

    void clear() {
        entries.clear();
        days.clear();
        dirty = true;
        save();
    }

    private boolean restoring;

    synchronized boolean beginRestore() {
        if (restoring) return false;
        restoring = true;
        return true;
    }

    synchronized void resumeSaving() { restoring = false; }

    synchronized void save() {
        if (restoring || !dirty) return;
        dirty = false;
        // Keep the busiest channels and about a year of days so the stored data stays small.
        // (A recent failure is kept ahead of channels that were only flicked past, so hiding failed streams works.)
        List<Entry> all = new ArrayList<>(entries.values());
        Collections.sort(all, (a, b) -> Long.compare(keepScore(b), keepScore(a)));
        if (all.size() > MAX_ENTRIES) {
            for (Entry e : all.subList(MAX_ENTRIES, all.size())) entries.remove(e.key);
        }
        Calendar cutoff = Calendar.getInstance();
        cutoff.add(Calendar.DAY_OF_YEAR, -KEEP_DAYS);
        String oldest = day(cutoff.getTime());
        days.keySet().removeIf(d -> d.compareTo(oldest) < 0);
        int y = thisYear();
        try {
            JSONObject o = new JSONObject();
            JSONArray a = new JSONArray();
            for (Entry e : entries.values()) {
                JSONObject j = new JSONObject().put("k", e.key).put("n", e.name).put("c", e.country)
                        .put("r", e.radio).put("ms", e.ms);
                if (e.json != null) j.put("j", e.json);
                JSONObject yrs = new JSONObject();
                for (Map.Entry<Integer, Long> x : e.years.entrySet()) {
                    if (x.getKey() >= y - 1) yrs.put(String.valueOf(x.getKey()), x.getValue()); // this year and last
                }
                if (yrs.length() > 0) j.put("y", yrs);
                if (e.tries > 0) j.put("t", e.tries);
                if (e.fails > 0) j.put("f", e.fails).put("fs", e.failStreak).put("lf", e.lastFail);
                a.put(j);
            }
            o.put("ch", a);
            JSONObject d = new JSONObject();
            for (Map.Entry<String, long[]> x : days.entrySet()) {
                d.put(x.getKey(), new JSONArray().put(x.getValue()[0]).put(x.getValue()[1]));
            }
            o.put("days", d);
            prefs.edit().putString("stats", o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }
}
