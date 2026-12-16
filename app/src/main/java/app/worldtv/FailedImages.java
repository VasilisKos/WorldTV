package app.worldtv;

import java.util.HashMap;
import java.util.Map;

/**
 * Logos that didn't load. One that can't be shown at all (no such file, not a picture) isn't asked for again;
 * one that failed for now (no network yet, a timeout) is tried again a little later.
 */
final class FailedImages {
    static final long RETRY_MS = 60_000;
    private static final int MAX = 500;
    /** When each may be tried again; Long.MAX_VALUE for never. */
    private final Map<String, Long> retryAt = new HashMap<>();

    synchronized void add(String url, boolean forGood, long now) {
        if (retryAt.size() >= MAX) retryAt.clear();
        retryAt.put(url, forGood ? Long.MAX_VALUE : now + RETRY_MS);
    }

    /** Not worth asking for right now. */
    synchronized boolean skip(String url, long now) {
        Long at = retryAt.get(url);
        if (at == null) return false;
        if (now < at) return true;
        retryAt.remove(url);
        return false;
    }

    synchronized void clear() {
        retryAt.clear();
    }
}
