package app.worldtv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal logo loader: background download, downsampling, memory cache, and the downloads kept on disk. */
final class ImageLoader {
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final int MAX_FAILED_CACHE = 500;
    private static final long MAX_DISK_BYTES = 30L * 1024 * 1024, KEEP_MS = 30L * 24 * 3600 * 1000;
    private static final int MAX_STORED_BYTES = 512 * 1024;
    private final File folder;
    private final Set<String> failed = Collections.synchronizedSet(new HashSet<>());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final PendingImages<ImageView> pending = new PendingImages<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    ImageLoader(File folder) {
        this.folder = folder;
        pool.execute(this::trim);
    }

    /** The picture's file: from disk when it was downloaded in the last month. */
    private byte[] bytes(String url) throws IOException {
        File f = new File(folder, fileName(url));
        if (f.length() > 0 && System.currentTimeMillis() - f.lastModified() < KEEP_MS) {
            byte[] data = new byte[(int) f.length()];
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
                in.readFully(data);
                return data;
            } catch (IOException ignored) {
                // downloaded again
            }
        }
        byte[] data = Http.getBytes(url, 3 * 1024 * 1024);
        if (data.length > 0 && data.length <= MAX_STORED_BYTES && (folder.isDirectory() || folder.mkdirs())) {
            File tmp = null;
            try {
                tmp = File.createTempFile("logo", ".part", folder);
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(data);
                }
                if (!tmp.renameTo(f)) throw new IOException();
            } catch (IOException e) { // shown all the same
                if (tmp != null) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
            }
        }
        return data;
    }

    private static String fileName(String url) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            return String.format("%032x", new BigInteger(1, d));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Android has it
        }
    }

    /** Once per start: deletes the oldest downloads when they take too much space, and unfinished ones. */
    private void trim() {
        File[] files = folder.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis(), total = 0;
        Map<File, Long> age = new HashMap<>(); // read once: a file may change while sorting
        for (File f : files) {
            if (f.getName().endsWith(".part") && now - f.lastModified() > 60_000 && f.delete()) continue;
            age.put(f, f.lastModified());
            total += f.length();
        }
        if (total <= MAX_DISK_BYTES) return;
        List<File> oldest = new ArrayList<>(age.keySet());
        Collections.sort(oldest, (a, b) -> Long.compare(age.get(a), age.get(b)));
        for (File f : oldest) {
            if (total <= MAX_DISK_BYTES * 2 / 3) return;
            long size = f.length();
            if (f.delete()) total -= size;
        }
    }

    void load(final String url, final ImageView iv, final int maxPx) {
        final String key = url + "@" + maxPx;
        Object previous = iv.getTag();
        if (previous instanceof String) pending.detach((String) previous, iv);
        iv.setTag(key);
        if (url == null || url.isEmpty() || failed.contains(url)) {
            iv.setImageDrawable(null);
            return;
        }
        Bitmap hit = cache.get(key);
        if (hit != null) {
            iv.setImageBitmap(hit);
            return;
        }
        iv.setImageDrawable(null);
        if (pool.isShutdown()) return; // the screen is closing
        if (!pending.attach(key, iv)) return;
        try {
            pool.execute(() -> {
                if (!pending.start(key)) return;
                Bitmap bmp = null;
                try {
                    byte[] data = bytes(url);
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    int sample = 1;
                    while (o.outWidth / (sample * 2) >= maxPx || o.outHeight / (sample * 2) >= maxPx) sample *= 2;
                    o = new BitmapFactory.Options();
                    o.inSampleSize = sample;
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                } catch (Exception | OutOfMemoryError ignored) {
                }
                final Bitmap result = bmp;
                if (result == null) {
                    synchronized (failed) {
                        if (failed.size() >= MAX_FAILED_CACHE) failed.clear();
                        failed.add(url);
                    }
                } else {
                    cache.put(key, result);
                }
                main.post(() -> {
                    Set<ImageView> targets = pending.finish(key);
                    if (pool.isShutdown()) return;
                    for (ImageView target : targets) {
                        if (key.equals(target.getTag())) target.setImageBitmap(result);
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            pending.finish(key);
        }
    }

    void clearCache() {
        cache.evictAll();
    }

    void shutdown() {
        pool.shutdownNow();
    }
}
