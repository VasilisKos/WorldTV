package app.worldtv;

import android.view.Gravity;

import androidx.media3.common.Player;

import java.util.Arrays;
import java.util.Locale;

/**
 * One stream's playback readings. It follows the stream when its player moves to another pane.
 * Only real values from the player are shown; anything it doesn't report is left out.
 */
final class StreamHealth {
    enum State {
        LOADING("Loading…", 0xFFEBC16B), PLAYING("Playing", 0xFF4ADE80),
        BUFFERING("Buffering", 0xFFFFB454), PAUSED("Paused", 0xFF9CCEFF),
        ENDED("The stream has ended.", 0xFF8B98A9), ERROR("Playback error", 0xFFFF7878);

        final String label;
        final int color;

        State(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    static final String[] CORNERS = {"top-left", "top-right", "bottom-left", "bottom-right"};
    static final String[] CORNER_NAMES = {"Top left", "Top right", "Bottom left", "Bottom right"};
    static final String DEFAULT_CORNER = "top-right";
    /** Fixed width (dp) in multi-view so switching between panes does not resize the overlay. */
    static final int MULTI_VIEW_WIDTH_DP = 310;
    /** Samples further apart than this came from a hidden or stopped pane, so the gap isn't counted. */
    static final long MAX_GAP_MS = 2500;

    /** Maximum number of single-line rows shown in multi-view (header, channel name, video/codec, audio, optional even volume, buffer, delay, drops, buffering). */
    static int multiViewLines(boolean evenVolume) {
        return evenVolume ? 10 : 9;
    }

    private State previous;
    private long lastSample, bufferedMs;

    static State state(boolean error, int playbackState, boolean playWhenReady, boolean playing, boolean paused) {
        if (error) return State.ERROR;
        if (playbackState == Player.STATE_ENDED) return State.ENDED;
        if (paused || !playWhenReady) return State.PAUSED;
        if (playbackState == Player.STATE_BUFFERING) return State.BUFFERING;
        return playbackState == Player.STATE_READY && playing ? State.PLAYING : State.LOADING;
    }

    /** Records a sample and returns the total time spent buffering while the readings were shown. */
    long track(State state, long now) {
        if (previous == State.BUFFERING && now - lastSample <= MAX_GAP_MS) bufferedMs += now - lastSample;
        previous = state;
        lastSample = now;
        return bufferedMs;
    }

    /** Hidden: the next sample starts a new interval. */
    void suspend() {
        previous = null;
    }

    /** "1920×1080 · 50 fps · 4.20 Mbps"; unknown parts are left out. */
    static String video(int width, int height, float fps, int bitrate) {
        StringBuilder b = new StringBuilder();
        if (width > 0 && height > 0) b.append(width).append('×').append(height);
        if (fps > 0) Channel.sep(b, Channel.KINDS_TIGHT).append(Math.round(fps)).append(" fps");
        if (bitrate > 0) Channel.sep(b, Channel.KINDS_TIGHT).append(String.format(Locale.ROOT, "%.2f Mbps", bitrate / 1_000_000.0));
        return b.toString();
    }

    /** "mp4a.40.2 · 48 kHz · 2 ch · 128 kbps"; unknown parts are left out. */
    static String audio(String codec, int sampleRate, int channels, int bitrate) {
        StringBuilder b = new StringBuilder();
        if (codec != null && !codec.isEmpty()) b.append(codec);
        if (sampleRate > 0) Channel.sep(b, Channel.KINDS_TIGHT).append(String.format(Locale.ROOT, "%.1f kHz", sampleRate / 1000.0).replace(".0 ", " "));
        if (channels > 0) Channel.sep(b, Channel.KINDS_TIGHT).append(channels).append(" ch");
        if (bitrate > 0) Channel.sep(b, Channel.KINDS_TIGHT).append(Math.round(bitrate / 1000.0)).append(" kbps");
        return b.toString();
    }

    /** The codec string the stream declares, or its format when it declares none. */
    static String codec(String codecs, String mimeType) {
        if (codecs != null && !codecs.isEmpty()) return codecs;
        if (mimeType == null) return "";
        int slash = mimeType.indexOf('/');
        return slash >= 0 ? mimeType.substring(slash + 1) : mimeType;
    }

    static String seconds(double s) {
        return I18n.f("%s s", String.format(Locale.ROOT, "%.1f", Math.max(0, s)));
    }

    /** A live delay: seconds while it is short, then minutes, hours or days (streams with long rewind windows). */
    static String delay(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s < 120) return seconds(Math.max(0, ms) / 1000.0);
        if (s < 2 * 3600) return I18n.f("%d min", s / 60);
        if (s < 2 * 86400) return I18n.f("%d h", s / 3600);
        return I18n.f("%d d", s / 86400);
    }

    static String corner(String value) {
        return Arrays.asList(CORNERS).contains(value) ? value : DEFAULT_CORNER;
    }

    static String nextCorner(String value) {
        return CORNERS[(Arrays.asList(CORNERS).indexOf(corner(value)) + 1) % CORNERS.length];
    }

    static String cornerName(String value) {
        return CORNER_NAMES[Arrays.asList(CORNERS).indexOf(corner(value))];
    }

    static int gravity(String value) {
        String c = corner(value);
        return (c.startsWith("top") ? Gravity.TOP : Gravity.BOTTOM) | (c.endsWith("left") ? Gravity.START : Gravity.END);
    }
}
