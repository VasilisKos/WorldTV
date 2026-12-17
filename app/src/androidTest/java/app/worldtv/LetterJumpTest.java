package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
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

    private Runnable putBack;

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
        putBack = Reach.keepPlays();
    }

    @After
    public void putPlaysBack() {
        putBack.run();
    }

    @Test
    public void holdingDownGoesFromLetterToLetterAToZAndHoldingUpStopsAtTheTop() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 500));
            focusTop(scenario);

            List<int[]> rows = Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 3000, Reach::channelList);
            List<String> names = names(scenario);
            int floor = folders(scenario);
            checkLetterSteps(names, floor, rows);
            int[] at = {0};
            scenario.onActivity(a -> at[0] = Reach.channelList(a).getSelectedItemPosition());
            assertEquals("the letter reached should show over the list",
                    String.valueOf(LetterJump.letter(names.get(at[0]))), badge(scenario));

            // Holding ▲ goes back up and stays on the list's top row, not the filters above it.
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 6000, Reach::channelList);
            assertEquals("a held ▲ should stop on the top row", "true at 0", where(scenario));

            // Also when the top comes before the letter steps start: two rows down, held for a second.
            scenario.onActivity(a -> Reach.channelList(a).setSelection(2));
            SystemClock.sleep(300);
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 1000, Reach::channelList);
            assertEquals("a held ▲ should stop on the top row, not move on to the filters", "true at 0", where(scenario));
        }
    }

    /** Owner (2026-12-17): lists are always A to Z, which the letters need, also on a TV once set to most played first. */
    @Test
    public void listsStayAToZWhateverIsPlayedMost() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 500));
            List<String> before = names(scenario);
            scenario.onActivity(a -> {
                SharedPreferences prefs = (SharedPreferences) Reach.field(a, "prefs");
                prefs.edit().putString("set_sortOrder", "mine").apply();
                List<?> shown = (List<?>) Reach.field(a, "shown");
                ((Stats) Reach.field(a, "stats")).add((Channel) shown.get(shown.size() - 1), null, null, 3_600_000);
                Reach.call(a, "reopenCurrentGroup");
                prefs.edit().remove("set_sortOrder").apply();
            });
            assertTrue("the list never came back", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 500));
            assertEquals("the channel played most stays at its letter", before, names(scenario));
            scenario.onActivity(a -> {
                Object settings = Reach.field(a, "settingsModel");
                assertNotNull("Settings' other rows", Reach.call(settings, "find", "recentCount"));
                assertNull("no setting for the order", Reach.call(settings, "find", "sortOrder"));
            });
        }
    }

    @Test
    public void popularWorldwideIsARadioRankingWhereAHeldKeyMovesRowByRow() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio stations never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 100));
            focusTop(scenario);
            assertTrue("other radio lists should offer letter jumps: " + hints(scenario), hints(scenario).contains("jump by letter"));

            scenario.onActivity(a -> {
                ListView m = Reach.leftMenu(a);
                for (int i = 0; i < m.getCount(); i++) {
                    Group g = (Group) m.getItemAtPosition(i);
                    if (g.type == Group.POPULAR) m.performItemClick(m.getChildAt(i - m.getFirstVisiblePosition()), i, i);
                }
            });
            assertTrue("Popular worldwide never listed stations", Reach.waitFor(scenario,
                    a -> Reach.channelList(a).getCount() > 100 && Reach.channelList(a).hasFocus()));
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
            List<int[]> rows = Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 2500, Reach::channelList);
            movesRowByRow(rows, 10);
            assertEquals("no letter should show over Popular worldwide", "hidden", badge(scenario));

            // A held ▲ still stops on the top row.
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_UP, 4000, Reach::channelList);
            assertEquals("a held ▲ should stop on the top row", "true at 0", where(scenario));
        }
    }

    /**
     * Owner (2026-12-17): Recent goes from the newest played to the oldest, so a held key moves row by row there, in the
     * pop-up too. What is played meanwhile comes to its top, but never under the highlight: once the menu opens.
     */
    @Test
    public void recentGoesFromNewestToOldestAndAHeldKeyMovesRowByRow() {
        Runnable setting = Reach.keep(Reach.prefs("worldtv"), "set_recentCount");
        Reach.prefs("worldtv").edit().putString("set_recentCount", "50").putString("recents", "[]").commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<Channel> played = new ArrayList<>();
            List<String> newestFirst = new ArrayList<>();
            for (int i = 0; i < 26; i++) { // Test A, Test H, Test O…: no order a list would come in by itself
                Channel c = Customs.make(false, "Test " + (char) ('A' + i * 7 % 26), "https://example.invalid/" + i, null);
                played.add(c);
                newestFirst.add(0, c.name);
            }
            scenario.onActivity(a -> {
                for (Channel c : played) Reach.call(Reach.field(a, "recents"), "add", c);
                for (Object g : (List<?>) Reach.field(a, "groups")) if (((Group) g).type == Group.RECENT) Reach.call(a, "openGroup", g);
            });
            assertEquals("the newest played first", newestFirst, names(scenario));

            focusTop(scenario);
            assertFalse("Recent's hints shouldn't offer letter jumps: " + hints(scenario), hints(scenario).contains("letter"));
            movesRowByRow(Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 1200, Reach::channelList), 5);
            assertEquals("no letter should show over Recent", "hidden", badge(scenario));

            Channel oldest = played.get(0);
            scenario.onActivity(a -> Reach.call(Reach.field(a, "recents"), "add", oldest));
            assertEquals("nothing moves under the highlight", newestFirst, names(scenario));
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            newestFirst.remove(oldest.name);
            newestFirst.add(0, oldest.name);
            assertTrue("with the menu open, what was played last is at the top", Reach.waitFor(scenario,
                    a -> ((Channel) ((List<?>) Reach.field(a, "shown")).get(0)).name.equals(oldest.name)));
            List<String> tests = names(scenario);
            tests.removeIf(name -> !name.startsWith("Test ")); // the channel in the preview was played too
            assertEquals("and the rest as it was", newestFirst, tests);

            Reach.playFullScreen(scenario, 1);
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "showSplitPicker", false);
                    Reach.call(a, "selectSplitPickerTab", 2); // Recent
                    ListView list = (ListView) Reach.field(a, "splitPickerList");
                    list.requestFocus();
                    list.setSelection(0);
                });
                assertTrue("the pop-up's Recent never listed them", Reach.waitFor(scenario,
                        a -> ((ListView) Reach.field(a, "splitPickerList")).getChildCount() > 2 && ((View) Reach.field(a, "splitPickerList")).hasFocus()));
                assertEquals("the pop-up lists the newest first too", newestFirst, Reach.read(scenario, a -> {
                    List<String> out = new ArrayList<>();
                    for (Object c : (List<?>) Reach.field(a, "splitPickerChannels")) if (((Channel) c).name.startsWith("Test ")) out.add(((Channel) c).name);
                    return out;
                }));
                String keys = Reach.read(scenario, a -> ((TextView) Reach.field(a, "splitPickerKeys")).getText().toString());
                assertFalse("its keys shouldn't offer letter jumps: " + keys, keys.contains("letter"));
                movesRowByRow(Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 1200, a -> (ListView) Reach.field(a, "splitPickerList")), 5);
                scenario.onActivity(a -> Reach.call(a, "hideSplitPicker"));
            } finally {
                Reach.exitFullScreen(scenario);
            }
        } finally {
            setting.run();
        }
    }

    /**
     * Owner (2026-12-17): only lists from A to Z jump by letter. The countries and categories to choose from are; the
     * groups and a group's channels keep their own order, and the menu languages are in none.
     */
    @Test
    public void onlyListsFromAToZOfferLetters() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            View none = null;
            scenario.onActivity(a -> Reach.call(a, "showBrowseCountries", none, false));
            assertEquals("TV's countries", "A–Z, letters", picker(scenario, 1));
            scenario.onActivity(a -> Reach.call(a, "showBrowseCategories", none,
                    Reach.call(a, "browseResult", ((TvRepository) Reach.field(a, "tv")).data(), "", false), false));
            assertEquals("TV's categories", "A–Z, letters", picker(scenario, 1));

            List<String[]> languages = new ArrayList<>(), groups = new ArrayList<>();
            for (int i = 1; i < I18n.CODES.length; i++) languages.add(new String[]{I18n.CODES[i], I18n.NAMES[i], I18n.NAMES[i]});
            scenario.onActivity(a -> Reach.call(a, "showListPicker", "Menu language", languages, 0, "en", null, none));
            assertEquals("the menu languages", "another order, no letters", picker(scenario, 0));
            for (int i = 0; i < 20; i++) groups.add(new String[]{"" + i, "Group " + i * 7 % 20, "Group " + i * 7 % 20});
            scenario.onActivity(a -> Reach.call(a, "showListPicker", "Groups", groups, 0, "", null, none));
            assertEquals("a long list of groups", "another order, no letters", picker(scenario, 0));

            scenario.onActivity(a -> {
                Reach.call(a, "hideListPicker");
                for (Object g : (List<?>) Reach.field(a, "groups")) if (((Group) g).type == Group.GROUPS) Reach.call(a, "openGroup", g);
                assertEquals("a group's channels", false, Reach.call(a, "jumpsByLetter", Reach.channelList(a)));
                for (int tab = 0; tab < 3; tab++) {
                    Reach.set(a, "splitPickerTab", tab);
                    assertEquals("the pop-up's tab " + tab, tab == 0, Reach.call(a, "jumpsByLetter", Reach.field(a, "splitPickerList")));
                }
                Reach.set(a, "splitPickerTab", 0);
            });
        }
    }

    /** The order of the list of choices that is open, after its first rows, and whether its keys offer letters. */
    private static String picker(ActivityScenario<MainActivity> scenario, int fixed) {
        return Reach.read(scenario, a -> {
            List<?> items = (List<?>) Reach.field(a, "listPickerItems");
            assertTrue("a list long enough for letters, not " + items.size(), items.size() > 13);
            boolean sorted = true;
            for (int i = fixed + 1; i < items.size(); i++) {
                sorted &= I18n.compare(((String[]) items.get(i - 1))[2], ((String[]) items.get(i))[2]) <= 0;
            }
            boolean letters = ((TextView) Reach.field(a, "listPickerHint")).getText().toString().contains("letter");
            assertEquals("the keys say what ◀ ▶ and a held key do", letters, (int) Reach.field(a, "listPickerFixed") >= 0);
            return (sorted ? "A–Z" : "another order") + (letters ? ", letters" : ", no letters");
        });
    }

    /** A held key's rows, each at most one from the last, at least as far as least. */
    private static void movesRowByRow(List<int[]> rows, int least) {
        int before = 0;
        for (int[] r : rows) {
            assertTrue("a held key should move one row at a time here, at " + r[0] + " ms: " + before + " -> " + r[1], r[1] - before <= 1);
            before = r[1];
        }
        assertTrue("the held key should have moved down the list: row " + before, before >= least);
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
        scenario.onActivity(a -> t.set(Reach.channelList(a).hasFocus() + " at " + Reach.channelList(a).getSelectedItemPosition()));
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
        Reach.focusTopChannel(scenario);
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
}
