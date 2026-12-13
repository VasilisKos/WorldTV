package app.worldtv;

/**
 * Decides what to do while a stream buffers, checked about once a second. Waiting stops early when nothing
 * new arrives; a stream that was already playing gets one reload at the live edge before it is given up.
 */
final class StallWatch {
    enum Step { WAIT, RELOAD, FAIL }

    /** Shortest wait with no new data before acting. */
    static final long QUIET_MS = 12_000;
    /** A stream that keeps stalling is reloaded at most this often; otherwise it fails over. */
    static final long RELOAD_EVERY_MS = 120_000;

    private static final long NONE = Long.MIN_VALUE;
    private boolean buffering, played;
    private long since, lastProgressAt, lastBuffered = NONE, lastReloadAt = -1, lastSeen;

    /** A new stream (or backup stream) starts loading. */
    void start(long now) {
        played = false;
        lastReloadAt = -1;
        buffering = false;
        buffering(now);
    }

    void buffering(long now) {
        // Checks come every second; a longer gap means the player was stopped or swapped meanwhile, and an
        // old start time would give up on the stream at once.
        boolean fresh = !buffering || now - lastSeen > 3_000;
        lastSeen = now;
        if (!fresh) return;
        buffering = true;
        since = now;
        lastProgressAt = now;
        lastBuffered = NONE;
    }

    /** Carries another watch's state over, when its player moves to a different place on screen. */
    void takeOver(StallWatch other) {
        buffering = other.buffering;
        played = other.played;
        since = other.since;
        lastProgressAt = other.lastProgressAt;
        lastBuffered = other.lastBuffered;
        lastReloadAt = other.lastReloadAt;
        lastSeen = other.lastSeen;
    }

    void ready() {
        buffering = false;
        played = true;
    }

    /**
     * @param buffered the player's buffered position; any change counts as data arriving
     * @param capMs    the longest wait the person chose ("Give up on a stream after")
     */
    Step check(long now, long buffered, long capMs) {
        if (!buffering) return Step.WAIT;
        if (now - lastSeen > 3_000) {
            // Not checked for a while (stopped, then resumed): start the wait over.
            since = now;
            lastProgressAt = now;
            lastBuffered = NONE;
        }
        lastSeen = now;
        // The first reading is only the baseline; a change after it means data arrived.
        if (lastBuffered != NONE && buffered != lastBuffered) lastProgressAt = now;
        lastBuffered = buffered;
        long quiet = Math.max(QUIET_MS, capMs / 2);
        boolean stuck = quiet < capMs && now - lastProgressAt >= quiet;
        if (!stuck && now - since < capMs) return Step.WAIT;
        if (played && (lastReloadAt < 0 || now - lastReloadAt >= RELOAD_EVERY_MS)) {
            lastReloadAt = now;
            since = now;
            lastProgressAt = now;
            lastBuffered = NONE;
            return Step.RELOAD;
        }
        return Step.FAIL;
    }
}
