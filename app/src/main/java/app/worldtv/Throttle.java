package app.worldtv;

/**
 * Runs work at most once per interval: at once when it hasn't run lately, else once at the end of the interval
 * for every request made meanwhile. On the UI thread only.
 */
final class Throttle {
    private final long intervalMs;
    private long lastRun = Long.MIN_VALUE / 2;
    private boolean waiting;

    Throttle(long intervalMs) {
        this.intervalMs = intervalMs;
    }

    /**
     * A request at {@code now}: how long until the work should run (0: now), or -1 when a run is already
     * waiting and covers this request too.
     */
    long request(long now) {
        if (waiting) return -1;
        long wait = lastRun + intervalMs - now;
        if (wait <= 0) return 0;
        waiting = true;
        return wait;
    }

    /** The work runs now. */
    void ran(long now) {
        lastRun = now;
        waiting = false;
    }

    /** Whatever was waiting no longer needs to run. */
    void cancel() {
        waiting = false;
    }
}
