package app.worldtv;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Stats' charts have a time scale (owner, 2026-12-17: without one, a bar's height said nothing): marks a round
 * amount of time apart, as few as the tallest bar needs and at most four, the same in the app and on the website.
 */
public class ChartScaleTest {
    private static final long MIN = 60_000, HOUR = 60 * MIN;

    private static List<long[]> bars(long... totals) {
        long[][] out = new long[totals.length][];
        for (int i = 0; i < totals.length; i++) out[i] = new long[]{totals[i] / 3, totals[i] - totals[i] / 3}; // TV and radio
        return Arrays.asList(out);
    }

    @Test
    public void theStepIsARoundTimeThatFitsTheTallestBarInFourMarks() {
        assertEquals("nothing played: a minute's scale", MIN, Stats.chartStep(bars(0, 0)));
        assertEquals("4 min fits 1-minute marks", MIN, Stats.chartStep(bars(4 * MIN)));
        assertEquals("45 min: 15-minute marks, not 10 (that would be five)", 15 * MIN, Stats.chartStep(bars(10 * MIN, 45 * MIN)));
        assertEquals("TV and radio stack: 25 + 25 min", 15 * MIN, Stats.chartStep(Arrays.asList(new long[]{25 * MIN, 25 * MIN})));
        assertEquals("2 h 10 min: hours", HOUR, Stats.chartStep(bars(130 * MIN)));
        assertEquals("a busy month, 90 h: 25-hour marks", 25 * HOUR, Stats.chartStep(bars(90 * HOUR)));
        assertEquals("beyond the list: ten times the last step", 10_000 * HOUR, Stats.chartStep(bars(20_000 * HOUR)));
    }

    @Test
    public void marksSayTheirTimeShortly() {
        assertEquals("0", MainActivity.BarChart.scaleLabel(0));
        assertEquals("30 min", MainActivity.BarChart.scaleLabel(30 * MIN));
        assertEquals("2 h", MainActivity.BarChart.scaleLabel(2 * HOUR));
        assertEquals("1 h 30 min", MainActivity.BarChart.scaleLabel(90 * MIN));
    }
}
