package app.worldtv;

import android.util.JsonReader;
import android.util.JsonToken;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Live TV channels from the iptv-org community database (https://github.com/iptv-org/api),
 * the same source Famelack uses. Files are cached on the device and refreshed as often
 * as Settings says.
 */
final class TvRepository {
    static final String API = "https://iptv-org.github.io/api/";
    /** How old the downloaded lists may get before they are fetched again (Settings, Refresh lists). */
    static volatile long maxAgeMs = 24L * 60 * 60 * 1000;
    static final String UNSORTED = "ZZ";

    interface Progress {
        void update(String message);
    }

    static final class Data {
        final List<Channel> all;
        final Map<String, List<Channel>> byCountry;
        final Map<String, List<Channel>> byCategory;
        final List<Group> countries;
        final List<Group> categories;

        Data(List<Channel> all, Map<String, List<Channel>> byCountry, Map<String, List<Channel>> byCategory,
             List<Group> countries, List<Group> categories) {
            this.all = all;
            this.byCountry = byCountry;
            this.byCategory = byCategory;
            this.countries = countries;
            this.categories = categories;
        }

        // Intersect from the smaller index. Callers check both filters in catalog order.
        List<Channel> pickerSource(String country, String category) {
            if (category != null) {
                List<Channel> categoryRows = byCategory.getOrDefault(category, Collections.emptyList());
                if (country == null) return categoryRows;
                List<Channel> countryRows = byCountry.getOrDefault(country, Collections.emptyList());
                return countryRows.size() < categoryRows.size() ? countryRows : categoryRows;
            }
            if (country != null) return byCountry.getOrDefault(country, Collections.emptyList());
            return all;
        }
    }

    private static final class Info {
        String name, country;
        String[] categories;
        boolean nsfw, closed;
    }

    private interface ObjectHandler {
        void handle(JsonReader r) throws IOException;
    }

    private volatile Data data;

    Data data() {
        return data;
    }

    private static final String[] FILES = {"countries.json", "categories.json", "channels.json", "logos.json", "streams.json", "feeds.json"};
    private static final String CATALOG = "catalog.bin";
    /** Raise when the layout or what is merged into the catalog changes. */
    private static final int CATALOG_FORMAT = 2;

    /** Everything taken from the downloaded files, before anything that depends on the menu language. */
    static final class Catalog {
        final Map<String, String[]> countries = new HashMap<>(); // code → name, flag
        final Map<String, String> categoryNames = new HashMap<>();
        List<Channel> all = new ArrayList<>(); // A–Z
    }

    /**
     * Reads the merged catalog kept from an earlier start, which takes a fraction of the time the downloaded
     * files do. Lists due for a refresh are still shown at once; see {@link #refresh}.
     */
    synchronized void load(File dir, boolean force, Progress p) throws IOException {
        File merged = new File(dir, CATALOG);
        if (!force) {
            try {
                data = arrange(read(merged, signature(dir)));
                return;
            } catch (IOException missingOrOutdated) {
                // made again below
            }
        }
        data = arrange(update(dir, force, p));
    }

    /** Some list is older than the Refresh lists setting. */
    static boolean due(File dir) {
        for (String name : FILES) if (!fresh(new File(dir, name))) return true;
        return false;
    }

    /** Downloads the lists that are due and merges them for the next start; what is on screen stays as it is. */
    synchronized void refresh(File dir) throws IOException {
        String before = signature(dir);
        for (String name : FILES) {
            try {
                fetch(name, dir, false, m -> { });
            } catch (IOException e) {
                if (!name.equals("feeds.json")) throw e; // the only one the lists can do without
            }
        }
        if (!signature(dir).equals(before)) update(dir, false, m -> { });
    }

    /** Which downloads a merged catalog was made from. */
    private static String signature(File dir) {
        StringBuilder b = new StringBuilder();
        for (String name : FILES) {
            File f = new File(dir, name);
            b.append(f.length()).append('@').append(f.lastModified()).append(' ');
        }
        return b.toString();
    }

    private static Catalog update(File dir, boolean force, Progress p) throws IOException {
        File fCountries = fetch("countries.json", dir, force, p);
        File fCategories = fetch("categories.json", dir, force, p);
        File fChannels = fetch("channels.json", dir, force, p);
        File fLogos = fetch("logos.json", dir, force, p);
        File fStreams = fetch("streams.json", dir, force, p);
        File fFeeds = null;
        try {
            fFeeds = fetch("feeds.json", dir, force, p);
        } catch (IOException ignored) {
            // Feeds are optional: broadcast language filtering degrades gracefully if offline.
        }
        p.update(I18n.t("Sorting channels…"));
        Catalog c = merge(fCountries, fCategories, fChannels, fLogos, fStreams, fFeeds);
        try {
            write(c, new File(dir, CATALOG), signature(dir));
        } catch (IOException e) {
            Diagnostics.log("The merged channel list couldn't be kept: " + e); // the next start merges again
        }
        return c;
    }

    private static Catalog merge(File fCountries, File fCategories, File fChannels, File fLogos, File fStreams, File fFeeds)
            throws IOException {
        final Catalog out = new Catalog();
        final Map<String, String[]> countries = out.countries;
        forEachObject(fCountries, r -> {
            String code = null, name = null, flag = null;
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "code": code = str(r); break;
                    case "name": name = str(r); break;
                    case "flag": flag = str(r); break;
                    default: r.skipValue();
                }
            }
            if (code != null) countries.put(code, new String[]{name != null ? name : code, flag});
        });

        final Map<String, String> categoryNames = out.categoryNames;
        forEachObject(fCategories, r -> {
            String id = null, name = null;
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "id": id = str(r); break;
                    case "name": name = str(r); break;
                    default: r.skipValue();
                }
            }
            if (id != null) categoryNames.put(id, name != null ? name : id);
        });

        final Map<String, Info> infos = new HashMap<>(60000);
        // Three large files that don't depend on each other: read side by side.
        java.util.concurrent.ExecutorService readers = java.util.concurrent.Executors.newFixedThreadPool(3);
        List<java.util.concurrent.Future<?>> reading = new ArrayList<>();
        reading.add(readers.submit(parse(fChannels, r -> {
            String id = null;
            Info info = new Info();
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "id": id = str(r); break;
                    case "name": info.name = str(r); break;
                    case "country": info.country = str(r); break;
                    case "categories": info.categories = strArray(r); break;
                    case "is_nsfw": info.nsfw = bool(r); break;
                    case "closed": info.closed = str(r) != null; break;
                    default: r.skipValue();
                }
            }
            if (id != null) infos.put(id, info);
        })));

        // Prefer a channel-level (not feed-specific) logo in a format Android can decode.
        final Map<String, String> logos = new HashMap<>(60000);
        final Map<String, Boolean> logoIsFeed = new HashMap<>(60000);
        reading.add(readers.submit(parse(fLogos, r -> {
            String channel = null, feed = null, format = null, url = null;
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "channel": channel = str(r); break;
                    case "feed": feed = str(r); break;
                    case "format": format = str(r); break;
                    case "url": url = str(r); break;
                    default: r.skipValue();
                }
            }
            if (channel == null || url == null) return;
            if (format != null && (format.equalsIgnoreCase("SVG") || format.equalsIgnoreCase("AVIF"))) return;
            if (url.toLowerCase(Locale.ROOT).endsWith(".svg")) return;
            boolean isFeed = feed != null;
            Boolean prev = logoIsFeed.get(channel);
            if (prev == null || (prev && !isFeed)) {
                logos.put(channel, url);
                logoIsFeed.put(channel, isFeed);
            }
        })));

        final Map<String, Set<String>> channelLangs = new HashMap<>(30000);
        if (fFeeds != null) {
            reading.add(readers.submit(parse(fFeeds, r -> {
                String ch = null;
                String[] langs = null;
                while (r.hasNext()) {
                    switch (r.nextName()) {
                        case "channel": ch = str(r); break;
                        case "languages": langs = strArray(r); break;
                        default: r.skipValue();
                    }
                }
                if (ch == null || langs == null || langs.length == 0) return;
                Set<String> set = channelLangs.get(ch);
                for (String code : langs) {
                    String iso2 = toIso2Language(code);
                    if (iso2 != null) {
                        if (set == null) channelLangs.put(ch, set = new LinkedHashSet<>());
                        set.add(iso2);
                    }
                }
            })));
        }
        readers.shutdown();
        try {
            for (java.util.concurrent.Future<?> f : reading) f.get();
        } catch (java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof IOException ? (IOException) e.getCause() : new IOException(e.getCause());
        } catch (InterruptedException e) {
            readers.shutdownNow();
            throw new java.io.InterruptedIOException();
        }

        final Map<String, Channel> channels = new LinkedHashMap<>();
        forEachObject(fStreams, r -> {
            String ch = null, feed = null, title = null, url = null, ref = null, ua = null, quality = null;
            String[] labels = null;
            while (r.hasNext()) {
                switch (r.nextName()) {
                    case "channel": ch = str(r); break;
                    case "feed": feed = str(r); break;
                    case "title": title = str(r); break;
                    case "url": url = str(r); break;
                    case "referrer": ref = str(r); break;
                    case "user_agent": ua = str(r); break;
                    case "quality": quality = str(r); break;
                    case "labels": labels = strArray(r); break;
                    default: r.skipValue();
                }
            }
            if (url == null) return;
            boolean geo = false;
            if (labels != null) for (String l : labels) if (l != null && l.toLowerCase(Locale.ROOT).contains("geo")) geo = true;
            Channel c;
            if (ch != null) {
                Info info = infos.get(ch);
                if (info == null || info.nsfw || info.closed) return;
                c = channels.get(ch);
                if (c == null) {
                    c = new Channel(false, ch, info.name != null ? info.name : ch);
                    String code = info.country != null ? info.country : UNSORTED;
                    c.country = code;
                    String[] cn = countries.get(code);
                    c.countryName = cn != null ? cn[0] : code;
                    c.categories = info.categories != null ? info.categories : new String[0];
                    c.logo = logos.get(ch);
                    Set<String> ls = channelLangs.get(ch);
                    if (ls != null && !ls.isEmpty()) c.languages = ls.toArray(new String[0]);
                    channels.put(ch, c);
                }
            } else {
                if (title == null) return;
                String key = "u:" + title;
                c = channels.get(key);
                if (c == null) {
                    c = new Channel(false, key, title);
                    c.country = UNSORTED;
                    c.countryName = "";
                    channels.put(key, c);
                }
            }
            // The title names the edition ("BBC One East"); without one the feed's name has to do.
            String label = title != null && !title.equalsIgnoreCase(c.name) ? title
                    : feed != null && !PLAIN_FEED.matcher(feed).matches() ? feed : null; // "SD" says nothing, and is often wrong
            Channel.Source s = new Channel.Source(url, ref, ua, quality, label, geo, feed);
            if (geo) c.sources.add(s);
            else { // non-geo-blocked sources first
                int i = 0;
                while (i < c.sources.size() && !c.sources.get(i).geoBlocked) i++;
                c.sources.add(i, s);
            }
        });

        out.all = new ArrayList<>(channels.values());
        Collections.sort(out.all, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    /** The lists by country and category, named in the menu language. */
    static Data arrange(Catalog catalog) {
        Map<String, String[]> countries = catalog.countries;
        Map<String, String> categoryNames = catalog.categoryNames;
        List<Channel> all = catalog.all;
        for (Channel c : all) {
            StringBuilder tags = new StringBuilder();
            for (String cat : c.categories) {
                if (tags.length() > 0) tags.append(Channel.BETWEEN);
                String n = categoryNames.get(cat);
                tags.append(I18n.t(n != null ? n : cat));
            }
            c.tags = tags.toString();
            c.searchName(); // worked out here, not during the first search
        }

        Map<String, List<Channel>> byCountry = new HashMap<>();
        Map<String, List<Channel>> byCategory = new HashMap<>();
        for (Channel c : all) {
            list(byCountry, c.country).add(c);
            for (String cat : c.categories) list(byCategory, cat).add(c);
        }

        List<Group> countryGroups = new ArrayList<>();
        Group unsorted = null;
        for (Map.Entry<String, List<Channel>> e : byCountry.entrySet()) {
            String code = e.getKey();
            if (code.equals(UNSORTED)) {
                unsorted = new Group(Group.COUNTRY, code, "🌐  " + I18n.t("Other / unsorted"), e.getValue().size());
                continue;
            }
            String[] cn = countries.get(code);
            String name = I18n.country(code, cn != null ? cn[0] : code);
            String flag = cn != null && cn[1] != null ? cn[1] : Util.flag(code);
            countryGroups.add(new Group(Group.COUNTRY, code, flag + "  " + name, e.getValue().size()));
        }
        Collections.sort(countryGroups, (a, b) -> I18n.compare(stripFlag(a.label), stripFlag(b.label)));
        if (unsorted != null) countryGroups.add(unsorted);

        List<Group> categoryGroups = new ArrayList<>();
        for (Map.Entry<String, List<Channel>> e : byCategory.entrySet()) {
            String n = categoryNames.get(e.getKey());
            categoryGroups.add(new Group(Group.CATEGORY, e.getKey(), I18n.t(n != null ? n : e.getKey()), e.getValue().size()));
        }
        Collections.sort(categoryGroups, (a, b) -> I18n.compare(a.label, b.label));

        return new Data(all, byCountry, byCategory, countryGroups, categoryGroups);
    }

    // ------------------------------------------------------------------ the merged catalog on disk

    static void write(Catalog c, File file, String signature) throws IOException {
        File tmp = new File(file.getPath() + ".part");
        boolean ok = false;
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 65536))) {
            out.writeInt(CATALOG_FORMAT);
            out.writeUTF(signature);
            out.writeInt(c.countries.size());
            for (Map.Entry<String, String[]> e : c.countries.entrySet()) {
                put(out, e.getKey());
                put(out, e.getValue()[0]);
                put(out, e.getValue()[1]);
            }
            out.writeInt(c.categoryNames.size());
            for (Map.Entry<String, String> e : c.categoryNames.entrySet()) {
                put(out, e.getKey());
                put(out, e.getValue());
            }
            out.writeInt(c.all.size());
            for (Channel ch : c.all) {
                put(out, ch.id);
                put(out, ch.name);
                put(out, ch.country);
                put(out, ch.countryName);
                put(out, ch.logo);
                put(out, ch.categories);
                put(out, ch.languages);
                out.writeShort(ch.sources.size());
                for (Channel.Source src : ch.sources) {
                    put(out, src.url);
                    put(out, src.referrer);
                    put(out, src.userAgent);
                    put(out, src.quality);
                    put(out, src.label);
                    out.writeBoolean(src.geoBlocked);
                    put(out, src.feed);
                }
            }
            out.writeInt(CATALOG_FORMAT); // complete
            ok = true;
        } finally {
            if (!ok) //noinspection ResultOfMethodCallIgnored
                tmp.delete();
        }
        if (!tmp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("Can't save " + file.getName());
        }
    }

    /** @throws IOException when there is none, or it was made from other downloads */
    static Catalog read(File file, String signature) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 65536))) {
            if (in.readInt() != CATALOG_FORMAT || !in.readUTF().equals(signature)) throw new IOException("Outdated");
            Map<String, String> same = new HashMap<>(); // one copy of values that repeat
            Catalog c = new Catalog();
            for (int n = in.readInt(); n > 0; n--) c.countries.put(get(in, same), new String[]{get(in, null), get(in, null)});
            for (int n = in.readInt(); n > 0; n--) c.categoryNames.put(get(in, same), get(in, null));
            for (int n = in.readInt(); n > 0; n--) {
                Channel ch = new Channel(false, get(in, null), get(in, null));
                ch.country = get(in, same);
                ch.countryName = get(in, same);
                ch.logo = get(in, null);
                ch.categories = getAll(in, same);
                ch.languages = getAll(in, same);
                for (int i = in.readShort(); i > 0; i--) {
                    ch.sources.add(new Channel.Source(get(in, null), get(in, same), get(in, same), get(in, same),
                            get(in, same), in.readBoolean(), get(in, same)));
                }
                c.all.add(ch);
            }
            if (in.readInt() != CATALOG_FORMAT) throw new IOException("Damaged");
            return c;
        } catch (RuntimeException e) {
            throw new IOException("Damaged", e);
        }
    }

    private static void put(DataOutputStream out, String s) throws IOException {
        out.writeBoolean(s != null);
        if (s != null) out.writeUTF(s);
    }

    private static void put(DataOutputStream out, String[] list) throws IOException {
        out.writeShort(list.length);
        for (String s : list) put(out, s);
    }

    private static String get(DataInputStream in, Map<String, String> same) throws IOException {
        if (!in.readBoolean()) return null;
        String s = in.readUTF();
        if (same == null) return s;
        String first = same.get(s);
        if (first != null) return first;
        same.put(s, s);
        return s;
    }

    private static String[] getAll(DataInputStream in, Map<String, String> same) throws IOException {
        String[] list = new String[in.readShort()];
        for (int i = 0; i < list.length; i++) list[i] = get(in, same);
        return list;
    }

    private static final java.util.regex.Pattern PLAIN_FEED = java.util.regex.Pattern.compile("[SFUH]?H?D|4K");

    private static String stripFlag(String label) {
        int i = label.indexOf("  ");
        return i >= 0 ? label.substring(i + 2) : label;
    }

    private static List<Channel> list(Map<String, List<Channel>> m, String key) {
        List<Channel> l = m.get(key);
        if (l == null) {
            l = new ArrayList<>();
            m.put(key, l);
        }
        return l;
    }

    private static boolean fresh(File f) {
        return f.exists() && System.currentTimeMillis() - f.lastModified() < maxAgeMs;
    }

    private static File fetch(String name, File dir, boolean force, Progress p) throws IOException {
        File f = new File(dir, name);
        if (!force && fresh(f)) return f;
        p.update(I18n.f("Downloading the channel list (%s)…", name));
        try {
            Http.download(API + name, f);
        } catch (IOException e) {
            if (f.exists()) return f; // fall back to the stale copy
            throw e;
        }
        return f;
    }

    private static java.util.concurrent.Callable<Void> parse(File f, ObjectHandler h) {
        return () -> {
            forEachObject(f, h);
            return null;
        };
    }

    private static void forEachObject(File f, ObjectHandler h) throws IOException {
        try (JsonReader r = new JsonReader(new InputStreamReader(
                new BufferedInputStream(new FileInputStream(f), 65536), StandardCharsets.UTF_8))) {
            r.beginArray();
            while (r.hasNext()) {
                r.beginObject();
                h.handle(r);
                r.endObject();
            }
            r.endArray();
        }
    }

    private static String str(JsonReader r) throws IOException {
        JsonToken t = r.peek();
        if (t == JsonToken.STRING || t == JsonToken.NUMBER) return r.nextString();
        r.skipValue();
        return null;
    }

    private static boolean bool(JsonReader r) throws IOException {
        if (r.peek() == JsonToken.BOOLEAN) return r.nextBoolean();
        r.skipValue();
        return false;
    }

    private static String[] strArray(JsonReader r) throws IOException {
        if (r.peek() != JsonToken.BEGIN_ARRAY) {
            r.skipValue();
            return null;
        }
        List<String> out = new ArrayList<>();
        r.beginArray();
        while (r.hasNext()) {
            String s = str(r);
            if (s != null) out.add(s);
        }
        r.endArray();
        return out.toArray(new String[0]);
    }

    private static volatile Map<String, String> iso3ToIso2;

    /** Maps an ISO 639-3 (or ISO 639-1) language code to a lowercase ISO 639-1 2-letter code. */
    static String toIso2Language(String code) {
        if (code == null) return null;
        String c = code.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) return null;
        if (c.length() == 2) return normalizeIso2(c);
        Map<String, String> m = iso3ToIso2;
        if (m == null) {
            m = new HashMap<>(256);
            for (String iso2 : Locale.getISOLanguages()) {
                try {
                    String iso3 = new Locale(iso2).getISO3Language();
                    if (iso3 != null && !iso3.isEmpty()) m.put(iso3.toLowerCase(Locale.ROOT), normalizeIso2(iso2));
                } catch (Exception ignored) {
                }
            }
            // Common ISO 639-2B and macrolanguage codes used by iptv-org
            String[][] extra = {
                    {"cmn", "zh"}, {"yue", "zh"}, {"wuu", "zh"}, {"nan", "zh"}, {"zho", "zh"}, {"chi", "zh"},
                    {"nob", "no"}, {"nno", "no"}, {"nor", "no"},
                    {"fas", "fa"}, {"per", "fa"}, {"pes", "fa"},
                    {"msa", "ms"}, {"may", "ms"}, {"zsm", "ms"},
                    {"arb", "ar"}, {"arz", "ar"}, {"ary", "ar"}, {"apc", "ar"}, {"ars", "ar"},
                    {"ind", "id"}, {"heb", "he"}, {"yid", "yi"},
                    {"fil", "tl"}, {"fre", "fr"}, {"ger", "de"}, {"dut", "nl"}, {"gre", "el"},
                    {"cze", "cs"}, {"rum", "ro"}, {"slo", "sk"}, {"alb", "sq"}, {"arm", "hy"},
                    {"baq", "eu"}, {"bur", "my"}, {"geo", "ka"}, {"ice", "is"}, {"mac", "mk"},
                    {"mao", "mi"}, {"tib", "bo"}, {"wel", "cy"}, {"scr", "hr"}, {"scc", "sr"},
                    {"hbs", "hr"}, {"pus", "ps"}, {"kur", "ku"}, {"aze", "az"}, {"uzb", "uz"},
                    {"mon", "mn"}, {"swa", "sw"},
            };
            for (String[] p : extra) m.put(p[0], p[1]);
            iso3ToIso2 = m;
        }
        return m.get(c);
    }

    /** Normalizes legacy Java/Android ISO 639-1 codes ("in", "iw", "ji") to modern codes ("id", "he", "yi"). */
    static String normalizeIso2(String iso2) {
        if ("in".equals(iso2)) return "id";
        if ("iw".equals(iso2)) return "he";
        if ("ji".equals(iso2)) return "yi";
        return iso2;
    }
}
