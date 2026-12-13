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
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Lightweight local Wi-Fi HTTP server used only while Settings → Backup & restore is open.
 * Lets a phone or computer download/upload a JSON backup, or another TV sync directly over LAN.
 * Protected by a per-session 6-digit PIN and same-origin checks to block unauthorized LAN access and CSRF.
 */
final class BackupServer {
    static final int DEFAULT_PORT = 8765;
    private static final int MAX_LINE_BYTES = 8192;
    private static final int MAX_HEADERS = 64;
    private static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
    private static final SecureRandom RNG = new SecureRandom();

    private final SharedPreferences prefs;
    private final Runnable onRestored;
    private volatile ServerSocket server;
    private volatile ExecutorService workers;
    private volatile boolean running;
    private volatile String pin = "";
    private int port = DEFAULT_PORT;

    private final BackupRestore restore;

    BackupServer(SharedPreferences prefs, BackupRestore restore, Runnable onRestored) {
        this.restore = restore;
        this.prefs = prefs;
        this.onRestored = onRestored;
    }

    int start() throws IOException {
        stop();
        ServerSocket ss;
        try {
            ss = new ServerSocket(DEFAULT_PORT);
        } catch (IOException e) {
            ss = new ServerSocket(0);
        }
        final ServerSocket bound = ss;
        final ExecutorService pool = Executors.newFixedThreadPool(4);
        server = bound;
        workers = pool;
        port = bound.getLocalPort();
        pin = String.format(Locale.ROOT, "%06d", RNG.nextInt(1_000_000));
        running = true;
        Thread t = new Thread(() -> {
            while (running) {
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
                } catch (IOException ignored) {
                    if (!running) break;
                }
            }
        }, "wtv-backup");
        t.setDaemon(true);
        t.start();
        return port;
    }

    void stop() {
        running = false;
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

    String pin() {
        return pin;
    }

    private boolean isAuthorized(String queryPin, String headerPin) {
        String expected = pin;
        if (expected == null || expected.isEmpty()) return false;
        String provided = (headerPin != null && !headerPin.isEmpty()) ? headerPin : queryPin;
        if (provided == null || provided.isEmpty()) return false;
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.trim().getBytes(StandardCharsets.UTF_8));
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

    private static String queryParam(String query, String key) {
        if (query == null || query.isEmpty()) return null;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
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
            String query = qIdx >= 0 ? rawTarget.substring(qIdx + 1) : "";
            int contentLength = 0;
            String headerPin = null;
            String origin = null;
            String host = null;
            String contentType = null;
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
                    } else if (name.equalsIgnoreCase("X-WorldTV-Pin")) {
                        headerPin = val;
                    } else if (name.equalsIgnoreCase("Origin")) {
                        origin = val;
                    } else if (name.equalsIgnoreCase("Host")) {
                        host = val;
                    } else if (name.equalsIgnoreCase("Content-Type")) {
                        contentType = val;
                    }
                }
            }
            String queryPin = queryParam(query, "pin");
            if ("GET".equals(method) && "/backup.json".equals(path)) {
                if (!isAuthorized(queryPin, headerPin)) {
                    writeResponse(out, "403 Forbidden", "application/json", "",
                            "{\"ok\":false,\"error\":\"Invalid PIN\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                byte[] body = exportBackup(prefs).getBytes(StandardCharsets.UTF_8);
                writeResponse(out, "200 OK", "application/json; charset=utf-8",
                        "Content-Disposition: attachment; filename=\"worldtv-backup.json\"\r\n", body);
            } else if ("POST".equals(method) && "/restore".equals(path)) {
                if (!isSameOrigin(origin, host)) {
                    writeResponse(out, "403 Forbidden", "application/json", "",
                            "{\"ok\":false,\"error\":\"Cross-origin request rejected\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
                    writeResponse(out, "415 Unsupported Media Type", "application/json", "",
                            "{\"ok\":false,\"error\":\"JSON content type required\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (!isAuthorized(queryPin, headerPin)) {
                    writeResponse(out, "403 Forbidden", "application/json", "",
                            "{\"ok\":false,\"error\":\"Invalid PIN\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                if (contentLength <= 0 || contentLength > MAX_BODY_BYTES) {
                    writeResponse(out, "400 Bad Request", "application/json", "",
                            "{\"ok\":false,\"error\":\"Invalid size\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                byte[] buf = readExact(in, contentLength);
                if (buf.length != contentLength) {
                    writeResponse(out, "400 Bad Request", "application/json", "",
                            "{\"ok\":false,\"error\":\"Incomplete upload\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                String json = new String(buf, StandardCharsets.UTF_8);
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
            } else if ("GET".equals(method) && "/".equals(path)) {
                byte[] body = HTML_PAGE.getBytes(StandardCharsets.UTF_8);
                writeResponse(out, "200 OK", "text/html; charset=utf-8", "", body);
            } else {
                writeResponse(out, "404 Not Found", "text/plain", "", "Not found".getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
        }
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

    private static JSONArray safeArray(String raw) {
        try {
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Exports settings, favorites, custom channels/stations, recents and stats as JSON. */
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
            root.put("favorites", safeArray(prefs.getString("favorites", "[]")));
            root.put("custom", safeArray(prefs.getString("custom", "[]")));
            root.put("recents", safeArray(prefs.getString("recents", "[]")));
            String st = prefs.getString("stats", null);
            if (st != null && !st.isEmpty()) {
                try {
                    root.put("stats", new JSONObject(st));
                } catch (JSONException ignored) {
                }
            }
            return root.toString(2);
        } catch (JSONException e) {
            return root.toString();
        }
    }

    /**
     * Builds the backup download URL from another TV's address/PIN input, e.g.:
     * "192.168.1.216 123456", "192.168.1.216?pin=123456", "192.168.1.216:8765/?pin=123456",
     * or a full "http://..." URL.
     */
    static String buildTvBackupUrl(String address) throws IOException {
        String a = address == null ? "" : address.trim();
        if (a.isEmpty()) throw new IOException("Empty address");
        String pinPart = "";
        // Support "192.168.1.216 123456" (IP + space + PIN) for easy TV remote entry.
        String[] ws = a.split("\\s+");
        if (ws.length == 2 && ws[1].matches("\\d{6}")) {
            a = ws[0];
            pinPart = "?pin=" + ws[1];
        }
        if (a.startsWith("http://") || a.startsWith("https://")) {
            int q = a.indexOf('?');
            String base = q >= 0 ? a.substring(0, q) : a;
            String existingQuery = q >= 0 ? a.substring(q) : pinPart;
            if (!base.endsWith(".json")) {
                base = base.endsWith("/") ? base + "backup.json" : base + "/backup.json";
            }
            return base + existingQuery;
        }
        int q = a.indexOf('?');
        String hostPart = q >= 0 ? a.substring(0, q) : a;
        String queryPart = q >= 0 ? a.substring(q) : pinPart;
        while (hostPart.endsWith("/")) hostPart = hostPart.substring(0, hostPart.length() - 1);
        if (hostPart.isEmpty()) throw new IOException("Empty host");
        if (hostPart.contains(":")) {
            return "http://" + hostPart + "/backup.json" + queryPart;
        }
        return "http://" + hostPart + ":" + DEFAULT_PORT + "/backup.json" + queryPart;
    }

    /** Downloads a backup JSON from another TV's IP/address (with PIN). */
    static String fetchFromTv(String address) throws IOException {
        return Http.getString(buildTvBackupUrl(address));
    }

    /** Returns this TV's local IPv4 address (e.g. 192.168.1.216), or null if offline. */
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

    private static final String HTML_PAGE = "<!doctype html><html><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<title>WorldTV Backup &amp; Restore</title>"
            + "<style>body{font-family:system-ui,sans-serif;background:#0D1117;color:#E6EDF3;margin:0;padding:24px;}"
            + ".card{max-width:480px;margin:0 auto;background:#161B22;border:1px solid #30363D;border-radius:12px;padding:24px;}"
            + "h1{margin:0 0 8px;font-size:22px;}p{color:#8B949E;font-size:14px;line-height:1.5;}"
            + "a.btn,button{display:inline-block;background:#3B82F6;color:#fff;border:0;border-radius:8px;padding:12px 18px;"
            + "font-size:15px;font-weight:600;text-decoration:none;cursor:pointer;margin-top:8px;}"
            + "hr{border:0;border-top:1px solid #30363D;margin:22px 0;}input[type=file]{color:#E6EDF3;margin:8px 0;display:block;}"
            + "input[type=text]{background:#0D1117;color:#E6EDF3;border:1px solid #30363D;border-radius:6px;padding:8px 12px;font-size:16px;width:140px;letter-spacing:2px;}"
            + "#msg{margin-top:12px;font-size:14px;color:#58A6FF;}</style></head><body><div class='card'>"
            + "<h1>WorldTV Backup &amp; Restore</h1>"
            + "<p>Back up or restore your Settings, Favorites, My channels / stations, Recent and Stats.</p>"
            + "<p><label>PIN shown on TV: <input id='pin' type='text' inputmode='numeric' maxlength='6' placeholder='000000'></label></p>"
            + "<button onclick='dl()'>Download backup (.json)</button>"
            + "<hr><h2 style='margin:0 0 6px;font-size:17px'>Restore from file</h2>"
            + "<input id='f' type='file' accept='.json,application/json'>"
            + "<button onclick='send()'>Upload &amp; restore</button><div id='msg'></div></div>"
            + "<script>"
            + "const pinEl=document.getElementById('pin');"
            + "const qPin=new URLSearchParams(location.search).get('pin');if(qPin)pinEl.value=qPin;"
            + "function getPin(){return pinEl.value.trim();}"
            + "function dl(){const p=getPin();const m=document.getElementById('msg');"
            + "if(!p){m.textContent='Enter the 6-digit PIN shown on your TV.';return;}"
            + "location.href='/backup.json?pin='+encodeURIComponent(p);}"
            + "async function send(){const f=document.getElementById('f').files[0];const p=getPin();"
            + "const m=document.getElementById('msg');if(!p){m.textContent='Enter the 6-digit PIN shown on your TV.';return;}"
            + "if(!f){m.textContent='Choose a .json backup file first.';return;}"
            + "if(f.size>" + MAX_BODY_BYTES + "){m.textContent='Backup exceeds the 4 MiB upload limit.';return;}"
            + "m.textContent='Uploading…';const t=await f.text();"
            + "const r=await fetch('/restore',{method:'POST',headers:{'Content-Type':'application/json','X-WorldTV-Pin':p},body:t});"
            + "m.textContent=r.ok?'Restored! WorldTV is reloading on your TV.':(r.status===403?'Wrong PIN.':'Could not restore that file.');}"
            + "</script></body></html>";
}
