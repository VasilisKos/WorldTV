package app.worldtv;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class Http {
    static final String UA = "WorldTV/1.0 (Android TV)";
    private static final long DEFAULT_MAX_DOWNLOAD_BYTES = 100L * 1024 * 1024;

    private Http() {}

    /** Opens a GET connection, following redirects (including http to https). */
    static HttpURLConnection open(String url) throws IOException {
        return open(url, true);
    }

    /** Opens an HTTPS-only GET connection, rejecting cleartext URLs and https-to-http downgrades. */
    static HttpURLConnection openHttps(String url) throws IOException {
        return open(url, false);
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

    private static HttpURLConnection open(String url, boolean allowHttp) throws IOException {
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
            int code = c.getResponseCode();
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
                throw new IOException("HTTP " + code);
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
        HttpURLConnection c = open(url, allowHttp);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > maxBytes) throw new IOException("Response too large");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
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

    /** Downloads to a unique temp file first, so a failed download never replaces a good cached copy. */
    static void download(String url, File dest) throws IOException {
        download(url, dest, true, DEFAULT_MAX_DOWNLOAD_BYTES);
    }

    /** HTTPS-only download with a maximum size cap. */
    static void downloadHttps(String url, File dest, long maxBytes) throws IOException {
        download(url, dest, false, maxBytes);
    }

    private static void download(String url, File dest, boolean allowHttp, long maxBytes) throws IOException {
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = File.createTempFile(dest.getName() + ".", ".part", parent);
        boolean ok = false;
        HttpURLConnection c = null;
        try {
            c = open(url, allowHttp);
            long total = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) throw new IOException("Download too large");
                    out.write(buf, 0, n);
                }
            }
            if (!tmp.renameTo(dest)) {
                if (dest.exists() && !dest.delete()) throw new IOException("Can't replace " + dest.getName());
                if (!tmp.renameTo(dest)) throw new IOException("Can't save " + dest.getName());
            }
            ok = true;
        } finally {
            if (c != null) c.disconnect();
            if (!ok) tmp.delete();
        }
    }
}
