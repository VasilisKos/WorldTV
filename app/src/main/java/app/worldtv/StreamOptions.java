package app.worldtv;

import java.util.Set;

/** Session choices follow a stream when its pane moves or expands. */
final class StreamOptions {
    private String key;
    private Boolean captions;
    int height; // 0 selects Auto
    /** The quality limit for a small pane didn't work with this stream. */
    boolean uncapped;

    /** Returns whether this is a different stream, so its choices start over. */
    boolean tune(String next) {
        if (next.equals(key)) return false;
        key = next;
        captions = null;
        height = 0;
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
        if (height != 0 || uncapped || paneHeight <= 0) return 0;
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
