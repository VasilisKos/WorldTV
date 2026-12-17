package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The TV's blue menu and black pages, and what is read on them. */
public class PaletteTest {
    /** Owner (2026-12-17): the left pane is blue and the others black, as plain as that to the eye. */
    @Test
    public void theMenuIsBlueAndThePagesAreBlack() {
        int page = Palette.BG, menu = Palette.MENU;
        for (int shift = 0; shift <= 16; shift += 8) assertTrue("the page is black", (page >> shift & 0xFF) <= 12);
        assertTrue("the menu's blue is well over its red and green",
                (menu & 0xFF) >= 2 * (menu >> 16 & 0xFF) && (menu & 0xFF) * 2 >= 3 * (menu >> 8 & 0xFF) && (menu & 0xFF) >= 80);
    }

    /**
     * The menu's icons and names stand out well on every blue they can be on (owner): 4.5 is WCAG's mark for small
     * text, 7 its stricter one.
     */
    @Test
    public void iconsAndTextStandOutOnTheBlues() {
        int lit = Palette.over(Palette.FOCUS_FILL, Palette.MENU), litOpen = Palette.over(Palette.FOCUS_FILL, Palette.MENU_ON);
        assertTrue("on the menu", contrast(Palette.TEXT, Palette.MENU) >= 12);
        assertTrue("on its open entry", contrast(Palette.TEXT, Palette.MENU_ON) >= 7);
        assertTrue("on the highlighted one", contrast(Palette.TEXT, lit) >= 7);
        assertTrue("on the open one, highlighted", contrast(Palette.TEXT, litOpen) >= 4.5);
        assertTrue("on the chosen pill", contrast(Palette.TEXT, Palette.PILL_ON) >= 4.5);
        for (int blue : new int[]{Palette.MENU, Palette.MENU_ON, lit}) {
            assertTrue("counts", contrast(Palette.MENU_MUTED, blue) >= 4.5);
        }
    }

    /** Nothing of the screen behind a pop-up shows between its words. */
    @Test
    public void popUpsAreOpaque() {
        assertEquals(0xFF, Palette.POPUP >>> 24);
    }

    /** WCAG's contrast ratio between two opaque colours: 1 (the same) to 21 (black and white). */
    static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(int c) {
        double[] weight = {0.0722, 0.7152, 0.2126};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double v = (c >> 8 * i & 0xFF) / 255.0;
            sum += weight[i] * (v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return sum;
    }
}
