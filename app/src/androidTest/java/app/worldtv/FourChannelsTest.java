package app.worldtv;

import static org.junit.Assert.assertTrue;

import android.media.MediaCodec;
import android.os.SystemClock;
import android.util.Log;

import androidx.media3.common.PlaybackException;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Four real channels in multi-view on a TV that has only three hardware video decoders free, as on the Google
 * TV Streamer (four in all) while another app keeps one: every pane plays, none is given up as broken.
 *
 * Run on a TV whose hardware decoders run out (Google TV Streamer, Fire TV): connectedDebugAndroidTest
 * (ANDROID_SERIAL picks one). The gumtv_test emulator's decoder never runs out, so there it fails saying so.
 * Real iptv-org channels; the debug app keeps its own data.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class FourChannelsTest {
    private static final String TAG = "FourChannelsTest";
    /** Channels with one stream each (nothing asks which), steady in earlier runs; others fill in if gone. */
    private static final List<String> STEADY = Arrays.asList("24 Hour Free Movies", "00s Replay", "70s Cinema", "111 TV");

    @Test
    public void fourChannelsPlayWithOnlyThreeHardwareDecodersFree() throws Exception {
        List<MediaCodec> held = PanePlayers.leaveFree(3);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<Channel> candidates = new ArrayList<>();
            scenario.onActivity(a -> {
                List<Channel> all = ((TvRepository) Reach.field(a, "tv")).data().all;
                for (String name : STEADY) {
                    for (Channel c : all) if (c.name.equals(name) && c.sources.size() == 1) candidates.add(c);
                }
                for (Channel c : all) {
                    if (candidates.size() == 30) break;
                    if (c.sources.size() == 1 && !c.sources.get(0).geoBlocked && !candidates.contains(c)) candidates.add(c);
                }
                Reach.call(a, "play", candidates, 0, true);
                for (int i = 1; i < 4; i++) Reach.call(a, "addMultiViewStream", candidates, i);
            });
            assertTrue("multi-view didn't open four panes", Reach.waitFor(scenario, a -> (int) Reach.field(a, "splitCount") == 4));
            Object[] panes = new Object[4];
            scenario.onActivity(a -> System.arraycopy((Object[]) Reach.field(a, "panes"), 0, panes, 0, 4));
            Channel[] shown = candidates.subList(0, 4).toArray(new Channel[0]);
            int next = 4;

            // Each pane shows pictures: a second's worth out of its decoder, counted as WorldTV's freeze check counts them. A channel whose stream is down
            // (iptv-org streams come and go) makes way for the next; a pane without a decoder fails the test.
            long end = SystemClock.elapsedRealtime() + 60_000;
            String state = "";
            boolean played = false;
            while (!played && SystemClock.elapsedRealtime() < end) {
                StringBuilder b = new StringBuilder();
                boolean all = true;
                for (int i = 0; i < 4; i++) {
                    Object pane = panes[i];
                    int[] pictures = {0};
                    int[] error = {-1};
                    boolean[] failed = {false};
                    scenario.onActivity(a -> {
                        failed[0] = (boolean) Reach.field(pane, "failed");
                        ExoPlayer p = (ExoPlayer) Reach.field(pane, "player");
                        if (p == null) return;
                        if (p.getPlayerError() != null) error[0] = p.getPlayerError().errorCode;
                        DecoderCounters video = p.getVideoDecoderCounters();
                        if (video != null) pictures[0] = MainActivity.pictures(video);
                    });
                    assertTrue("pane " + (i + 1) + " (" + shown[i].name + ") found no video decoder",
                            error[0] != PlaybackException.ERROR_CODE_DECODER_INIT_FAILED);
                    if (failed[0]) {
                        assertTrue("no more channels to try", next < candidates.size());
                        Log.i(TAG, "pane " + (i + 1) + ": " + shown[i].name + " is down (" + error[0] + "), trying " + candidates.get(next).name);
                        shown[i] = candidates.get(next);
                        int index = next++;
                        scenario.onActivity(a -> Reach.call(pane, "play", candidates, index));
                    }
                    b.append("\n  pane ").append(i + 1).append(' ').append(shown[i].name).append(": ").append(pictures[0]).append(" pictures");
                    all &= !failed[0] && pictures[0] >= 25;
                }
                state = b.toString();
                played = all;
                if (!played) SystemClock.sleep(500);
            }
            Log.i(TAG, state);
            assertTrue("not every pane played:" + state, played);
            scenario.onActivity(a -> Reach.call(a, "exitSplitScreen", true));
        } finally {
            for (MediaCodec codec : held) codec.release();
        }
    }
}
