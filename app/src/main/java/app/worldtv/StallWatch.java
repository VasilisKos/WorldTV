package app.worldtv;

import java.util.ArrayDeque;

/**
 * Decides what to do when a stream buffers or breaks. Buffering is checked about once a second: waiting
 * stops early when nothing new arrives. A stream that has already played is reloaded a few times (live
 * feeds often stall or stop updating their playlist for a moment) before it is given up.
 */
final class StallWatch {
    enum Step { WAIT, RELOAD, FAIL }

    /** Shortest wait with no new data before acting. */
    static final long QUIET_MS = 12_000;
    /** At most this many reloads within {@link #RELOAD_WINDOW_MS}; after that the stream fails over. */
    static final int MAX_RELOADS = 3;
    static final long RELOAD_WINDOW_MS = 180_000;
    /** Pause before reloading after an error, times the reloads already made in the window. */
    static final long RETRY_STEP_MS = 2_000;

    private static final long NONE = Long.MIN_VALUE;
    private boolean buffering, played;
    private long since, lastProgressAt, lastBuffered = NONE, lastSeen;
    private final ArrayDeque<Long> reloads = new ArrayDeque<>();

    /** A new stream (or backup stream) starts loading. */
    void start(long now) {
        played = false;
        reloads.clear();
        buffering = false;
        buffering(now);
    }

    void buffering(long now) {
        // Checks come every second; a longer gap means the player was stopped or swapped meanwhile, and an
        // old start time would give up on the stream at once.
        boolean fresh = !buffering || now - lastSeen > 3_000;
        lastSeen = now;
        if (!fresh) return;
        restart(now);
    }

    /** The wait starts over: a reload is under way. */
    void restart(long now) {
        buffering = true;
        since = now;
        lastProgressAt = now;
        lastBuffered = NONE;
        lastSeen = now;
    }

    /** Carries another watch's state over, when its player moves to a different place on screen. */
    void takeOver(StallWatch other) {
        buffering = other.buffering;
        played = other.played;
        since = other.since;
        lastProgressAt = other.lastProgressAt;
        lastBuffered = other.lastBuffered;
        lastSeen = other.lastSeen;
        reloads.clear();
        reloads.addAll(other.reloads);
    }

    void ready() {
        buffering = false;
        played = true;
    }

    /** Takes one reload from the budget, or returns false when the stream has used it up. */
    private boolean takeReload(long now) {
        while (!reloads.isEmpty() && now - reloads.peekFirst() >= RELOAD_WINDOW_MS) reloads.pollFirst();
        if (!played || reloads.size() >= MAX_RELOADS) return false;
        reloads.addLast(now);
        return true;
    }

    /**
     * A playback error. A stream that never played fails over at once; one that played is reloaded after
     * the returned pause (2, 4, 6 s), until the budget runs out.
     *
     * @return the pause in ms before reloading, or -1 to give up
     */
    long retryAfterError(long now) {
        if (!takeReload(now)) return -1;
        return RETRY_STEP_MS * reloads.size();
    }

    /**
     * @param buffered the player's buffered position; any change counts as data arriving
     * @param capMs    the longest wait the person chose ("Give up on a stream after")
     */
    Step check(long now, long buffered, long capMs) {
        if (!buffering) return Step.WAIT;
        if (now - lastSeen > 3_000) {
            // Not checked for a while (stopped, then resumed): start the wait over.
            restart(now);
        }
        lastSeen = now;
        // The first reading is only the baseline; a change after it means data arrived.
        if (lastBuffered != NONE && buffered != lastBuffered) lastProgressAt = now;
        lastBuffered = buffered;
        long quiet = Math.max(QUIET_MS, capMs / 2);
        boolean stuck = quiet < capMs && now - lastProgressAt >= quiet;
        if (!stuck && now - since < capMs) return Step.WAIT;
        if (takeReload(now)) {
            restart(now);
            return Step.RELOAD;
        }
        return Step.FAIL;
    }
}
