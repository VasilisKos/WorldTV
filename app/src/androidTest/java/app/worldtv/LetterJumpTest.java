package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Holding ▲ or ▼ in a list of real channels and stations, with the remote's own key repeats: after a moment the
 * highlight goes from letter to letter, A to Z, shows the letter, and never runs off the list into the filters.
 * Radio's Popular worldwide is a menu entry of its own, a ranking in the directory's order: there a held key only
 * moves row by row, it has no filters, and the hints offer neither (owner, 2026-12-16).
 */
@RunWith(AndroidJUnit4.class)
public class LetterJumpTest {
    private static final String TAG = "LetterJumpTest";

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void holdingDownGoesFromLetterToLetterAToZAndHoldingUpStopsAtTheTop() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> list(a).getCount() > 500));
            focusTop(scenario);

            List<int[]> rows = Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 3000, LetterJumpTest::list);
            List<String> names = names(scenario);
            int floor = folders(scenario);
            checkLetterSteps(names, floor, rows);
            int[] at = {0};
            scenario.onActivity(a -> at[0] = list(a).getSelectedItemPosition());
            assertEquals("the letter reached should show over the list",
                    String.valueOf(LetterJump.letter(names.get(at[0]))), badge(scenario));

            // Holding ▲ goes back up and stays on the list's top row, not the filters above it.
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 6000, LetterJumpTest::list);
            assertEquals("a held ▲ should stop on the top row", "true at 0", where(scenario));

            // Also when the top comes before the letter steps start: two rows down, held for a second.
            scenario.onActivity(a -> list(a).setSelection(2));
            SystemClock.sleep(300);
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 1000, LetterJumpTest::list);
            assertEquals("a held ▲ should stop on the top row, not move on to the filters", "true at 0", where(scenario));
        }
    }

    @Test
    public void popularWorldwideIsARadioRankingWhereAHeldKeyMovesRowByRow() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio stations never loaded", Reach.waitFor(scenario, a -> list(a).getCount() > 100));
            focusTop(scenario);
            assertTrue("other radio lists should offer letter jumps: " + hints(scenario), hints(scenario).contains("jump by letter"));

            scenario.onActivity(a -> {
                ListView m = menu(a);
                for (int i = 0; i < m.getCount(); i++) {
                    Group g = (Group) m.getItemAtPosition(i);
                    if (g.type == Group.POPULAR) m.performItemClick(m.getChildAt(i - m.getFirstVisiblePosition()), i, i);
                }
            });
            assertTrue("Popular worldwide never listed stations", Reach.waitFor(scenario,
                    a -> list(a).getCount() > 100 && list(a).hasFocus()));
            SystemClock.sleep(3000); // the rest of the pages
            List<String> names = names(scenario);
            int outOfOrder = 0;
            for (int i = 1; i < names.size(); i++) if (I18n.compare(names.get(i - 1), names.get(i)) > 0) outOfOrder++;
            assertTrue("Popular worldwide should keep the directory's order, not A–Z (" + outOfOrder + " of " + names.size() + ")",
                    outOfOrder > names.size() / 10);

            focusTop(scenario);
            assertFalse("Popular worldwide's hints shouldn't offer letter jumps: " + hints(scenario),
                    hints(scenario).contains("letter"));
            // A ranking of the whole directory: no filters above it, and no hint pointing at them.
            AtomicReference<Integer> bar = new AtomicReference<>();
            scenario.onActivity(a -> bar.set(((View) Reach.field(a, "browseBar")).getVisibility()));
            assertEquals("Popular worldwide shouldn't show filters", View.GONE, bar.get().intValue());
            assertFalse("Popular worldwide's hints shouldn't mention filters: " + hints(scenario),
                    hints(scenario).contains("filter"));
            List<int[]> rows = Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 2500, LetterJumpTest::list);
            int before = 0;
            for (int[] r : rows) {
                assertTrue("a held key should move one row at a time here, at " + r[0] + " ms: " + before + " -> " + r[1],
                        r[1] - before <= 1);
                before = r[1];
            }
            assertTrue("the held key should have moved down the list: row " + before, before >= 10);
            assertEquals("no letter should show over Popular worldwide", "hidden", badge(scenario));

            // A held ▲ still stops on the top row.
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 4000, LetterJumpTest::list);
            assertEquals("a held ▲ should stop on the top row", "true at 0", where(scenario));
        }
    }

    /** The letter showing over the list, or "hidden". */
    private static String badge(ActivityScenario<MainActivity> scenario) {
        AtomicReference<String> t = new AtomicReference<>();
        scenario.onActivity(a -> {
            TextView b = (TextView) Reach.field(a, "letterBadge");
            t.set(b != null && b.getVisibility() == View.VISIBLE ? String.valueOf(b.getText()) : "hidden");
        });
        return t.get();
    }

    /** Whether the list has focus, and its highlighted row. */
    private static String where(ActivityScenario<MainActivity> scenario) {
        AtomicReference<String> t = new AtomicReference<>();
        scenario.onActivity(a -> t.set(list(a).hasFocus() + " at " + list(a).getSelectedItemPosition()));
        return t.get();
    }

    private static String hints(ActivityScenario<MainActivity> scenario) {
        AtomicReference<String> t = new AtomicReference<>();
        scenario.onActivity(a -> t.set(String.valueOf(((TextView) Reach.field(a, "hintsView")).getText())));
        return t.get();
    }

    /**
     * The rows a held key landed on after the first moment are each the first row with their letter, and the
     * letters come one after the other in A–Z order, none skipped (the last step may end on the last row).
     */
    private static void checkLetterSteps(List<String> names, int floor, List<int[]> rows) {
        List<Character> letters = new ArrayList<>();
        List<Integer> firstRow = new ArrayList<>();
        for (int i = floor; i < names.size(); i++) {
            char c = LetterJump.letter(names.get(i));
            if (!letters.contains(c)) {
                letters.add(c);
                firstRow.add(i);
            }
        }
        List<Integer> sorted = new ArrayList<>();
        for (int i = 0; i < letters.size(); i++) sorted.add(i);
        sorted.sort((x, y) -> LetterJump.before(letters.get(x), letters.get(y)) ? -1 : LetterJump.before(letters.get(y), letters.get(x)) ? 1 : 0);
        // The first moment of a hold moves row by row; then come the letter steps.
        List<Integer> landed = new ArrayList<>();
        int before = -1;
        for (int[] r : rows) {
            if (r[0] < LetterJump.HOLD_MS) {
                assertTrue("before the hold a key moves one row: " + before + " -> " + r[1], before < 0 || Math.abs(r[1] - before) <= 1);
            } else if (r[1] != before) {
                landed.add(r[1]);
            }
            before = r[1];
        }
        Log.i(TAG, "landed on " + landed + " of " + names.size() + " rows");
        assertTrue("the hold should have stepped by letter at least 4 times: " + landed, landed.size() >= 4);
        int expect = -1;
        for (int j = 0; j < landed.size(); j++) {
            int row = landed.get(j);
            if (row == names.size() - 1 && j == landed.size() - 1 && expect == sorted.size() - 1) break;
            int at = sorted.indexOf(letters.indexOf(LetterJump.letter(names.get(row))));
            if (expect < 0) expect = at;
            assertEquals("step " + j + " to row " + row + " (" + names.get(row) + ") skipped or repeated a letter", expect, at);
            assertEquals("step " + j + " should land on the first row with " + letters.get(sorted.get(at)),
                    firstRow.get(sorted.get(at)).intValue(), row);
            expect++;
        }
    }

    private static void focusTop(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> {
            list(a).requestFocus();
            list(a).setSelection(0);
        });
        SystemClock.sleep(500);
    }

    @SuppressWarnings("unchecked")
    private static List<String> names(ActivityScenario<MainActivity> scenario) {
        List<String> out = new ArrayList<>();
        scenario.onActivity(a -> {
            for (Group g : (List<Group>) Reach.field(a, "shownCountries")) out.add(null);
            for (Channel c : (List<Channel>) Reach.field(a, "shown")) out.add(c.name);
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static int folders(ActivityScenario<MainActivity> scenario) {
        int[] n = {0};
        scenario.onActivity(a -> n[0] = ((List<Group>) Reach.field(a, "shownCountries")).size());
        return n[0];
    }

    private static ListView list(MainActivity a) {
        return (ListView) Reach.field(a, "channelList");
    }

    private static ListView menu(MainActivity a) {
        return (ListView) Reach.field(a, "leftList");
    }
}
