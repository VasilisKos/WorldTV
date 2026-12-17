package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Surface;

import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * A TV has a few hardware video decoders for every app together: the Google TV Streamer four, and another app
 * paused in the background can keep one. With them all taken, a multi-view pane must still play, on another
 * decoder (the Google TV Streamer's low-latency one, or the software one), instead of failing as a broken channel.
 *
 * Run on a TV whose hardware decoders run out (Google TV Streamer, Fire TV): connectedDebugAndroidTest
 * (ANDROID_SERIAL picks one). The gumtv_test emulator's decoder never runs out, so there it fails saying so.
 * The player is silent and the decoders it takes are given back at the end.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class DecoderFallbackTest {
    private static final String TAG = "DecoderFallbackTest";
    private final HandlerThread thread = new HandlerThread("players");
    private Handler handler;
    private final List<MediaCodec> taken = new ArrayList<>();
    private ExoPlayer player;
    private Surface surface;
    private volatile String decoder;

    @Test
    public void aPaneStillPlaysWhenEveryHardwareDecoderIsTaken() throws Exception {
        String hardware = PanePlayers.hardwareAvcDecoder();
        taken.addAll(PanePlayers.leaveFree(0));

        String uri = PanePlayers.copy("hls/muxed", "index.m3u8");
        thread.start();
        handler = new Handler(thread.getLooper());
        surface = new Surface(new SurfaceTexture(false)); // where a pane's pictures go
        player = Reach.on(handler, () -> {
            ExoPlayer p = PanePlayers.start(handler, new PaneSelection.Limit(), uri, new AnalyticsListener() {
                @Override public void onVideoDecoderInitialized(EventTime time, String name, long initializedTimestampMs, long initializationDurationMs) {
                    decoder = name;
                }
            });
            p.setVideoSurface(surface);
            return p;
        });
        // A second of pictures out of the decoder, counted as WorldTV's freeze check counts them.
        PanePlayers.waitFor(handler, "the pane to play", 20_000,
                () -> player.isPlaying() && pictures() >= 25,
                () -> "\n  state " + player.getPlaybackState() + ", decoder " + decoder + ", " + pictures() + " pictures, error "
                        + (player.getPlayerError() == null ? "none" : player.getPlayerError().getErrorCodeName()
                        + ": " + player.getPlayerError().getCause()));
        Log.i(TAG, "played on " + decoder);
        assertNotEquals("played on the hardware decoder it couldn't have", hardware, decoder);
        assertEquals(Player.STATE_READY, (int) Reach.on(handler, () -> player.getPlaybackState()));
    }

    /** The pictures out so far; none before there is a decoder. */
    private int pictures() {
        return player.getVideoDecoderCounters() == null ? 0 : MainActivity.pictures(player.getVideoDecoderCounters());
    }

    @After
    public void release() throws Exception {
        if (player != null) Reach.on(handler, () -> {
            player.release();
            return null;
        });
        thread.quitSafely();
        if (surface != null) surface.release();
        for (MediaCodec codec : taken) codec.release();
    }
}
