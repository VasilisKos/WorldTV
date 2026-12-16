package app.worldtv;

import java.util.HashSet;
import java.util.Set;

/** UI-thread state for one random selection and its retries. */
final class RandomPlayback {
    final Set<String> tried = new HashSet<>();
    private int generation;
    private int attempts = -1;

    void begin() {
        generation++;
        attempts = 0;
        tried.clear();
    }

    void cancel() {
        attempts = -1;
        tried.clear(); // only a pick that is still running needs them
    }
    int token() { return generation; }
    boolean accepts(int token) { return attempts >= 0 && token == generation; }

    boolean retry() {
        if (attempts < 0 || attempts >= 25) return false;
        attempts++;
        generation++;
        return true;
    }
}
