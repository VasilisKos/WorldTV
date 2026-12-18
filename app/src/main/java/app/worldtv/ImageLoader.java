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
            if (now == null) tiles.remove(key); // worked out again if the picture is loaded again
        }
    };
    /**
     * A song's album art: only the few shown last, kept apart so the art of song after song never pushes the
     * lists' logos out, and never written to disk (a new picture every few minutes).
     */
    private final LruCache<String, Bitmap> art = new LruCache<>(ART_KEPT);
    static final int ART_KEPT = 4;
    /** Bytes written to disk since the last trim: the folder is trimmed again once they pass TRIM_EVERY_BYTES. */
    private final java.util.concurrent.atomic.AtomicLong storedSinceTrim = new java.util.concurrent.atomic.AtomicLong();
    static final long TRIM_EVERY_BYTES = 10L * 1024 * 1024;
    /** What each view would fall back to: a picture is kept while the next one loads when that's the same. */
    private final java.util.Map<ImageView, String> fallbacks = new java.util.WeakHashMap<>();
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
     * Told each time a picture (or none) is shown, with the tile it needs behind it ({@link LogoShade#tile}): the
     * dark one for a white or cyan logo on a see-through background, the deep one for a logo in pale and middling
     * colours alike, worked out once per picture as it is loaded; the dark one for the light icon in place of a
     * missing logo; otherwise the light one.
     */
    volatile java.util.function.BiConsumer<ImageView, Integer> onShown;
    /** The tile each loaded logo needs, where it isn't the light one. */
    private final java.util.Map<String, Integer> tiles = new java.util.concurrent.ConcurrentHashMap<>();

    ImageLoader(File folder) {
        this.folder = folder;
        pool.execute(this::trim);
    }

    /** The picture's file: from disk when it was downloaded in the last month. @param store kept on disk */
    private byte[] bytes(String url, boolean store) throws IOException {
        File f = new File(folder, fileName(url));
        if (store && f.length() > 0 && System.currentTimeMillis() - f.lastModified() < KEEP_MS) {
            byte[] data = new byte[(int) f.length()];
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
                in.readFully(data);
                return data;
            } catch (IOException ignored) {
                // downloaded again
            }
        }
        byte[] data = Http.getBytes(url, 3 * 1024 * 1024);
        if (store && data.length > 0 && data.length <= MAX_STORED_BYTES) {
            try {
                Util.writeAtomically(f, out -> out.write(data));
                stored(data.length);
            } catch (IOException ignored) {
                // shown all the same
            }
        }
        return data;
    }

    /** Notes bytes written; trims the folder again once enough are, so a TV left on for days stays within bounds. */
    void stored(long bytes) {
        if (storedSinceTrim.addAndGet(bytes) < TRIM_EVERY_BYTES) return;
        storedSinceTrim.set(0);
        trim();
    }

    private static String fileName(String url) {
        return Util.sha256Hex(url);
    }

    /** At start and as downloads add up: deletes the oldest downloads when they take too much space, and unfinished ones. */
    private void trim() {
        Util.trim(folder, null, Integer.MAX_VALUE, MAX_DISK_BYTES, MAX_DISK_BYTES * 2 / 3, System.currentTimeMillis());
    }

    /** What a picture is known by, in the cache and as the tag of the view showing it. */
    static String key(String url, int maxPx) {
        return url + "@" + maxPx;
    }

    void load(final String url, final ImageView iv, final int maxPx) {
        load(url, iv, maxPx, null);
    }

    /** @param none what shows when there's no picture or it can't be loaded (an emoji, drawn as its icon: {@link GlyphDrawable}), or null */
    void load(final String url, final ImageView iv, final int maxPx, final String none) {
        load(url, iv, maxPx, none, null);
    }

    /**
     * Loads {@code url} into {@code iv}; if {@code url} is absent or fails to load and {@code fallbackUrl} is
     * provided, falls back to loading {@code fallbackUrl} before showing {@code none}.
     */
    void load(final String url, final ImageView iv, final int maxPx, final String none, final String fallbackUrl) {
        load(url, iv, maxPx, none, fallbackUrl, true);
    }

    /** A song's album art, falling back to {@code fallbackUrl} (the station's logo): kept in memory only, and few. */
    void loadArt(final String url, final ImageView iv, final int maxPx, final String none, final String fallbackUrl) {
        load(url, iv, maxPx, none, fallbackUrl, false);
    }

    private void load(final String url, final ImageView iv, final int maxPx, final String none, final String fallbackUrl, final boolean store) {
        final String alt = fallbackUrl != null && !fallbackUrl.isEmpty() && !fallbackUrl.equals(url) ? fallbackUrl : null;
        // The picture the view showed for the same station (its logo or a song's art) stays until the next one lands;
        // anything else is cleared at once.
        String wasAlt = fallbacks.get(iv);
        boolean sameStation = wasAlt != null && (wasAlt.equals(alt) || wasAlt.equals(url)); // next song, or back to the logo
        if (alt != null) fallbacks.put(iv, alt);
        else if (wasAlt != null) fallbacks.remove(iv);
        boolean missing = url == null || url.isEmpty() || failed.skip(url, System.currentTimeMillis());
        if (missing && alt != null) {
            load(alt, iv, maxPx, none, null);
            return;
        }
        final String key = key(url, maxPx);
        Object previous = iv.getTag();
        boolean sameKey = key.equals(previous);
        final LruCache<String, Bitmap> memory = store ? cache : art;
        Bitmap hit = missing ? null : memory.get(key);
        // Unchanged row while its logo is still downloading: keep the existing subscription without detaching.
        if (!missing && hit == null && sameKey && pending.keep(key, iv, none, alt)) return;
        if (!sameKey) {
            if (previous instanceof String) pending.detach((String) previous, iv);
            iv.setTag(key);
        }
        if (missing) {
            showNone(iv, none);
            return;
        }
        if (hit != null) {
            // A row bound again (or a failed artwork falling back to an already-shown cached logo) avoids re-setting the bitmap.
            if (!showing(iv, hit)) iv.setImageBitmap(hit);
            shown(iv, tiles.getOrDefault(key, LogoShade.LIGHT_TILE));
            return;
        }
        // From this station's logo to a song's art, or from one song's art to the next: the picture stays until the
        // new one lands. Another station's picture is cleared at once.
        boolean keepStationLogo = sameStation || (alt != null && key(alt, maxPx).equals(previous));
        if (!keepStationLogo) {
            if (iv.getDrawable() != null) iv.setImageDrawable(null);
            shown(iv, LogoShade.LIGHT_TILE); // a reused row: the light tile while the next picture loads
        }
        if (pool.isShutdown()) return; // the screen is closing
        if (!pending.attach(key, iv, none, alt)) return;
        try {
            pool.execute(() -> {
                if (!pending.start(key)) return;
                Bitmap bmp = null;
                // Only a picture that can't be shown at all is given up on: the network may be back in a minute.
                boolean forGood = false;
                try {
                    byte[] data = bytes(url, store);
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
                        int tile = LogoShade.tile(px, w, box);
                        if (tile != LogoShade.LIGHT_TILE) tiles.put(key, tile);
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
                    memory.put(key, result);
                }
                main.post(() -> {
                    java.util.Map<ImageView, PendingImages.Options> targets = pending.finishWithOptions(key);
                    if (targets == null || pool.isShutdown()) return;
                    for (java.util.Map.Entry<ImageView, PendingImages.Options> entry : targets.entrySet()) {
                        ImageView target = entry.getKey();
                        if (!key.equals(target.getTag())) continue;
                        PendingImages.Options opt = entry.getValue();
                        if (result == null) {
                            if (opt.fallbackUrl != null) load(opt.fallbackUrl, target, maxPx, opt.none, null);
                            else showNone(target, opt.none);
                        } else {
                            if (!showing(target, result)) target.setImageBitmap(result);
                            shown(target, tiles.getOrDefault(key, LogoShade.LIGHT_TILE));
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

    private void shown(ImageView iv, int tile) {
        java.util.function.BiConsumer<ImageView, Integer> tell = onShown;
        if (tell != null) tell.accept(iv, tile);
    }

    /** The icon for no picture, made only when one is missing; the same one already showing is kept. */
    private void showNone(ImageView iv, String none) {
        if (none == null) {
            if (iv.getDrawable() != null) iv.setImageDrawable(null);
        } else if (!(iv.getDrawable() instanceof GlyphDrawable) || !((GlyphDrawable) iv.getDrawable()).glyph.equals(none)) {
            iv.setImageDrawable(new GlyphDrawable(none));
        }
        shown(iv, none != null ? LogoShade.DARK_TILE : LogoShade.LIGHT_TILE); // after the icon is in: whoever is told looks at what the view shows now
    }

    void clearCache() {
        cache.evictAll();
        art.evictAll();
        tiles.clear();
        failed.clear();
    }

    void shutdown() {
        pool.shutdownNow();
    }
}
