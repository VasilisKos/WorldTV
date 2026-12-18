package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The website's Stats follow the app's: Data used comes after Habits (as in Stats), and first in the year's
 * highlights, always shown (as in the recap). Its sizes come written out from the app, so the page has no copy
 * of formatBytes.
 */
public class CompanionStatsOrderTest {
    private static String renderStats() {
        String html = CompanionPage.HTML;
        int from = html.indexOf("function renderStats(");
        assertTrue("the page draws Stats", from >= 0);
        return html.substring(from, html.indexOf("\nfunction ", from + 1));
    }

    @Test
    public void dataUsedComesAfterHabitsAsInTheApp() {
        String js = renderStats();
        int habits = js.indexOf("card('Habits'"), data = js.indexOf("card('Data used'");
        assertTrue("no Habits or Data used card", habits >= 0 && data >= 0);
        assertTrue("Data used comes before Habits", habits < data);
    }

    @Test
    public void theYearsHighlightsStartWithDataUsedAlways() {
        String js = renderStats();
        assertTrue("the year's highlights don't start with Data used", js.contains("const recap=[['Data used',d.data.year]"));
    }

    /** Owner (2026-12-17): the charts' bars are only to read, as in the app: nothing in them can be chosen. */
    @Test
    public void theChartsBarsCantBeChosen() {
        String html = CompanionPage.HTML;
        int from = html.indexOf("function chart(");
        assertTrue("the page draws charts", from >= 0);
        String js = html.substring(from, html.indexOf("\nfunction ", from + 1));
        for (String choosing : new String[]{"button", "onclick", "onfocus", "onkeydown", "tabIndex", "aria-pressed"}) {
            assertFalse("a chart's bar can be chosen: " + choosing, js.contains(choosing));
        }
        assertFalse("the page still styles bars as buttons", html.contains(".chart button"));
    }

    @Test
    public void thePageHasNoCopyOfFormatBytes() {
        assertFalse(CompanionPage.HTML.contains("function formatBytes"));
    }
}
