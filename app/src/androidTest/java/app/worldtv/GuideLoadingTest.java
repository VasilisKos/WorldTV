package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

/**
 * The Guide with the real catalog and guides, while they load: the rows say so themselves, so the
 * "Updating the guide…" pop-up stays off them, and each file that arrives doesn't build the filters again.
 */
@RunWith(AndroidJUnit4.class)
public class GuideLoadingTest {

    /** Longer than BusyNote takes to show or hide (0.4 s, 0.6 s and its fade). */
    private static final long NOTE_SETTLES = 1500;

    @Test
    public void theUpdatingNoteStaysOffTheGuideAndComesBackAfterIt() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<String> seen = new AtomicReference<>();
            try {
                scenario.onActivity(a -> Reach.call(a, "guideUpdating", true)); // a download starts
                SystemClock.sleep(NOTE_SETTLES);
                scenario.onActivity(a -> seen.set(note(a)));
                assertEquals("the pop-up covered the Guide's rows", "hidden", seen.get());

                scenario.onActivity(a -> Reach.call(a, "hideGuide")); // still downloading
                SystemClock.sleep(NOTE_SETTLES);
                scenario.onActivity(a -> seen.set(note(a)));
                assertEquals("closing the Guide should show what is still being updated", "shown", seen.get());
            } finally {
                scenario.onActivity(a -> Reach.call(a, "guideUpdating", false));
            }
        }
    }

    @Test
    public void anArrivingGuideKeepsTheFiltersButANewFilterRebuildsThem() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<View> first = new AtomicReference<>(), after = new AtomicReference<>();
            scenario.onActivity(a -> {
                first.set(filters(a).getChildAt(0));
                Reach.call(a, "fillGuide"); // what each arriving file does
                after.set(filters(a).getChildAt(0));
            });
            assertSame("the filters were built again for a guide file", first.get(), after.get());

            AtomicReference<String> country = new AtomicReference<>(), category = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    country.set((String) Reach.field(a, "guideCountry"));
                    category.set((String) Reach.field(a, "guideCategory"));
                    Reach.call(a, "setGuideFilters", "US".equals(country.get()) ? "GB" : "US", category.get());
                    Reach.call(a, "listGuide");
                    after.set(filters(a).getChildAt(0));
                });
                assertNotSame("a new country should show on its filter", first.get(), after.get());
            } finally {
                scenario.onActivity(a -> {
                    Reach.call(a, "setGuideFilters", country.get(), category.get());
                    Reach.call(a, "hideGuide");
                });
            }
        }
    }

    /** TV, with the catalog read, the Guide open and its first files checked. */
    private static ActivityScenario<MainActivity> openGuide() {
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        assertTrue("the channel list never loaded",
                Reach.waitFor(scenario, a -> ((TvRepository) Reach.field(a, "tv")).data() != null));
        scenario.onActivity(a -> Reach.call(a, "showGuide"));
        assertTrue("the Guide never filled", Reach.waitFor(scenario,
                a -> filters(a).getChildCount() > 0 && !(boolean) Reach.field(a, "checkingGuides"), 120_000));
        return scenario;
    }

    private static LinearLayout filters(MainActivity a) {
        return (LinearLayout) Reach.field(a, "guideFilters");
    }

    private static String note(MainActivity a) {
        return ((View) Reach.field(a, "busy")).getVisibility() == View.VISIBLE ? "shown" : "hidden";
    }
}
