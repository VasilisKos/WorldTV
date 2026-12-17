package app.worldtv;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Locale;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight HTTP server for the home network, running while WorldTV is on screen.
 *
 * Another TV can find this one and ask to send or receive a setup (see TvSync): nothing is sent or replaced
 * until someone chooses Allow on this TV. The companion website (settings, own channels, backup and
 * diagnostics) answers only devices on the home network.
 */
final class BackupServer {
    static final int DEFAULT_PORT = 8765;
    private static final int MAX_LINE_BYTES = 8192;
    private static final int MAX_HEADERS = 64;
    /** The largest setup taken or sent: by the website, and between TVs in both directions. */
    static final int MAX_BODY_BYTES = 8 * 1024 * 1024;
    private static final long ACCEPT_RETRY_MS = 250;
    /** The companion website's address; its requests are below it. */
    static final String PAGE = "/worldtv";

    private final SharedPreferences prefs;
    private final Runnable onRestored;
    private volatile ServerSocket server;
    private volatile ExecutorService workers;
    private volatile boolean running;
    private int port = DEFAULT_PORT;

    private final BackupRestore restore;
    private final SyncHost host;
    private final AtomicBoolean asking = new AtomicBoolean();
    private final AtomicBoolean finding = new AtomicBoolean();
    private final AtomicReference<TvSync.Call> copying = new AtomicReference<>();
    private volatile List<TvSync.Peer> peers = Collections.emptyList();

    boolean copying() {
        return copying.get() != null;
    }

    /** The screen of this TV, as another TV sees it. Called on the server's threads. */
    interface SyncHost {
        String name();

        String model();

        String version();

        List<TvSync.Peer> findTvs();

        boolean prepareCopy() throws IOException;

        /** Shows the question; whoever answers calls settle(). */
        void ask(TvSync.Question q);

        /** The question went away without an answer. */
        void dismiss(TvSync.Question q);
    }

    BackupServer(SharedPreferences prefs, BackupRestore restore, SyncHost host, Runnable onRestored) {
        this.host = host;
        this.restore = restore;
        this.prefs = prefs;
        this.onRestored = onRestored;
    }

    /** Settings and own channels, for the companion website; null while not set. Called on the server's threads. */
    volatile Site site;

    interface Site {
        /** Change whenever the website should ask again, for each part it shows. */
        Revisions revisions();

        String settings() throws IOException;
        String stats() throws IOException;
        String library() throws IOException;

        boolean set(String id, String value) throws IOException;

        boolean run(String id) throws IOException;

        String channels() throws IOException;

        int add(boolean radio, java.util.List<Channel> found) throws IOException;

        boolean remove(String key) throws IOException;
    }

    /**
     * Where the website's two parts are at: Settings and My channels. The page asks again only for a part whose
     * revision moved. Settings show Recent and the groups only as two counts, so those count only when a count does.
     */
    static final class Revisions {
        private final java.util.concurrent.atomic.AtomicLong settings, channels;
        /**
         * Changed since the page last asked: the revision moves once when it's next read, so however many changes come
         * between two looks (a setting and its row, "Checking…" then "Up to date"), the page fetches once.
         */
        private final AtomicBoolean settingsDirty = new AtomicBoolean(), channelsDirty = new AtomicBoolean();
        /** The counts of Recent and of groups the settings last showed; -1: not known yet. */
        private int recents = -1, groups = -1;

        Revisions(long start) {
            settings = new java.util.concurrent.atomic.AtomicLong(start);
            channels = new java.util.concurrent.atomic.AtomicLong(start);
        }

        void settingsChanged() {
            settingsDirty.set(true);
        }

        void channelsChanged() {
            channelsDirty.set(true);
        }

        long settings() {
            return read(settings, settingsDirty);
        }

        long channels() {
            return read(channels, channelsDirty);
        }

        private static long read(java.util.concurrent.atomic.AtomicLong revision, AtomicBoolean dirty) {
            return dirty.getAndSet(false) ? revision.incrementAndGet() : revision.get();
        }

        /** Notes the counts Settings show now; returns whether they differ from the ones before. */
        synchronized boolean counts(int recentCount, int groupCount) {
            boolean changed = recentCount != recents || groupCount != groups;
            recents = recentCount;
            groups = groupCount;
            return changed;
        }

        /**
         * A stored preference changed (key null: all of them were cleared). For "recents" and "groups", the counts
         * Settings show for them now.
         */
        void stored(String key, int recentCount, int groupCount) {
            if (key == null) {
                settingsChanged();
                channelsChanged();
            } else if (key.startsWith("set_")) {
                settingsChanged();
            } else if (key.equals("custom")) {
                channelsChanged();
            } else if ((key.equals("recents") || key.equals("groups")) && counts(recentCount, groupCount)) {
                settingsChanged();
            }
        }

        /** What /status answers: both revisions, settings first. */
        String status() {
            return settings() + " " + channels();
        }
    }

    /** Opens the app's own icon, for the page; null while not set. */
    volatile java.util.function.Supplier<InputStream> icon;

    private byte[] iconBytes() {
        java.util.function.Supplier<InputStream> source = icon;
        if (source == null) return null;
        try (InputStream in = source.get()) {
            return Util.readAll(in, MAX_BODY_BYTES);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    int start() throws IOException {
        return start(DEFAULT_PORT);
    }

    /** @param preferred the port to listen on, if it is free (0: any free one) */
    int start(int preferred) throws IOException {
        stop();
        ServerSocket ss;
        try {
            ss = new ServerSocket(preferred);
        } catch (IOException e) {
            ss = new ServerSocket(0);
        }
        final ServerSocket bound = ss;
        final ExecutorService pool = Executors.newFixedThreadPool(4);
        server = bound;
        workers = pool;
        port = bound.getLocalPort();
        running = true;
        Thread t = new Thread(() -> {
            // Its own socket decides: a later start() sets `running` again for another one.
            while (running && !bound.isClosed()) {
                try {
                    Socket sock = bound.accept();
                    try {
                        pool.execute(() -> handle(sock));
                    } catch (RejectedExecutionException e) {
                        try {
                            sock.close();
                        } catch (IOException ignored) {
                        }
                    }
                } catch (IOException e) {
                    if (!running || bound.isClosed()) break;
                    try {
                        Thread.sleep(ACCEPT_RETRY_MS); // out of sockets, for one: no busy loop meanwhile
                    } catch (InterruptedException interrupted) {
                        break;
                    }
                }
            }
        }, "wtv-backup");
        t.setDaemon(true);
        t.start();
        return port;
    }

    /** The companion website's address on the home network, or null while it can't be reached. */
    String address() {
        return address(localIp());
    }

    /** The same, for this TV's address already looked up (localIp()): the network isn't listed again. */
    String address(String ip) {
        return ip != null && running() ? "http://" + ip + ":" + port() + PAGE : null;
    }

    boolean running() {
        return running;
    }

    void stop() {
        running = false;
        peers = Collections.emptyList();
        TvSync.Call activeCopy = copying.getAndSet(null);
        if (activeCopy != null) new Thread(activeCopy::cancel, "wtv-cancel").start();
        ServerSocket ss = server;
        server = null;
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException ignored) {
            }
        }
        ExecutorService pool = workers;
        workers = null;
        if (pool != null) pool.shutdownNow();
    }

    int port() {
        return port;
    }

    /**
     * The TV's address has to be used as a number: a site elsewhere could otherwise point its own name at
     * this TV and read the answers.
     */
    private static boolean isTvAddress(String host) {
        if (host == null) return false;
        int colon = host.indexOf(':');
        String name = (colon < 0 ? host : host.substring(0, colon)).trim();
        return name.equalsIgnoreCase("localhost") || TvSync.isIpv4(name);
    }

    private static boolean isSameOrigin(String origin, String host) {
        if (origin == null || origin.isEmpty()) return true;
        if (host == null || host.isEmpty()) return false;
        try {
            URL u = new URL(origin);
            String originHost = u.getHost();
            if (u.getPort() != -1) originHost += ":" + u.getPort();
            return originHost.equalsIgnoreCase(host.trim());
        } catch (Exception e) {
            return false;
        }
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
            try {
                serve(s);
            } catch (RuntimeException | StackOverflowError e) {
                // A request this TV can't make sense of (JSON nested thousands deep, for one) is refused: it
                // must never close WorldTV.
                Diagnostics.log("A request from the home network was refused: " + e.getClass().getSimpleName());
                writeResponse(s.getOutputStream(), "400 Bad Request", "text/plain", "",
                        "Bad request".getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
        }
    }

    private void serve(Socket s) throws IOException {
        {
            s.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                writeResponse(out, "400 Bad Request", "text/plain", "", "Bad request".getBytes(StandardCharsets.UTF_8));
                return;
            }
            String method = parts[0];
            String rawTarget = parts[1];
            int qIdx = rawTarget.indexOf('?');
            String path = qIdx >= 0 ? rawTarget.substring(0, qIdx) : rawTarget;
            int contentLength = 0;
            boolean fromPage = false;
            String origin = null;
            String hostHeader = null;
            String contentType = null;
            boolean fromTv = false;
            String line;
            int headerCount = 0;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                if (++headerCount > MAX_HEADERS) {
                    writeResponse(out, "431 Request Header Fields Too Large", "text/plain", "",
                            "Too many headers".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String name = line.substring(0, colon).trim();
                    String val = line.substring(colon + 1).trim();
                    if (name.equalsIgnoreCase("Content-Length")) {
                        try {
                            contentLength = Integer.parseInt(val);
                        } catch (NumberFormatException ignored) {
                            contentLength = -1;
                        }
                    } else if (name.equalsIgnoreCase("X-WorldTV-Page")) {
                        fromPage = true;
                    } else if (name.equalsIgnoreCase(TvSync.HEADER)) {
                        fromTv = true;
                    } else if (name.equalsIgnoreCase("Origin")) {
                        origin = val;
                    } else if (name.equalsIgnoreCase("Host")) {
                        hostHeader = val;
                    } else if (name.equalsIgnoreCase("Content-Type")) {
                        contentType = val;
                    }
                }
            }
            // This TV's own address on the network the request came in on: no need to list the network's interfaces.
            String self = s.getLocalAddress().getHostAddress();
            if (TvSync.HELLO.equals(path) || TvSync.OFFER.equals(path) || TvSync.REQUEST.equals(path)) {
                // Browsers send Origin with every POST, and can't add the header to a request of their own.
                if (host == null || !fromTv || origin != null || !TvSync.isHomeNetwork(s.getInetAddress(), self)) {
                    writeJson(out, "403 Forbidden", "{\"ok\":false}");
                } else {
                    handleSync(s, in, out, method, path, contentType, contentLength);
                }
                return;
            }
            boolean get = "GET".equals(method), post = "POST".equals(method);
            if (!TvSync.isHomeNetwork(s.getInetAddress(), self) || !isTvAddress(hostHeader)
                    || !isSameOrigin(origin, hostHeader)) {
                writeJson(out, "403 Forbidden", "{\"ok\":false}");
                return;
            }
            if (get && "/".equals(path)) {
                writeResponse(out, "302 Found", "text/plain", "Location: " + PAGE + "\r\n", new byte[0]);
                return;
            }
            if (get && (PAGE.equals(path) || (PAGE + "/").equals(path))) {
                // Like Rewind's, it works whenever the app is on screen, for devices on the home network.
                writeResponse(out, "200 OK", "text/html; charset=utf-8", "X-Frame-Options: DENY\r\n",
                        CompanionPage.HTML.getBytes(StandardCharsets.UTF_8));
                return;
            }
            if (get && ((PAGE + "/icon.png").equals(path) || "/favicon.ico".equals(path))) {
                byte[] png = iconBytes();
                if (png != null) writeResponse(out, "200 OK", "image/png", "", png);
                else writeResponse(out, "404 Not Found", "text/plain", "", new byte[0]);
                return;
            }
            if (get && (PAGE + "/status").equals(path)) { // the page asks every few seconds whether the TV is still there
                Site now = site;
                writeResponse(out, "200 OK", "text/plain", "",
                        (now == null ? "" : now.revisions().status()).getBytes(StandardCharsets.UTF_8));
                return;
            }
            String route = path.startsWith(PAGE + "/") ? path.substring(PAGE.length()) : "";
            boolean backup = get && "/backup.json".equals(route), restoring = post && "/restore".equals(route);
            boolean report = get && "/diagnostics.txt".equals(route), summary = get && "/diagnostics.json".equals(route);
            boolean clear = post && "/diagnostics/clear".equals(route);
            Site web = site;
            boolean sync = post && host != null && (route.equals("/sync/find")
                    || route.equals("/sync/copy") || route.equals("/sync/cancel"));
            boolean data = web != null && (get ? route.equals("/stats.json") || route.equals("/library.json")
                    || route.equals("/settings.json") || route.equals("/channels.json")
                    : post && (route.equals("/settings/set") || route.equals("/settings/run")
                            || route.equals("/channels/add") || route.equals("/channels/remove")));
            if (!backup && !restoring && !report && !summary && !clear && !data && !sync) {
                writeResponse(out, "404 Not Found", "text/plain", "", "Not found".getBytes(StandardCharsets.UTF_8));
                return;
            }
            // Another site can't add this header to a request without asking first, which is never allowed.
            if (!fromPage) {
                writeJson(out, "403 Forbidden", "{\"ok\":false}");
                return;
            }
            if (sync) {
                String body = readJson(in, out, contentType, contentLength);
                if (body != null) handleWebsiteSync(out, route, body);
            } else if (data) {
                String body = null;
                if (post && (body = readJson(in, out, contentType, contentLength)) == null) return;
                handleSite(web, out, route, body);
            } else if (backup) {
                writeBackup(out, exportBackup(prefs).getBytes(StandardCharsets.UTF_8));
            } else if (report) {
                writeResponse(out, "200 OK", "text/plain; charset=utf-8",
                        "Content-Disposition: attachment; filename=\"worldtv-diagnostics.txt\"\r\n",
                        Diagnostics.report().getBytes(StandardCharsets.UTF_8));
            } else if (summary) {
                String json;
                try {
                    json = Diagnostics.summary().toString();
                } catch (JSONException e) {
                    writeJson(out, "500 Internal Server Error", "{\"ok\":false}");
                    return;
                }
                writeJson(out, "200 OK", json);
            } else if (clear) {
                Diagnostics.clear();
                writeJson(out, "200 OK", "{\"ok\":true}");
            } else {
                String json = readJson(in, out, contentType, contentLength);
                if (json == null) return;
                try {
                    restore.apply(json);
                } catch (IOException e) {
                    writeResponse(out, "500 Internal Server Error", "application/json", "",
                            "{\"ok\":false}".getBytes(StandardCharsets.UTF_8));
                    return;
                } catch (JSONException e) {
                    writeResponse(out, "400 Bad Request", "application/json", "",
                            "{\"ok\":false,\"error\":\"Invalid backup file\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                try {
                    writeResponse(out, "200 OK", "application/json", "", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
                } finally {
                    if (onRestored != null) onRestored.run();
                }
            }
        }
    }

    /** The browser chooses a TV discovered by this app. The two TVs exchange the setup directly. */
    private void handleWebsiteSync(OutputStream out, String route, String body) throws IOException {
        boolean restored = false;
        try {
            JSONObject request = new JSONObject(body);
            if (route.equals("/sync/find")) {
                if (!finding.compareAndSet(false, true)) {
                    syncResult(out, "busy");
                    return;
                }
                String reply;
                try {
                    List<TvSync.Peer> found = host.findTvs();
                    JSONArray rows = new JSONArray();
                    for (TvSync.Peer peer : found) {
                        rows.put(new JSONObject().put("id", peer.id).put("name", peer.name)
                                .put("model", peer.model).put("groups", peer.groups).put("address", peer.ip));
                    }
                    if (!running || Thread.currentThread().isInterrupted()) return;
                    peers = found;
                    reply = new JSONObject().put("name", host.name()).put("peers", rows).toString();
                } finally {
                    finding.set(false); // over before the reply goes out: the page may look again the moment it has it
                }
                writeJson(out, "200 OK", reply);
                return;
            }
            if (route.equals("/sync/cancel")) {
                TvSync.Call call = copying.getAndSet(null);
                if (call != null) call.cancel();
                syncResult(out, call == null ? "finished" : "cancelled");
                return;
            }
            String id = request.getString("id"), direction = request.getString("direction");
            boolean send = direction.equals("send");
            if (!send && !direction.equals("copy")) throw new JSONException("Unknown direction");
            TvSync.Peer target = null;
            for (TvSync.Peer p : peers) if (id.equals(p.id)) target = p;
            if (target == null) {
                syncResult(out, "missing");
                return;
            }
            if (!asking.compareAndSet(false, true)) {
                syncResult(out, "busy");
                return;
            }
            TvSync.Call call = new TvSync.Call();
            copying.set(call);
            String status;
            try {
                status = copyWith(call, target, send);
                restored = !send && "done".equals(status);
            } finally {
                // Over before the reply goes out: the page may start another copy the moment it has it.
                copying.compareAndSet(call, null);
                asking.set(false);
            }
            try {
                syncResult(out, status);
            } finally {
                if (restored && onRestored != null) onRestored.run();
            }
        } catch (JSONException invalid) {
            writeJson(out, "400 Bad Request", ok(false));
        }
    }

    /** Copies to or from another TV for the website: the result to answer with (done, busy, cancelled, failed…). */
    private String copyWith(TvSync.Call call, TvSync.Peer target, boolean send) throws IOException, JSONException {
        if (!running || !host.prepareCopy()) return "busy";
        TvSync.Result result = call.send(target, host.name(), send ? new JSONObject(exportBackup(prefs)) : null);
        if (!copying.compareAndSet(call, null) || !running) return "cancelled";
        if (!send && result == TvSync.Result.DONE) {
            try {
                restore.apply(call.backup);
            } catch (JSONException | IOException invalid) {
                result = TvSync.Result.FAILED;
            }
        }
        return result.name().toLowerCase(Locale.ROOT);
    }

    private static void syncResult(OutputStream out, String status) throws IOException {
        writeJson(out, "200 OK", result(status));
    }

    /** What another TV is told of its call: {"result": status}. */
    private static String result(String status) {
        return "{\"result\":\"" + status + "\"}";
    }

    /** The JSON sent with a request, or null after answering that it's no good. */
    /** Whether a JSON body of an allowed size is coming; answers the request itself when not. */
    private static boolean jsonComing(OutputStream out, String contentType, int contentLength, int max) throws IOException {
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            writeJson(out, "415 Unsupported Media Type", "{\"ok\":false,\"error\":\"JSON content type required\"}");
            return false;
        }
        if (contentLength <= 0 || contentLength > max) {
            writeJson(out, "400 Bad Request", "{\"ok\":false,\"error\":\"Invalid size\"}");
            return false;
        }
        return true;
    }

    private static String readJson(InputStream in, OutputStream out, String contentType, int contentLength) throws IOException {
        if (!jsonComing(out, contentType, contentLength, MAX_BODY_BYTES)) return null;
        byte[] buf = readExact(in, contentLength);
        if (buf.length != contentLength) {
            writeJson(out, "400 Bad Request", "{\"ok\":false,\"error\":\"Incomplete upload\"}");
            return null;
        }
        return new String(buf, StandardCharsets.UTF_8);
    }

    /** Settings and own channels. */
    private static void handleSite(Site web, OutputStream out, String route, String body) throws IOException {
        String answer;
        try {
            JSONObject o = body == null ? null : new JSONObject(body);
            switch (route) {
                case "/stats.json":
                    answer = web.stats();
                    break;
                case "/library.json":
                    answer = web.library();
                    break;
                case "/settings.json":
                    answer = web.settings();
                    break;
                case "/channels.json":
                    answer = web.channels();
                    break;
                case "/settings/set":
                    answer = ok(web.set(o.getString("id"), o.getString("value")));
                    break;
                case "/settings/run":
                    answer = ok(web.run(o.getString("id")));
                    break;
                case "/channels/remove":
                    answer = ok(web.remove(o.getString("key")));
                    break;
                default:
                    answer = addChannels(web, o);
                    break;
            }
        } catch (JSONException e) {
            writeJson(out, "400 Bad Request", "{\"ok\":false}");
            return;
        } catch (IOException e) { // the screen didn't answer in time
            writeJson(out, "500 Internal Server Error", "{\"ok\":false}");
            return;
        }
        writeJson(out, "200 OK", answer);
    }

    private static String ok(boolean done) {
        return "{\"ok\":" + done + "}";
    }

    /** From a link, or from the text of a playlist file. */
    private static String addChannels(Site web, JSONObject o) throws JSONException, IOException {
        boolean radio = o.optBoolean("radio");
        String name = o.optString("name").trim(), link = o.optString("link").trim();
        if (name.length() > 120) name = name.substring(0, 120);
        java.util.List<Channel> found = null;
        if (o.has("playlist")) {
            String text = o.getString("playlist");
            // A stream's own list of pieces has no channels in it.
            if (!text.contains("#EXT-X-")) found = Customs.parsePlaylist(radio, name, "", text);
        } else {
            if (!Customs.isLink(link)) return "{\"ok\":false,\"error\":\"link\"}";
            try {
                found = Customs.resolve(radio, name, link);
            } catch (IOException | RuntimeException e) {
                found = null;
            }
        }
        if (found == null || found.isEmpty()) return "{\"ok\":false,\"error\":\"" + (o.has("playlist") ? "file" : "read") + "\"}";
        return new JSONObject().put("ok", true).put("added", web.add(radio, found)).put("name", found.get(0).name).toString();
    }

    private static void writeJson(OutputStream out, String status, String json) throws IOException {
        writeResponse(out, status, "application/json; charset=utf-8", "", json.getBytes(StandardCharsets.UTF_8));
    }

    /** Another TV: says who this TV is, or asks on screen and then takes or hands over the setup. */
    private void handleSync(Socket s, InputStream in, OutputStream out, String method, String path,
                            String contentType, int contentLength) throws IOException {
        if ("GET".equals(method) && TvSync.HELLO.equals(path)) {
            try {
                writeJson(out, "200 OK", new JSONObject()
                        .put("app", "WorldTV")
                        .put("id", TvSync.SELF_ID)
                        .put("name", host.name())
                        .put("model", host.model())
                        .put("version", host.version())
                        .put("groups", Util.array(prefs.getString("groups", "[]")).length())
                        .toString());
            } catch (JSONException e) {
                writeJson(out, "500 Internal Server Error", "{\"ok\":false}");
            }
            return;
        }
        boolean offer = TvSync.OFFER.equals(path);
        if (!"POST".equals(method) || (!offer && !TvSync.REQUEST.equals(path))) {
            writeJson(out, "404 Not Found", "{\"ok\":false}");
            return;
        }
        if (!jsonComing(out, contentType, contentLength, offer ? MAX_BODY_BYTES : MAX_LINE_BYTES)) return;
        if (!asking.compareAndSet(false, true)) { // one question at a time
            writeJson(out, "409 Conflict", "{\"ok\":false}");
            return;
        }
        SyncReply reply;
        try {
            reply = askOnScreen(s, in, offer, contentLength);
        } finally {
            // Over before the reply goes out: the other TV may ask again the moment it has it.
            asking.set(false);
        }
        if (reply == null) return; // the other TV hung up
        try {
            writeJson(out, reply.status, reply.json);
        } finally {
            if (reply.restored && onRestored != null) onRestored.run();
        }
    }

    /** What to tell another TV, and whether its setup was taken. */
    private static final class SyncReply {
        final String status, json;
        final boolean restored;

        SyncReply(String status, String json, boolean restored) {
            this.status = status;
            this.json = json;
            this.restored = restored;
        }

        static SyncReply ok(String json) {
            return new SyncReply("200 OK", json, false);
        }
    }

    /** Asks on screen and acts on the answer; null when the other TV hung up meanwhile. */
    private SyncReply askOnScreen(Socket s, InputStream in, boolean offer, int contentLength) throws IOException {
        String backup = null;
        TvSync.Question q;
        try {
            byte[] body = readExact(in, contentLength);
            if (body.length != contentLength) throw new JSONException("Incomplete");
            JSONObject o = new JSONObject(new String(body, StandardCharsets.UTF_8));
            if (offer) {
                JSONObject b = o.getJSONObject("backup");
                if (!"WorldTV".equals(b.optString("app"))) throw new JSONException("Not a WorldTV backup");
                backup = b.toString();
            }
            q = new TvSync.Question(offer, TvSync.cleanName(o.optString("from"), s.getInetAddress().getHostAddress()));
        } catch (JSONException e) {
            return new SyncReply("400 Bad Request", "{\"ok\":false}", false);
        }
        host.ask(q);
        boolean gone = false;
        long until = System.nanoTime() + TvSync.ANSWER_SECONDS * 1_000_000_000L;
        s.setSoTimeout(300);
        while (running && !gone && !q.settled() && System.nanoTime() < until) {
            try {
                gone = in.read() == -1; // cancelled on the other TV
            } catch (SocketTimeoutException stillWaiting) {
                // the other TV is waiting for the answer
            } catch (IOException e) {
                gone = true;
            }
        }
        Boolean answer = q.close();
        if (answer == null) {
            host.dismiss(q);
            return gone ? null : SyncReply.ok(result("timeout"));
        }
        if (!answer) return SyncReply.ok(result("declined"));
        if (!offer) return SyncReply.ok("{\"result\":\"done\",\"backup\":" + exportBackup(prefs) + "}");
        try {
            restore.apply(backup);
        } catch (IOException | JSONException e) {
            return new SyncReply("500 Internal Server Error", "{\"ok\":false}", false);
        }
        return new SyncReply("200 OK", result("done"), true);
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') buf.write(b);
            if (buf.size() > MAX_LINE_BYTES) throw new IOException("Header line too long");
        }
        return b == -1 && buf.size() == 0 ? null : buf.toString("UTF-8");
    }

    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int pos = 0;
        while (pos < len) {
            int n = in.read(buf, pos, len - pos);
            if (n < 0) break;
            pos += n;
        }
        if (pos == len) return buf;
        byte[] slim = new byte[pos];
        System.arraycopy(buf, 0, slim, 0, pos);
        return slim;
    }

    private static void writeResponse(OutputStream out, String status, String contentType, String extraHeaders, byte[] body)
            throws IOException {
        String header = "HTTP/1.1 " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + extraHeaders
                + "Connection: close\r\n\r\n";
        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    static void writeBackup(OutputStream out, byte[] body) throws IOException {
        if (body.length > MAX_BODY_BYTES) {
            writeJson(out, "413 Payload Too Large", ok(false));
            return;
        }
        writeResponse(out, "200 OK", "application/json; charset=utf-8",
                "Content-Disposition: attachment; filename=\"worldtv-backup.json\"\r\n", body);
    }

    /** Exports settings, groups, custom channels/stations, recents and stats as JSON. */
    static String exportBackup(SharedPreferences prefs) {
        JSONObject root = new JSONObject();
        try {
            root.put("app", "WorldTV");
            root.put("version", 1);
            JSONObject settings = new JSONObject();
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (k != null && k.startsWith("set_") && e.getValue() instanceof String) {
                    settings.put(k, e.getValue());
                }
            }
            root.put("settings", settings);
            if (prefs.contains("groups")) root.put("groups", Util.array(prefs.getString("groups", "[]")));
            else root.put("favorites", Util.array(prefs.getString("favorites", "[]"))); // of older versions
            root.put("custom", Util.array(prefs.getString("custom", "[]")));
            root.put("recents", Util.array(prefs.getString("recents", "[]")));
            String st = prefs.getString("stats", null);
            if (st != null && !st.isEmpty()) {
                try {
                    root.put("stats", new JSONObject(st));
                } catch (JSONException ignored) {
                }
            }
            return root.toString(); // compact: the same setup stays under the size limit for longer
        } catch (JSONException e) {
            return root.toString();
        }
    }

    /** Returns this TV's local IPv4 address (e.g. 192.168.1.20), or null if offline. */
    static String localIp() {
        try {
            String fallback = null;
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs != null && ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (ip != null && ip.startsWith("192.168.")) return ip;
                        if (fallback == null) fallback = ip;
                    }
                }
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }
}
