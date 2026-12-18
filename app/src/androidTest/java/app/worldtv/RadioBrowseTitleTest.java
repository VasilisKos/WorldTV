package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * Found taking the README's pictures (2026-12-17): Radio's Search & browse, opened before the list of countries had
 * come, kept saying "All countries" over a list of French stations, with France lit in the filters.
 */
@RunWith(AndroidJUnit4.class)
public class RadioBrowseTitleTest {
    @Test
    public void theTitleNamesTheCountryWhenTheCountriesComeLate() {
        Reach.startOnTheMenu();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                Reach.call(a, "switchMode", true);
                ((RadioBrowse) Reach.field(a, "radioBrowse")).country("FR");
                Reach.call(a, "openBrowse", false); // at once: the countries are still on their way
            });
            assertTrue("the stations never came", Reach.waitFor(scenario, a ->
                    !((List<?>) Reach.field(a, "radioCountries")).isEmpty() && !((List<?>) Reach.field(a, "shown")).isEmpty()
                            && !(boolean) Reach.field(a, "loadingMore"), 120_000));
            scenario.onActivity(a -> {
                for (Object o : (List<?>) Reach.field(a, "shown")) assertEquals("a station from elsewhere", "FR", ((Channel) o).country);
                String title = ((TextView) Reach.field(a, "middleTitle")).getText().toString();
                assertTrue("the title doesn't name France: " + title, title.contains("France"));
                ((RadioBrowse) Reach.field(a, "radioBrowse")).country(null);
                Reach.call(a, "switchMode", false);
            });
        }
    }
}
