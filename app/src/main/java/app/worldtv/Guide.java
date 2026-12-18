package app.worldtv;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/**
 * The program guide: what is on now and next, for the channels whose streams have a published guide.
 *
 * <p>iptv-org's guides.json says where each stream's guide is published. Only the ready-made XMLTV files are
 * used (i.mjh.nz and the files iptv-org lists as sources); the other guide sites would have to be scraped. A
 * guide file is checked in the background for the Guide and full-screen program information, read as it arrives, and only the
 * programs of the next day for the channels WorldTV knows are kept, here and on disk for a few hours.
 */
final class Guide {
    static final String INDEX_URL = "https://iptv-org.github.io/api/guides.json";
    private static final String MJH = "https://raw.githubusercontent.com/matthuisman/i.mjh.nz/master/";
    /** A guide file is downloaded again after this long. */
    static final long KEEP_MS = 6L * 60 * 60 * 1000;
    /** How far ahead programs are kept, unless Settings says otherwise. */
    static final int DEFAULT_AHEAD_HOURS = 24;
    /** A guide file that couldn't be loaded is tried again after this long. */
    private static final long RETRY_MS = 30L * 60 * 1000;
    private static final long MAX_DOWNLOAD = 40L * 1024 * 1024;
    private static final int CACHE_FORMAT = 6;
    private static final int MAX_DESCRIPTION = 512;
    /** Where some guides stop every description (tvguide.com's, through epg.kanya.io), often in the middle of a word. */
    static final int SOURCE_CUT = 199;

    /**
     * A description as it is best shown: one a guide stopped short at its limit ends on its last whole word with
     * "…", rather than in the middle of a word ("…and the winners g"); a stand-in such as "no info available" is
     * no description at all.
     */
    static String tidyDescription(String d) {
        if (d.isEmpty()) return d;
        if (d.equalsIgnoreCase("no info available") || d.equalsIgnoreCase("no description available")) return "";
        if (d.length() < SOURCE_CUT || d.length() > SOURCE_CUT + 1) return d;
        char last = d.charAt(d.length() - 1);
        if (".!?…\"'”’)]".indexOf(last) >= 0) return d; // a sentence that happens to end there
        int space = d.lastIndexOf(' ');
        String kept = space > d.length() / 2 ? d.substring(0, space) : d;
        int end = kept.length();
        while (end > 0 && ",;:-–—".indexOf(kept.charAt(end - 1)) >= 0) end--;
        return kept.substring(0, end).trim() + "…";
    }
    private static final Program[] EMPTY = new Program[0];
    static final long HALF_HOUR = 30L * 60 * 1000;

    /** One program. Times are milliseconds since 1970. */
    static final class Program {
        final long start, stop;
        final String title, description;

        Program(long start, long stop, String title) {
            this(start, stop, title, "");
        }

        Program(long start, long stop, String title, String description) {
            this.description = description;
            this.start = start;
            this.stop = stop;
            this.title = title;
        }
    }

    /** Where one stream's guide is published: the stream's feed, the guide file and the channel's id in it. */
    static final class Ref {
        final String feed, file, id;

        Ref(String feed, String file, String id) {
            this.feed = feed;
            this.file = file;
            this.id = id;
        }
    }

    /** One line of guides.json that WorldTV can use. */
    static final class Entry {
        final String channel, feed, file, id;

        Entry(String channel, String feed, String file, String id) {
            this.channel = channel;
            this.feed = feed;
            this.file = file;
            this.id = id;
        }
    }

    /** Where every stream's guide is published, and which channels each guide file has to be read for. */
    static final class Index {
        /** Channel id → where its streams' guides are, the preferred ones first. */
        final Map<String, List<Ref>> byChannel;
        /** Guide file → the ids of the channels in it that WorldTV knows, each once (an array: it stays in memory). */
        final Map<String, String[]> idsByFile;

        Index(Map<String, List<Ref>> byChannel, Map<String, String[]> idsByFile) {
            this.byChannel = byChannel;
            this.idsByFile = idsByFile;
        }
    }

    private final File dir;
    private volatile long aheadMs = DEFAULT_AHEAD_HOURS * 2 * HALF_HOUR;
    /** Null until read. */
    private volatile Index index;
    /** Guide file → channel id in it → programs, by start time. */
    private final Map<String, Map<String, Program[]>> schedules = new ConcurrentHashMap<>();
    private final Map<String, Long> loadedAt = new ConcurrentHashMap<>();
    private final Map<String, Long> failedAt = new ConcurrentHashMap<>();
    private final Set<String> pending = Collections.newSetFromMap(new ConcurrentHashMap<>());
    /** Files that finished loading (or failed) since the Guide last processed arrivals. */
    /** Each file once, in the order they arrived: while the Guide is closed nothing drains it, so it mustn't grow. */
    private final Set<String> arrivedFiles = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
    private volatile int scheduleReset;
    /** One file at a time, behind everything else: the guide never slows down playback or the lists. */
    private final ExecutorService work = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "guide");
        t.setPriority(Thread.MIN_PRIORITY);
        t.setDaemon(true);
        return t;
    });

    Guide(File dir) {
        this.dir = dir;
    }

    /** How far ahead to keep programs. What was kept for a shorter time is loaded again when it's on screen. */
    void ahead(int hours) {
        long ms = hours * 2 * HALF_HOUR;
        if (ms == aheadMs) return;
        aheadMs = ms;
        clearSchedules();
    }

    synchronized void clearSchedules() {
        schedules.clear();
        loadedAt.clear();
        arrivedFiles.clear();
        scheduleReset++;
    }

    int scheduleReset() {
        return scheduleReset;
    }

    Object indexToken() {
        return index;
    }

    /** Drains files that finished loading since the last call, deduplicated in arrival order. */
    Set<String> drainArrivedFiles() {
        synchronized (arrivedFiles) {
            Set<String> out = new java.util.LinkedHashSet<>(arrivedFiles);
            arrivedFiles.clear();
            return out;
        }
    }

    void clearArrivedFiles() {
        arrivedFiles.clear();
    }

    long aheadMs() {
        return aheadMs;
    }

    void shutdown() {
        work.shutdownNow();
    }

    boolean hasIndex() {
        return index != null;
    }

    private List<Channel> withGuides = Collections.emptyList(), withGuidesFrom;
    private Map<String, List<Channel>> channelsByFile = Collections.emptyMap();
    private List<String> guideFiles = Collections.emptyList();
    private Index withGuidesIndex;

    /**
     * The channels in {@code all} that have a guide published anywhere, in the same order. Worked out once for
     * each channel list and index, together with the reverse file index used for incremental program arrivals.
     * On the UI thread only.
     */
    List<Channel> withGuides(List<Channel> all) {
        Index i = index;
        if (all != withGuidesFrom || i != withGuidesIndex) {
            List<Channel> out = new ArrayList<>();
            Map<String, List<Channel>> byFile = new HashMap<>();
            java.util.LinkedHashSet<String> files = new java.util.LinkedHashSet<>();
            if (i != null) {
                Set<String> seen = new HashSet<>();
                for (Channel c : all) {
                    List<Ref> r = i.byChannel.get(c.id);
                    if (r == null || r.isEmpty()) continue;
                    out.add(c);
                    seen.clear();
                    for (Ref ref : r) {
                        if (seen.add(ref.file)) {
                            byFile.computeIfAbsent(ref.file, k -> new ArrayList<>()).add(c);
                            files.add(ref.file);
                        }
                    }
                }
            }
            withGuides = out;
            channelsByFile = byFile;
            guideFiles = new ArrayList<>(files);
            withGuidesFrom = all;
            withGuidesIndex = i;
        }
        return withGuides;
    }

    /** Channels in {@code all} whose guide index references {@code file}. On the UI thread only. */
    List<Channel> channelsInFile(List<Channel> all, String file) {
        withGuides(all);
        List<Channel> list = channelsByFile.get(file);
        return list != null ? list : Collections.emptyList();
    }

    /** Distinct guide files referenced by {@code all}, in encounter order. On the UI thread only. */
    List<String> filesFor(List<Channel> all) {
        withGuides(all);
        return guideFiles;
    }

    /** The Guide closed: the channel list it was worked out from need not stay. */
    void forgetChannels() {
        withGuides = Collections.emptyList();
        channelsByFile = Collections.emptyMap();
        guideFiles = Collections.emptyList();
        withGuidesFrom = null;
        arrivedFiles.clear();
    }

    /** Where a channel's streams' guides are published, the preferred ones first; empty when none is. */
    List<Ref> refs(String channelId) {
        Index i = index;
        List<Ref> r = i != null ? i.byChannel.get(channelId) : null;
        return r != null ? r : Collections.emptyList();
    }

    /**
     * Reads the index, asking for it again when it is older than the lists (downloaded only when it changed);
     * then runs done (on this thread) if the index differs from the one there when this was asked: one that was
     * fresh or unchanged changes nothing to fill. Compared with the one at the time of asking, not when the work
     * starts: a request still queued behind another that brought the first index (the info bar's, say) is then
     * told of it too.
     */
    void loadIndex(Runnable done, java.util.function.Consumer<IOException> failed) {
        Index before = index;
        work.execute(() -> {
            try {
                loadIndex(INDEX_URL);
                if (index != before) done.run();
            } catch (IOException e) {
                failed.accept(e);
            }
        });
    }

    /** @param from where iptv-org publishes the index */
    void loadIndex(String from) throws IOException {
        loadIndex(from, false);
    }

    /** @param allowHttp whether {@code from} may be plain HTTP: only a test's own server is */
    void loadIndex(String from, boolean allowHttp) throws IOException {
        File f = new File(dir, "guides.txt");
        boolean fresh = TvRepository.fresh(f);
        if (index == null && f.exists()) {
            try {
                List<Entry> entries = new ArrayList<>();
                readIndex(f, entries, null);
                if (entries.isEmpty()) throw new IOException("Empty guide index");
                index = arrange(entries);
            } catch (IOException e) {
                fresh = false;
            }
        }
        if (fresh) return;
        try {
            // Only an index that was read can stay as it is.
            List<Entry> entries = Http.getIfChanged(from, allowHttp, f, index != null,
                    in -> keepIndex(parseIndex(in), f));
            if (entries == null) entries = cameBack(f); // the same as last time
            if (entries != null) index = arrange(entries);
        } catch (IOException e) {
            if (index == null) throw e; // an older index will do
            Diagnostics.log("The guide index couldn't be refreshed: " + e);
        }
    }

    /**
     * The programs of a stream's guide, or null while they are still to be loaded: then they are loaded in the
     * background and loaded runs afterwards (on the guide's thread).
     */
    Program[] programs(Ref r, Runnable loaded) {
        Map<String, Program[]> s = schedules.get(r.file);
        Long at = loadedAt.get(r.file);
        long now = System.currentTimeMillis();
        boolean stale = at == null || now - at > KEEP_MS;
        if (stale) request(r.file, loaded);
        if (s != null) {
            Program[] p = s.get(r.id);
            return p != null ? p : EMPTY;
        }
        return failed(r.file) ? EMPTY : null;
    }

    /** Known not to load lately: its channels show no guide. */
    boolean failed(String file) {
        Long at = failedAt.get(file);
        return at != null && System.currentTimeMillis() - at < RETRY_MS;
    }

    /** Keep usable listings even when a refresh failed. */
    static boolean hasListings(Program[] p, long now) {
        return p != null && p.length > 0 && p[p.length - 1].stop > now;
    }

    boolean confirmed(Ref ref, long now) {
        Map<String, Program[]> file = schedules.get(ref.file);
        return file != null && hasListings(file.get(ref.id), now);
    }

    boolean fileNeedsCheck(String file, long now) {
        Long at = loadedAt.get(file);
        return (at == null || now - at > KEEP_MS) && !failed(file);
    }

    boolean needsCheck(Ref ref, long now) {
        return fileNeedsCheck(ref.file, now);
    }

    void requestFile(String file, Runnable loaded) {
        if (fileNeedsCheck(file, System.currentTimeMillis())) request(file, loaded);
    }

    private void request(String file, Runnable loaded) {
        if (failed(file) || !pending.add(file)) return;
        work.execute(() -> {
            try {
                load(file);
            } catch (IOException | RuntimeException e) {
                failedAt.put(file, System.currentTimeMillis());
                Diagnostics.log("A program guide from " + Customs.hostName(file) + " couldn't be loaded: " + e);
            } finally {
                pending.remove(file);
                arrivedFiles.add(file);
            }
            loaded.run();
        });
    }

    private void load(String file) throws IOException {
        long now = System.currentTimeMillis(), ahead = aheadMs;
        File cache = new File(dir, "g" + Integer.toHexString(file.hashCode()) + ".bin");
        if (cache.exists() && now - cache.lastModified() < KEEP_MS) {
            try {
                put(file, readSchedule(cache, file, ahead), cache.lastModified(), ahead);
                return;
            } catch (IOException damaged) {
                // downloaded again below
            }
        }
        Index i = index;
        String[] known = i != null ? i.idsByFile.get(file) : null;
        Set<String> ids = known != null ? new HashSet<>(java.util.Arrays.asList(known)) : new HashSet<>();
        Map<String, Program[]> s = download(file, ids, now - 6L * 60 * 60 * 1000, now + ahead);
        try {
            writeSchedule(s, cache, file, ahead);
        } catch (IOException e) {
            Diagnostics.log("A program guide couldn't be kept: " + e);
        }
        put(file, s, now, ahead);
    }

    private static Map<String, Program[]> download(String file, Set<String> ids, long from, long to) throws IOException {
        HttpURLConnection c = Http.openHttps(file);
        try (InputStream raw = new Limited(new BufferedInputStream(c.getInputStream(), 65536), MAX_DOWNLOAD)) {
            return parseXmltv(file.endsWith(".gz") ? new GZIPInputStream(raw, 65536) : raw, ids, from, to);
        } finally {
            c.disconnect();
        }
    }

    synchronized void put(String file, Map<String, Program[]> s, long at, long ahead) {
        if (ahead != aheadMs) return; // the setting changed meanwhile: it is asked for again
        schedules.put(file, s);
        loadedAt.put(file, at);
        failedAt.remove(file);
    }

    // ------------------------------------------------------------------ what's on

    /** The program on at that time, or null. */
    static Program now(Program[] p, long t) {
        int i = at(p, t);
        return i >= 0 ? p[i] : null;
    }

    /** The first program after the one on at that time (or after that time, if nothing is on), or null. */
    static Program next(Program[] p, long t) {
        int i = after(p, t);
        return p != null && i < p.length ? p[i] : null;
    }

    /**
     * The highlight on the time line, one program on (dir 1) or back (dir -1) from this time: the start of that
     * program, but never before now or after end. Where nothing is listed it moves by half an hour.
     */
    static long move(Program[] p, long cursor, int dir, long now, long end) {
        long to = cursor + dir * HALF_HOUR;
        if (p != null && p.length > 0) {
            int next = after(p, cursor);
            if (dir > 0 && next == p.length) return cursor; // the listings end here
            int before = next - 1;
            if (before >= 0 && p[before].stop > cursor) before--; // skip the current program
            to = dir > 0 ? p[next].start : before < 0 ? now : p[before].start;
        }
        return dir > 0 ? (to > end ? cursor : to) : Math.max(now, to);
    }

    /**
     * The time at the left edge, on the half hour, so that the cursor is well in view; moves only when it has to.
     *
     * @param zone how far the TV's clock is ahead of UTC, in ms: half hours are the clock's (not UTC's, which
     *             are a quarter of an hour off in Nepal, for one)
     */
    static long window(long from, long cursor, long now, long span, long zone) {
        long first = onHalfHour(now, zone);
        if (from < first) from = first;
        if (cursor < from) from = onHalfHour(cursor, zone);
        else if (cursor >= from + span * 3 / 4) from = onHalfHour(cursor, zone) - HALF_HOUR;
        return Math.max(first, from);
    }

    private static long onHalfHour(long t, long zone) {
        return t - Math.floorMod(t + zone, HALF_HOUR);
    }

    private static int at(Program[] p, long t) {
        int i = after(p, t) - 1;
        return i >= 0 && p[i].stop > t ? i : -1;
    }

    private static int after(Program[] p, long t) {
        int lo = 0, hi = p == null ? 0 : p.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (p[mid].start <= t) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    // ------------------------------------------------------------------ the index

    private static List<Entry> parseIndex(InputStream raw) throws IOException {
        List<Entry> out = new ArrayList<>();
        try (android.util.JsonReader r = new android.util.JsonReader(new InputStreamReader(
                new Limited(new BufferedInputStream(raw, 65536), 200L * 1024 * 1024), StandardCharsets.UTF_8))) {
            r.beginArray();
            while (r.hasNext()) {
                String channel = null, feed = null, site = null, siteId = null, source = null;
                r.beginObject();
                while (r.hasNext()) {
                    switch (r.nextName()) {
                        case "channel": channel = str(r); break;
                        case "feed": feed = str(r); break;
                        case "site": site = str(r); break;
                        case "site_id": siteId = str(r); break;
                        case "sources": source = source(r); break;
                        default: r.skipValue();
                    }
                }
                r.endObject();
                Entry e = entry(channel, feed, site, siteId, source);
                if (e != null) out.add(e);
            }
            r.endArray();
        } catch (IllegalStateException | NumberFormatException e) {
            throw new IOException("Unreadable guide index", e);
        }
        return out;
    }

    private static String str(android.util.JsonReader r) throws IOException {
        if (r.peek() == android.util.JsonToken.NULL) {
            r.nextNull();
            return null;
        }
        return r.nextString();
    }

    /** The ready-made file among a guide's sources, compressed when offered. */
    private static String source(android.util.JsonReader r) throws IOException {
        String plain = null, gz = null;
        if (r.peek() == android.util.JsonToken.NULL) {
            r.nextNull();
            return null;
        }
        r.beginArray();
        while (r.hasNext()) {
            String url = null, format = null;
            r.beginObject();
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "url": url = str(r); break;
                    case "format": format = str(r); break;
                    default: r.skipValue();
                }
            }
            r.endObject();
            if (url == null || !url.startsWith("https://")) continue;
            if ("GZIP".equals(format) || url.endsWith(".gz")) gz = url;
            else if (plain == null) plain = url;
        }
        r.endArray();
        return gz != null ? gz : plain;
    }

    /** A guide WorldTV can download as it is, or null: i.mjh.nz's files, or a source iptv-org lists. */
    static Entry entry(String channel, String feed, String site, String siteId, String source) {
        if (channel == null || channel.isEmpty()) return null;
        String f = feed != null ? feed : "";
        if ("i.mjh.nz".equals(site) && siteId != null) {
            int hash = siteId.indexOf('#');
            if (hash <= 0 || hash == siteId.length() - 1) return null;
            String path = siteId.substring(0, hash);
            if (path.contains("..")) return null;
            return new Entry(channel, f, MJH + path + ".xml.gz", siteId.substring(hash + 1));
        }
        if (source != null) return new Entry(channel, f, source, feed != null ? channel + "@" + feed : channel);
        return null;
    }

    /**
     * Every guide of each stream, the one to try first in front: i.mjh.nz's, and among those the file most other
     * streams use, so fewer files are downloaded; the large catch-all files come last. The others stand in when
     * a file turns out to have nothing (some are no longer updated).
     */
    static Index arrange(List<Entry> entries) {
        Map<String, Integer> uses = new HashMap<>();
        for (Entry e : entries) uses.merge(e.file, 1, Integer::sum);
        List<Entry> sorted = new ArrayList<>(entries);
        Collections.sort(sorted, (a, b) -> {
            int ours = Boolean.compare(b.file.startsWith(MJH), a.file.startsWith(MJH));
            return ours != 0 ? ours : uses.get(b.file) - uses.get(a.file);
        });
        Map<String, List<Ref>> out = new HashMap<>();
        Map<String, Set<String>> ids = new HashMap<>();
        for (Entry e : sorted) {
            List<Ref> l = out.get(e.channel);
            if (l == null) out.put(e.channel, l = new ArrayList<>(1));
            l.add(new Ref(e.feed, e.file, e.id));
            Set<String> inFile = ids.get(e.file);
            if (inFile == null) ids.put(e.file, inFile = new java.util.LinkedHashSet<>());
            inFile.add(e.id);
        }
        Map<String, String[]> idsByFile = new HashMap<>(ids.size() * 2);
        for (Map.Entry<String, Set<String>> f : ids.entrySet()) idsByFile.put(f.getKey(), f.getValue().toArray(new String[0]));
        return new Index(out, idsByFile);
    }

    /**
     * Keeps the index just downloaded, without the files that are gone. Those are kept aside in the same file:
     * while the server's index stays the same, only they are checked again (see {@link #cameBack}).
     *
     * @return the entries kept
     */
    static List<Entry> keepIndex(List<Entry> entries, File f) throws IOException {
        writeIndex(entries, dropMissing(entries), f);
        return entries;
    }

    /**
     * The server's index is the same as last time: only the files that were gone then are checked again, and
     * those that are back join the index (the file is written again only then).
     *
     * @return the entries in use now, or null when none came back
     */
    static List<Entry> cameBack(File f) throws IOException {
        List<Entry> entries = new ArrayList<>(), gone = new ArrayList<>();
        readIndex(f, entries, gone);
        if (gone.isEmpty()) return null;
        List<Entry> back = new ArrayList<>(gone);
        gone = dropMissing(back);
        if (back.isEmpty()) return null;
        entries.addAll(back);
        writeIndex(entries, gone, f);
        return entries;
    }

    /**
     * iptv-org's list can name files that are gone: those would only look like a guide until they are opened.
     *
     * @return the entries left out
     */
    private static List<Entry> dropMissing(List<Entry> entries) {
        Map<String, Boolean> missing = new HashMap<>();
        try {
            for (Entry e : entries) if (!missing.containsKey(e.file)) missing.put(e.file, Http.isMissing(e.file));
        } catch (IOException e) { // the rest is tried when it's needed
            Diagnostics.log("The program guides couldn't all be checked: " + e);
        }
        List<Entry> gone = new ArrayList<>();
        entries.removeIf(e -> Boolean.TRUE.equals(missing.get(e.file)) && gone.add(e));
        return gone;
    }

    /** The fifth field of the line of an entry whose file was gone (older versions skip lines of five fields). */
    private static final String GONE = "gone";

    private static void writeIndex(List<Entry> entries, List<Entry> gone, File f) throws IOException {
        Util.writeAtomically(f, raw -> {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(raw, StandardCharsets.UTF_8));
            for (Entry e : entries) writeEntry(w, e, "\n");
            for (Entry e : gone) writeEntry(w, e, "\t" + GONE + "\n");
            w.flush();
        });
    }

    private static void writeEntry(BufferedWriter w, Entry e, String end) throws IOException {
        w.write(e.channel + "\t" + e.feed + "\t" + e.file + "\t" + e.id + end);
    }

    /**
     * Reads the index kept on disk.
     *
     * @param gone where the entries whose files were gone go; null to skip them
     */
    private static void readIndex(File f, List<Entry> entries, List<Entry> gone) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.split("\t", -1);
                if (p.length == 4) entries.add(new Entry(p[0], p[1], p[2], p[3]));
                else if (gone != null && p.length == 5 && GONE.equals(p[4])) gone.add(new Entry(p[0], p[1], p[2], p[3]));
            }
        }
    }

    // ------------------------------------------------------------------ XMLTV

    /**
     * Reads an XMLTV file as it arrives, keeping only the programs of these channels that overlap the given
     * time. Programs come out by start time, without overlaps.
     */
    static Map<String, Program[]> parseXmltv(InputStream in, Set<String> ids, long from, long to) throws IOException {
        Map<String, List<Program>> found = new HashMap<>();
        // Plex puts its own prefix before a channel's id, and changes it from time to time ("prefix-id"): an id
        // the file doesn't have is found by what follows the dash.
        Map<String, String> byEnd = new HashMap<>();
        for (String id : ids) {
            int dash = id.lastIndexOf('-');
            if (dash > 0 && dash < id.length() - 1) byEnd.put(id.substring(dash + 1), id);
        }
        Map<String, String> titles = new HashMap<>(); // the same shows come back all day: each title is kept once
        try {
            XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
            XmlPullParser x = factory.newPullParser();
            x.setInput(in, null);
            String channel = null, title = null;
            long start = 0, stop = 0;
            boolean inTitle = false, inDescription = false, wanted = false;
            String description = "";
            StringBuilder summary = new StringBuilder();
            for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = x.getName();
                    if ("programme".equals(tag)) {
                        channel = x.getAttributeValue(null, "channel");
                        if (channel != null && !ids.contains(channel) && !byEnd.isEmpty()) {
                            int dash = channel.lastIndexOf('-');
                            String same = dash > 0 ? byEnd.get(channel.substring(dash + 1)) : null;
                            if (same != null) channel = same;
                        }
                        start = time(x.getAttributeValue(null, "start"));
                        stop = time(x.getAttributeValue(null, "stop"));
                        wanted = channel != null && ids.contains(channel) && start > 0 && stop > start
                                && stop > from && start < to;
                        title = null;
                        description = "";
                    } else if (wanted && "desc".equals(tag) && description.isEmpty()) {
                        inDescription = true;
                        summary.setLength(0);
                    } else if (wanted && "title".equals(tag) && title == null) {
                        inTitle = true;
                        title = "";
                    }
                } else if (ev == XmlPullParser.TEXT && inTitle) {
                    title += x.getText();
                } else if (ev == XmlPullParser.TEXT && inDescription && summary.length() <= MAX_DESCRIPTION) {
                    String part = x.getText();
                    summary.append(part, 0, Math.min(part.length(), MAX_DESCRIPTION + 1 - summary.length()));
                } else if (ev == XmlPullParser.END_TAG) {
                    String tag = x.getName();
                    if ("desc".equals(tag) && inDescription) {
                        inDescription = false;
                        if (summary.length() > MAX_DESCRIPTION) {
                            int cut = MAX_DESCRIPTION - 1;
                            if (Character.isHighSurrogate(summary.charAt(cut - 1))) cut--;
                            summary.setLength(cut);
                            summary.append('…');
                        }
                        description = tidyDescription(summary.toString().trim());
                    } else if ("title".equals(tag)) inTitle = false;
                    else if ("programme".equals(tag)) {
                        if (wanted && title != null) title = title.trim();
                        if (wanted && title != null && !title.isEmpty()
                                && !title.equalsIgnoreCase("No guide information available at this time")
                                && !title.equalsIgnoreCase("No guide information available at this time.")) {
                            List<Program> l = found.get(channel);
                            if (l == null) found.put(channel, l = new ArrayList<>());
                            if (description.equalsIgnoreCase(title)) description = "";
                            l.add(new Program(start, stop, DataFile.same(titles, title), DataFile.same(titles, description)));
                        }
                        wanted = false;
                    }
                }
            }
        } catch (XmlPullParserException e) {
            throw new IOException("Unreadable guide", e);
        }
        Map<String, Program[]> out = new HashMap<>();
        for (Map.Entry<String, List<Program>> e : found.entrySet()) {
            List<Program> l = e.getValue();
            Collections.sort(l, (a, b) -> Long.compare(a.start, b.start));
            List<Program> clean = new ArrayList<>(l.size());
            for (Program p : l) { // a repeated or overlapping listing keeps the first
                if (!clean.isEmpty() && p.start < clean.get(clean.size() - 1).stop) continue;
                clean.add(p);
            }
            out.put(e.getKey(), clean.toArray(new Program[0]));
        }
        return out;
    }

    /** XMLTV's "20261213193700 +0000" (the offset may be missing: then UTC), or 0. */
    static long time(String s) {
        if (s == null) return 0;
        s = s.trim();
        if (s.length() < 12) return 0;
        try {
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            c.clear();
            c.set(Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(4, 6)) - 1,
                    Integer.parseInt(s.substring(6, 8)), Integer.parseInt(s.substring(8, 10)),
                    Integer.parseInt(s.substring(10, 12)), s.length() >= 14 && Character.isDigit(s.charAt(13))
                            ? Integer.parseInt(s.substring(12, 14)) : 0);
            long t = c.getTimeInMillis();
            int sp = s.indexOf(' ');
            if (sp > 0 && s.length() >= sp + 6) {
                String z = s.substring(sp + 1).trim();
                int sign = z.charAt(0) == '-' ? -1 : 1;
                if (z.charAt(0) == '+' || z.charAt(0) == '-') {
                    int h = Integer.parseInt(z.substring(1, 3)), m = Integer.parseInt(z.substring(3, 5));
                    t -= sign * (h * 60L + m) * 60_000L;
                }
            }
            return t;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ kept on disk

    /** Keeps a guide file's programs, made from that file for this long ahead. */
    static void writeSchedule(Map<String, Program[]> s, File f, String file, long ahead) throws IOException {
        DataFile.write(f, CACHE_FORMAT, file, out -> {
            out.writeLong(ahead);
            out.writeInt(s.size());
            for (Map.Entry<String, Program[]> e : s.entrySet()) {
                DataFile.put(out, e.getKey());
                out.writeInt(e.getValue().length);
                for (Program p : e.getValue()) {
                    out.writeLong(p.start);
                    out.writeLong(p.stop);
                    DataFile.put(out, p.description);
                    DataFile.put(out, p.title.length() > 200 ? p.title.substring(0, 200) : p.title);
                }
            }
        });
    }

    /** What was kept, if it was made from that file and reaches as far ahead as asked for. */
    static Map<String, Program[]> readSchedule(File f, String file, long ahead) throws IOException {
        return DataFile.read(f, CACHE_FORMAT, file, in -> {
            if (in.readLong() < ahead) throw new IOException("Outdated");
            Map<String, Program[]> s = new HashMap<>();
            Map<String, String> same = new HashMap<>(); // the same shows come back all day: each text is kept once
            for (int n = in.readInt(); n > 0; n--) {
                String id = DataFile.get(in, null);
                Program[] p = new Program[in.readInt()];
                for (int i = 0; i < p.length; i++) {
                    long start = in.readLong(), stop = in.readLong();
                    String description = tidyDescription(DataFile.get(in, same)); // also in guides saved before it
                    p[i] = new Program(start, stop, DataFile.get(in, same), description);
                }
                s.put(id, p);
            }
            return s;
        });
    }

    /** Stops a download that grows past a limit. */
    private static final class Limited extends FilterInputStream {
        private long left;

        Limited(InputStream in, long max) {
            super(in);
            left = max;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) throw new IOException("Download too large");
            int b = super.read();
            if (b >= 0) left--;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) throw new IOException("Download too large");
            int n = super.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
    }
}
