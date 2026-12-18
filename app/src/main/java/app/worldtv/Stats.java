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
    /** One of a channel's streams. */
    static final class Stream {
        String name;
        long ms;
        int works, fails;   // how often it played and how often it didn't, while other streams did
        boolean failing;    // it didn't play the last time
        long lastFail;
        final Map<Integer, Long> years = new HashMap<>(); // year → ms
    }

    /** Time on a channel, or on one of its streams when it has several. */
    static final class Play {
        final Entry entry;
        final Stream stream; // null when it isn't known which (or there is only one)
        final String url;    // the stream's address, or null
        final long ms;

        Play(Entry entry, String url, Stream stream, long ms) {
            this.entry = entry;
            this.url = url;
            this.stream = stream;
            this.ms = ms;
        }
    }

    /** A channel that didn't play, or one stream of a channel whose other streams do. */
    static final class Failing {
        final Entry entry;
        final Stream stream; // null for the whole channel
        final String url;    // the stream's address, or null
        final int fails, tries;
        final long last;

        Failing(Entry e, String url, Stream s) {
            this.url = url;
            entry = e;
            stream = s;
            fails = s == null ? e.fails : s.fails;
            tries = s == null ? Math.max(e.tries, e.fails) : s.fails + s.works;
            last = s == null ? e.lastFail : s.lastFail;
        }
    }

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

        /** For channels with several streams: address → time. */
        final Map<String, Stream> streams = new HashMap<>();

        long yearMs(int year) {
            Long v = years.get(year);
            return v == null ? 0 : v;
        }
    }

    /** One minute: shorter plays don't count as having watched or listened. */
    static final long MINUTE = 60_000;
    static final long DAY = 24L * 3600 * 1000;
    /** How long a stream that failed is skipped by default (Settings, Skip failed streams for). */
    static final int DEFAULT_SKIP_DAYS = 7;
    /**
     * A stream that failed the last time it was tried is skipped (and hidden, when that's turned on) for this
     * long; {@link Long#MAX_VALUE} until it is restored.
     */
    private volatile long skipFailedFor = DEFAULT_SKIP_DAYS * DAY;

    private static final int MAX_ENTRIES = 300;
    private static final int MAX_STREAMS = 10; // kept per channel, besides as many that failed
    private static final int KEEP_DAYS = 400; // a full year for the recap, plus a little

    private final SharedPreferences prefs;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    /** "yyyy-MM-dd" → {TV ms, radio ms, TV bytes, radio bytes}. */
    private final Map<String, long[]> days = new HashMap<>();
    // Independent of the bounded channel and day histories. TV first, radio second.
    private final long[] lifetime = new long[2];
    private final long[] lifetimeBytes = new long[2];
    private boolean dirty;
    /** Changes to what counts as failing since WorldTV started; see {@link #hiddenChanges}. */
    private final java.util.concurrent.atomic.AtomicInteger hiddenChanges = new java.util.concurrent.atomic.AtomicInteger();

    Stats(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONObject o = new JSONObject(prefs.getString("stats", "{}"));
            JSONArray totals = o.optJSONArray("lifetime");
            JSONArray byteTotals = o.optJSONArray("lifetimeBytes");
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
                        readYears(e.optJSONObject("y"), en.years);
                        JSONArray streams = e.optJSONArray("s");
                        for (int k = 0; streams != null && k < streams.length(); k++) {
                            JSONObject x = streams.getJSONObject(k);
                            Stream st = new Stream();
                            st.name = x.optString("n");
                            st.ms = x.optLong("ms");
                            readYears(x.optJSONObject("y"), st.years);
                            if (st.years.isEmpty() && st.ms > 0) st.years.put(thisYear(), st.ms);
                            st.works = x.optInt("o");
                            st.fails = x.optInt("f");
                            st.failing = x.optBoolean("x");
                            st.lastFail = x.optLong("lf");
                            en.streams.put(x.getString("u"), st);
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
                        days.put(day, new long[]{v.optLong(0), v.optLong(1), v.optLong(2), v.optLong(3)});
                    } catch (JSONException ignored) {
                    }
                }
            }
            // Older saves may have dropped channels or days. The two histories overlap,
            // so use the larger surviving total for each mode, never their sum.
            for (Entry e : entries.values()) lifetime[e.radio ? 1 : 0] += e.ms;
            for (int i = 0; i < lifetime.length; i++) {
                long recent = 0, recentBytes = 0;
                for (long[] times : days.values()) {
                    recent += times[i];
                    recentBytes += times[2 + i];
                }
                lifetime[i] = Math.max(lifetime[i], Math.max(recent, totals == null ? 0 : totals.optLong(i)));
                lifetimeBytes[i] = Math.max(recentBytes, byteTotals == null ? 0 : byteTotals.optLong(i));
            }
        } catch (JSONException ignored) {
        }
    }

    private static void readYears(JSONObject y, Map<Integer, Long> into) {
        if (y == null) return;
        for (Iterator<String> it = y.keys(); it.hasNext(); ) {
            String yr = it.next();
            try {
                into.put(Integer.parseInt(yr), y.optLong(yr));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** This year and last. */
    private static void writeYears(Map<Integer, Long> years, JSONObject into) throws JSONException {
        JSONObject yrs = new JSONObject();
        for (Map.Entry<Integer, Long> x : years.entrySet()) {
            if (x.getKey() >= thisYear() - 1) yrs.put(String.valueOf(x.getKey()), x.getValue());
        }
        if (yrs.length() > 0) into.put("y", yrs);
    }

    private static final ThreadLocal<SimpleDateFormat> DAY_FMT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        }
    };

    private static SimpleDateFormat dayFormat() {
        SimpleDateFormat format = DAY_FMT.get();
        format.setTimeZone(java.util.TimeZone.getDefault());
        return format;
    }

    static String day(Date d) {
        return dayFormat().format(d);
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

    /** @param stream the address of the stream played and how it's shown, or null when the channel has only one */
    void add(Channel c, String stream, String streamName, long ms) {
        add(c, stream, streamName, ms, true);
    }

    /** @param total whether it also counts as time tuned in (in multi-view only one pane's time does) */
    void add(Channel c, String stream, String streamName, long ms, boolean total) {
        if (c == null || ms <= 0) return;
        Entry e = entry(c);
        e.ms += ms;
        if (total) lifetime[c.radio ? 1 : 0] += ms;
        int y = thisYear();
        if (stream != null) {
            Stream s = e.streams.get(stream);
            if (s == null) e.streams.put(stream, s = new Stream());
            s.name = streamName;
            s.ms += ms;
            s.years.merge(y, ms, Long::sum);
        }
        e.years.put(y, e.yearMs(y) + ms);
        if (total) {
            String today = day(new Date());
            long[] t = days.get(today);
            if (t == null) days.put(today, t = new long[4]);
            t[c.radio ? 1 : 0] += ms;
        }
        dirty = true;
    }

    /** Adds real network bytes streamed for TV or radio playback. */
    synchronized void addBytes(boolean radio, long bytes) {
        if (bytes <= 0) return;
        int idx = radio ? 1 : 0;
        lifetimeBytes[idx] += bytes;
        String today = day(new Date());
        long[] t = days.get(today);
        if (t == null) days.put(today, t = new long[4]);
        t[2 + idx] += bytes;
        dirty = true;
    }

    /** A play was started. */
    void tried(Channel c) {
        if (c == null) return;
        Entry e = entry(c);
        e.tries++;
        try { // kept as it is now: its streams' addresses change over time
            e.json = c.toJson().toString();
        } catch (JSONException ignored) {
        }
        dirty = true;
    }

    /** The stream started playing: it's working again, and so is the channel. */
    void worked(Channel c, int stream) {
        Entry e = c == null ? null : entries.get(c.key());
        if (e == null) return;
        if (e.failStreak > 0) {
            e.failStreak = 0;
            dirty = true;
            hiddenChanges.incrementAndGet();
        }
        Stream s = stream < 0 || stream >= c.sources.size() ? null : e.streams.get(c.sources.get(stream).url);
        if (s == null) return;
        s.works++;
        if (s.failing) hiddenChanges.incrementAndGet();
        s.failing = false;
        dirty = true;
    }

    /** Only this stream failed so far; nothing is noted for a channel without others. */
    void streamFailed(Channel c, int stream, String name) {
        if (c == null || c.sources.size() < 2 || stream < 0 || stream >= c.sources.size()) return;
        Entry e = entry(c);
        String url = c.sources.get(stream).url;
        Stream s = e.streams.get(url);
        if (s == null) e.streams.put(url, s = new Stream());
        s.name = name;
        s.fails++;
        s.failing = true;
        s.lastFail = System.currentTimeMillis();
        dirty = true;
        hiddenChanges.incrementAndGet();
    }

    /** Every stream for the channel failed: that counts for the channel, not for each stream. */
    void failed(Channel c) {
        if (c == null) return;
        Entry e = entry(c);
        for (Channel.Source source : c.sources) {
            Stream s = e.streams.get(source.url);
            if (s == null || !s.failing) continue;
            s.fails = Math.max(0, s.fails - 1); // the mark stays, for when another one works again
        }
        e.fails++;
        e.failStreak++;
        e.lastFail = System.currentTimeMillis();
        dirty = true;
        hiddenChanges.incrementAndGet();
    }

    /**
     * Changes whenever something is noted as failing or as working again (it only ever grows), so a list worked
     * out from what is failing need not be worked out again while it stays the same.
     */
    int hiddenChanges() {
        return hiddenChanges.get();
    }

    /**
     * @param days how long what failed is skipped; 0 for until it is restored
     * @return whether that changed
     */
    boolean skipFailedFor(int days) {
        long ms = days <= 0 ? Long.MAX_VALUE : days * DAY;
        if (ms == skipFailedFor) return false;
        skipFailedFor = ms;
        hiddenChanges.incrementAndGet(); // what counts as failing changed
        return true;
    }

    /** The stream failed the last time it was tried, within the time it is skipped for. */
    boolean streamFailing(Channel c, int stream) {
        Entry e = entries.get(c.key());
        Stream s = e == null ? null : e.streams.get(c.sources.get(stream).url);
        return s != null && s.failing && System.currentTimeMillis() - s.lastFail < skipFailedFor;
    }

    /**
     * The stream failed while its channel has others, so it counts by itself (the Guide shows the channel with
     * another one). A channel's only stream failing is the channel failing: recentlyFailed().
     */
    boolean oneOfSeveralFailing(Channel c, int stream) {
        return c.sources.size() > 1 && streamFailing(c, stream);
    }

    /**
     * Didn't play the last time, within the time it is skipped for: every stream in one go, or one by one over several
     * visits (nobody waits for a long list of broken streams to be tried to the end).
     */
    boolean recentlyFailed(Channel c) {
        Entry e = entries.get(c.key());
        if (e == null) return false;
        if (e.failStreak > 0 && System.currentTimeMillis() - e.lastFail < skipFailedFor) return true;
        if (c.sources.size() < 2 || e.streams.size() < c.sources.size()) return false;
        for (int i = 0; i < c.sources.size(); i++) if (!streamFailing(c, i)) return false;
        return true;
    }

    /** Whether anything counts as not working now. */
    boolean hasFailing() {
        long since = System.currentTimeMillis() - skipFailedFor; // no overflow: the clock is past 0
        for (Entry e : entries.values()) {
            if (e.failStreak > 0 && e.lastFail > since) return true;
            for (Stream s : e.streams.values()) if (s.failing && s.lastFail > since) return true;
        }
        return false;
    }

    /** Everything counts as working again until it fails the next time; the totals stay. */
    void forgetFailing() {
        boolean any = false;
        for (Entry e : entries.values()) {
            any |= markedFailing(e);
            e.failStreak = 0;
            for (Stream s : e.streams.values()) s.failing = false;
        }
        if (any) hiddenChanges.incrementAndGet();
        dirty = true;
        save();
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

    long total(boolean radio) {
        return lifetime[radio ? 1 : 0];
    }

    long totalBytes(boolean radio) {
        return lifetimeBytes[radio ? 1 : 0];
    }

    long totalBytes() {
        return lifetimeBytes[0] + lifetimeBytes[1];
    }

    private long[] dayTotals(Calendar cal) {
        long[] t = days.get(day(cal.getTime()));
        return t == null ? new long[4] : t;
    }

    /** What the given slots of each day add up to over the last {@code n} days, today included. */
    private synchronized long recent(int n, int... slots) {
        Calendar cal = Calendar.getInstance();
        long sum = 0;
        for (int i = 0; i < n; i++) {
            long[] t = dayTotals(cal);
            for (int slot : slots) sum += t[slot];
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return sum;
    }

    /** What the given slots add up to over the days whose "yyyy-MM-dd" starts with {@code prefix} (a year or a month). */
    private synchronized long within(String prefix, int... slots) {
        long sum = 0;
        for (Map.Entry<String, long[]> d : days.entrySet()) {
            if (d.getKey().startsWith(prefix)) for (int slot : slots) sum += d.getValue()[slot];
        }
        return sum;
    }

    private static final int TV_MS = 0, RADIO_MS = 1, TV_BYTES = 2, RADIO_BYTES = 3;

    /** Time over the last {@code n} days, today included. */
    long lastDays(int n, boolean radio) {
        return recent(n, radio ? RADIO_MS : TV_MS);
    }

    /** Streamed bytes over the last {@code n} days, today included. */
    long lastDaysBytes(int n, boolean radio) {
        return recent(n, radio ? RADIO_BYTES : TV_BYTES);
    }

    long lastDaysBytes(int n) {
        return recent(n, TV_BYTES, RADIO_BYTES);
    }

    /** Streamed bytes in the given calendar month (1 = January). */
    long monthBytes(int year, int month) {
        return within(String.format(Locale.ROOT, "%04d-%02d-", year, month), TV_BYTES, RADIO_BYTES);
    }

    /** Streamed bytes this calendar month. */
    long thisMonthBytes() {
        Calendar now = Calendar.getInstance();
        return monthBytes(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1);
    }

    long yearBytes(int year, boolean radio) {
        return within(year + "-", radio ? RADIO_BYTES : TV_BYTES);
    }

    long yearBytes(int year) {
        return within(year + "-", TV_BYTES, RADIO_BYTES);
    }

    /** The steps a chart's time scale can go up by, in minutes: round amounts of time. */
    private static final int[] CHART_STEPS = {1, 2, 5, 10, 15, 20, 30, 60, 120, 180, 240, 300, 360, 600, 720, 1200, 1500,
            3000, 6000, 12000, 15000, 30000, 60000};

    /**
     * How far apart a chart's time scale marks are, in ms: a round amount of time, as few marks as the tallest bar
     * needs, at most {@value #CHART_MARKS}. The app's and the website's Stats charts both use it.
     *
     * @param series pairs of times (TV, radio), each bar the two together
     */
    static long chartStep(List<long[]> series) {
        long tallest = 0;
        for (long[] v : series) tallest = Math.max(tallest, v[0] + v[1]);
        for (int minutes : CHART_STEPS) {
            long step = minutes * 60_000L;
            if (tallest <= step * CHART_MARKS) return step;
        }
        long step = CHART_STEPS[CHART_STEPS.length - 1] * 60_000L;
        while (tallest > step * CHART_MARKS) step *= 10;
        return step;
    }

    /** The most marks a chart's time scale has, above 0. */
    static final int CHART_MARKS = 4;

    /** Formats a byte count cleanly using decimal units (KB / MB / GB), matching StreamHealth's Mbps/kbps units. */
    static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 MB";
        if (bytes < 1_000_000L) return Math.max(1, Math.round(bytes / 1_000.0)) + " KB";
        if (bytes < 100_000_000L) return String.format(Locale.ROOT, "%.1f MB", bytes / 1_000_000.0);
        if (bytes < 1_000_000_000L) return Math.round(bytes / 1_000_000.0) + " MB";
        return String.format(Locale.ROOT, "%.2f GB", bytes / 1_000_000_000.0);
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
                    Date parsed = dayFormat().parse(prev);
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

    /**
     * What was played longest, in one year or (with 0) ever. Streams can show different things, so each one counts by
     * itself; time from before streams were told apart is listed for the channel.
     */
    List<Play> plays(boolean radio, int year, int n) {
        return plays(e -> e.radio == radio, year, n);
    }

    /** Every channel's and station's streams played in a country (ISO code, GB for UK), longest first. */
    List<Play> playsIn(String country, int year, Boolean radio) {
        return plays(e -> (radio == null || e.radio == radio) && country.equals(countryCode(e)), year, Integer.MAX_VALUE);
    }

    private static String countryCode(Entry e) {
        if (e.country == null || e.country.length() != 2 || e.country.equals(TvRepository.UNSORTED)) return null;
        String code = e.country.toUpperCase(Locale.ROOT);
        return code.equals("UK") ? "GB" : code;
    }

    private List<Play> plays(java.util.function.Predicate<Entry> which, int year, int n) {
        List<Play> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (!which.test(e)) continue;
            long rest = year > 0 ? e.yearMs(year) : e.ms;
            for (Map.Entry<String, Stream> x : e.streams.entrySet()) {
                Stream s = x.getValue();
                Long inYear = year > 0 ? s.years.get(year) : Long.valueOf(s.ms);
                long ms = inYear == null ? 0 : inYear;
                rest -= ms;
                if (ms >= MINUTE) out.add(new Play(e, x.getKey(), s, ms));
            }
            if (rest >= MINUTE) out.add(new Play(e, null, null, rest));
        }
        Collections.sort(out, (a, b) -> Long.compare(b.ms, a.ms));
        return out.size() > n ? out.subList(0, n) : out;
    }

    /** Country code → time, TV and radio together, largest first. */
    List<Map.Entry<String, Long>> topCountries(int n) {
        return countriesBy(0, n);
    }

    /** Country codes with at least a minute, largest first; {@code year} > 0 counts only that year. */
    List<Map.Entry<String, Long>> countriesBy(int year, int n) {
        return countriesBy(year, n, null);
    }

    /** @param radio only radio (true) or only TV (false); null for both together */
    List<Map.Entry<String, Long>> countriesBy(int year, int n, Boolean radio) {
        Map<String, Long> m = new HashMap<>();
        for (Entry e : entries.values()) {
            if (radio != null && e.radio != radio) continue;
            String code = countryCode(e);
            if (code == null) continue;
            m.merge(code, year > 0 ? e.yearMs(year) : e.ms, Long::sum);
        }
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        for (Map.Entry<String, Long> x : m.entrySet()) if (x.getValue() >= MINUTE) out.add(x);
        Collections.sort(out, (a, b) -> {
            int byTime = Long.compare(b.getValue(), a.getValue());
            return byTime != 0 ? byTime : a.getKey().compareTo(b.getKey());
        });
        return n > 0 && out.size() > n ? out.subList(0, n) : out;
    }

    /** What failed at least once, most failures first. */
    List<Failing> failing(int n) {
        List<Failing> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (e.fails > 0) out.add(new Failing(e, null, null));
            for (Map.Entry<String, Stream> s : e.streams.entrySet()) {
                if (s.getValue().fails > 0) out.add(new Failing(e, s.getKey(), s.getValue()));
            }
        }
        Collections.sort(out, (a, b) -> a.fails != b.fails ? Integer.compare(b.fails, a.fails) : Long.compare(b.last, a.last));
        return out.size() > n ? out.subList(0, n) : out;
    }

    /** A chart for the website: its bars, and its time scale's step as in the app's (see {@link #chartStep}). */
    private static JSONObject chart(List<long[]> series) throws JSONException {
        return new JSONObject().put("bars", new JSONArray(series)).put("step", chartStep(series));
    }

    /** Companion data is requested only when Stats is opened. Never serialize channel snapshots or keys. */
    synchronized JSONObject summary(int year) throws JSONException { // the website asks on its own thread
        JSONObject result = new JSONObject().put("year", year).put("streak", currentStreak())
                .put("best", longestStreak(0)).put("average", averagePerActiveDay(30))
                .put("days", chart(dailySeries(14))).put("months", chart(monthlySeries(year)))
                .put("active", activeDays(year)).put("yearBest", longestStreak(year));
        String busiest = busiestDay(year);
        if (busiest != null) result.put("busiest", busiest).put("peak", dayTotal(busiest));
        for (boolean radio : new boolean[]{false, true}) {
            result.put(radio ? "radio" : "tv", new JSONObject().put("total", total(radio))
                    .put("week", lastDays(7, radio)).put("count", count(radio)).put("year", yearTotal(year, radio))
                    .put("top", topRows(radio, 0)).put("yearTop", topRows(radio, year)));
        }
        JSONArray countries = new JSONArray(), failures = new JSONArray();
        for (Map.Entry<String, Long> e : countriesBy(0, 0)) {
            countries.put(new JSONArray().put(e.getKey()).put(e.getValue()));
        }
        for (Failing f : failing(5)) {
            failures.put(new JSONArray().put(displayName(f.entry, f.stream)).put(f.fails).put(f.tries));
        }
        // Written out here, as the app shows them, so the website needs no copy of formatBytes.
        long tvBytes = totalBytes(false), radioBytes = totalBytes(true);
        JSONObject data = new JSONObject()
                .put("today", formatBytes(lastDaysBytes(1)))
                .put("week", formatBytes(lastDaysBytes(7)))
                .put("month", formatBytes(thisMonthBytes()))
                .put("total", formatBytes(totalBytes()))
                .put("year", formatBytes(yearBytes(year)))
                .put("split", tvBytes > 0 && radioBytes > 0 ? formatBytes(tvBytes) + " · " + formatBytes(radioBytes) : "");
        return result.put("countries", countries).put("failures", failures).put("data", data);
    }

    private JSONArray topRows(boolean radio, int year) {
        JSONArray rows = new JSONArray();
        for (Play p : plays(radio, year, 5)) rows.put(new JSONArray().put(displayName(p.entry, p.stream)).put(p.ms));
        return rows;
    }

    private static String displayName(Entry e, Stream s) {
        if (s == null || s.name == null || s.name.isEmpty()) return e.name;
        // A stream's name can be the channel's, also with its quality behind it: said once.
        boolean named = s.name.startsWith(e.name) && (s.name.length() == e.name.length() || s.name.startsWith(Channel.KINDS, e.name.length())
                || s.name.startsWith(Channel.KINDS_TIGHT, e.name.length()));
        return named ? s.name : e.name + Channel.KINDS_TIGHT + s.name;
    }

    // ---- the year ----

    long yearTotal(int year, boolean radio) {
        return within(year + "-", radio ? RADIO_MS : TV_MS);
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
        return e.ms + (markedFailing(e) ? 1 : 0);
    }

    /** Marked as failing, the channel or any of its streams (however long ago). */
    private static boolean markedFailing(Entry e) {
        if (e.failStreak > 0) return true;
        for (Stream s : e.streams.values()) if (s.failing) return true;
        return false;
    }

    void clear() {
        synchronized (this) {
            hiddenChanges.incrementAndGet();
            entries.clear();
            days.clear();
            lifetime[0] = lifetime[1] = 0;
            lifetimeBytes[0] = lifetimeBytes[1] = 0;
            dirty = true;
        }
        save(); // outside the lock: write() takes "writing" before this, so holding this here could deadlock
    }

    private boolean restoring;

    boolean beginRestore() {
        synchronized (writing) { // a save that is being written finishes first; one still waiting is dropped
            synchronized (this) {
                if (restoring) return false;
                restoring = true;
                if (unwritten != null) dirty = true; // written after all if the restore fails
                unwritten = null;
                return true;
            }
        }
    }

    synchronized void resumeSaving() { restoring = false; }

    private final Object writing = new Object();
    /** What the latest save holds, until it is written. */
    private JSONObject unwritten;

    private static final class Writer {
        static final java.util.concurrent.ExecutorService THREAD = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "wtv-stats");
            t.setDaemon(true);
            return t;
        });
    }

    /** The thread that {@link #saveSoon} writes on. */
    static java.util.concurrent.ExecutorService writer() {
        return Writer.THREAD;
    }

    /** Saved when this returns: for leaving WorldTV, and before a backup or a sync reads what is stored. */
    void save() {
        stage();
        write();
    }

    /**
     * Saves without holding up the caller: turning everything into text takes a moment on a slow TV, too long for
     * the thread that draws the screen while something plays.
     */
    void saveSoon() {
        if (stage()) writer().execute(this::write);
    }

    /** Writes the latest save that isn't written yet; an older one never replaces a newer one. */
    private void write() {
        synchronized (writing) {
            JSONObject o;
            synchronized (this) {
                o = unwritten;
                unwritten = null;
            }
            if (o != null) prefs.edit().putString("stats", o.toString()).apply();
        }
    }

    /** Notes everything as it is now; returns whether there is something new to write. */
    private synchronized boolean stage() {
        if (restoring || !dirty) return false;
        dirty = false;
        // Keep the busiest channels and about a year of days so the stored data stays small.
        // (A recent failure is kept ahead of channels that were only flicked past, so hiding failed streams works.)
        List<Entry> all = new ArrayList<>(entries.values());
        Collections.sort(all, (a, b) -> Long.compare(keepScore(b), keepScore(a)));
        if (all.size() > MAX_ENTRIES) {
            for (Entry e : all.subList(MAX_ENTRIES, all.size())) {
                entries.remove(e.key);
                if (markedFailing(e)) hiddenChanges.incrementAndGet(); // no longer hidden
            }
        }
        Calendar cutoff = Calendar.getInstance();
        cutoff.add(Calendar.DAY_OF_YEAR, -KEEP_DAYS);
        String oldest = day(cutoff.getTime());
        days.keySet().removeIf(d -> d.compareTo(oldest) < 0);
        try {
            JSONObject o = new JSONObject();
            JSONArray a = new JSONArray();
            for (Entry e : entries.values()) {
                JSONObject j = new JSONObject().put("k", e.key).put("n", e.name).put("c", e.country)
                        .put("r", e.radio).put("ms", e.ms);
                if (e.json != null) j.put("j", e.json);
                writeYears(e.years, j);
                if (!e.streams.isEmpty()) {
                    List<Map.Entry<String, Stream>> most = new ArrayList<>(e.streams.entrySet());
                    Collections.sort(most, (p, q) -> Long.compare(q.getValue().ms, p.getValue().ms));
                    JSONArray s = new JSONArray();
                    int kept = 0, keptFailed = 0;
                    for (Map.Entry<String, Stream> x : most) {
                        Stream v = x.getValue();
                        if (v.ms > 0 && kept < MAX_STREAMS) kept++;
                        else if ((v.fails > 0 || v.failing) && keptFailed < MAX_STREAMS) keptFailed++;
                        else continue;
                        JSONObject w = new JSONObject().put("u", x.getKey()).put("n", v.name).put("ms", v.ms);
                        writeYears(v.years, w);
                        if (v.works > 0) w.put("o", v.works);
                        if (v.fails > 0 || v.failing) w.put("f", v.fails).put("x", v.failing).put("lf", v.lastFail);
                        s.put(w);
                    }
                    j.put("s", s);
                }
                if (e.tries > 0) j.put("t", e.tries);
                if (e.fails > 0) j.put("f", e.fails).put("fs", e.failStreak).put("lf", e.lastFail);
                a.put(j);
            }
            o.put("ch", a);
            o.put("lifetime", new JSONArray().put(lifetime[0]).put(lifetime[1]));
            if (lifetimeBytes[0] > 0 || lifetimeBytes[1] > 0) {
                o.put("lifetimeBytes", new JSONArray().put(lifetimeBytes[0]).put(lifetimeBytes[1]));
            }
            JSONObject d = new JSONObject();
            for (Map.Entry<String, long[]> x : days.entrySet()) {
                long[] v = x.getValue();
                JSONArray row = new JSONArray().put(v[0]).put(v[1]);
                if (v[2] > 0 || v[3] > 0) row.put(v[2]).put(v[3]);
                d.put(x.getKey(), row);
            }
            o.put("days", d);
            unwritten = o;
            return true;
        } catch (JSONException ignored) {
            return false;
        }
    }
}
