package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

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
import java.util.concurrent.Callable;

/**
 * Multi-view leaves the sound of panes that aren't heard undecoded. Moving to such a pane must still be heard
 * quickly. Four players are set up the way WorldTV's panes are and the sound moves from pane to pane, as with
 * the arrows. Each move must be heard within {@link #BUDGET_MS}, without the picture starting over.
 *
 * Run on the gumtv_test emulator or an authorized TV: connectedDebugAndroidTest (ANDROID_SERIAL picks one).
 * The players are silent (volume 0) and use the debug app, so the TV's own WorldTV is left alone.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class MultiViewSoundTest {
    /** The longest a chosen pane may stay silent. Measured 0.3-0.8 s on the Fire TV Stick and Google TV Streamer. */
    static final long BUDGET_MS = 1000;
    private static final String TAG = "MultiViewSoundTest";
    private static final int PANES = 4;

    private final HandlerThread thread = new HandlerThread("players");
    private Handler handler;
    private final List<ExoPlayer> players = new ArrayList<>();
    /** When each player's sound started playing, or 0. */
    private final long[] soundAt = new long[PANES];

    @Test
    public void soundMixedIntoTheVideoSegments() throws Exception {
        moveSoundAround(PanePlayers.copy("hls/muxed", "index.m3u8"));
    }

    @Test
    public void soundInItsOwnPlaylist() throws Exception {
        moveSoundAround(PanePlayers.copy("hls/separate", "index.m3u8"));
    }

    private void moveSoundAround(String uri) throws Exception {
        thread.start();
        handler = new Handler(thread.getLooper());
        on(() -> {
            for (int i = 0; i < PANES; i++) players.add(pane(i, uri));
            hear(0);
            return null;
        });
        waitFor("all panes playing", 20_000, () -> {
            for (ExoPlayer p : players) {
                if (p.getPlaybackState() != Player.STATE_READY || !p.isPlaying() || p.getCurrentPosition() < 1500) return false;
            }
            return true;
        });

        List<Long> times = new ArrayList<>();
        for (int next = 1; next < PANES; next++) {
            final int pane = next;
            assertNull("pane " + pane + " decodes its sound while muted", on(() -> players.get(pane).getAudioFormat()));
            long before = on(() -> players.get(pane).getCurrentPosition());
            long asked = on(() -> {
                soundAt[pane] = 0;
                hear(pane);
                return SystemClock.elapsedRealtime();
            });
            waitFor("sound of pane " + pane, BUDGET_MS * 5, () -> soundAt[pane] != 0);
            long took = soundAt[pane] - asked;
            times.add(took);
            Log.i(TAG, uri + ": pane " + pane + " heard after " + took + " ms");
            assertTrue("pane " + pane + " heard after " + took + " ms, over " + BUDGET_MS + " ms", took <= BUDGET_MS);
            assertNotNull(on(() -> players.get(pane).getAudioFormat()));
            long after = on(() -> players.get(pane).getCurrentPosition());
            assertTrue("pane " + pane + " started over: " + before + " -> " + after + " ms", after >= before);
            final int left = pane - 1;
            waitFor("pane " + left + " to drop its sound", 3000, () -> players.get(left).getAudioFormat() == null);
            assertEquals(Player.STATE_READY, (int) on(() -> players.get(pane).getPlaybackState()));
        }
        Log.i(TAG, uri + ": " + times);
    }

    /** A pane's player, made as WorldTV makes one for multi-view. */
    private ExoPlayer pane(int index, String uri) {
        return PanePlayers.start(handler, new PaneSelection.Limit(), uri, new AnalyticsListener() {
            @Override public void onAudioPositionAdvancing(EventTime time, long playoutStartSystemTimeMs) {
                soundAt[index] = SystemClock.elapsedRealtime();
            }
        });
    }

    /** What WorldTV's applyVolume does to the panes' sound: the others first, then the one heard. */
    private void hear(int heard) {
        for (int i = 0; i < players.size(); i++) {
            if (i != heard) set(i, false);
        }
        set(heard, true);
    }

    private void set(int i, boolean heard) {
        ExoPlayer p = players.get(i);
        p.setTrackSelectionParameters(MainActivity.withAudio(p.getTrackSelectionParameters(),
                MainActivity.decodesAudio(heard, true)));
    }

    private <T> T on(Callable<T> work) throws Exception {
        return PanePlayers.on(handler, work);
    }

    private void waitFor(String what, long ms, Callable<Boolean> done) throws Exception {
        PanePlayers.waitFor(handler, what, ms, done, this::states);
    }

    private String states() {
        StringBuilder b = new StringBuilder();
        for (ExoPlayer p : players) {
            b.append("\n  state ").append(p.getPlaybackState()).append(p.isPlaying() ? " playing" : "")
                    .append(" at ").append(p.getCurrentPosition()).append(" ms");
            if (p.getPlayerError() != null) b.append(", ").append(p.getPlayerError().getErrorCodeName())
                    .append(": ").append(p.getPlayerError().getCause());
        }
        return b.toString();
    }

    @After
    public void release() throws Exception {
        if (handler != null) on(() -> {
            for (ExoPlayer p : players) p.release();
            return null;
        });
        thread.quitSafely();
    }
}
