package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

/**
 * A filter chosen on the globe is the highlighted country's: leaving the globe, Search & browse shows that country with
 * it, in TV and Radio alike (it used to keep its old country with the globe's category). Real catalog data.
 */
@RunWith(AndroidJUnit4.class)
public class GlobeFiltersTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void aCategoryChosenOnTheGlobeComesWithItsCountry() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Object[] was = new Object[2];
            scenario.onActivity(a -> {
                was[0] = Reach.field(a, "browseCountry");
                was[1] = Reach.field(a, "browseCategory");
                Reach.set(a, "browseCountry", "US");
                Reach.set(a, "browseCategory", null);
            });
            try {
                AtomicReference<String> filters = new AtomicReference<>();
                chooseOnTheGlobe(scenario, "news");
                scenario.onActivity(a -> filters.set(Reach.field(a, "browseCountry") + " · " + Reach.field(a, "browseCategory")));
                assertEquals("TV: Search & browse after the globe", "JP · news", filters.get());
            } finally {
                scenario.onActivity(a -> {
                    Reach.set(a, "browseCountry", was[0]);
                    Reach.set(a, "browseCategory", was[1]);
                    Reach.call(a, "saveBrowse");
                });
            }

            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio countries never loaded", Reach.waitFor(scenario, a -> {
                Object countries = Reach.field(a, "radioCountries");
                return countries instanceof java.util.List && !((java.util.List<?>) countries).isEmpty();
            }, 60_000));
            AtomicReference<RadioBrowse> radio = new AtomicReference<>();
            String[] radioWas = new String[2];
            scenario.onActivity(a -> {
                RadioBrowse r = (RadioBrowse) Reach.field(a, "radioBrowse");
                radio.set(r);
                radioWas[0] = r.country();
                radioWas[1] = r.genreOf("JP");
                r.country("US");
            });
            try {
                chooseOnTheGlobe(scenario, "news");
                assertEquals("Radio: Search & browse after the globe", "JP · news",
                        radio.get().country() + " · " + radio.get().genreOf("JP"));
            } finally {
                radio.get().genre("JP", radioWas[1]);
                radio.get().country(radioWas[0]);
                scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            }
        }
    }

    /** Opens the globe on Japan, chooses the category there as its drop-down does, and leaves with BACK. */
    private static void chooseOnTheGlobe(ActivityScenario<MainActivity> scenario, String category) {
        scenario.onActivity(a -> Reach.call(a, "showGlobe", "JP"));
        assertTrue("the globe never turned to Japan", Reach.waitFor(scenario, a -> {
            Object g = Reach.call(a, "globeCountry");
            return (boolean) Reach.call(a, "globeShowing") && g != null && ((Group) g).id.equals("JP");
        }, 60_000));
        scenario.onActivity(a -> {
            Reach.call(a, "chooseGlobeCategory", category);
            Reach.call(a, "hideGlobe");
        });
    }
}
