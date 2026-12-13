package app.worldtv;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Finds other TVs running WorldTV on the home network and copies the setup between them. The other TV
 * always asks on screen first; see BackupServer for the side that answers.
 */
final class TvSync {
    static final String HELLO = "/worldtv/hello", OFFER = "/worldtv/offer", REQUEST = "/worldtv/request";
    /** Sent with every call. A web page can't add it without the server's permission, which is never given. */
    static final String HEADER = "X-WorldTV-Sync";
    /** How long the question stays on the other TV's screen. */
    static final int ANSWER_SECONDS = 45;
    /** Tells this TV apart from the others when it is on Ethernet and Wi-Fi at once and finds itself. */
    static final String SELF_ID = UUID.randomUUID().toString();

    private static final int MAX_REPLY_BYTES = 20 * 1024 * 1024;

    private TvSync() {}

    static final class Peer {
        String id, name, model, version, ip;
        int port, groups;
    }

    /** What the other TV said. */
    enum Result { DONE, DECLINED, NO_ANSWER, BUSY, FAILED }

    /** A question from another TV, waiting for someone to answer it on this one. */
    static final class Question {
        /** True when the other TV sends its setup here, false when it asks for this TV's setup. */
        final boolean offer;
        final String from;
        private final CountDownLatch done = new CountDownLatch(1);
        private Boolean answer;

        Question(boolean offer, String from) {
            this.offer = offer;
            this.from = from;
        }

        /** The first answer counts; false when the question was already settled. */
        synchronized boolean settle(boolean yes) {
            if (done.getCount() == 0) return false;
            answer = yes;
            done.countDown();
            return true;
        }

        /** Closes the question without an answer. Returns the answer when one was given first, else null. */
        synchronized Boolean close() {
            done.countDown();
            return answer;
        }

        boolean settled() {
            return done.getCount() == 0;
        }
    }

    /** One call to another TV that waits for its answer. Cancelling closes the question over there too. */
    static final class Call {
        private volatile HttpURLConnection conn;
        private volatile boolean cancelled;
        /** The other TV's backup, when its setup was asked for and allowed. */
        String backup;

        /** Blocks for up to ANSWER_SECONDS and a little more; never call it on the UI thread. */
        Result send(Peer peer, String myName, JSONObject backupToSend) {
            HttpURLConnection c = null;
            try {
                JSONObject body = new JSONObject().put("from", myName);
                if (backupToSend != null) body.put("backup", backupToSend);
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                c = open(peer.ip, peer.port, backupToSend != null ? OFFER : REQUEST, 4000, (ANSWER_SECONDS + 15) * 1000);
                conn = c;
                if (cancelled) return Result.FAILED;
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(payload);
                }
                int code = c.getResponseCode();
                if (code == 409) return Result.BUSY;
                if (code != 200) return Result.FAILED;
                JSONObject reply = new JSONObject(read(c.getInputStream(), MAX_REPLY_BYTES));
                switch (reply.optString("result")) {
                    case "declined":
                        return Result.DECLINED;
                    case "timeout":
                        return Result.NO_ANSWER;
                    case "done":
                        if (backupToSend == null) backup = reply.getJSONObject("backup").toString();
                        return Result.DONE;
                    default:
                        return Result.FAILED;
                }
            } catch (Exception e) {
                return Result.FAILED;
            } finally {
                if (c != null) c.disconnect();
            }
        }

        void cancel() {
            cancelled = true;
            HttpURLConnection c = conn;
            if (c != null) c.disconnect();
        }
    }

    private static HttpURLConnection open(String ip, int port, String path, int connectMs, int readMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("http", ip, port, path).openConnection(java.net.Proxy.NO_PROXY);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(connectMs);
        c.setReadTimeout(readMs);
        c.setRequestProperty("User-Agent", Http.UA);
        c.setRequestProperty(HEADER, "1");
        return c;
    }

    /**
     * Looks at every address next to this TV's, up to 64 at a time (about 2 seconds).
     *
     * @param recent addresses where TVs were found before, tried first
     */
    static List<Peer> scan(String self, List<String> recent, int port) {
        List<Peer> found = new ArrayList<>();
        if (!isIpv4(self)) return found;
        String prefix = self.substring(0, self.lastIndexOf('.') + 1);
        Set<String> order = new LinkedHashSet<>();
        for (String ip : recent) if (isIpv4(ip) && ip.startsWith(prefix)) order.add(ip);
        for (int i = 1; i <= 254; i++) order.add(prefix + i);
        order.remove(self);
        ExecutorService pool = Executors.newFixedThreadPool(64);
        List<Future<Peer>> tasks = new ArrayList<>(order.size());
        for (String ip : order) tasks.add(pool.submit(() -> probe(ip, port)));
        pool.shutdown();
        try {
            pool.awaitTermination(6, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
        Set<String> ids = new HashSet<>(); // a TV on Ethernet and Wi-Fi at once answers at two addresses
        for (Future<Peer> f : tasks) {
            if (!f.isDone() || f.isCancelled()) continue;
            try {
                Peer p = f.get();
                if (p != null && ids.add(p.id)) found.add(p);
            } catch (Exception ignored) {
            }
        }
        Collections.sort(found, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return found;
    }

    /** The WorldTV at this address, or null. */
    static Peer probe(String ip, int port) {
        try (Socket s = new Socket(java.net.Proxy.NO_PROXY)) {
            s.connect(new InetSocketAddress(ip, port), 400);
        } catch (Exception e) {
            return null;
        }
        HttpURLConnection c = null;
        try {
            c = open(ip, port, HELLO, 1000, 2000);
            if (c.getResponseCode() != 200) return null;
            JSONObject o = new JSONObject(read(c.getInputStream(), 16 * 1024));
            if (!"WorldTV".equals(o.optString("app")) || SELF_ID.equals(o.optString("id"))) return null;
            Peer p = new Peer();
            p.id = o.optString("id", ip);
            p.name = cleanName(o.optString("name"), ip);
            p.model = cleanName(o.optString("model"), "");
            p.version = cleanName(o.optString("version"), "");
            p.groups = Math.max(0, o.optInt("groups"));
            p.ip = ip;
            p.port = port;
            return p;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** A name from another device, made safe to show: one line, no control characters, not too long. */
    static String cleanName(String name, String fallback) {
        if (name == null) return fallback;
        String n = name.replaceAll("[\\p{C}\\p{Z}]+", " ").trim();
        if (n.isEmpty()) return fallback;
        return n.codePointCount(0, n.length()) > 40 ? n.substring(0, n.offsetByCodePoints(0, 40)).trim() + "…" : n;
    }

    static boolean isIpv4(String ip) {
        if (ip == null || !ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        for (String part : ip.split("\\.")) if (Integer.parseInt(part) > 255) return false;
        return true;
    }

    /** Whether a device is on the home network: a private address, or next to this TV's own address. */
    static boolean isHomeNetwork(InetAddress a, String self) {
        if (a == null) return false;
        if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress()) return true;
        String ip = a.getHostAddress();
        return isIpv4(ip) && isIpv4(self) && ip.startsWith(self.substring(0, self.lastIndexOf('.') + 1));
    }

    private static String read(InputStream in, int max) throws IOException {
        try (InputStream src = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = src.read(buf)) > 0) {
                if (out.size() + n > max) throw new IOException("Response too large");
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        }
    }
}
