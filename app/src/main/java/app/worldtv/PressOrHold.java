package app.worldtv;

/**
 * Tells a press of a key (OK, or ▲ on the globe) from holding it. Remotes repeat a held key; some never mark
 * the hold as a long press, so the second repeat counts too. A key let go that went down somewhere else, such
 * as OK that opened this list, is neither.
 */
final class PressOrHold {
    static final int NOTHING = 0, PRESS = 1, HOLD = 2;

    /** Whether this key went down here and hasn't counted as held yet. */
    private boolean pending;

    /**
     * @param down   key down, else key up
     * @param repeat the key event's repeat count
     * @return PRESS when the key is let go before it counts as held, HOLD once while held, otherwise NOTHING
     */
    int key(boolean down, int repeat, boolean longPress) {
        if (down) {
            if (repeat == 0) {
                pending = true;
            } else if (pending && (longPress || repeat >= 2)) {
                pending = false;
                return HOLD;
            }
            return NOTHING;
        }
        boolean press = pending;
        pending = false;
        return press ? PRESS : NOTHING;
    }

    /** Forgets a key on its way down: the screen it went down on has changed. */
    void reset() {
        pending = false;
    }
}
