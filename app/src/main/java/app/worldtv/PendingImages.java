package app.worldtv;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** One pending download per logo and size. Recycled rows leave their old request. */
final class PendingImages<T> {
    private final Map<String, Set<T>> waiting = new HashMap<>();

    synchronized void detach(String key, T target) {
        Set<T> targets = waiting.get(key);
        if (targets != null) targets.remove(target);
    }

    /** Only the first subscriber schedules a worker. */
    synchronized boolean attach(String key, T target) {
        Set<T> targets = waiting.get(key);
        boolean first = targets == null;
        if (first) {
            targets = new HashSet<>();
            waiting.put(key, targets);
        }
        targets.add(target);
        return first;
    }

    synchronized boolean start(String key) {
        Set<T> targets = waiting.get(key);
        if (targets != null && !targets.isEmpty()) return true;
        waiting.remove(key);
        return false;
    }

    synchronized Set<T> finish(String key) {
        return waiting.remove(key);
    }
}
