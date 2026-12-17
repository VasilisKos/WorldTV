package app.worldtv;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class Http {
    static final String UA = "WorldTV/1.0 (Android TV)";
    private static final long DEFAULT_MAX_DOWNLOAD_BYTES = 100L * 1024 * 1024;

    private Http() {}

    /** Opens a GET connection, following redirects (including http to https). */
    static HttpURLConnection open(String url) throws IOException {
        return open(url, true, null);
    }

    /** Opens an HTTPS-only GET connection, rejecting cleartext URLs and https-to-http downgrades. */
    static HttpURLConnection openHttps(String url) throws IOException {
        return open(url, false, null);
    }

    // ------------------------------------------------------------------ conditional downloads

    private static final String ETAG = "ETag", MODIFIED = "Last-Modified";

    /**
     * Beside a downloaded file: what the server said identifies its content (ETag, Last-Modified), to ask next
     * time only for something newer. Its time says when the server was last asked (see {@link #checkedAt}).
     */
    private static File metaFile(File f) {
        return new File(f.getPath() + ".etag");
    }

    /**
     * The validators kept for a file: ETag and Last-Modified, each null when the server sent none; null when
     * there is no such file (a "not modified" would leave nothing) or none were kept.
     */
    private static String[] kept(File f) {
        if (f == null || !f.exists()) return null;
        try (InputStream in = new java.io.FileInputStream(metaFile(f))) {
            String[] lines = new String(Util.readAll(in, 16 * 1024), StandardCharsets.UTF_8).split("\n", -1);
            if (lines.length >= 2) return new String[]{empty(lines[0]), empty(lines[1])};
        } catch (IOException | RuntimeException none) {
            // a plain download, then
        }
        return null;
    }

    private static String empty(String s) {
        return s.isEmpty() ? null : s;
    }

    /** The validators a reply came with. */
    private static String[] validators(HttpURLConnection c) {
        return new String[]{c.getHeaderField(ETAG), c.getHeaderField(MODIFIED)};
    }

    /**
     * Keeps the validators of a file that was just written (once it is complete, never before), or forgets them
     * when the server sent none. Ones that can't be kept are forgotten: the next time, it is downloaded again.
     */
    static void keep(File f, String[] v) {
        File meta = metaFile(f);
        if (v != null && (v[0] != null || v[1] != null)) {
            String text = (v[0] != null ? v[0] : "") + "\n" + (v[1] != null ? v[1] : "") + "\n";
            if (Util.succeeds(() -> Util.writeAtomically(meta, out -> out.write(text.getBytes(StandardCharsets.UTF_8))))) {
                return;
            }
        }
        //noinspection ResultOfMethodCallIgnored
        meta.delete();
    }

    /**
     * Whether the server said {@code have} is still current (304 Not Modified). Then the file stays exactly as
     * it is, and only the time of the check is noted (see {@link #checkedAt}): what identifies it is written
     * again only when the server changed that.
     *
     * @param sent the validators the request was sent with
     */
    private static boolean unchanged(HttpURLConnection c, File have, String[] sent) throws IOException {
        if (c.getResponseCode() != HttpURLConnection.HTTP_NOT_MODIFIED) return false;
        String[] now = validators(c);
        if (now[0] == null) now[0] = sent[0]; // a 304 need not repeat them
        if (now[1] == null) now[1] = sent[1];
        if (!java.util.Arrays.equals(now, sent) || !metaFile(have).setLastModified(System.currentTimeMillis())) {
            keep(have, now);
        }
        return true;
    }

    /**
     * When the server was last asked for a file's content: when it was downloaded, or last found unchanged since;
     * 0 when there is no such file. The file itself keeps the time of its content.
     */
    static long checkedAt(File f) {
        if (!f.exists()) return 0;
        return Math.max(f.lastModified(), metaFile(f).lastModified()); // 0 for a file that isn't there
    }

    /** Whether the server says there is no such file, without downloading it. */
    static boolean isMissing(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod("HEAD");
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent", UA);
            int code = c.getResponseCode();
            return code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE;
        } finally {
            c.disconnect();
        }
    }

    /** The server answered with an error. */
    static final class Status extends IOException {
        final int code;

        Status(int code) {
            super("HTTP " + code);
            this.code = code;
        }
    }

    /**
     * Whether asking again later is pointless: the address itself is wrong or the server says the file isn't
     * there. No network, a timeout, a busy server (408, 429, 5xx) may all be over in a minute.
     */
    static boolean isGone(IOException e) {
        if (e instanceof java.net.MalformedURLException) return true;
        if (!(e instanceof Status)) return false;
        int code = ((Status) e).code;
        return code >= 400 && code < 500 && code != 408 && code != 429;
    }

    /** @param validators an earlier download's ETag and Last-Modified, to be told when nothing changed; or null */
    private static HttpURLConnection open(String url, boolean allowHttp, String[] validators) throws IOException {
        String u = url;
        for (int i = 0; i < 6; i++) {
            URL parsed = new URL(u);
            String proto = parsed.getProtocol();
            if (allowHttp) {
                if (!"http".equalsIgnoreCase(proto) && !"https".equalsIgnoreCase(proto)) {
                    throw new IOException("Unsupported URL scheme: " + proto);
                }
            } else if (!"https".equalsIgnoreCase(proto)) {
                throw new IOException("HTTPS required");
            }
            java.net.URLConnection conn = parsed.openConnection();
            if (!(conn instanceof HttpURLConnection)) {
                throw new IOException("Not an HTTP connection");
            }
            HttpURLConnection c = (HttpURLConnection) conn;
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", UA);
            if (validators != null) {
                if (validators[0] != null) c.setRequestProperty("If-None-Match", validators[0]);
                if (validators[1] != null) c.setRequestProperty("If-Modified-Since", validators[1]);
            }
            int code = c.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED && validators != null) return c;
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("Redirect without location");
                URL next = new URL(parsed, loc);
                if (!allowHttp && !"https".equalsIgnoreCase(next.getProtocol())) {
                    throw new IOException("Refusing redirect downgrade to " + next.getProtocol());
                }
                u = next.toString();
                continue;
            }
            if (code >= 400) {
                c.disconnect();
                throw new Status(code);
            }
            return c;
        }
        throw new IOException("Too many redirects");
    }

    static byte[] getBytes(String url, int maxBytes) throws IOException {
        return getBytes(url, maxBytes, true);
    }

    static byte[] getBytesHttps(String url, int maxBytes) throws IOException {
        return getBytes(url, maxBytes, false);
    }

    private static byte[] getBytes(String url, int maxBytes, boolean allowHttp) throws IOException {
        HttpURLConnection c = open(url, allowHttp, null);
        try (InputStream in = c.getInputStream()) {
            return Util.readAll(in, maxBytes);
        } finally {
            c.disconnect();
        }
    }

    static String getString(String url) throws IOException {
        return new String(getBytes(url, 20 * 1024 * 1024, true), StandardCharsets.UTF_8);
    }

    static String getStringHttps(String url) throws IOException {
        return new String(getBytes(url, 20 * 1024 * 1024, false), StandardCharsets.UTF_8);
    }

    /**
     * Downloads to a unique temp file first, so a failed download never replaces a good cached copy. When an
     * earlier download is there and {@code ifChanged}, the server is asked only for something newer: if it has
     * nothing, the file is left exactly as it is (see {@link #unchanged}). Otherwise (Refresh channel list, which
     * also repairs a damaged copy) it is downloaded in full. Servers that don't say what identifies their files
     * are simply downloaded from each time.
     *
     * @return whether the file was replaced
     */
    static boolean download(String url, File dest, boolean ifChanged) throws IOException {
        return download(url, dest, true, DEFAULT_MAX_DOWNLOAD_BYTES, ifChanged, true);
    }

    /** HTTPS-only download with a maximum size cap, in any case. */
    static void downloadHttps(String url, File dest, long maxBytes) throws IOException {
        download(url, dest, false, maxBytes, false, false);
    }

    private static boolean download(String url, File dest, boolean allowHttp, long maxBytes, boolean ifChanged,
                                    boolean remember) throws IOException {
        return get(url, allowHttp, dest, ifChanged, remember, in -> {
            Util.writeAtomically(dest, out -> Util.copy(in, out, maxBytes));
            return Boolean.TRUE;
        }) != null;
    }

    /** Makes a file from what a download brings. */
    interface Save<T> {
        /** @return what was made of it, never null */
        T save(InputStream in) throws IOException;
    }

    /**
     * Downloads {@code dest}'s content, asking only for something newer when {@code ifChanged} and an earlier
     * download is there: if the server has nothing newer, the file is left exactly as it is (see
     * {@link #unchanged}). Otherwise save makes the file from what arrives, and once it is complete (never
     * before), what the server said identifies that content is kept, to ask with it next time.
     *
     * @return what save made, or null when the server said the file is still current
     */
    static <T> T getIfChanged(String url, boolean allowHttp, File dest, boolean ifChanged, Save<T> save) throws IOException {
        return get(url, allowHttp, dest, ifChanged, true, save);
    }

    /** @param remember whether to keep what the server said identifies the content, to ask with it next time */
    private static <T> T get(String url, boolean allowHttp, File dest, boolean ifChanged, boolean remember,
                             Save<T> save) throws IOException {
        String[] sent = ifChanged ? kept(dest) : null;
        HttpURLConnection c = open(url, allowHttp, sent);
        try {
            if (sent != null && unchanged(c, dest, sent)) return null;
            String[] v = validators(c);
            T made;
            try (InputStream in = c.getInputStream()) {
                made = save.save(in);
            }
            if (remember) keep(dest, v);
            return made;
        } finally {
            c.disconnect();
        }
    }

    /**
     * A downloaded file turned out unreadable: what the server said about it is forgotten and it is due at
     * once, so the next time it is downloaded in full rather than found "not modified".
     */
    static void forget(File f) {
        keep(f, null);
        //noinspection ResultOfMethodCallIgnored: then it is due after the Refresh lists interval, still in full
        f.setLastModified(0);
    }
}
