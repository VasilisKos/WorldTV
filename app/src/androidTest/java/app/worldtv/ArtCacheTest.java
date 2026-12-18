package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Owner (2026-12-17): no cache grows for ever. A song's album art is kept in memory only, and only the few shown
 * last; the logos' folder is trimmed again while WorldTV runs; and the picture stays while the next song's art
 * loads, so it never goes blank in between. Real pictures from the internet.
 */
@RunWith(AndroidJUnit4.class)
public class ArtCacheTest {
    private static final String LOGO = "https://images.open-epg.com/x1761.png";
    private File folder;
    private ImageLoader images;

    @Before
    public void make() {
        folder = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(), "art-cache-test");
        delete(folder);
        //noinspection ResultOfMethodCallIgnored
        folder.mkdirs();
        images = Reach.onMain(() -> new ImageLoader(folder));
    }

    @After
    public void clean() {
        delete(folder);
    }

    private static String art(int n) {
        return Reach.EURONEWS_LOGO + "?song=" + n; // the same real picture, known by another address each song
    }

    private static ImageView view() {
        return Reach.onMain(() -> new ImageView(InstrumentationRegistry.getInstrumentation().getTargetContext()));
    }

    private static boolean showing(ImageView iv, String url) {
        return Reach.onMain(() -> ImageLoader.key(url, 400).equals(iv.getTag()) && iv.getDrawable() instanceof BitmapDrawable);
    }

    @Test
    public void songArtStaysOffTheDiskWhileLogosAreKept() {
        ImageView song = view(), station = view();
        Reach.onMain(() -> {
            images.loadArt(art(1), song, 400, "📻", LOGO);
            images.load(LOGO, station, 400);
            return null;
        });
        assertTrue("the song's art never showed", Reach.waitUntil(() -> showing(song, art(1)), 20_000));
        assertTrue("the logo never showed", Reach.waitUntil(() -> showing(station, LOGO), 20_000));
        assertFalse("the song's art was written to disk", new File(folder, Util.sha256Hex(art(1))).exists());
        assertTrue("the logo wasn't kept on disk", new File(folder, Util.sha256Hex(LOGO)).exists());
    }

    @Test
    public void onlyTheLastFewSongsArtIsHeldInMemory() throws Exception {
        for (int n = 0; n < ImageLoader.ART_KEPT + 3; n++) {
            ImageView iv = view();
            String url = art(10 + n);
            Reach.onMain(() -> {
                images.loadArt(url, iv, 400, "📻", null);
                return null;
            });
            assertTrue("song " + n + "'s art never showed", Reach.waitUntil(() -> showing(iv, url), 20_000));
        }
        java.lang.reflect.Field f = ImageLoader.class.getDeclaredField("art");
        f.setAccessible(true);
        int held = ((LruCache<?, ?>) f.get(images)).size();
        assertTrue("held the art of " + held + " songs", held <= 4);
    }

    @Test
    public void thePictureStaysWhileTheNextSongsArtLoads() {
        ImageView stage = view();
        Reach.onMain(() -> {
            images.loadArt(art(20), stage, 400, "📻", LOGO);
            return null;
        });
        assertTrue("the first song's art never showed", Reach.waitUntil(() -> showing(stage, art(20)), 20_000));
        Drawable first = Reach.onMain(stage::getDrawable);
        Drawable meanwhile = Reach.onMain(() -> {
            images.loadArt(art(21), stage, 400, "📻", LOGO); // not loaded yet: it comes from the internet
            return stage.getDrawable();
        });
        assertNotNull("the picture went blank between songs", meanwhile);
        assertSame("the picture changed before the next art came", first, meanwhile);
        assertTrue("the next song's art never showed", Reach.waitUntil(() -> showing(stage, art(21)), 20_000));
    }

    @Test
    public void theLogosFolderIsTrimmedWhileRunning() throws IOException {
        byte[] eight = new byte[8 * 1024 * 1024];
        long old = System.currentTimeMillis() - 3_600_000L;
        for (int i = 0; i < 5; i++) { // 40 MB, more than the folder may hold
            File f = new File(folder, "old" + i);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(eight);
            }
            assertTrue(f.setLastModified(old + i));
        }
        images.stored(ImageLoader.TRIM_EVERY_BYTES); // as the downloads written since the last trim add up
        long left = 0;
        for (File f : folder.listFiles()) left += f.length();
        assertTrue("still " + left / (1024 * 1024) + " MB on disk", left <= 30L * 1024 * 1024);
    }

    private static void delete(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File each : in) delete(each);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
