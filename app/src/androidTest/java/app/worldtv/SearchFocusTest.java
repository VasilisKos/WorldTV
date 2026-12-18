package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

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
            assertTrue("the popular stations never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 0));

            scenario.onActivity(a -> {
                Reach.call(a, "focusInlineSearch", false); // as ▲ or ◀ does: the box opens and takes the highlight
                EditText box = box(a);
                box.setText("zqxjzqxj");
                box.onEditorAction(EditorInfo.IME_ACTION_SEARCH); // Search on the keyboard: nothing matches
            });
            SystemClock.sleep(6000); // radio-browser.info answers
            AtomicInteger count = new AtomicInteger();
            scenario.onActivity(a -> count.set(Reach.channelList(a).getCount()));
            assertEquals("the first search should find nothing", 0, count.get());

            scenario.onActivity(a -> {
                EditText box = box(a);
                box.performClick(); // OK on the box: typing again
                box.setText("jazz");
            });
            assertTrue("“jazz” should find stations", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 0));
            SystemClock.sleep(500);
            AtomicReference<String> focus = new AtomicReference<>();
            scenario.onActivity(a -> focus.set(box(a).hasFocus() ? "box" : String.valueOf(a.getCurrentFocus())));
            assertEquals("the highlight left the search box while typing", "box", focus.get());
        }
    }

    /** ▶ at the end of the box can open full screen: the box closes all the same, so BACK finds it folded. */
    @Test
    public void theBoxClosesWhenFullScreenTakesTheHighlight() {
        Runnable putBack = Reach.keepPlays();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the popular stations never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 0));
            scenario.onActivity(a -> {
                Reach.call(a, "play", Reach.field(a, "shown"), 0, false); // in the preview
                Reach.call(a, "focusInlineSearch", false);
                assertTrue("the box didn't open", (boolean) Reach.field(a, "browseSearchExpanded"));
                Reach.call(a, "previewFullscreen");
            });
            assertTrue("full screen didn't open", Reach.waitFor(scenario, a -> (boolean) Reach.field(a, "fullscreen")));
            scenario.onActivity(a -> assertFalse("the box stayed open behind full screen", (boolean) Reach.field(a, "browseSearchExpanded")));
            Reach.exitFullScreen(scenario);
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        } finally {
            putBack.run();
        }
    }

    /** Results that arrive while the highlight is on the list's "nothing found" message take the highlight. */
    @Test
    public void resultsArrivingTakeTheHighlightFromTheEmptyMessage() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            assertTrue("the list never filled", Reach.waitFor(scenario, a -> !((java.util.List<?>) Reach.field(a, "shown")).isEmpty()));
            scenario.onActivity(a -> {
                java.util.List<Channel> some = new java.util.ArrayList<>(Reach.singleStreamChannels(a, 3));
                Reach.set(a, "focusChannelsWhenLoaded", false);
                Reach.call(a, "setChannels", "Test", new java.util.ArrayList<Channel>(), "Nothing here");
                android.view.View empty = (android.view.View) Reach.field(a, "emptyText");
                assertTrue("the empty message can't take the highlight", empty.requestFocus());
                Reach.call(a, "setChannels", "Test", some, "Nothing here");
                assertTrue("the results didn't take the highlight: " + a.getCurrentFocus(), Reach.channelList(a).hasFocus());
            });
        }
    }

    /** On Search & browse with nothing found, ▲ from the "nothing found" message reaches the search and filters. */
    @Test
    public void upFromNothingFoundReachesTheSearch() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> {
                Reach.call(a, "openBrowse", false);
                Reach.call(a, "setChannels", "Test", new java.util.ArrayList<Channel>(), "Nothing here");
                assertTrue("the empty message can't take the highlight", ((android.view.View) Reach.field(a, "emptyText")).requestFocus());
                Reach.call(a, "browseBarKey", android.view.KeyEvent.KEYCODE_DPAD_UP, true, 0);
                // Where ▲ from the list goes: the filter in use, else the search box.
                android.view.View bar = (android.view.View) Reach.field(a, "browseBar"), at = a.getCurrentFocus();
                boolean inBar = false;
                for (android.view.View v = at; v != null; v = v.getParent() instanceof android.view.View ? (android.view.View) v.getParent() : null) inBar |= v == bar;
                assertTrue("▲ didn't reach the search and filters: " + at, inBar);
            });
        }
    }

    private static EditText box(MainActivity a) {
        return (EditText) Reach.field(a, "searchBox");
    }
}
