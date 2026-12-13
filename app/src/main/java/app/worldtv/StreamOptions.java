package app.worldtv;

/** Session choices follow a stream when its pane moves or expands. */
final class StreamOptions {
    private String key;
    private Boolean captions;
    int height; // 0 selects Auto

    /** Returns whether this is a different stream, so its choices start over. */
    boolean tune(String next) {
        if (next.equals(key)) return false;
        key = next;
        captions = null;
        height = 0;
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

    boolean limitAuto(int count) {
        return height == 0 && count >= 3;
    }
}
