package app.worldtv;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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
 * guide file is downloaded only when one of its channels is on screen, read as it arrives, and only the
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
    private static final int CACHE_FORMAT = 3;
    private static final long HALF_HOUR = 30L * 60 * 1000;

    /** One program. Times are milliseconds since 1970. */
    static final class Program {
        final long start, stop;
        final String title;

        Program(long start, long stop, String title) {
            this.start = start;
            this.stop = stop;
            this.title = title;
        }

        /** How far it has got, 0 to 1. */
        float progress(long now) {
            if (stop <= start) return 0;
            return Math.max(0, Math.min(1, (now - start) / (float) (stop - start)));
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

    private final File dir;
    private volatile long aheadMs = DEFAULT_AHEAD_HOURS * 2 * HALF_HOUR;
    /** Channel id → where its streams' guides are; null until read. */
    private volatile Map<String, List<Ref>> index;
    /** Guide file → channel id in it → programs, by start time. */
    private final Map<String, Map<String, Program[]>> schedules = new ConcurrentHashMap<>();
    private final Map<String, Long> loadedAt = new ConcurrentHashMap<>();
    private final Map<String, Long> failedAt = new ConcurrentHashMap<>();
    private final Set<String> pending = Collections.newSetFromMap(new ConcurrentHashMap<>());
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
        schedules.clear();
        loadedAt.clear();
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

    /** Where a channel's streams' guides are published, the preferred ones first; empty when none is. */
    List<Ref> refs(String channelId) {
        Map<String, List<Ref>> i = index;
        List<Ref> r = i != null ? i.get(channelId) : null;
        return r != null ? r : Collections.emptyList();
    }

    /** Reads the index, downloading it again when it is older than the lists; then runs done (on this thread). */
    void loadIndex(Runnable done, java.util.function.Consumer<IOException> failed) {
        work.execute(() -> {
            File f = new File(dir, "guides.txt");
            try {
                boolean fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < TvRepository.maxAgeMs;
                if (index == null && f.exists()) {
                    try {
                        index = readIndex(f);
                    } catch (IOException e) {
                        fresh = false;
                    }
                }
                if (!fresh) {
                    try {
                        List<Entry> entries = downloadIndex();
                        dropMissing(entries);
                        writeIndex(entries, f);
                        index = arrange(entries);
                    } catch (IOException e) {
                        if (index == null) throw e; // an older index will do
                        Diagnostics.log("The guide index couldn't be refreshed: " + e);
                    }
                }
                done.run();
            } catch (IOException e) {
                failed.accept(e);
            }
        });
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
            return p != null ? p : new Program[0];
        }
        return failed(r.file) ? new Program[0] : null;
    }

    /** Known not to load lately: its channels show no guide. */
    boolean failed(String file) {
        Long at = failedAt.get(file);
        return at != null && System.currentTimeMillis() - at < RETRY_MS;
    }

    /** Known to have nothing for this stream: it can be left out of the Guide. */
    boolean knownEmpty(Ref r) {
        if (failed(r.file)) return true;
        Map<String, Program[]> s = schedules.get(r.file);
        if (s == null) return false;
        Program[] p = s.get(r.id);
        return p == null || p.length == 0 || p[p.length - 1].stop < System.currentTimeMillis();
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
        Set<String> ids = new HashSet<>();
        Map<String, List<Ref>> i = index;
        if (i != null) for (List<Ref> refs : i.values()) for (Ref r : refs) if (r.file.equals(file)) ids.add(r.id);
        Map<String, Program[]> s;
        HttpURLConnection c = Http.openHttps(file);
        try (InputStream raw = new Limited(new BufferedInputStream(c.getInputStream(), 65536), MAX_DOWNLOAD)) {
            InputStream in = file.endsWith(".gz") ? new GZIPInputStream(raw, 65536) : raw;
            s = parseXmltv(in, ids, now - 6L * 60 * 60 * 1000, now + ahead);
        } finally {
            c.disconnect();
        }
        try {
            writeSchedule(s, cache, file, ahead);
        } catch (IOException e) {
            Diagnostics.log("A program guide couldn't be kept: " + e);
        }
        put(file, s, now, ahead);
    }

    private void put(String file, Map<String, Program[]> s, long at, long ahead) {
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
        if (p == null) return null;
        int i = at(p, t);
        if (i >= 0) return i + 1 < p.length ? p[i + 1] : null;
        for (Program x : p) if (x.start > t) return x;
        return null;
    }

    /**
     * The highlight on the time line, one program on (dir 1) or back (dir -1) from this time: the start of that
     * program, but never before now or after end. Where nothing is listed it moves by half an hour.
     */
    static long move(Program[] p, long cursor, int dir, long now, long end) {
        long to = cursor + dir * HALF_HOUR;
        if (p != null && p.length > 0) {
            int i = at(p, cursor), next = -1, before = -1;
            for (int k = 0; k < p.length; k++) {
                if (p[k].start > cursor && next < 0) next = k;
                if (p[k].start <= cursor && k != i) before = k;
            }
            if (dir > 0 && next < 0) return cursor; // the listings end here
            to = dir > 0 ? p[next].start : before < 0 ? now : p[before].start;
        }
        return dir > 0 ? (to > end ? cursor : to) : Math.max(now, to);
    }

    /** The time at the left edge, on the half hour, so that the cursor is well in view; moves only when it has to. */
    static long window(long from, long cursor, long now, long span) {
        long first = now - now % HALF_HOUR;
        if (from < first) from = first;
        if (cursor < from) from = cursor - cursor % HALF_HOUR;
        else if (cursor >= from + span * 3 / 4) from = cursor - cursor % HALF_HOUR - HALF_HOUR;
        return Math.max(first, from);
    }

    private static int at(Program[] p, long t) {
        if (p == null) return -1;
        int lo = 0, hi = p.length - 1, found = -1;
        while (lo <= hi) { // the last program that started by then
            int mid = (lo + hi) >>> 1;
            if (p[mid].start <= t) {
                found = mid;
                lo = mid + 1;
            } else hi = mid - 1;
        }
        return found >= 0 && p[found].stop > t ? found : -1;
    }

    // ------------------------------------------------------------------ the index

    private static List<Entry> downloadIndex() throws IOException {
        HttpURLConnection c = Http.openHttps(INDEX_URL);
        List<Entry> out = new ArrayList<>();
        try (android.util.JsonReader r = new android.util.JsonReader(new InputStreamReader(
                new Limited(new BufferedInputStream(c.getInputStream(), 65536), 200L * 1024 * 1024), StandardCharsets.UTF_8))) {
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
        } finally {
            c.disconnect();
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
    static Map<String, List<Ref>> arrange(List<Entry> entries) {
        Map<String, Integer> uses = new HashMap<>();
        for (Entry e : entries) uses.merge(e.file, 1, Integer::sum);
        List<Entry> sorted = new ArrayList<>(entries);
        Collections.sort(sorted, (a, b) -> {
            int ours = Boolean.compare(b.file.startsWith(MJH), a.file.startsWith(MJH));
            return ours != 0 ? ours : uses.get(b.file) - uses.get(a.file);
        });
        Map<String, List<Ref>> out = new HashMap<>();
        for (Entry e : sorted) {
            List<Ref> l = out.get(e.channel);
            if (l == null) out.put(e.channel, l = new ArrayList<>(1));
            l.add(new Ref(e.feed, e.file, e.id));
        }
        return out;
    }

    /** iptv-org's list can name files that are gone: those would only look like a guide until they are opened. */
    private static void dropMissing(List<Entry> entries) {
        Map<String, Boolean> missing = new HashMap<>();
        try {
            for (Entry e : entries) if (!missing.containsKey(e.file)) missing.put(e.file, Http.isMissing(e.file));
        } catch (IOException e) { // the rest is tried when it's needed
            Diagnostics.log("The program guides couldn't all be checked: " + e);
        }
        entries.removeIf(e -> Boolean.TRUE.equals(missing.get(e.file)));
    }

    private static void writeIndex(List<Entry> entries, File f) throws IOException {
        File tmp = new File(f.getPath() + ".part");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            for (Entry e : entries) {
                w.write(e.channel + "\t" + e.feed + "\t" + e.file + "\t" + e.id);
                w.write('\n');
            }
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("Can't save the guide index");
        }
    }

    private static Map<String, List<Ref>> readIndex(File f) throws IOException {
        List<Entry> entries = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.split("\t", -1);
                if (p.length == 4) entries.add(new Entry(p[0], p[1], p[2], p[3]));
            }
        }
        if (entries.isEmpty()) throw new IOException("Empty guide index");
        return arrange(entries);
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
            boolean inTitle = false, wanted = false;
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
                    } else if (wanted && "title".equals(tag) && title == null) {
                        inTitle = true;
                        title = "";
                    }
                } else if (ev == XmlPullParser.TEXT && inTitle) {
                    title += x.getText();
                } else if (ev == XmlPullParser.END_TAG) {
                    String tag = x.getName();
                    if ("title".equals(tag)) inTitle = false;
                    else if ("programme".equals(tag)) {
                        if (wanted && title != null && !title.trim().isEmpty()) {
                            List<Program> l = found.get(channel);
                            if (l == null) found.put(channel, l = new ArrayList<>());
                            title = title.trim();
                            String same = titles.putIfAbsent(title, title);
                            l.add(new Program(start, stop, same != null ? same : title));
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

    static void writeSchedule(Map<String, Program[]> s, File f, String file, long ahead) throws IOException {
        File tmp = new File(f.getPath() + ".part");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 65536))) {
            out.writeInt(CACHE_FORMAT);
            out.writeUTF(file);
            out.writeLong(ahead);
            out.writeInt(s.size());
            for (Map.Entry<String, Program[]> e : s.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue().length);
                for (Program p : e.getValue()) {
                    out.writeLong(p.start);
                    out.writeLong(p.stop);
                    out.writeUTF(p.title.length() > 200 ? p.title.substring(0, 200) : p.title);
                }
            }
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("Can't save " + f.getName());
        }
    }

    /** What was kept, if it reaches as far ahead as asked for. */
    static Map<String, Program[]> readSchedule(File f, String file, long ahead) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 65536))) {
            if (in.readInt() != CACHE_FORMAT || !in.readUTF().equals(file) || in.readLong() < ahead) throw new IOException("Outdated");
            Map<String, Program[]> s = new HashMap<>();
            Map<String, String> titles = new HashMap<>();
            for (int n = in.readInt(); n > 0; n--) {
                String id = in.readUTF();
                Program[] p = new Program[in.readInt()];
                for (int i = 0; i < p.length; i++) {
                    long start = in.readLong(), stop = in.readLong();
                    String title = in.readUTF(), same = titles.putIfAbsent(title, title);
                    p[i] = new Program(start, stop, same != null ? same : title);
                }
                s.put(id, p);
            }
            return s;
        } catch (RuntimeException e) {
            throw new IOException("Damaged", e);
        }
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
