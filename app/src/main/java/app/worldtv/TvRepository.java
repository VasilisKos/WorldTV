package app.worldtv;

import android.util.JsonReader;
import android.util.JsonToken;

import java.io.BufferedInputStream;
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
 * Live TV channels from the iptv-org community database (https://github.com/iptv-org/api), with the channels
 * Free-TV/IPTV's playlist and Famelack's list add to it ({@link ExtraChannels}). Files are cached on the device and
 * refreshed as often as Settings says.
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
        String[] categories, altNames;
        boolean nsfw, closed;
    }

    private interface ObjectHandler {
        void handle(JsonReader r) throws IOException;
    }

    private volatile Data data;

    Data data() {
        return data;
    }

    static final String[] FILES = {"countries.json", "categories.json", "channels.json", "logos.json", "streams.json", "feeds.json",
            "blocklist.json", ExtraChannels.FREE_TV, ExtraChannels.FAMELACK};
    private static final String CATALOG = "catalog.bin";
    /** Raise when the layout or what is merged into the catalog changes. */
    private static final int CATALOG_FORMAT = 3;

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
        load(dir, API, force, p);
    }

    /** @param from where the lists are published */
    synchronized void load(File dir, String from, boolean force, Progress p) throws IOException {
        File merged = new File(dir, CATALOG);
        if (!force) {
            try {
                data = arrange(read(merged, signature(dir)));
                return;
            } catch (IOException missingOrOutdated) {
                // made again below
            }
        }
        data = arrange(update(dir, from, force, p, null));
    }

    /** Some list is older than the Refresh lists setting. */
    static boolean due(File dir) {
        for (String name : FILES) {
            if (extraList(name) && !new File(dir, "blocklist.json").exists()) continue;
            if (!fresh(new File(dir, name))) return true;
        }
        return false;
    }

    /** Downloads the lists that are due and merges them for the next start; what is on screen stays as it is. */
    synchronized void refresh(File dir) throws IOException {
        refresh(dir, API);
    }

    /**
     * @param from where the lists are published. The server is asked only for what changed: a list it says is
     *             unchanged keeps its file as it is, and when none changed the merged catalog stays as it is too.
     */
    synchronized void refresh(File dir, String from) throws IOException {
        update(dir, from, false, m -> { }, signature(dir));
    }

    /**
     * Which downloads a merged catalog was made from. A list the server found unchanged keeps its file untouched
     * (see {@link Http#download(String, File, boolean)}), so the signature changes only with new content.
     */
    static String signature(File dir) {
        StringBuilder b = new StringBuilder();
        for (String name : FILES) {
            File f = new File(dir, name);
            b.append(f.length()).append('@').append(f.lastModified()).append(' ');
        }
        return b.toString();
    }

    /** A list the catalog can do without: languages, and the lists that only add channels (with their blocklist). */
    private static boolean optional(String name) {
        return name.equals("feeds.json") || name.equals("blocklist.json") || extraList(name);
    }

    private static boolean extraList(String name) {
        return name.equals(ExtraChannels.FREE_TV) || name.equals(ExtraChannels.FAMELACK);
    }

    /** A list the catalog can do without, or null when there is none to read. */
    private static File optionalFetch(String from, String name, File dir, boolean force, Progress p) {
        try {
            File f = fetch(from, name, dir, force, p);
            return f.exists() ? f : null; // asked for lately and not to be had
        } catch (IOException e) {
            return null;
        }
    }

    /** Beside an optional list: its time says when it was last asked for, had or not. */
    private static File tried(File f) {
        return new File(f.getPath() + ".tried");
    }

    private static Catalog update(File dir, String from, boolean force, Progress p, String before) throws IOException {
        File fCountries = fetch(from, "countries.json", dir, force, p);
        File fCategories = fetch(from, "categories.json", dir, force, p);
        File fChannels = fetch(from, "channels.json", dir, force, p);
        File fLogos = fetch(from, "logos.json", dir, force, p);
        File fStreams = fetch(from, "streams.json", dir, force, p);
        // Optional: without feeds, broadcast languages are unknown; without the other lists, their channels are missing.
        File fFeeds = optionalFetch(from, "feeds.json", dir, force, p);
        File fBlocklist = optionalFetch(from, "blocklist.json", dir, force, p);
        File fFreeTv = null, fFamelack = null;
        if (fBlocklist != null) { // only with what iptv-org took down at hand, to keep it out
            // Use one worker only when both downloads are due. Join before releasing the repository lock.
            boolean bothDue = force || (!fresh(new File(dir, ExtraChannels.FREE_TV))
                    && !fresh(new File(dir, ExtraChannels.FAMELACK)));
            java.util.concurrent.Executor executor = bothDue
                    ? task -> new Thread(task, "Free-TV download").start() : Runnable::run;
            java.util.concurrent.CompletableFuture<File> free = java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> optionalFetch(from, ExtraChannels.FREE_TV, dir, force, p), executor);
            try {
                fFamelack = optionalFetch(from, ExtraChannels.FAMELACK, dir, force, p);
            } finally {
                fFreeTv = free.join();
            }
        }
        if (before != null && before.equals(signature(dir))) return null;
        p.update(I18n.t("Sorting channels…"));
        Catalog c = merge(fCountries, fCategories, fChannels, fLogos, fStreams, fFeeds, fBlocklist, fFreeTv, fFamelack);
        try {
            write(c, new File(dir, CATALOG), signature(dir));
        } catch (IOException e) {
            Diagnostics.log("The merged channel list couldn't be kept: " + e); // the next start merges again
        }
        return c;
    }

    private static Catalog merge(File fCountries, File fCategories, File fChannels, File fLogos, File fStreams, File fFeeds,
                                 File fBlocklist, File fFreeTv, File fFamelack) throws IOException {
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
        // Large files that don't depend on each other: read side by side.
        java.util.concurrent.ExecutorService readers = java.util.concurrent.Executors.newFixedThreadPool(4);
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
                    case "alt_names": info.altNames = strArray(r); break;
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
        // The lists that only add channels are read alongside; what they add is worked out once iptv-org's is known.
        final List<ExtraChannels.Entry> freeTv = new ArrayList<>(), famelack = new ArrayList<>();
        final Set<String> blocked = new java.util.HashSet<>();
        final java.util.concurrent.atomic.AtomicBoolean blocklistRead = new java.util.concurrent.atomic.AtomicBoolean();
        if (fBlocklist != null) reading.add(readers.submit(() -> {
            try {
                forEachObject(fBlocklist, r -> {
                    while (r.hasNext()) {
                        if (r.nextName().equals("channel")) {
                            String id = str(r);
                            if (id != null) blocked.add(id);
                        } else r.skipValue();
                    }
                });
                blocklistRead.set(true);
            } catch (IOException e) {
                Diagnostics.log("iptv-org's blocklist couldn't be read: " + e); // so nothing is added this time
            }
            return null;
        }));
        if (fFreeTv != null) reading.add(readers.submit(() -> {
            try (java.io.Reader in = new InputStreamReader(new BufferedInputStream(new FileInputStream(fFreeTv), 65536),
                    StandardCharsets.UTF_8)) {
                freeTv.addAll(ExtraChannels.freeTv(in));
            } catch (IOException | RuntimeException e) {
                Diagnostics.log("Free-TV's list couldn't be read: " + e);
            }
            return null;
        }));
        if (fFamelack != null) reading.add(readers.submit(() -> {
            try {
                forEachObject(fFamelack, r -> famelack.add(famelackEntry(r)));
            } catch (IOException e) {
                famelack.clear();
                Diagnostics.log("Famelack's list couldn't be read: " + e);
            }
            return null;
        }));
        readers.shutdown();
        try {
            for (java.util.concurrent.Future<?> f : reading) f.get();
        } catch (java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof IOException ? (IOException) e.getCause() : new IOException(e.getCause());
        } catch (InterruptedException e) {
            readers.shutdownNow();
            throw new java.io.InterruptedIOException();
        }

        // A channel iptv-org knows, as its own lists describe it, or null for one it doesn't know or WorldTV leaves out.
        java.util.function.Function<String, Channel> known = ch -> {
            Info info = infos.get(ch);
            if (info == null || info.nsfw || info.closed) return null;
            Channel c = new Channel(false, ch, info.name != null ? info.name : ch);
            c.country = info.country != null ? info.country : UNSORTED;
            c.categories = info.categories != null ? info.categories : new String[0];
            c.logo = logos.get(ch);
            Set<String> ls = channelLangs.get(ch);
            if (ls != null && !ls.isEmpty()) c.languages = ls.toArray(new String[0]);
            return c;
        };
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
                c = channels.get(ch);
                if (c == null) {
                    c = known.apply(ch);
                    if (c == null) return;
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
            ExtraChannels.addSource(c, new Channel.Source(url, ref, ua, quality, label, geo, feed));
        });

        List<Channel> added = mergeExtras(blocklistRead.get(), freeTv, famelack, channels, known, countries, infos, blocked);

        out.all = new ArrayList<>(channels.size() + added.size());
        out.all.addAll(channels.values());
        out.all.addAll(added);
        for (Channel c : out.all) c.countryName = countryName(countries, c.country);
        Collections.sort(out.all, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    static List<Channel> mergeExtras(boolean blocklistRead, List<ExtraChannels.Entry> freeTv,
            List<ExtraChannels.Entry> famelack, Map<String, Channel> channels, java.util.function.Function<String, Channel> known,
            Map<String, String[]> countries, Map<String, Info> infos, Set<String> blocked) {
        if (!blocklistRead || (freeTv.isEmpty() && famelack.isEmpty())) return Collections.emptyList();
        // Free-TV's channels first, then Famelack's: each list only adds what the catalog doesn't have yet.
        ExtraChannels extra = new ExtraChannels(channels, known, countries);
        for (Map.Entry<String, Info> e : infos.entrySet()) {
            Info i = e.getValue();
            if (i.nsfw || blocked.contains(e.getKey())) {
                String code = i.country != null ? i.country : UNSORTED;
                extra.refuse(e.getKey(), code, i.name);
                if (i.altNames != null) extra.refuse(e.getKey(), code, i.altNames);
            } else if (i.closed) extra.refuse(e.getKey(), null);
        }
        List<Channel> added = new ArrayList<>();
        for (ExtraChannels.Entry e : freeTv) {
            Channel c = extra.add(e, "freetv:");
            if (c != null) added.add(c);
        }
        for (ExtraChannels.Entry e : famelack) {
            Channel c = extra.add(e, "famelack:");
            if (c != null) added.add(c);
        }
        return added;
    }

    private static String countryName(Map<String, String[]> countries, String code) {
        if (code.equals(UNSORTED)) return "";
        String[] cn = countries.get(code);
        return cn != null ? cn[0] : code;
    }

    /** One of Famelack's channels: its name, country, languages and direct streams (its YouTube pages are left out). */
    private static ExtraChannels.Entry famelackEntry(JsonReader r) throws IOException {
        ExtraChannels.Entry e = new ExtraChannels.Entry();
        while (r.hasNext()) {
            switch (r.nextName()) {
                case "nanoid": e.ownId = str(r); break;
                case "name": e.name = str(r); break;
                case "country": e.country = str(r); break;
                case "isGeoBlocked": e.geo = bool(r); break;
                case "languages": {
                    String[] codes = strArray(r);
                    List<String> iso2 = new ArrayList<>();
                    if (codes != null) for (String code : codes) {
                        String l = toIso2Language(code);
                        if (l != null && !iso2.contains(l)) iso2.add(l);
                    }
                    e.languages = iso2.toArray(new String[0]);
                    break;
                }
                case "sources": {
                    if (r.peek() != JsonToken.BEGIN_OBJECT) {
                        r.skipValue();
                        break;
                    }
                    r.beginObject();
                    while (r.hasNext()) {
                        if (r.nextName().equals("streams")) {
                            String[] urls = strArray(r);
                            if (urls != null) java.util.Collections.addAll(e.urls, urls);
                        } else r.skipValue();
                    }
                    r.endObject();
                    break;
                }
                default: r.skipValue();
            }
        }
        return e;
    }

    /** The lists by country and category, named in the menu language. */
    static Data arrange(Catalog catalog) {
        Map<String, String[]> countries = catalog.countries;
        Map<String, String> names = new HashMap<>();
        for (Map.Entry<String, String[]> e : countries.entrySet()) names.put(e.getKey(), e.getValue()[0]);
        I18n.catalogCountryNames(names);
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
        for (Map.Entry<String, List<Channel>> e : byCountry.entrySet()) {
            String code = e.getKey();
            if (code.equals(UNSORTED)) {
                countryGroups.add(new Group(Group.COUNTRY, code, "🌐  " + I18n.t("Other / unsorted"), e.getValue().size()));
                continue;
            }
            String[] cn = countries.get(code);
            String name = I18n.country(code, cn != null ? cn[0] : code);
            String flag = cn != null && cn[1] != null ? cn[1] : Util.flag(code);
            countryGroups.add(new Group(Group.COUNTRY, code, flag + "  " + name, e.getValue().size()));
        }
        Collections.sort(countryGroups, (a, b) -> I18n.compare(a.name(), b.name()));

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
        DataFile.write(file, CATALOG_FORMAT, signature, out -> {
            out.writeInt(c.countries.size());
            for (Map.Entry<String, String[]> e : c.countries.entrySet()) {
                DataFile.put(out, e.getKey());
                DataFile.put(out, e.getValue()[0]);
                DataFile.put(out, e.getValue()[1]);
            }
            out.writeInt(c.categoryNames.size());
            for (Map.Entry<String, String> e : c.categoryNames.entrySet()) {
                DataFile.put(out, e.getKey());
                DataFile.put(out, e.getValue());
            }
            out.writeInt(c.all.size());
            for (Channel ch : c.all) DataFile.putChannel(out, ch);
        });
    }

    /** @throws IOException when there is none, or it was made from other downloads */
    static Catalog read(File file, String signature) throws IOException {
        return DataFile.read(file, CATALOG_FORMAT, signature, in -> {
            Map<String, String> same = new HashMap<>(); // one copy of values that repeat
            Catalog c = new Catalog();
            for (int n = in.readInt(); n > 0; n--) {
                c.countries.put(DataFile.get(in, same), new String[]{DataFile.get(in, null), DataFile.get(in, null)});
            }
            for (int n = in.readInt(); n > 0; n--) c.categoryNames.put(DataFile.get(in, same), DataFile.get(in, null));
            for (int n = in.readInt(); n > 0; n--) c.all.add(DataFile.getChannel(in, false, same));
            return c;
        });
    }

    private static final java.util.regex.Pattern PLAIN_FEED = java.util.regex.Pattern.compile("[SFUH]?H?D|4K");

    private static List<Channel> list(Map<String, List<Channel>> m, String key) {
        List<Channel> l = m.get(key);
        if (l == null) {
            l = new ArrayList<>();
            m.put(key, l);
        }
        return l;
    }

    /** Downloaded, or found unchanged on the server, within the Refresh lists interval. */
    static boolean fresh(File f) {
        long at = Http.checkedAt(f);
        // An optional list that couldn't be had is asked for again with the rest, not at every start.
        if (optional(f.getName())) at = Math.max(at, tried(f).lastModified());
        return System.currentTimeMillis() - at < maxAgeMs;
    }

    /** @param force downloaded in full in any case (Refresh channel list), which also repairs a damaged copy */
    static File fetch(String from, String name, File dir, boolean force, Progress p) throws IOException {
        File f = new File(dir, name);
        if (!force && fresh(f)) return f;
        p.update(I18n.f("Downloading the channel list (%s)…", name));
        boolean extra = extraList(name);
        try {
            Http.download(extra ? ExtraChannels.url(from, name) : from + name, f, !force);
        } catch (IOException e) {
            if (optional(name)) Util.succeeds(() -> touch(tried(f)));
            if (f.exists()) return f; // fall back to the stale copy
            throw e;
        }
        return f;
    }

    private static void touch(File f) throws IOException {
        if (!f.exists()) new FileOutputStream(f).close();
        if (!f.setLastModified(System.currentTimeMillis())) throw new IOException("Can't note the time on " + f);
    }

    private static java.util.concurrent.Callable<Void> parse(File f, ObjectHandler h) {
        return () -> {
            forEachObject(f, h);
            return null;
        };
    }

    /**
     * A list that can't be read (cut short, damaged) is downloaded in full the next time; see {@link Http#forget}.
     * An optional one is kept as it came, to be asked for again with the rest: what only adds to the catalog
     * isn't downloaded and merged again at every start because its makers changed how it's written.
     */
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
        } catch (IOException | RuntimeException e) {
            if (!optional(f.getName())) Http.forget(f);
            throw e instanceof IOException ? (IOException) e : new IOException("Unreadable " + f.getName(), e);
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
