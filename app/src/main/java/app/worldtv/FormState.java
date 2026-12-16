package app.worldtv;

/**
 * The add-a-channel form's work in the background. A link takes a while to read: when the form was closed
 * meanwhile (Cancel, BACK) or opened again for something else, the answer is dropped, so a cancelled link is
 * never added and the screen the person moved on to keeps its highlight.
 */
final class FormState {
    private int opened;
    private int working = -1;

    /** The form opens (again): earlier work no longer belongs to it. */
    void open() {
        opened++;
        working = -1;
    }

    /** The form closes. */
    void close() {
        open();
    }

    boolean busy() {
        return working == opened;
    }

    /** @return the ticket for the work that starts now, or -1 when work is already running */
    int begin() {
        if (busy()) return -1;
        working = opened;
        return working;
    }

    /** The work with this ticket is done: whether its answer still belongs on the form that is open. */
    boolean finish(int ticket) {
        if (ticket != opened || working != ticket) return false;
        working = -1;
        return true;
    }
}
