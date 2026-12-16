package app.worldtv;

import java.util.HashMap;
import java.util.Map;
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
        newStream();
        return true;
    }

    /** Another of the channel's streams, or another channel: quality is automatic again and nothing learned applies. */
    void newStream() {
        quality(0, false);
        uncapped = false;
        forgetSizes();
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

    /**
     * How long each picture height has played at each rate of the stream, in ms: some streams list their levels
     * by rate only. Ads come in other sizes at the same rate (Pluto TV), so a level's size is the one it shows most.
     */
    private final Map<Integer, Map<Integer, Long>> shown = new HashMap<>();
    /** The level playing since {@code since}, or 0. */
    private int playingRate, playingHeight;
    private long since;

    /** Notes the size of the level playing from {@code now} on; true when a level's usual size changed. */
    boolean saw(int rate, int height, long now) {
        if (rate <= 0 || height <= 0) return false;
        int before = playingRate > 0 ? usualHeight(playingRate) : 0, next = usualHeight(rate);
        if (playingRate > 0) shown.get(playingRate).merge(playingHeight, Math.max(0, now - since), Long::sum);
        boolean changed = playingRate > 0 && usualHeight(playingRate) != before;
        shown.computeIfAbsent(rate, r -> new HashMap<>()).putIfAbsent(height, 0L);
        changed |= usualHeight(rate) != next;
        playingRate = rate;
        playingHeight = height;
        since = now;
        return changed;
    }

    /** The height a level has shown longest, or 0 when it hasn't played. */
    private int usualHeight(int rate) {
        Map<Integer, Long> heights = shown.get(rate);
        if (heights == null) return 0;
        int usual = 0;
        long most = -1;
        for (Map.Entry<Integer, Long> e : heights.entrySet()) {
            if (e.getValue() > most || (e.getValue() == most && e.getKey() < usual)) {
                usual = e.getKey();
                most = e.getValue();
            }
        }
        return usual;
    }

    /** Another stream: its levels are other ones. */
    void forgetSizes() {
        shown.clear();
        playingRate = playingHeight = 0;
    }

    /**
     * {@link #cap} for levels listed by rate only: the highest rate whose picture fits the pane, or
     * Integer.MAX_VALUE for no limit (yet). Sizes come from the levels seen playing; for the others, from the
     * nearest seen level, as a picture's height grows with the square root of its rate.
     */
    int rateCap(int paneHeight, Set<Integer> rates) {
        if (!automatic() || uncapped || paneHeight <= 0 || rates.size() < 2 || shown.isEmpty()) return Integer.MAX_VALUE;
        int below = 0, above = Integer.MAX_VALUE, lowest = Integer.MAX_VALUE;
        double belowHeight = 0;
        for (int rate : rates) {
            lowest = Math.min(lowest, rate);
            double h = heightAt(rate);
            // A guessed size gets some room: when it plays, its real size decides (one step down at most).
            if (h <= (shown.containsKey(rate) ? paneHeight : paneHeight * GUESS_ROOM)) {
                if (rate > below) {
                    below = rate;
                    belowHeight = h;
                }
            } else above = Math.min(above, rate);
        }
        if (below == 0) return lowest; // none fits: the smallest there is
        // Only a very low level fits: the next one up is the better choice.
        return belowHeight < MIN_HEIGHT && above != Integer.MAX_VALUE ? above : below;
    }

    /** How much taller than the pane a guessed size may be. */
    static final double GUESS_ROOM = 1.05;

    /** Between two seen levels, in proportion to theirs; beyond them, from the nearest. */
    private double heightAt(int rate) {
        if (shown.containsKey(rate)) return usualHeight(rate);
        int below = 0, above = 0;
        for (int r : shown.keySet()) {
            if (r < rate && r > below) below = r;
            if (r > rate && (above == 0 || r < above)) above = r;
        }
        if (below > 0 && above > 0) {
            double t = Math.log((double) rate / below) / Math.log((double) above / below);
            return usualHeight(below) * Math.pow((double) usualHeight(above) / usualHeight(below), t);
        }
        int near = below > 0 ? below : above;
        return usualHeight(near) * Math.sqrt((double) rate / near);
    }

    static boolean tallerThan(int cap, Set<Integer> heights) {
        if (cap <= 0 || heights.size() < 2) return false;
        for (int h : heights) if (h > cap) return true;
        return false;
    }
}
