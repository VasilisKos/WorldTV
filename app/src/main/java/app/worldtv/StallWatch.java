package app.worldtv;

import java.util.ArrayDeque;

/**
 * Decides what to do when a stream buffers or breaks. Buffering is checked about once a second: waiting
 * stops early when nothing new arrives. A stream that has already played is reloaded a few times (live
 * feeds often stall or stop updating their playlist for a moment) before it is given up. While it plays, it
 * is watched for a picture that stands still.
 */
final class StallWatch {
    enum Step { WAIT, RELOAD, FAIL }

    /** Shortest wait with no new data before acting. */
    static final long QUIET_MS = 12_000;
    /** At most this many reloads within {@link #RELOAD_WINDOW_MS}; after that the stream fails over. */
    static final int MAX_RELOADS = 3;
    static final long RELOAD_WINDOW_MS = 180_000;
    /**
     * And at most this many within {@link #LONG_WINDOW_MS}: a stream that stalls every minute or so, playing in
     * between, would otherwise never use up the short budget and be reloaded for ever instead of failing over.
     */
    static final int MAX_RELOADS_LONG = 6;
    static final long LONG_WINDOW_MS = 600_000;
    /** Pause before reloading after an error, times the reloads already made in the window. */
    static final long RETRY_STEP_MS = 2_000;

    /** A picture that stands still this long, while the player says it plays, has frozen. */
    static final long FROZEN_MS = 8_000;
    /** Fewer pictures than this since the start: a still image with sound, which is meant to stand still. */
    static final int MOVING_PICTURES = 100;

    private static final long NONE = Long.MIN_VALUE;
    private boolean buffering, played;
    private long since, lastProgressAt, lastBuffered = NONE, lastSeen;
    private final ArrayDeque<Long> reloads = new ArrayDeque<>();

    /** A new stream (or backup stream) starts loading. */
    void start(long now) {
        played = false;
        frozenSeen = NONE;
        moved = 0;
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

    void ready() {
        buffering = false;
        played = true;
    }

    private long frozenSeen = NONE, position, pictureAt, positionAt;
    private int pictures, moved;

    /**
     * The player says it is playing, checked about once a second. A video decoder can stop while the sound goes
     * on, and nothing reports it.
     *
     * @param pictures how many pictures have come out of the decoder so far, or -1 without video; any change counts
     * @param position the playback position
     * @return RELOAD when it has frozen. FAIL only when nothing moves at all and reloading hasn't helped: with the
     *     sound still going, the stream stays.
     */
    Step playing(long now, int pictures, long position) {
        boolean fresh = frozenSeen == NONE || now - frozenSeen > 3_000;
        frozenSeen = now;
        if (fresh || position != this.position) positionAt = now;
        if (fresh || pictures != this.pictures) {
            if (!fresh) moved += Math.max(0, pictures - this.pictures);
            pictureAt = now;
        }
        this.pictures = pictures;
        this.position = position;
        boolean stopped = now - positionAt >= FROZEN_MS;
        boolean pictureStopped = pictures >= 0 && moved >= MOVING_PICTURES && now - pictureAt >= FROZEN_MS;
        if (!stopped && !pictureStopped) return Step.WAIT;
        frozenSeen = NONE; // what follows is timed from here
        if (takeReload(now)) return Step.RELOAD;
        return stopped ? Step.FAIL : Step.WAIT;
    }

    /** Takes one reload from the budget, or returns false when the stream has used it up. */
    private boolean takeReload(long now) {
        return played && retryLiveEdge(now);
    }

    /** Behind the live window can occur even before the first picture. Share the same retry budget. */
    boolean retryLiveEdge(long now) {
        while (!reloads.isEmpty() && now - reloads.peekFirst() >= LONG_WINDOW_MS) reloads.pollFirst();
        if (recentReloads(now) >= MAX_RELOADS || reloads.size() >= MAX_RELOADS_LONG) return false;
        reloads.addLast(now);
        return true;
    }

    /** Reloads within {@link #RELOAD_WINDOW_MS}. */
    private int recentReloads(long now) {
        int n = 0;
        for (long t : reloads) if (now - t < RELOAD_WINDOW_MS) n++;
        return n;
    }

    /**
     * A playback error. A stream that never played fails over at once; one that played is reloaded after
     * the returned pause (2, 4, 6 s), until the budget runs out.
     *
     * @return the pause in ms before reloading, or -1 to give up
     */
    long retryAfterError(long now) {
        if (!takeReload(now)) return -1;
        return RETRY_STEP_MS * recentReloads(now);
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
