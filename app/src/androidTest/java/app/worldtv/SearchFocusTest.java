package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Search & browse with real radio stations: a search with no results leaves a wish to move to its results when
 * they arrive. Going back to typing (OK on the box) must drop it, or the next results, which come from the
 * internet a moment later, take the highlight away from the box while you type.
 */
@RunWith(AndroidJUnit4.class)
public class SearchFocusTest {

    @Test
    public void typingAgainAfterAnEmptySearchKeepsTheHighlightInTheBox() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> call(a, "switchMode", true));
            AtomicInteger count = new AtomicInteger();
            assertTrue("the popular stations never loaded", waitFor(scenario, count, n -> n > 0));

            scenario.onActivity(a -> {
                EditText box = box(a);
                box.requestFocus();
                box.setText("zqxjzqxj");
                box.onEditorAction(EditorInfo.IME_ACTION_SEARCH); // Search on the keyboard: nothing matches
            });
            SystemClock.sleep(6000); // radio-browser.info answers
            scenario.onActivity(a -> count.set(list(a).getCount()));
            assertEquals("the first search should find nothing", 0, count.get());

            scenario.onActivity(a -> {
                EditText box = box(a);
                box.performClick(); // OK on the box: typing again
                box.setText("jazz");
            });
            assertTrue("“jazz” should find stations", waitFor(scenario, count, n -> n > 0));
            SystemClock.sleep(500);
            AtomicReference<String> focus = new AtomicReference<>();
            scenario.onActivity(a -> focus.set(box(a).hasFocus() ? "box" : String.valueOf(a.getCurrentFocus())));
            assertEquals("the highlight left the search box while typing", "box", focus.get());
        }
    }

    /** Waits up to 30 s for the list's row count to satisfy the test. */
    private static boolean waitFor(ActivityScenario<MainActivity> scenario, AtomicInteger count,
                                   java.util.function.IntPredicate ok) {
        long until = SystemClock.elapsedRealtime() + 30_000;
        while (SystemClock.elapsedRealtime() < until) {
            scenario.onActivity(a -> count.set(list(a).getCount()));
            if (ok.test(count.get())) return true;
            SystemClock.sleep(250);
        }
        return false;
    }

    private static void call(MainActivity a, String method, boolean arg) {
        try {
            java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod(method, boolean.class);
            m.setAccessible(true);
            m.invoke(a, arg);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(method, e);
        }
    }

    private static EditText box(MainActivity a) {
        return (EditText) field(a, "searchBox");
    }

    private static ListView list(MainActivity a) {
        return (ListView) field(a, "channelList");
    }

    private static Object field(Object o, String name) {
        try {
            Field f = MainActivity.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name, e);
        }
    }
}
