package app.worldtv;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * An event log and crash reports for the companion website, grouped by session: one each time WorldTV is
 * opened. Only the newest are kept, on this TV, and nothing is sent anywhere.
 * Channel names are included; stream addresses are never written down.
 */
final class Diagnostics {
    static final int KEEP_CRASHES = 10;
    static final int KEEP_SESSIONS = 20;
    /** A session that gets longer loses its oldest half. */
    static final int MAX_SESSION_BYTES = 64 * 1024;
    private static final long MAX_LOG_BYTES = 512 * 1024; // all sessions together
    /** Back on screen sooner than this, it's still the same session. */
    private static final long SAME_SESSION_MS = 10 * 60_000;
    private static final int MAX_REPORT_CHARS = 64 * 1024;
    private static final int MAX_READ_BYTES = 512 * 1024;
    private static final int RECENT = 60;

    private static File dir;
    private static Context app;
    private static ExecutorService writer;
    private static File session; // this one's events
    private static long lastStamp; // the newest session's or crash report's name
    private static long offScreenSince;
    private static final ArrayDeque<String> recent = new ArrayDeque<>();

    private Diagnostics() {}

    /** Once, as early as possible. A crash is saved, then handled by Android as usual. */
    static synchronized void install(Context context) {
        if (app != null) return;
        app = context.getApplicationContext();
        open(new File(app.getFilesDir(), "diagnostics"));
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                saveCrash(t.getName(), e);
            } catch (Throwable ignored) {
            }
            if (before != null) before.uncaughtException(t, e);
        });
        log("Started");
    }

    /** Where the files go; the folder is made when there is something to write. */
    static synchronized void open(File folder) {
        dir = folder;
        newSession();
        if (writer == null) {
            writer = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "wtv-log");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
        }
    }

    private static synchronized void newSession() {
        session = new File(dir, "session-" + stamp() + ".txt");
        recent.clear();
    }

    /**
     * Names a session or crash report: the time, or just after the last one if that's not later.
     * Two in one millisecond would share a file, and the order the website shows them in comes from these.
     */
    private static synchronized long stamp() {
        return lastStamp = Math.max(System.currentTimeMillis(), lastStamp + 1);
    }

    static synchronized void onScreen() {
        if (dir != null && offScreenSince > 0 && System.currentTimeMillis() - offScreenSince > SAME_SESSION_MS) newSession();
        offScreenSince = 0;
        log("On screen");
    }

    static synchronized void offScreen() {
        offScreenSince = System.currentTimeMillis();
        log("Off screen");
    }

    static void log(String event) {
        log(event, null);
    }

    /** @param channel the channel it happened on, or null */
    static void log(String event, String channel) {
        String line = time(System.currentTimeMillis()) + "\t" + oneLine(redact(event))
                + (channel == null || channel.isEmpty() ? "" : "  [" + oneLine(channel) + "]");
        synchronized (Diagnostics.class) {
            if (dir == null) return;
            if (recent.size() >= RECENT) recent.removeFirst();
            recent.addLast(line);
            File file = session;
            writer.execute(() -> append(file, line + "\n"));
        }
    }

    private static String oneLine(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String time(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(ms));
    }

    private static synchronized void append(File file, String line) {
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        try {
            if (!file.exists()) {
                line = VERSION + version() + "\n" + line;
                trim();
            } else if (file.length() > MAX_SESSION_BYTES) {
                String all = read(file);
                int half = all.indexOf('\n', all.length() / 2) + 1;
                write(file, VERSION + version() + "\n" + time(System.currentTimeMillis()) + "\t(older events removed)\n"
                        + all.substring(half), false);
            }
            write(file, line, true);
        } catch (IOException ignored) {
        }
    }

    private static final String VERSION = "WorldTV\t";

    private static void write(File file, String text, boolean add) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file, add)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Makes room for a new session. */
    private static void trim() {
        File[] all = files("session-");
        long total = 0;
        for (int i = 0; i < all.length; i++) {
            total += all[i].length();
            if (i >= KEEP_SESSIONS - 1 || total > MAX_LOG_BYTES - MAX_SESSION_BYTES) //noinspection ResultOfMethodCallIgnored
                all[i].delete();
        }
    }

    private static final Pattern ADDRESS = Pattern.compile("(?i)\\b[a-z][a-z0-9+.-]*://[^\\s\"'<>\\])]+");
    private static final Pattern HOST = Pattern.compile("(?i)\\b(host(?:name)?[ =:]+\"?|connect(?:ion)? to /?)[^\\s\",]+");
    private static final Pattern IP = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?\\b");

    /** Takes out web addresses, server names and IP addresses: they can hold private keys or tell what was watched. */
    static String redact(String s) {
        if (s == null) return "";
        s = ADDRESS.matcher(s).replaceAll("(address)");
        s = HOST.matcher(s).replaceAll("$1(server)");
        return IP.matcher(s).replaceAll("(ip)");
    }

    // ------------------------------------------------------------------ crashes

    static void saveCrash(String thread, Throwable e) throws IOException {
        File folder;
        String before;
        long now;
        synchronized (Diagnostics.class) {
            folder = dir;
            now = stamp(); // after this session's start, so it belongs to it
            before = String.join("\n", recent).replace('\t', ' ');
        }
        if (folder == null || (!folder.isDirectory() && !folder.mkdirs())) return;
        StringWriter trace = new StringWriter();
        e.printStackTrace(new PrintWriter(trace, true));
        String cause = redact(trace.toString());
        if (cause.length() > MAX_REPORT_CHARS) cause = cause.substring(0, MAX_REPORT_CHARS) + "\n…";
        String text = "Time: " + time(now) + "\n" + "WorldTV: " + version() + "\n" + "Device: " + device() + "\n"
                + "Thread: " + thread + "\n\n" + cause.trim() + "\n\nBefore the crash:\n" + before + "\n";
        write(new File(folder, "crash-" + now + ".txt"), text, false);
        File[] all = crashes();
        for (int i = KEEP_CRASHES; i < all.length; i++) //noinspection ResultOfMethodCallIgnored
            all[i].delete();
    }

    static File[] crashes() {
        return files("crash-");
    }

    /** Newest first. */
    private static File[] files(String prefix) {
        File folder = dir;
        File[] f = folder == null ? null : folder.listFiles((d, n) -> n.startsWith(prefix) && n.endsWith(".txt"));
        if (f == null) return new File[0];
        Arrays.sort(f, (a, b) -> Long.compare(timeOf(b), timeOf(a)));
        return f;
    }

    /** From the file's name. */
    private static long timeOf(File f) {
        String n = f.getName();
        try {
            return Long.parseLong(n.substring(n.indexOf('-') + 1, n.length() - ".txt".length()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Deletes the crash reports and every session's events. */
    static synchronized void clear() {
        recent.clear();
        File[] all = dir == null ? null : dir.listFiles();
        if (all != null) for (File f : all) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    // ------------------------------------------------------------------ reports

    private static String version() {
        return BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")";
    }

    private static String device() {
        return model() + ", " + android() + " (API " + Build.VERSION.SDK_INT + ")";
    }

    /** The TV's Android version, as people know it: "Android 12". */
    static String android() {
        return "Android " + Build.VERSION.RELEASE;
    }

    /** The TV's maker and model, the maker once ("Google Chromecast", not "Google Google Chromecast"). */
    static String model() {
        return modelName(Build.MANUFACTURER, Build.MODEL);
    }

    static String modelName(String maker, String model) {
        if (maker == null || maker.isEmpty()) return model;
        return model.toLowerCase(java.util.Locale.ROOT).startsWith(maker.toLowerCase(java.util.Locale.ROOT)) ? model : maker + " " + model;
    }

    private static String mb(long bytes) {
        return bytes / (1024 * 1024) + " MB";
    }

    /** One time WorldTV was open, with what happened in it. */
    private static final class Session {
        long start, end;
        String version = "", events = "";
        final List<File> crashes = new ArrayList<>();
        final List<String> exits = new ArrayList<>();
    }

    /** Newest first. Crashes from before the oldest kept session come last, in one without a start. */
    private static List<Session> sessions() {
        List<Session> out = new ArrayList<>();
        for (File f : files("session-")) {
            Session s = new Session();
            s.start = timeOf(f);
            s.end = Math.max(s.start, f.lastModified());
            StringBuilder b = new StringBuilder();
            for (String line : read(f).split("\n")) {
                if (line.startsWith(VERSION)) {
                    s.version = line.substring(VERSION.length());
                    continue;
                }
                String[] parts = line.split("\t");
                if (parts.length < 2) continue;
                b.append(parts[0]).append("  ").append(parts[1]).append('\n');
            }
            s.events = b.toString();
            out.add(s);
        }
        Session earlier = new Session();
        for (File f : crashes()) at(out, timeOf(f), earlier).crashes.add(f);
        for (Map.Entry<Long, String> e : exits().entrySet()) at(out, e.getKey(), earlier).exits.add(e.getValue());
        if (!earlier.crashes.isEmpty()) out.add(earlier);
        return out;
    }

    private static Session at(List<Session> all, long time, Session otherwise) {
        for (Session s : all) if (s.start <= time) return s;
        return otherwise;
    }

    /** What the website shows. */
    static JSONObject summary() throws JSONException {
        JSONArray list = new JSONArray();
        for (Session s : sessions()) {
            JSONArray crashes = new JSONArray();
            for (File f : s.crashes) {
                String text = read(f);
                int at = text.indexOf("\n\n");
                String headline = at < 0 ? "" : text.substring(at + 2);
                int end = headline.indexOf('\n');
                if (end >= 0) headline = headline.substring(0, end);
                crashes.put(new JSONObject().put("time", timeOf(f)).put("headline", headline).put("text", text));
            }
            list.put(new JSONObject().put("start", s.start).put("end", s.end).put("version", s.version)
                    .put("events", s.events).put("crashes", crashes).put("exits", new JSONArray(s.exits)));
        }
        return new JSONObject().put("system", system()).put("sessions", list);
    }

    /** Everything in one text file. */
    static String report() {
        StringBuilder b = new StringBuilder("WorldTV diagnostics\nMade: ").append(time(System.currentTimeMillis())).append("\n\n");
        section(b, "This TV", system());
        for (Session s : sessions()) {
            StringBuilder t = new StringBuilder(s.events);
            for (String e : s.exits) t.append("\nEnded: ").append(e).append('\n');
            for (File f : s.crashes) t.append("\n---- Crash report ----\n").append(read(f));
            section(b, s.start == 0 ? "Earlier crashes"
                    : "Session " + time(s.start) + " to " + time(s.end) + ", WorldTV " + s.version, t.toString());
        }
        section(b, "Android's log of WorldTV", systemLog());
        return b.toString();
    }

    private static void section(StringBuilder b, String title, String text) {
        b.append("==== ").append(title).append(" ====\n").append(text.trim()).append("\n\n");
    }

    private static String system() {
        StringBuilder b = new StringBuilder("WorldTV: ").append(version()).append('\n');
        Context c = app;
        if (c == null) return b.toString();
        b.append("Device: ").append(device()).append('\n');
        b.append("Build: ").append(Build.DISPLAY).append(", security patch ").append(Build.VERSION.SECURITY_PATCH).append('\n');
        b.append("Chip: ").append(Build.VERSION.SDK_INT >= 31 ? Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : Build.HARDWARE)
                .append(", ").append(Runtime.getRuntime().availableProcessors()).append(" cores, ")
                .append(String.join(" / ", Build.SUPPORTED_ABIS)).append('\n');
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        b.append("Screen: ").append(m.widthPixels).append("×").append(m.heightPixels).append(", density ").append(m.densityDpi)
                .append(output(c)).append('\n');
        b.append("Video decoders: ").append(decoders()).append('\n');
        b.append("Network: ").append(network()).append('\n');
        Runtime r = Runtime.getRuntime();
        b.append("App memory: ").append(mb(r.totalMemory() - r.freeMemory())).append(" of ").append(mb(r.maxMemory())).append('\n');
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            b.append("TV memory: ").append(mb(info.availMem)).append(" free of ").append(mb(info.totalMem))
                    .append(info.lowMemory ? " (low)" : "").append('\n');
        }
        b.append("Free storage: ").append(mb(c.getFilesDir().getUsableSpace())).append('\n');
        File lists = new File(c.getFilesDir(), "streams.json");
        b.append("Channel list: ").append(lists.exists() ? "from " + time(lists.lastModified()) : "not downloaded").append('\n');
        SharedPreferences prefs = c.getSharedPreferences("worldtv", Context.MODE_PRIVATE);
        b.append("Settings:");
        for (String key : new String[]{"lang", "stallSecs", "skipBrokenZap", "captions", "refreshHours", "startMode"}) {
            b.append(' ').append(key).append('=').append(prefs.getString("set_" + key, "default"));
        }
        return b.append('\n').toString();
    }

    /** The picture sent to the TV, which can be larger than what apps draw on. */
    private static String output(Context c) {
        DisplayManager dm = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
        Display d = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (d == null) return "";
        Display.Mode mode = d.getMode();
        return ", output " + mode.getPhysicalWidth() + "×" + mode.getPhysicalHeight() + " at " + Math.round(mode.getRefreshRate()) + " Hz";
    }

    private static String decoders; // asking takes a while, and the answer never changes

    /** Android's own decoders, which run on the processor instead of the TV's chip. */
    static boolean softwareDecoder(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("omx.google.") || n.startsWith("c2.android.");
    }

    /** The video formats this TV decodes, up to which size and whether the chip does it. */
    private static synchronized String decoders() {
        if (decoders != null) return decoders;
        Map<String, String> found = new LinkedHashMap<>();
        String[][] formats = {{"video/avc", "H.264"}, {"video/hevc", "H.265"}, {"video/x-vnd.on2.vp9", "VP9"}, {"video/av01", "AV1"}, {"video/mpeg2", "MPEG-2"}};
        try {
            for (MediaCodecInfo i : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (i.isEncoder()) continue;
                boolean software = softwareDecoder(i.getName());
                for (String type : i.getSupportedTypes()) {
                    for (String[] f : formats) {
                        if (!f[0].equalsIgnoreCase(type) || (software && found.containsKey(f[1]))) continue;
                        MediaCodecInfo.VideoCapabilities v = i.getCapabilitiesForType(type).getVideoCapabilities();
                        if (v == null) continue;
                        found.put(f[1], (v.isSizeSupported(3840, 2160) ? v.areSizeAndRateSupported(3840, 2160, 60) ? "4K60" : "4K30"
                                : v.isSizeSupported(1920, 1080) ? v.areSizeAndRateSupported(1920, 1080, 60) ? "1080p60" : "1080p30" : "720p or less")
                                + (software ? " (software)" : ""));
                    }
                }
            }
        } catch (RuntimeException e) {
            return "unknown";
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : found.entrySet()) b.append(b.length() == 0 ? "" : ", ").append(e.getKey()).append(' ').append(e.getValue());
        return decoders = b.toString();
    }

    /** Only the kind: no names or addresses. */
    private static String network() {
        List<String> kinds = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback() || !n.getInetAddresses().hasMoreElements()) continue;
                String name = n.getName();
                String kind = name.startsWith("wlan") ? "Wi-Fi" : name.startsWith("eth") ? "Ethernet" : name.startsWith("tun") ? "VPN" : null;
                if (kind != null && !kinds.contains(kind)) kinds.add(kind);
            }
        } catch (IOException | RuntimeException e) {
            return "unknown";
        }
        return kinds.isEmpty() ? "none" : String.join(" / ", kinds);
    }

    /** Android's own record of when and why the app ended: also covers freezes and low memory, which leave no crash report. */
    private static Map<Long, String> exits() {
        Map<Long, String> out = new LinkedHashMap<>();
        Context c = app;
        if (c == null || Build.VERSION.SDK_INT < 30) return out;
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return out;
        boolean frozen = false;
        try {
            for (ApplicationExitInfo i : am.getHistoricalProcessExitReasons(null, 0, KEEP_SESSIONS)) {
                StringBuilder b = new StringBuilder(time(i.getTimestamp())).append("  ").append(reason(i.getReason()));
                if (i.getDescription() != null) b.append(" · ").append(oneLine(redact(i.getDescription())));
                b.append(" · used ").append(i.getPss() / 1024).append(" MB");
                if (i.getReason() == ApplicationExitInfo.REASON_ANR && !frozen) { // the newest one's main thread
                    frozen = true;
                    try (InputStream in = i.getTraceInputStream()) {
                        String trace = in == null ? "" : read(in);
                        int at = trace.indexOf("\"main\"");
                        int end = at < 0 ? -1 : trace.indexOf("\n\n", at);
                        if (at >= 0) b.append('\n').append(redact(end < 0 ? trace.substring(at) : trace.substring(at, end)));
                    } catch (IOException ignored) {
                    }
                }
                out.put(i.getTimestamp(), b.toString());
            }
        } catch (RuntimeException ignored) {
            // some TVs refuse; the rest of the report still helps
        }
        return out;
    }

    private static String reason(int reason) {
        switch (reason) {
            case 1: return "Closed itself";
            case 2: return "Ended by a signal";
            case 3: return "Out of memory: closed by Android";
            case 4: return "Crash";
            case 5: return "Crash in native code";
            case 6: return "Stopped responding";
            case 7: return "Failed to start";
            case 8: return "Permission changed";
            case 9: return "Used too many resources";
            case 10: return "Closed by the user or an update";
            case 11: return "Stopped by the user";
            case 12: return "Something it needs closed";
            case 14: return "Frozen in the background";
            case 15: case 16: return "An update was installed";
            default: return "Other (" + reason + ")";
        }
    }

    /** An app can read its own lines without a permission. */
    private static String systemLog() {
        if (app == null) return "Not available";
        Process p = null;
        try {
            p = new ProcessBuilder("logcat", "-d", "-v", "time", "-t", "800").redirectErrorStream(true).start();
            try (InputStream in = p.getInputStream()) {
                return redact(read(in));
            }
        } catch (IOException e) {
            return "Not available";
        } finally {
            if (p != null) p.destroy();
        }
    }

    private static String read(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            return read(in);
        } catch (IOException e) {
            return "";
        }
    }

    private static String read(InputStream in) throws IOException {
        return new String(Util.readStart(in, MAX_READ_BYTES), StandardCharsets.UTF_8);
    }
}
