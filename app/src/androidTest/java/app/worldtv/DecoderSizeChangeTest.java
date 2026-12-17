package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;

import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * A pane that goes on to a stream of another picture size (as TRT World 1080p, then 24 Hour Free Movies 720p).
 * The emulator's decoder drew the new picture at the old size, small in a corner: there it is made afresh. A TV's
 * decoder copes, and keeps being reused.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class DecoderSizeChangeTest {
    private final HandlerThread thread = new HandlerThread("size change");
    private Handler handler;
    private ExoPlayer player;

    @After
    public void release() {
        if (player != null) Reach.on(handler, () -> {
            player.release();
            return null;
        });
        thread.quitSafely();
    }

    @Test
    public void aStreamOfAnotherSizeGetsAFreshDecoderOnlyWhereTheOldOneWouldKeepItsSize() throws Exception {
        String big = PanePlayers.copy("hls/ladder", "h288.m3u8"), small = PanePlayers.copy("hls/ladder", "h96.m3u8");
        List<String> decoders = new ArrayList<>();
        List<DecoderReuseEvaluation> changes = new ArrayList<>();
        AnalyticsListener listener = new AnalyticsListener() {
            @Override public void onVideoDecoderInitialized(EventTime time, String name, long initializedAt, long took) {
                decoders.add(name);
            }

            @Override public void onVideoInputFormatChanged(EventTime time, Format format, DecoderReuseEvaluation reuse) {
                if (reuse != null) changes.add(reuse);
            }
        };
        thread.start();
        handler = new Handler(thread.getLooper());
        player = Reach.on(handler, () -> PanePlayers.start(handler, new PaneSelection.Limit(), big, listener));
        PanePlayers.waitFor(handler, "the 288p stream to play", 20_000,
                () -> player.isPlaying() && player.getVideoFormat() != null && player.getVideoFormat().height == 288,
                () -> " (decoders " + decoders + ")");

        // The same pane goes on to the 96p stream, as WorldTV tunes a pane to another channel.
        Reach.on(handler, () -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            player.setMediaSource(MainActivity.repairedHls(new DefaultDataSource.Factory(context), new MediaItem.Builder().setUri(small)));
            player.prepare();
            return null;
        });
        PanePlayers.waitFor(handler, "the 96p stream to play", 20_000,
                () -> player.isPlaying() && player.getVideoFormat() != null && player.getVideoFormat().height == 96,
                () -> " (decoders " + decoders + ", changes " + changes.size() + ")");

        List<DecoderReuseEvaluation> sizeChanges = Reach.on(handler, () -> {
            List<DecoderReuseEvaluation> out = new ArrayList<>();
            for (DecoderReuseEvaluation e : changes) if (e.oldFormat.height != e.newFormat.height) out.add(e);
            return out;
        });
        assertEquals("one change of size, 288p to 96p: " + sizeChanges, 1, sizeChanges.size());
        DecoderReuseEvaluation change = sizeChanges.get(0);
        assertNotNull(change.decoderName);
        boolean renew = WholePictures.renewForSize(change.decoderName, change.oldFormat, change.newFormat);
        boolean refusedForSize = (change.discardReasons & DecoderReuseEvaluation.DISCARD_REASON_WORKAROUND) != 0;
        if (renew) {
            assertEquals(change.decoderName + " keeps the old size: it should be made afresh",
                    DecoderReuseEvaluation.REUSE_RESULT_NO, change.result);
            assertTrue("refused for the size, as a workaround", refusedForSize);
            assertEquals("a second decoder for the 96p stream: " + decoders, 2, Reach.on(handler, decoders::size).intValue());
        } else {
            assertFalse(change.decoderName + " copes with a new size: it shouldn't be refused for it", refusedForSize);
        }
    }
}
