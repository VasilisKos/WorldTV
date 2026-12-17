package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

final class Util {
    private Util() {}

    /** Emoji flag for a two-letter country code. */
    static String flag(String code) {
        if (code == null || code.length() != 2) return "🌐";
        String c = code.toUpperCase(Locale.US);
        if (c.equals("UK")) c = "GB";
        char a = c.charAt(0), b = c.charAt(1);
        if (a < 'A' || a > 'Z' || b < 'A' || b > 'Z') return "🌐";
        return new String(Character.toChars(0x1F1E6 + (a - 'A'))) + new String(Character.toChars(0x1F1E6 + (b - 'A')));
    }

    /** JSON string value, "" when missing or null (org.json's optString turns null into "null"). */
    static String opt(JSONObject o, String key) {
        Object v = o.opt(key);
        return (v == null || v == JSONObject.NULL) ? "" : v.toString();
    }

    /** A saved list; empty when what was saved can't be read. */
    static JSONArray array(String json) {
        try {
            return new JSONArray(json);
        } catch (JSONException | RuntimeException e) {
            return new JSONArray();
        }
    }

    static String optNull(JSONObject o, String key) {
        String s = opt(o, key).trim();
        return s.isEmpty() ? null : s;
    }

    /**
     * Copies a stream to its end.
     *
     * @throws IOException when it holds more than {@code max} bytes
     */
    static long copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[16384];
        long total = 0;
        for (int n; (n = in.read(buf)) != -1; ) {
            total += n;
            if (total > max) throw new IOException("Too large: more than " + max + " bytes");
            out.write(buf, 0, n);
        }
        return total;
    }

    /** @throws IOException when the stream holds more than {@code max} bytes */
    static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        copy(in, out, max);
        return out.toByteArray();
    }

    /** The first {@code max} bytes of a stream, or all of it when it is shorter. */
    static byte[] readStart(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        for (int n; out.size() < max && (n = in.read(buf, 0, Math.min(buf.length, max - out.size()))) != -1; ) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** SHA-256 of a text, as 64 lowercase hex digits. */
    static String sha256Hex(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : hash) {
                hex.append(Character.forDigit((b & 255) >>> 4, 16));
                hex.append(Character.forDigit(b & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible); // every Android has it
        }
    }

    interface Step {
        void run() throws Exception;
    }

    /**
     * Whether a step went through. Any exception is a failure, also one without a message, and a system service
     * that refuses (a SecurityException, for one) doesn't escape to close WorldTV.
     */
    static boolean succeeds(Step step) {
        try {
            step.run();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Ending of a file that is still being written. */
    static final String PART = ".part";

    interface Sink {
        void write(OutputStream out) throws IOException;
    }

    /**
     * Writes a file under another name first and renames it when it is complete, so a failed or interrupted
     * write never replaces a good copy. Each write has its own unfinished file: two can run at once.
     */
    static void writeAtomically(File dest, Sink sink) throws IOException {
        File parent = dest.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Can't save " + dest.getName());
        }
        File tmp = File.createTempFile(dest.getName() + ".", PART, parent);
        boolean ok = false;
        try {
            try (OutputStream out = new FileOutputStream(tmp)) {
                sink.write(out);
            }
            // Renaming replaces the old file in one step; if it fails, the old one stays as it was.
            if (!tmp.renameTo(dest)) throw new IOException("Can't save " + dest.getName());
            ok = true;
        } finally {
            if (!ok) //noinspection ResultOfMethodCallIgnored
                tmp.delete();
        }
    }

    /** Deletes what writes left unfinished in a folder (WorldTV was closed meanwhile); ones still growing stay. */
    static void deleteUnfinished(File folder, long now) {
        File[] parts = folder.listFiles((dir, name) -> name.endsWith(PART));
        if (parts == null) return;
        for (File f : parts) {
            if (now - f.lastModified() > UNFINISHED_MS) //noinspection ResultOfMethodCallIgnored
                f.delete();
        }
    }

    static final long UNFINISHED_MS = 10 * 60_000;

    /**
     * Keeps a folder of downloads within limits: deletes what writes left unfinished, then, once the files that
     * match are more than {@code maxFiles} or {@code maxBytes}, the ones used least recently (by their time) until
     * no more than {@code maxFiles} and {@code keepBytes} are left. The one used last always stays.
     *
     * @param which the files that count, or null for all
     * @param keepBytes at most maxBytes; less leaves room, so it isn't trimmed again at the next download
     */
    static void trim(File folder, java.io.FileFilter which, int maxFiles, long maxBytes, long keepBytes, long now) {
        deleteUnfinished(folder, now);
        File[] files = folder.listFiles(which);
        if (files == null) return;
        long[] used = new long[files.length]; // read once: a file may change while sorting
        Integer[] order = new Integer[files.length];
        long total = 0;
        for (int i = 0; i < files.length; i++) {
            used[i] = files[i].lastModified();
            order[i] = i;
            total += files[i].length();
        }
        if (files.length <= maxFiles && total <= maxBytes) return;
        java.util.Arrays.sort(order, (a, b) -> Long.compare(used[b], used[a])); // the last used first
        long bytes = 0;
        for (int k = 0; k < order.length; k++) {
            File f = files[order[k]];
            bytes += f.length();
            if (k > 0 && (k >= maxFiles || bytes > keepBytes)) //noinspection ResultOfMethodCallIgnored
                f.delete();
        }
    }
}
