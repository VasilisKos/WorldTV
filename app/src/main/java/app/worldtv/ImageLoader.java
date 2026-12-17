package app.worldtv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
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

        @Override
        protected void entryRemoved(boolean evicted, String key, Bitmap old, Bitmap now) {
            if (now == null) needDarkTile.remove(key); // worked out again if the picture is loaded again
        }
    };
    /** The size logos are loaded at for the tiles in lists: only these are trimmed and looked at for a dark tile. */
    static final int TILE_PX = 160;
    private static final long MAX_DISK_BYTES = 30L * 1024 * 1024, KEEP_MS = 30L * 24 * 3600 * 1000;
    private static final int MAX_STORED_BYTES = 512 * 1024;
    private final File folder;
    private final FailedImages failed = new FailedImages();
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final PendingImages<ImageView> pending = new PendingImages<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    /**
     * Told each time a picture (or none) is shown: true for one that needs a dark tile behind it, as a white or
     * cyan logo on a see-through background does ({@link LogoShade}), worked out once per picture as it is loaded, and as the
     * light icon in place of a missing logo does.
     */
    volatile java.util.function.BiConsumer<ImageView, Boolean> onShown;
    private final Set<String> needDarkTile = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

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
        if (data.length > 0 && data.length <= MAX_STORED_BYTES) {
            try {
                Util.writeAtomically(f, out -> out.write(data));
            } catch (IOException ignored) {
                // shown all the same
            }
        }
        return data;
    }

    private static String fileName(String url) {
        return Util.sha256Hex(url);
    }

    /** Once per start: deletes the oldest downloads when they take too much space, and unfinished ones. */
    private void trim() {
        Util.trim(folder, null, Integer.MAX_VALUE, MAX_DISK_BYTES, MAX_DISK_BYTES * 2 / 3, System.currentTimeMillis());
    }

    void load(final String url, final ImageView iv, final int maxPx) {
        load(url, iv, maxPx, null);
    }

    /** @param none what shows when there's no picture or it can't be loaded (an emoji, drawn as its icon: {@link GlyphDrawable}), or null */
    void load(final String url, final ImageView iv, final int maxPx, final String none) {
        final String key = url + "@" + maxPx;
        Object previous = iv.getTag();
        if (previous instanceof String) pending.detach((String) previous, iv);
        iv.setTag(key);
        if (url == null || url.isEmpty() || failed.skip(url, System.currentTimeMillis())) {
            showNone(iv, none);
            return;
        }
        Bitmap hit = cache.get(key);
        if (hit != null) {
            // A row bound again (each guide or count that arrives does) already shows it: not set, measured and drawn again.
            if (!key.equals(previous) || !showing(iv, hit)) iv.setImageBitmap(hit);
            shown(iv, needDarkTile.contains(key));
            return;
        }
        iv.setImageDrawable(null);
        shown(iv, false); // a reused row: the light tile while the next picture loads
        if (pool.isShutdown()) return; // the screen is closing
        if (!pending.attach(key, iv)) return;
        try {
            pool.execute(() -> {
                if (!pending.start(key)) return;
                Bitmap bmp = null;
                // Only a picture that can't be shown at all is given up on: the network may be back in a minute.
                boolean forGood = false;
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
                    if (bmp != null && maxPx <= TILE_PX && bmp.hasAlpha()) {
                        int w = bmp.getWidth(), h = bmp.getHeight(); // each under 2 * TILE_PX, so 400 KB at most, for a moment
                        int[] px = new int[w * h];
                        bmp.getPixels(px, 0, w, 0, 0, w, h);
                        int[] box = LogoShade.drawing(px, w, h);
                        if (LogoShade.needsDarkTile(px, w, box)) needDarkTile.add(key);
                        bmp = trimmed(bmp, box);
                    }
                    if (bmp == null) { // not a picture (an error page, for one): not kept for a month either
                        forGood = true;
                        //noinspection ResultOfMethodCallIgnored
                        new File(folder, fileName(url)).delete();
                    }
                } catch (IOException e) {
                    forGood = Http.isGone(e);
                } catch (Exception | OutOfMemoryError ignored) {
                }
                final Bitmap result = bmp;
                if (result == null) {
                    failed.add(url, forGood, System.currentTimeMillis());
                } else {
                    cache.put(key, result);
                }
                main.post(() -> {
                    Set<ImageView> targets = pending.finish(key);
                    if (pool.isShutdown()) return;
                    for (ImageView target : targets) {
                        if (!key.equals(target.getTag())) continue;
                        if (result == null) {
                            showNone(target, none);
                        } else {
                            target.setImageBitmap(result);
                            shown(target, needDarkTile.contains(key));
                        }
                    }
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            pending.finish(key);
        }
    }

    /** The picture without its see-through margins, so the logo fills its tile: the picture itself when it has none. */
    private static Bitmap trimmed(Bitmap bmp, int[] box) {
        if (box[2] == bmp.getWidth() && box[3] == bmp.getHeight()) return bmp;
        Bitmap cut = Bitmap.createBitmap(bmp, box[0], box[1], box[2], box[3]);
        bmp.recycle();
        return cut;
    }

    private static boolean showing(ImageView iv, Bitmap bmp) {
        Drawable d = iv.getDrawable();
        return d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() == bmp;
    }

    private void shown(ImageView iv, boolean dark) {
        java.util.function.BiConsumer<ImageView, Boolean> tell = onShown;
        if (tell != null) tell.accept(iv, dark);
    }

    /** The icon for no picture, made only when one is missing; the same one already showing is kept. */
    private void showNone(ImageView iv, String none) {
        shown(iv, none != null);
        if (none == null) {
            iv.setImageDrawable(null);
        } else if (!(iv.getDrawable() instanceof GlyphDrawable) || !((GlyphDrawable) iv.getDrawable()).glyph.equals(none)) {
            iv.setImageDrawable(new GlyphDrawable(none));
        }
    }

    void clearCache() {
        cache.evictAll();
        needDarkTile.clear();
        failed.clear();
    }

    void shutdown() {
        pool.shutdownNow();
    }
}
