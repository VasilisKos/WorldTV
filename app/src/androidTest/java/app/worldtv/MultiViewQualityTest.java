package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaLoadData;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Focus view: putting a side pane in the main view swaps two panes' quality limits. Each pane's level must
 * follow its new limit without the player stalling or starting over. (A limit in the player's track settings
 * made live HLS throw its buffer away and stall about 1.5 s on the TVs.) The stream has three levels,
 * 200, 400 and 800 kbps; once listed with their sizes, once by rate only, as Pluto TV does.
 *
 * Run on the gumtv_test emulator or an authorized TV: connectedDebugAndroidTest (ANDROID_SERIAL picks one).
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class MultiViewQualityTest {
    private static final String TAG = "MultiViewQualityTest";
    private static final int LOW = 200_000, TOP = 800_000;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Context fixtures = InstrumentationRegistry.getInstrumentation().getContext();
    private final HandlerThread thread = new HandlerThread("players");
    private Handler handler;
    private final Pane main = new Pane(), side = new Pane();

    /** A player made as WorldTV makes one for a multi-view pane, and what it did. */
    private final class Pane {
        final PaneSelection.Limit limit = new PaneSelection.Limit();
        ExoPlayer player;
        volatile int loading; // the rate of the level loading now
        volatile int stalls;  // times it waited for data after it first played
        volatile boolean played;
        long lastPosition;

        void start(String uri) {
            player = new ExoPlayer.Builder(context, new WholePictures(context))
                    .setLooper(thread.getLooper())
                    .setLoadControl(MainActivity.multiViewLoadControl())
                    .setTrackSelector(new DefaultTrackSelector(context, new PaneSelection(limit, MainActivity.MULTI_VIEW_BETTER_AFTER_MS)))
                    .build();
            player.setVolume(0f);
            player.addAnalyticsListener(new AnalyticsListener() {
                @Override public void onDownstreamFormatChanged(EventTime time, MediaLoadData data) {
                    if (data.trackFormat != null && data.trackType != C.TRACK_TYPE_AUDIO) loading = data.trackFormat.bitrate;
                }

                @Override public void onPlaybackStateChanged(EventTime time, int state) {
                    if (state == Player.STATE_READY) played = true;
                    else if (state == Player.STATE_BUFFERING && played) stalls++;
                }
            });
            PlaylistRepair repair = new PlaylistRepair();
            MediaItem item = new MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.APPLICATION_M3U8).setTag(repair).build();
            player.setMediaSource(new HlsMediaSource.Factory(new DefaultDataSource.Factory(context))
                    .setPlaylistParserFactory(repair).createMediaSource(item));
            player.prepare();
            player.play();
        }

        /** Playback only goes forward. */
        boolean movesOn() {
            long now = player.getCurrentPosition();
            boolean forward = now >= lastPosition;
            lastPosition = now;
            return forward;
        }
    }

    @Test
    public void levelsListedWithSizes() throws Exception {
        String uri = copy("hls/ladder", "sized.m3u8");
        swap(uri, () -> {
            main.limit.height = 0;     // the main view: any level
            side.limit.height = 100;   // a side pane: the 96p level
        }, () -> {
            main.limit.height = 100;
            side.limit.height = 0;
        });
    }

    @Test
    public void levelsListedByRateOnly() throws Exception {
        String uri = copy("hls/ladder", "rates.m3u8");
        swap(uri, () -> {
            main.limit.rate = Integer.MAX_VALUE;
            side.limit.rate = LOW;
        }, () -> {
            main.limit.rate = LOW;
            side.limit.rate = Integer.MAX_VALUE;
        });
    }

    private void swap(String uri, Runnable focus, Runnable swapped) throws Exception {
        thread.start();
        handler = new Handler(thread.getLooper());
        focus.run();
        on(() -> {
            main.start(uri);
            side.start(uri);
            return null;
        });
        waitFor("the main pane at the top level and the side pane at the lowest", 15_000,
                () -> main.loading == TOP && side.loading == LOW && main.player.isPlaying() && side.player.isPlaying());
        assertEquals("the side pane went over its limit", LOW, side.loading);

        long swappedAt = SystemClock.elapsedRealtime();
        swapped.run(); // the side pane is put in the main view
        waitFor("the levels to follow the swap", 40_000, () -> {
            assertTrue("a pane started over", main.movesOn() && side.movesOn());
            return main.loading == LOW && side.loading == TOP;
        });
        long took = SystemClock.elapsedRealtime() - swappedAt;
        Log.i(TAG, uri + ": levels followed the swap after " + took + " ms");
        assertEquals("the main pane stalled", 0, main.stalls);
        assertEquals("the side pane stalled", 0, side.stalls);
        assertEquals(Player.STATE_READY, (int) on(() -> main.player.getPlaybackState()));
        assertEquals(Player.STATE_READY, (int) on(() -> side.player.getPlaybackState()));
    }

    /** The test's streams, copied where the player reads them (its asset reader only sees the app's own). */
    private String copy(String dir, String playlist) throws IOException {
        File to = new File(context.getCacheDir(), dir);
        if (!to.isDirectory() && !to.mkdirs()) throw new IOException("can't make " + to);
        for (String name : fixtures.getAssets().list(dir)) {
            try (InputStream in = fixtures.getAssets().open(dir + "/" + name);
                 OutputStream out = new FileOutputStream(new File(to, name))) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
        }
        return Uri.fromFile(new File(to, playlist)).toString();
    }

    private <T> T on(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        handler.post(task);
        return task.get(5, TimeUnit.SECONDS);
    }

    private void waitFor(String what, long ms, Callable<Boolean> done) throws Exception {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!on(done)) {
            if (SystemClock.elapsedRealtime() > end) {
                throw new AssertionError("timed out waiting for " + what + ": main " + main.loading + " bps, "
                        + main.stalls + " stalls; side " + side.loading + " bps, " + side.stalls + " stalls");
            }
            SystemClock.sleep(50);
        }
    }

    @After
    public void release() throws Exception {
        if (handler != null) on(() -> {
            if (main.player != null) main.player.release();
            if (side.player != null) side.player.release();
            return null;
        });
        thread.quitSafely();
    }
}
