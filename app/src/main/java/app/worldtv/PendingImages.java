package app.worldtv;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** One pending download per logo and size. Recycled rows leave their old request; unchanged rows stay attached. */
final class PendingImages<T> {
    static final class Options {
        final String none;
        final String fallbackUrl;

        Options(String none, String fallbackUrl) {
            this.none = none;
            this.fallbackUrl = fallbackUrl;
        }
    }

    private final Map<String, Map<T, Options>> waiting = new HashMap<>();

    synchronized void detach(String key, T target) {
        Map<T, Options> targets = waiting.get(key);
        if (targets != null) targets.remove(target);
    }

    /** Only the first subscriber schedules a worker. */
    synchronized boolean attach(String key, T target) {
        return attach(key, target, null, null);
    }

    /** Subscribes {@code target} with its fallback options; returns whether this is the first subscriber for {@code key}. */
    synchronized boolean attach(String key, T target, String none, String fallbackUrl) {
        Map<T, Options> targets = waiting.get(key);
        boolean first = targets == null;
        if (first) {
            targets = new HashMap<>();
            waiting.put(key, targets);
        }
        targets.put(target, new Options(none, fallbackUrl));
        return first;
    }

    /** Keeps an already-pending subscription without detaching it, updating its fallback options if needed. */
    synchronized boolean keep(String key, T target, String none, String fallbackUrl) {
        Map<T, Options> targets = waiting.get(key);
        if (targets == null || !targets.containsKey(target)) return false;
        targets.put(target, new Options(none, fallbackUrl));
        return true;
    }

    synchronized boolean start(String key) {
        Map<T, Options> targets = waiting.get(key);
        if (targets != null && !targets.isEmpty()) return true;
        waiting.remove(key);
        return false;
    }

    synchronized Set<T> finish(String key) {
        Map<T, Options> targets = waiting.remove(key);
        return targets != null ? targets.keySet() : null;
    }

    synchronized Map<T, Options> finishWithOptions(String key) {
        return waiting.remove(key);
    }
}
