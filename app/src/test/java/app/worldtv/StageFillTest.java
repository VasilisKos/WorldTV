package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Owner (2026-12-17): 011.fm's House of Hair has a square picture, solid to its edges, and on the radio page it sat
 * small inside its box. A picture like that fills the box, as album art does; a logo with see-through margins or
 * corners, or one wider than square, keeps its margin, since filling would crop it.
 */
public class StageFillTest {
    private static final int SOLID = 0xFF203040, CLEAR = 0x00000000;

    /** A picture of the given size whose pixels are solid, except where {@code clear} says. */
    private static boolean fills(int w, int h, java.util.function.BiPredicate<Integer, Integer> clear) {
        return LogoShade.fillsSquare(w, h, (x, y) -> {
            if (x < 0 || y < 0 || x >= w || y >= h) throw new AssertionError("outside the picture: " + x + "," + y);
            return clear.test(x, y) ? CLEAR : SOLID;
        });
    }

    @Test
    public void aSolidSquareFillsTheBox() {
        assertTrue("House of Hair's 145 x 145 picture", fills(145, 145, (x, y) -> false));
        assertTrue("SomaFM's 400 x 400 cover", fills(400, 400, (x, y) -> false));
        assertTrue("nearly square", fills(150, 140, (x, y) -> false));
    }

    @Test
    public void aBannerKeepsItsMargin() {
        assertFalse("twice as wide", fills(400, 200, (x, y) -> false));
        assertFalse("taller than square", fills(140, 160, (x, y) -> false));
    }

    @Test
    public void aLogoWithSeeThroughEdgesKeepsItsMargin() {
        // BBC Radio 1's 145 x 145 logo: a drawing on a see-through square.
        assertFalse("see-through margin", fills(145, 145, (x, y) -> x < 10 || y < 10 || x > 134 || y > 134));
        assertFalse("rounded corners", fills(180, 180, (x, y) -> (x < 6 || x > 173) && (y < 6 || y > 173)));
        assertFalse("the bottom edge, between its corners", fills(145, 145, (x, y) -> y == 144 && x > 0 && x < 144));
        assertFalse("the right edge, between its corners", fills(145, 145, (x, y) -> x == 144 && y > 0 && y < 144));
        assertFalse("half see-through edge", LogoShade.fillsSquare(100, 100, (x, y) -> x == 0 ? 0x80FFFFFF : SOLID));
    }

    @Test
    public void noPictureKeepsItsMargin() {
        assertFalse(fills(0, 0, (x, y) -> false));
        assertFalse(fills(0, 10, (x, y) -> false));
    }
}
