package app.worldtv;

import java.util.Set;

/** Session choices follow a stream when its pane moves or expands. */
final class StreamOptions {
    private String key;
    private Boolean captions;
    int height, bitrate; // both zero selects Auto
    int autoLimit = Integer.MAX_VALUE;
    private long stableSince = -1;
    private long ignoreBufferBefore;

    /** Changing the selected tracks can itself flush the player and refill the buffer.
     * Do not react to that refill by forcing yet another track change. */
    void tracksChanged(long now) {
        ignoreBufferBefore = now + 12_000;
    }

    boolean canAdapt(long bufferStart) {
        return automatic() && bufferStart >= ignoreBufferBefore;
    }

    private static final long RECOVER_MS = 45_000;

    boolean automatic() {
        return height == 0 && bitrate == 0;
    }

    void quality(int level, boolean byRate) {
        height = byRate ? 0 : level;
        bitrate = byRate ? level : 0;
        autoLimit = Integer.MAX_VALUE;
        stableSince = -1;
    }

    /** After an interruption, leave adaptation on but take the current rate out of
     * consideration until playback has been stable. Never raise a previous limit here. */
    boolean rebuffer(int current, Set<Integer> rates) {
        stableSince = -1;
        if (!automatic() || current <= 0) return false;
        int lower = 0;
        for (int rate : rates) if (rate < current) lower = Math.max(lower, rate);
        if (lower == 0 || lower >= autoLimit) return false;
        autoLimit = lower;
        return true;
    }

    boolean releaseRateLimit() {
        if (autoLimit == Integer.MAX_VALUE) return false;
        autoLimit = Integer.MAX_VALUE;
        stableSince = -1;
        return true;
    }

    boolean playing(long now, boolean running) {
        if (autoLimit == Integer.MAX_VALUE) return false;
        if (!running) stableSince = -1;
        else if (stableSince < 0) stableSince = now;
        else if (now - stableSince >= RECOVER_MS) return releaseRateLimit();
        return false;
    }

    /** The quality limit for a small pane didn't work with this stream. */
    boolean uncapped;

    /** Returns whether this is a different stream, so its choices start over. */
    boolean tune(String next) {
        if (next.equals(key)) return false;
        key = next;
        ignoreBufferBefore = 0;
        captions = null;
        quality(0, false);
        uncapped = false;
        return true;
    }

    boolean captions(boolean defaultOn) {
        return captions == null ? defaultOn : captions;
    }

    void toggleCaptions(boolean defaultOn) {
        captions = !captions(defaultOn);
    }

    void useDefaultCaptions() {
        captions = null;
    }

    /** Below this a picture looks poor even in a small pane. */
    static final int MIN_HEIGHT = 360;

    /**
     * The tallest quality level Auto may use in a multi-view pane, or 0 for no limit.
     *
     * @param paneHeight what suits the pane's size, 0 outside multi-view
     * @param heights    the stream's levels, empty while they aren't known
     */
    int cap(int paneHeight, Set<Integer> heights) {
        if (!automatic() || uncapped || paneHeight <= 0) return 0;
        int below = 0, above = Integer.MAX_VALUE;
        for (int h : heights) {
            if (h <= paneHeight) below = Math.max(below, h);
            else above = Math.min(above, h);
        }
        // Only a very low level fits: the next one up is the better choice.
        return below < MIN_HEIGHT && above != Integer.MAX_VALUE ? above : paneHeight;
    }

    static boolean tallerThan(int cap, Set<Integer> heights) {
        if (cap <= 0 || heights.size() < 2) return false;
        for (int h : heights) if (h > cap) return true;
        return false;
    }
}
