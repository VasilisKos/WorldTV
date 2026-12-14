package app.worldtv;

import androidx.media3.common.Format;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.util.Clock;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection;
import androidx.media3.exoplayer.upstream.BandwidthMeter;

import com.google.common.collect.ImmutableList;

/**
 * Picks a stream's quality level within what its pane is worth showing. The limit moves with the pane
 * (more panes, a pane put in the main view) and the level follows at the next segment. A limit in the
 * player's track settings would instead throw the buffer away: live HLS then stalls for a moment.
 */
@UnstableApi
final class PaneSelection extends AdaptiveTrackSelection.Factory {
    /** Set on the main thread, read on the player's while it loads. */
    static final class Limit {
        /** The tallest picture; 0 for any. */
        volatile int height;
        /** The highest rate, for levels listed without sizes; Integer.MAX_VALUE for any. */
        volatile int rate = Integer.MAX_VALUE;
    }

    private final Limit limit;
    private final int betterAfterMs;

    /**
     * @param betterAfterMs how much must be buffered before a better level is taken. Multi-view's small buffer
     *                      never holds the default 10 s once HLS counts the segment a switch loads again.
     */
    PaneSelection(Limit limit, int betterAfterMs) {
        this.limit = limit;
        this.betterAfterMs = betterAfterMs;
    }

    /** Whether a level is within the limit; one listed without size or rate can't be judged, and is. */
    static boolean fits(Format format, int height, int rate) {
        if (height > 0 && format.height > height) return false;
        return format.bitrate == Format.NO_VALUE || format.bitrate <= rate;
    }

    @Override
    protected AdaptiveTrackSelection createAdaptiveTrackSelection(TrackGroup group, int[] tracks, int type,
            BandwidthMeter bandwidthMeter, ImmutableList<AdaptiveTrackSelection.AdaptationCheckpoint> checkpoints) {
        // Otherwise the settings of AdaptiveTrackSelection.Factory(), which WorldTV used before.
        return new AdaptiveTrackSelection(group, tracks, type, bandwidthMeter,
                betterAfterMs, AdaptiveTrackSelection.DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS,
                AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS, AdaptiveTrackSelection.DEFAULT_MAX_WIDTH_TO_DISCARD,
                AdaptiveTrackSelection.DEFAULT_MAX_HEIGHT_TO_DISCARD, AdaptiveTrackSelection.DEFAULT_BANDWIDTH_FRACTION,
                AdaptiveTrackSelection.DEFAULT_BUFFERED_FRACTION_TO_LIVE_EDGE_FOR_QUALITY_INCREASE, checkpoints, Clock.DEFAULT) {
            @Override
            protected boolean canSelectFormat(Format format, int trackBitrate, long effectiveBitrate) {
                // When nothing fits, the lowest level plays.
                return fits(format, limit.height, limit.rate) && super.canSelectFormat(format, trackBitrate, effectiveBitrate);
            }
        };
    }
}
