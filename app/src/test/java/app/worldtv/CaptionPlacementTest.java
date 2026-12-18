package app.worldtv;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Caption size and placement for a pane: readable in multi-view, and beside the picture when there's room. */
public class CaptionPlacementTest {
    @Test
    public void captionsAcrossTheWholeScreenKeepTheirFullSize() {
        assertEquals(26, MainActivity.captionSize(1920, 1920));
    }

    @Test
    public void captionsInHalfTheScreenAreLargerThanHalfTheFullSize() {
        // Two or four streams: each pane is half the screen wide. In step with the width this would be 13 sp.
        assertEquals(18, MainActivity.captionSize(960, 1920));
    }

    @Test
    public void theLargeStreamOfFocusViewGetsLargeCaptions() {
        assertEquals(22, MainActivity.captionSize(1382, 1920)); // 72% of the screen
    }

    @Test
    public void captionsNeverGetSmallerThanFifteen() {
        assertEquals(15, MainActivity.captionSize(538, 1920)); // a side stream of focus view, 28%
        assertEquals(15, MainActivity.captionSize(10, 1920));
    }

    @Test
    public void captionsGoInTheBlackBandWhenTwoLinesFitThere() {
        // A 240 px band under the picture, a 100 px two-line caption, 12 px gaps: the caption starts 12 px under
        // the picture, so its bottom is 240 - 12 - 100 = 128 px above the pane's edge.
        assertEquals(128, MainActivity.captionMargin(240, 100, 12, 20));
        assertEquals(12, MainActivity.captionMargin(124, 100, 12, 20)); // just room: a gap either side
    }

    @Test
    public void captionsStayOnThePictureWhenTheBandIsTooNarrow() {
        assertEquals(120, MainActivity.captionMargin(100, 100, 12, 20)); // 20 px inside the picture's edge
        assertEquals(143, MainActivity.captionMargin(123, 100, 12, 20)); // one pixel short of room
        assertEquals(20, MainActivity.captionMargin(0, 100, 12, 20)); // the picture fills the pane
    }
}
