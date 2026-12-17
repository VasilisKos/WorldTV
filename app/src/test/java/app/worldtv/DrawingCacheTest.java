package app.worldtv;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** The Guide's time line keeps what it works out between frames, and is drawn again only when it looks different. */
public class DrawingCacheTest {
    /** Two hours on a time line 720 pixels wide: one pixel is ten seconds. */
    private static final long SPAN = 7_200_000L, FROM = 1_765_000_000_000L, HOUR = 3_600_000L;
    private static final int WIDTH = 720;

    /** One program on from an hour before the left edge until an hour in, the next until an hour past the right edge. */
    private static final Guide.Program[] PROGRAMS = {
            new Guide.Program(FROM - HOUR, FROM + HOUR, "Morning news"),
            new Guide.Program(FROM + HOUR, FROM + 3 * HOUR, "Football"),
    };

    /** Counts how often words are worked out, and says which item and room they were for. */
    private static final class CountingFit implements GuideDrawing.Fit {
        final List<String> calls = new ArrayList<>();

        @Override
        public String fit(int item, float room) {
            String words = "item " + item + " in " + room;
            calls.add(words);
            return words;
        }
    }

    @Test
    public void wordsAreWorkedOutOncePerItemAndRoom() {
        GuideDrawing cache = new GuideDrawing();
        CountingFit fit = new CountingFit();
        assertEquals("item 1 in 120.5", cache.fitted(PROGRAMS, 2, 1, 120.5f, fit));
        assertEquals("item 1 in 120.5", cache.fitted(PROGRAMS, 2, 1, 120.5f, fit));
        assertEquals("item 1 in 120.5", cache.fitted(PROGRAMS, 2, 1, 120.5f, fit));
        assertEquals(1, fit.calls.size());
        assertEquals("item 0 in 120.5", cache.fitted(PROGRAMS, 2, 0, 120.5f, fit)); // each item has its own words
        assertEquals(2, fit.calls.size());
    }

    @Test
    public void wordsAreFittedAgainWhenTheRoomChanges() {
        GuideDrawing cache = new GuideDrawing();
        CountingFit fit = new CountingFit();
        cache.fitted(PROGRAMS, 2, 0, 200f, fit);
        assertEquals("item 0 in 90.0", cache.fitted(PROGRAMS, 2, 0, 90f, fit));
        assertEquals("item 0 in 200.0", cache.fitted(PROGRAMS, 2, 0, 200f, fit));
        assertEquals(3, fit.calls.size());
    }

    @Test
    public void newItemsAreNeverGivenTheOldOnesWords() {
        GuideDrawing cache = new GuideDrawing();
        Guide.Program[] later = {new Guide.Program(FROM, FROM + HOUR, "Film")};
        assertEquals("Morning news", cache.fitted(PROGRAMS, 2, 0, 100f, (item, room) -> PROGRAMS[item].title));
        // Other items just as many (the guide downloaded again): words are only kept for the very same array.
        Guide.Program[] again = {PROGRAMS[1], PROGRAMS[0]};
        assertEquals("Football", cache.fitted(again, 2, 0, 100f, (item, room) -> again[item].title));
        // The same index and room, in a row given fewer programs (a list row reused for another channel).
        assertEquals("Film", cache.fitted(later, 1, 0, 100f, (item, room) -> later[item].title));
    }

    @Test
    public void forgottenWordsAreWorkedOutAgain() {
        GuideDrawing cache = new GuideDrawing();
        CountingFit fit = new CountingFit();
        cache.fitted(PROGRAMS, 2, 0, 100f, fit);
        cache.forget();
        cache.fitted(PROGRAMS, 2, 0, 100f, fit);
        assertEquals(2, fit.calls.size());
    }

    @Test
    public void lessThanAPixelLaterIsNotDrawnAgain() {
        long drawn = FROM + 10 * 60_000; // ten minutes in, the first program still on
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn));
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 1));
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 5_000)); // half a pixel
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 9_000));
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 10_000)); // a whole pixel
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 30_000)); // the Guide's 30 s tick
        // The header has no programs: the same holds for its line.
        assertFalse(GuideDrawing.nowMoved(null, FROM, SPAN, WIDTH, drawn, drawn + 5_000));
        assertTrue(GuideDrawing.nowMoved(null, FROM, SPAN, WIDTH, drawn, drawn + 12_000));
    }

    @Test
    public void smallStepsAddUpToAPixel() {
        // Three seconds at a time: compared with what was last drawn, not with the step before, so the line still moves.
        long drawn = FROM + 20 * 60_000;
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 3_000));
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 6_000));
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 9_000));
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, drawn, drawn + 12_000));
    }

    @Test
    public void anotherProgramComingOnIsDrawnEvenWithinAPixel() {
        long end = FROM + HOUR; // the first program ends and the second starts
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, end - 1, end));
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, end - 2_000, end + 2_000));
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, end, end + 2_000)); // already on when drawn
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, end - 3_000, end - 1));
    }

    @Test
    public void theLineLeavingOrEnteringTheTimeLineIsDrawn() {
        long edge = FROM + SPAN; // the right edge, within the second program
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, edge - 1, edge));
        assertTrue(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, FROM - 1, FROM)); // coming in at the left
        assertFalse(GuideDrawing.nowMoved(PROGRAMS, FROM, SPAN, WIDTH, edge, edge + 60_000)); // off it all along
    }

    @Test
    public void theHighlightMovesOnlyToAnotherProgram() {
        long drawn = FROM + 10 * 60_000;
        assertFalse(GuideDrawing.cursorMoved(PROGRAMS, drawn, drawn));
        assertFalse(GuideDrawing.cursorMoved(PROGRAMS, drawn, drawn + 30 * 60_000)); // still the first program
        assertTrue(GuideDrawing.cursorMoved(PROGRAMS, drawn, FROM + HOUR)); // the second starts
        assertTrue(GuideDrawing.cursorMoved(PROGRAMS, FROM + HOUR, drawn)); // and back
        assertFalse(GuideDrawing.cursorMoved(null, drawn, FROM + HOUR)); // nothing listed: it goes round the whole row
    }

    @Test
    public void theHighlightMovesFromAProgramToTheGapAfterIt() {
        Guide.Program[] withGap = {
                new Guide.Program(FROM, FROM + HOUR, "News"),
                new Guide.Program(FROM + 2 * HOUR, FROM + 3 * HOUR, "Weather"),
        };
        assertTrue(GuideDrawing.cursorMoved(withGap, FROM + HOUR - 1, FROM + HOUR)); // News ends: the gap
        assertFalse(GuideDrawing.cursorMoved(withGap, FROM + HOUR, FROM + HOUR + 30 * 60_000)); // within the gap
        assertTrue(GuideDrawing.cursorMoved(withGap, FROM + HOUR + 1, FROM + 2 * HOUR)); // Weather starts
    }

    @Test
    public void theHeadersClockTimesAreFormattedOncePerLeftEdge() {
        GuideDrawing cache = new GuideDrawing();
        List<Long> formatted = new ArrayList<>();
        java.util.function.LongFunction<String> label = t -> {
            formatted.add(t);
            return (t - FROM) / 60_000 + " min";
        };
        String[] first = cache.labels(FROM, 4, HOUR / 2, label);
        assertArrayEquals(new String[]{"0 min", "30 min", "60 min", "90 min"}, first);
        assertEquals(4, formatted.size());
        // Redrawn (the now line moved a pixel, a row was highlighted): the same edge, nothing formatted again.
        assertArrayEquals(first, cache.labels(FROM, 4, HOUR / 2, label));
        cache.labels(FROM, 4, HOUR / 2, label);
        assertEquals(4, formatted.size());
        // Scrolled half an hour later: the times along the top are new.
        assertArrayEquals(new String[]{"30 min", "60 min", "90 min", "120 min"}, cache.labels(FROM + HOUR / 2, 4, HOUR / 2, label));
        assertEquals(8, formatted.size());
    }
}
