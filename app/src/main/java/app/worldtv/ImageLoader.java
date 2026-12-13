package app.worldtv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal logo loader: background download, downsampling, memory cache. */
final class ImageLoader {
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final int MAX_FAILED_CACHE = 500;
    private final Set<String> failed = Collections.synchronizedSet(new HashSet<>());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final PendingImages<ImageView> pending = new PendingImages<>();
    private final Handler main = new Handler(Looper.getMainLooper());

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
                    byte[] data = Http.getBytes(url, 3 * 1024 * 1024);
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

    void shutdown() {
        pool.shutdownNow();
    }
}
