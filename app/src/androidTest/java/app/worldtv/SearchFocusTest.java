package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Search & browse with real radio stations: a search with no results leaves a wish to move to its results when
 * they arrive. Going back to typing (OK on the box) must drop it, or the next results, which come from the
 * internet a moment later, take the highlight away from the box while you type.
 */
@RunWith(AndroidJUnit4.class)
public class SearchFocusTest {

    /** Search & browse, not another list an earlier test left open (such as Popular worldwide). */
    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void typingAgainAfterAnEmptySearchKeepsTheHighlightInTheBox() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the popular stations never loaded", Reach.waitFor(scenario, a -> list(a).getCount() > 0));

            scenario.onActivity(a -> {
                EditText box = box(a);
                box.requestFocus();
                box.setText("zqxjzqxj");
                box.onEditorAction(EditorInfo.IME_ACTION_SEARCH); // Search on the keyboard: nothing matches
            });
            SystemClock.sleep(6000); // radio-browser.info answers
            AtomicInteger count = new AtomicInteger();
            scenario.onActivity(a -> count.set(list(a).getCount()));
            assertEquals("the first search should find nothing", 0, count.get());

            scenario.onActivity(a -> {
                EditText box = box(a);
                box.performClick(); // OK on the box: typing again
                box.setText("jazz");
            });
            assertTrue("“jazz” should find stations", Reach.waitFor(scenario, a -> list(a).getCount() > 0));
            SystemClock.sleep(500);
            AtomicReference<String> focus = new AtomicReference<>();
            scenario.onActivity(a -> focus.set(box(a).hasFocus() ? "box" : String.valueOf(a.getCurrentFocus())));
            assertEquals("the highlight left the search box while typing", "box", focus.get());
        }
    }

    private static EditText box(MainActivity a) {
        return (EditText) Reach.field(a, "searchBox");
    }

    private static ListView list(MainActivity a) {
        return (ListView) Reach.field(a, "channelList");
    }
}
