package app.worldtv;

import androidx.media3.common.Timeline;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.upstream.Allocator;
import androidx.media3.exoplayer.upstream.DefaultAllocator;

/**
 * A pane's buffering: as one stream's while it is the only one, as multi-view's while there are several. It
 * follows as panes come and go, without rebuilding the player (which would stop the stream for a moment).
 * Both share the memory they buffer into and hear of everything the player does; only the one in use decides.
 */
@UnstableApi
final class PaneLoadControl implements LoadControl {
    private final DefaultAllocator allocator = new DefaultAllocator(true, androidx.media3.common.C.DEFAULT_BUFFER_SEGMENT_SIZE);
    private final LoadControl single = new DefaultLoadControl.Builder().setAllocator(allocator).build();
    private final LoadControl multi = MainActivity.multiViewLoadControl(allocator);
    /** Set on the main thread, read on the player's while it loads. */
    volatile boolean multiView;

    LoadControl inUse() {
        return multiView ? multi : single;
    }

    @Override public void onPrepared(PlayerId id) {
        single.onPrepared(id);
        multi.onPrepared(id);
    }

    @Override public void onTracksSelected(Parameters p, TrackGroupArray groups, ExoTrackSelection[] selections) {
        single.onTracksSelected(p, groups, selections);
        multi.onTracksSelected(p, groups, selections);
    }

    @Override public void onStopped(PlayerId id) {
        single.onStopped(id);
        multi.onStopped(id);
    }

    @Override public void onReleased(PlayerId id) {
        single.onReleased(id);
        multi.onReleased(id);
    }

    @Override public Allocator getAllocator() {
        return allocator;
    }

    @Override public long getBackBufferDurationUs(PlayerId id) {
        return inUse().getBackBufferDurationUs(id);
    }

    @Override public boolean retainBackBufferFromKeyframe(PlayerId id) {
        return inUse().retainBackBufferFromKeyframe(id);
    }

    @Override public boolean shouldContinueLoading(Parameters p) {
        return inUse().shouldContinueLoading(p);
    }

    @Override public boolean shouldStartPlayback(Parameters p) {
        return inUse().shouldStartPlayback(p);
    }

    @Override public boolean shouldContinuePreloading(Timeline timeline, MediaSource.MediaPeriodId id, long bufferedDurationUs) {
        return inUse().shouldContinuePreloading(timeline, id, bufferedDurationUs);
    }
}
