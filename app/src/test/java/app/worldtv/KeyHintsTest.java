package app.worldtv;

import static app.worldtv.FakeSpanned.EXCLUSIVE;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Key hints are built anew each time a screen asks for them; written with UiWrites.setIfChanged, the same hint is
 * not drawn again. Each key's keycap is a new span every time, so keycaps must count as alike.
 */
public class KeyHintsTest {
    /** "OK  open" as KeyHints builds it: the key OK in a keycap. */
    private static FakeSpanned hint(String text, int keyEnd) {
        return new FakeSpanned(text).span(new KeyHints.Keycap(), 0, keyEnd, EXCLUSIVE);
    }

    @Test
    public void theSameHintBuiltAgainIsNotWrittenAgain() {
        assertTrue(UiWrites.same(hint("OK  open", 2), hint("OK  open", 2)));
        FakeSpanned two = new FakeSpanned("OK  open  BACK  close").span(new KeyHints.Keycap(), 0, 2, EXCLUSIVE)
                .span(new KeyHints.Keycap(), 10, 14, EXCLUSIVE);
        FakeSpanned twoAgain = new FakeSpanned("OK  open  BACK  close").span(new KeyHints.Keycap(), 10, 14, EXCLUSIVE)
                .span(new KeyHints.Keycap(), 0, 2, EXCLUSIVE);
        assertTrue("two keys, made in another order", UiWrites.same(two, twoAgain));
    }

    @Test
    public void anotherHintIsWritten() {
        assertFalse("other words", UiWrites.same(hint("OK  open", 2), hint("OK  play", 2)));
        assertFalse("another key in the cap", UiWrites.same(hint("OK  open", 2), hint("OK  open", 1)));
        assertFalse("the key without its cap", UiWrites.same(hint("OK  open", 2), "OK  open"));
        assertFalse("another kind of span in its place", UiWrites.same(hint("OK  open", 2),
                new FakeSpanned("OK  open").span(new Object(), 0, 2, EXCLUSIVE)));
    }
}
