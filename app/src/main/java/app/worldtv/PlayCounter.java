package app.worldtv;

/**
 * The play time of one pane, added to the stats in pieces: every half minute and whenever what plays changes.
 * In multi-view every pane counts for its own channel and stream; the time tuned in counts once, from one pane.
 */
final class PlayCounter {
    private Channel channel; // what is being counted, or null
    private String stream, streamName;
    private boolean total;
    private long since;

    /**
     * Adds the time since the last call to what was playing, then counts what plays now.
     *
     * @param playing what plays now, or null
     * @param stream  the address of the stream and how it's shown, or null when the channel has only one
     * @param total   whether this pane's time also counts as time tuned in
     */
    void record(Stats stats, long now, Channel playing, String stream, String streamName, boolean total) {
        if (since > 0 && channel != null) stats.add(channel, this.stream, this.streamName, now - since, this.total);
        channel = playing;
        this.stream = playing != null ? stream : null;
        this.streamName = playing != null ? streamName : null;
        this.total = total;
        since = playing != null ? now : 0;
    }

    /** Nothing more to count until the next {@link #record}. */
    void stop() {
        since = 0;
    }

    /** The pane whose time counts as time tuned in: the one heard when it plays, or else the first that plays; -1 for none. */
    static int totalFrom(boolean[] playing, int heard) {
        if (heard >= 0 && heard < playing.length && playing[heard]) return heard;
        for (int i = 0; i < playing.length; i++) if (playing[i]) return i;
        return -1;
    }
}
