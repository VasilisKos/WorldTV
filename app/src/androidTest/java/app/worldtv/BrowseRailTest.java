package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * The browse screen's layout (owner, 2026-12-17): the left menu folds to a rail of its icons, like Rewind's, rather
 * than going away; the list and the preview never move or change size; over the list sits only Random, since the
 * left menu already holds Search & browse, Groups and Recent.
 */
@RunWith(AndroidJUnit4.class)
public class BrowseRailTest {
    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void theMenuFoldsToARailOfIconsAndTheListAndPreviewStayPut() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            assertTrue("the menu never opened", Reach.waitFor(scenario, a -> Reach.leftMenu(a).hasFocus()
                    && Reach.leftMenu(a).getChildCount() > 3 && Reach.channelList(a).getCount() > 0 && menuOver(a) > 0));
            String open = Reach.read(scenario, BrowseRailTest::places);
            List<String> openLabels = Reach.read(scenario, BrowseRailTest::labels);
            for (String l : openLabels) assertTrue("open, each entry shows its name: " + openLabels, hasLetters(l));
            assertEquals("open, the title shows", View.VISIBLE, (int) Reach.read(scenario, a -> ((View) Reach.field(a, "menuTitle")).getVisibility()));
            assertEquals("open, both TV and Radio show by name", "📺 TV, 📻 Radio", Reach.read(scenario, BrowseRailTest::modes));

            Reach.focusTopChannel(scenario);
            assertTrue("the menu never folded", Reach.waitFor(scenario, a -> menuOver(a) <= 0 && !hasLetters(labels(a).get(0))));
            assertEquals("the list and the preview, menu open / folded", open, Reach.read(scenario, BrowseRailTest::places));
            List<String> rail = Reach.read(scenario, BrowseRailTest::labels);
            assertEquals("every entry stays in the rail", openLabels.size(), rail.size());
            for (int i = 0; i < rail.size(); i++) {
                assertTrue("folded, an entry shows only its icon: " + rail, !hasLetters(rail.get(i)) && !rail.get(i).trim().isEmpty());
                assertTrue("the icon is the one before its name: " + rail.get(i) + " / " + openLabels.get(i), openLabels.get(i).startsWith(rail.get(i)));
            }
            assertEquals("every icon shows whole", "", Reach.read(scenario, BrowseRailTest::cutIcons));
            assertEquals("folded, the title goes", View.GONE, (int) Reach.read(scenario, a -> ((View) Reach.field(a, "menuTitle")).getVisibility()));
            assertEquals("folded, only the mode in use shows, by its icon", "📺", Reach.read(scenario, BrowseRailTest::modes));
        }
    }

    /** Owner (2026-12-17): the globe over the menu is one of its icons: in their colour, centred over them, open and folded. */
    @Test
    public void theGlobeOverTheMenuLinesUpWithItsIcons() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            for (boolean folded : new boolean[]{false, true}) {
                if (folded) Reach.focusTopChannel(scenario);
                else scenario.onActivity(a -> Reach.call(a, "focusLeft"));
                assertTrue("the menu never " + (folded ? "folded" : "opened"), Reach.waitFor(scenario, a -> Reach.leftMenu(a).getChildCount() > 3
                        && !((View) Reach.field(a, "leftPane")).isLayoutRequested() && menuOver(a) <= 0 == folded
                        && hasLetters(labels(a).get(0)) != folded));
                float off = Reach.read(scenario, a -> {
                    View logo = ((ViewGroup) Reach.field(a, "menuHeader")).getChildAt(0);
                    assertTrue("a globe without a tile", logo.getBackground() instanceof GlyphDrawable);
                    TextView entry = ((TextView[]) Reach.leftMenu(a).getChildAt(1).getTag())[0];
                    int[] over = new int[2], at = new int[2];
                    logo.getLocationInWindow(over);
                    entry.getLocationInWindow(at);
                    // The icon starts the entry's text.
                    float icon = at[0] + entry.getTotalPaddingLeft() - entry.getScrollX() + entry.getLayout().getLineLeft(0)
                            + entry.getTextSize() * Icons.EM / 2;
                    return (over[0] + logo.getWidth() / 2f - icon) / a.getResources().getDisplayMetrics().density;
                });
                assertEquals((folded ? "folded" : "open") + ", dp from the icons' middle", 0, off, 1.5f);
            }
        }
    }

    @Test
    public void searchIconExpandsOnHighlightWhileFilterIconsStayVisibleAndRandomSitsAfterRecentSearches() {
        Runnable keepSearches = Reach.keep(Reach.prefs("worldtv_state"), "recentSearchesTv");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            // Seed a recent search so we can verify Random sits right after Recent searches.
            scenario.onActivity(a -> {
                Reach.call(a, "rememberSearch", "news");
                Reach.call(a, "runSearch", "");
            });
            Reach.focusTopChannel(scenario);
            assertTrue("the list never showed", Reach.waitFor(scenario, a -> Reach.channelList(a).getChildCount() > 0));
            // While browsing the list: single compact row stays visible with 🔍 icon + filter icons (searchBox collapsed).
            int[] listTop = new int[2];
            scenario.onActivity(a -> {
                View bar = (View) Reach.field(a, "browseBar");
                TextView chip = (TextView) Reach.field(a, "searchChip");
                View box = (View) Reach.field(a, "searchBox");
                assertEquals("filter icon row stays visible while browsing", View.VISIBLE, bar.getVisibility());
                assertEquals("search icon chip visible while collapsed", View.VISIBLE, chip.getVisibility());
                assertEquals("🔍", chip.getText().toString());
                assertEquals("searchBox collapsed until highlighted", View.GONE, box.getVisibility());
                // Search chip and filter row sit on the same horizontal row.
                int[] chipPos = new int[2], filterPos = new int[2], listPos = new int[2];
                chip.getLocationOnScreen(chipPos);
                filters(a, "browseCountryRow").getChildAt(0).getLocationOnScreen(filterPos);
                Reach.channelList(a).getLocationOnScreen(listPos);
                listTop[0] = listPos[1];
                assertTrue("search icon and filter chips sit on the same row",
                        Math.abs((chipPos[1] + chip.getHeight() / 2) - (filterPos[1] + filters(a, "browseCountryRow").getChildAt(0).getHeight() / 2)) < 12);
                // Left menu Search & browse uses the distinct 🔎 icon.
                assertEquals("🔎", labels(a).get(0));
            });

            // ▲ from row 0 lands on the lit Country filter chip (or searchBox if no filter is lit).
            press(KeyEvent.KEYCODE_DPAD_UP);
            boolean landedOnFilter = Reach.read(scenario, a -> a.getCurrentFocus() != null
                    && a.getCurrentFocus().getParent() == filters(a, "browseCountryRow"));
            if (landedOnFilter) press(KeyEvent.KEYCODE_DPAD_LEFT);
            assertTrue("highlighting search icon should expand and focus searchBox", Reach.waitFor(scenario, a ->
                    ((View) Reach.field(a, "searchBox")).getVisibility() == View.VISIBLE
                            && ((View) Reach.field(a, "searchBox")).hasFocus()
                            && ((View) Reach.field(a, "searchChip")).getVisibility() == View.GONE));
            scenario.onActivity(a -> {
                int[] listPos = new int[2];
                Reach.channelList(a).getLocationOnScreen(listPos);
                listTop[1] = listPos[1];
            });
            assertEquals("expanding 🔍 must not shift the channel list vertically", listTop[0], listTop[1]);

            // ▶ moves from the open searchBox to the Country filter chip: the box stays open along its row, so the
            // chip taking the highlight doesn't jump sideways (owner, 2026-12-17).
            int[] chipX = new int[2];
            scenario.onActivity(a -> chipX[0] = layoutX(filters(a, "browseCountryRow").getChildAt(0)));
            press(KeyEvent.KEYCODE_DPAD_RIGHT);
            assertTrue("▶ didn't reach the Country filter", Reach.waitFor(scenario, a ->
                    filters(a, "browseCountryRow").getChildAt(0).hasFocus() && !((View) Reach.field(a, "browseBar")).isLayoutRequested()));
            scenario.onActivity(a -> {
                assertEquals("the box folded along its own row", View.VISIBLE, ((View) Reach.field(a, "searchBox")).getVisibility());
                chipX[1] = layoutX(filters(a, "browseCountryRow").getChildAt(0));
            });
            assertEquals("the Country filter jumped as it took the highlight", chipX[0], chipX[1]);

            // Random sits right after Recent searches and shows only its icon until highlighted.
            List<String> tags = Reach.read(scenario, a -> {
                ViewGroup row = filters(a, "browseCountryRow");
                List<String> out = new ArrayList<>();
                for (int i = 0; i < row.getChildCount(); i++) out.add(String.valueOf(row.getChildAt(i).getTag()));
                return out;
            });
            int recentIdx = tags.indexOf("recent"), randomIdx = tags.indexOf("random");
            assertTrue("recent searches chip should be present: " + tags, recentIdx >= 0);
            assertEquals("Random should sit immediately after Recent searches: " + tags, recentIdx + 1, randomIdx);
            assertEquals("Random shows only its icon when not highlighted", "🎲",
                    Reach.read(scenario, a -> ((TextView) filters(a, "browseCountryRow").getChildAt(randomIdx)).getText().toString()));
            scenario.onActivity(a -> filters(a, "browseCountryRow").getChildAt(randomIdx).requestFocus());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals("Random shows its name when highlighted", "🎲  Random",
                    Reach.read(scenario, a -> ((TextView) filters(a, "browseCountryRow").getChildAt(randomIdx)).getText().toString()));

            // ▼ returns straight to the list, keeping filter icons visible and searchBox collapsed.
            press(KeyEvent.KEYCODE_DPAD_DOWN);
            assertTrue("▼ returns to channelList", Reach.waitFor(scenario, a ->
                    Reach.channelList(a).hasFocus()
                            && ((View) Reach.field(a, "searchBox")).getVisibility() == View.GONE
                            && ((View) Reach.field(a, "browseBar")).getVisibility() == View.VISIBLE));

            // Change channel pop-up has its 3 tabs (Random moved into its filter chip row too).
            assertEquals("the Change channel pop-up keeps its three tabs", 3,
                    (int) Reach.read(scenario, a -> ((ViewGroup) Reach.field(a, "splitPickerTabs")).getChildCount()));
        } finally {
            keepSearches.run();
        }
    }

    /** ▲ from the top of the list reaches the filter row; ◀ to the start expands searchBox; ◀ again opens the menu. */
    @Test
    public void upFromTheListReachesSearchAndLeftOpensTheMenu() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.focusTopChannel(scenario);
            assertTrue("the list never took the highlight", Reach.waitFor(scenario, a -> Reach.channelList(a).hasFocus() && menuOver(a) <= 0));
            press(KeyEvent.KEYCODE_DPAD_UP);
            if (!"searchBox".equals(focused(scenario))) press(KeyEvent.KEYCODE_DPAD_LEFT);
            assertEquals("reaching the left end of the filter row should expand and focus searchBox", "searchBox", focused(scenario));
            press(KeyEvent.KEYCODE_DPAD_LEFT);
            assertTrue("← from searchBox should open the menu", Reach.waitFor(scenario, a -> Reach.leftMenu(a).hasFocus() && menuOver(a) > 0));
        }
    }

    /**
     * The TV / Radio switch is reached and used with the remote alone: ▲ from the menu's top, ▶ to Radio, OK. The open
     * menu lies over the search page, whose own buttons are nearer than the switch: the highlight must not go there.
     */
    @Test
    public void theRemoteSwitchesBetweenTvAndRadio() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenuOverSearch(scenario);
            press(KeyEvent.KEYCODE_DPAD_UP);
            assertEquals("▲ from the menu's top", "modeTv", focused(scenario));
            press(KeyEvent.KEYCODE_DPAD_RIGHT);
            assertEquals("▶ from TV", "modeRadio", focused(scenario));
            press(KeyEvent.KEYCODE_DPAD_LEFT);
            assertEquals("◀ from Radio", "modeTv", focused(scenario));
            press(KeyEvent.KEYCODE_DPAD_RIGHT);
            press(KeyEvent.KEYCODE_DPAD_CENTER);
            assertTrue("OK on Radio should switch to it", Reach.waitFor(scenario, a -> (boolean) Reach.field(a, "radioMode")));
            assertTrue("the menu should stay open", Reach.read(scenario, a -> menuOver(a) > 0));
            assertTrue("Radio's menu never loaded", Reach.waitFor(scenario, a -> !((List<?>) Reach.field(a, "radioCountries")).isEmpty()));
            assertEquals("after OK the highlight goes to the menu", "leftList", focused(scenario));
            scenario.onActivity(a -> {
                ((View) Reach.field(a, "modeRadio")).requestFocus();
                Reach.call(a, "setRadioGroups", Reach.field(a, "radioCountries")); // as when they arrive a moment later
            });
            assertEquals("the menu filling in must not take the highlight off the switch", "modeRadio", focused(scenario));
            press(KeyEvent.KEYCODE_DPAD_LEFT);
            press(KeyEvent.KEYCODE_DPAD_CENTER);
            assertTrue("OK on TV should switch back", Reach.waitFor(scenario, a -> !(boolean) Reach.field(a, "radioMode")));
        }
    }

    /** Owner (2026-12-17): BACK with the menu open closes it, also when its list is empty; only with it closed does it leave. */
    @Test
    public void backClosesTheOpenMenuAndLeavesOnlyFromTheClosedOne() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenuOverSearch(scenario);
            press(KeyEvent.KEYCODE_BACK);
            assertTrue("BACK should close the menu", Reach.waitFor(scenario, a -> menuOver(a) <= 0));
            assertEquals("the highlight goes to the list", "channelList", focused(scenario));
            assertEquals("WorldTV stays open", Lifecycle.State.RESUMED, scenario.getState());

            // From the TV / Radio switch, over a list with nothing in it.
            scenario.onActivity(a -> {
                Reach.call(a, "setResults", "", new ArrayList<Group>(), new ArrayList<Channel>(), "");
                Reach.set(a, "currentGroup", recent(a));
                Reach.set(a, "returnControl", null);
                Reach.call(a, "focusLeft");
                ((View) Reach.field(a, "modeTv")).requestFocus();
            });
            press(KeyEvent.KEYCODE_BACK);
            assertTrue("BACK should close the menu over an empty list", Reach.waitFor(scenario, a -> menuOver(a) <= 0));
            assertEquals("WorldTV stays open", Lifecycle.State.RESUMED, scenario.getState());

            press(KeyEvent.KEYCODE_BACK);
            assertTrue("BACK with the menu closed should leave WorldTV", Reach.waitUntil(() -> scenario.getState() != Lifecycle.State.RESUMED, 5000));
        }
    }

    /** The menu open, its first entry highlighted, over the search page's list. */
    private static void openMenuOverSearch(ActivityScenario<MainActivity> scenario) {
        Reach.tv(scenario);
        scenario.onActivity(a -> Reach.call(a, "openBrowse", false));
        assertTrue("the list never filled", Reach.waitFor(scenario, a -> Reach.channelList(a).getChildCount() > 2));
        scenario.onActivity(a -> {
            Reach.call(a, "focusLeft");
            Reach.leftMenu(a).setSelection(0);
        });
        assertTrue("the menu never opened", Reach.waitFor(scenario, a -> menuOver(a) > 0 && Reach.leftMenu(a).getSelectedItemPosition() == 0));
    }

    private static void press(int key) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key);
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    /** Which of the browse screen's views has the highlight. */
    private static String focused(ActivityScenario<MainActivity> scenario) {
        return Reach.read(scenario, a -> {
            for (String name : new String[]{"leftList", "modeTv", "modeRadio", "channelList", "searchBox"}) {
                if (a.getCurrentFocus() == Reach.field(a, name)) return name;
            }
            return String.valueOf(a.getCurrentFocus());
        });
    }

    /** Folded, the TV or Radio icon sits in the middle of its button, as drawn: its antenna made its body sit low. */
    @Test
    public void theFoldedModeIconIsCentredInItsButton() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            for (String name : new String[]{"modeTv", "modeRadio"}) {
                scenario.onActivity(a -> Reach.call(a, "switchMode", name.equals("modeRadio")));
                // Its list first: the highlight goes to the menu when it comes, which opens the menu.
                assertTrue(name + "'s list never came", Reach.waitFor(scenario, a -> !((List<?>) Reach.field(a, "shown")).isEmpty()));
                scenario.onActivity(a -> Reach.call(a, "setLeftCollapsed", true));
                assertTrue(name + " never folded", Reach.waitFor(scenario, a -> {
                    TextView b = (TextView) Reach.field(a, name);
                    return b.getVisibility() == View.VISIBLE && b.getWidth() > 0 && !b.isLayoutRequested() && !hasLetters(b.getText().toString());
                }));
                float[] off = Reach.read(scenario, a -> offCentre((TextView) Reach.field(a, name)));
                assertEquals(name + ", dp right of the middle", 0, off[0], 1.5f);
                assertEquals(name + ", dp below the middle", 0, off[1], 1.5f);
            }
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        }
    }

    /** How far the middle (by weight) of what b draws over its background is from b's own middle, in dp: right, down. */
    private static float[] offCentre(TextView b) {
        Drawable back = b.getBackground();
        Bitmap drawn = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        back.setAlpha(0);
        Canvas canvas = new Canvas(drawn);
        canvas.translate(-b.getScrollX(), -b.getScrollY()); // a single line is centred by scrolling to it
        b.draw(canvas);
        back.setAlpha(255);
        double sum = 0, sx = 0, sy = 0;
        for (int y = 0; y < drawn.getHeight(); y++) {
            for (int x = 0; x < drawn.getWidth(); x++) {
                int alpha = Color.alpha(drawn.getPixel(x, y));
                sum += alpha;
                sx += alpha * (x + 0.5);
                sy += alpha * (y + 0.5);
            }
        }
        assertTrue("nothing drawn: “" + b.getText() + "” " + b.getWidth() + "x" + b.getHeight() + " " + b.getLayout(), sum > 0);
        float dp = b.getResources().getDisplayMetrics().density;
        return new float[]{(float) (sx / sum - b.getWidth() / 2f) / dp, (float) (sy / sum - b.getHeight() / 2f) / dp};
    }

    /**
     * The filters (here in Search & browse and the Guide; one piece of code makes them all) show only their icons;
     * the highlighted one shows its whole name, inside its row, and folds again when the highlight moves on.
     */
    @Test
    public void filtersShowOnlyTheirIconsUntilHighlighted() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.focusTopChannel(scenario);
            checkFilters(scenario, "browseCountryRow");
            Reach.openGuide(scenario);
            checkFilters(scenario, "guideFilters");
        }
    }

    private static void checkFilters(ActivityScenario<MainActivity> scenario, String row) {
        assertTrue(row + " never filled", Reach.waitFor(scenario, a -> filters(a, row).getChildCount() >= 3));
        for (String s : Reach.read(scenario, a -> texts(filters(a, row)))) assertTrue(row + ", a name shows without the highlight: " + s, !hasLetters(s));
        for (int i = 0; i < 3; i++) {
            final int at = i;
            scenario.onActivity(a -> filters(a, row).getChildAt(at).requestFocus());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            List<String> now = Reach.read(scenario, a -> texts(filters(a, row)));
            for (int j = 0; j < now.size(); j++) assertEquals(row + ", filter " + i + " highlighted: " + now, j == i, hasLetters(now.get(j)));
            assertEquals(row + ", the highlighted filter's name is cut off", "", Reach.read(scenario, a -> {
                View chip = filters(a, row).getChildAt(at), scroll = (View) filters(a, row).getParent();
                int left = chip.getLeft() - scroll.getScrollX(), right = chip.getRight() - scroll.getScrollX();
                return left >= 0 && right <= scroll.getWidth() ? "" : left + ".." + right + " of " + scroll.getWidth();
            }));
        }
    }

    private static ViewGroup filters(MainActivity a, String row) {
        return (ViewGroup) Reach.field(a, row);
    }

    private static List<String> texts(ViewGroup row) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) out.add(((TextView) row.getChildAt(i)).getText().toString());
        return out;
    }

    /**
     * Random in Radio's Search & browse, chosen as a country's stations start loading, waits for them (they arrive a
     * moment later), rather than finding none in the list still loading.
     */
    @Test
    public void randomInRadioWaitsForTheSearchsStations() {
        Runnable plays = Reach.keepPlays(), country = Reach.keep(Reach.prefs("worldtv_state"), "radioCountry");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            try {
                scenario.onActivity(a -> Reach.call(a, "switchMode", true));
                assertTrue("the radio menu never loaded", Reach.waitFor(scenario, a -> recent(a) != null));
                scenario.onActivity(a -> {
                    Reach.call(Reach.field(a, "radioBrowse"), "country", "FR");
                    Reach.call(a, "openBrowse", false); // the country's stations start loading
                    Reach.call(a, "playRandomHere");
                });
                assertTrue("Random never played a station", Reach.waitFor(scenario, a -> {
                    Channel c = (Channel) Reach.call(a, "current");
                    return (boolean) Reach.field(a, "fullscreen") && c != null && c.radio;
                }, 60_000));
            } finally {
                scenario.onActivity(a -> {
                    if ((boolean) Reach.field(a, "fullscreen")) Reach.call(a, "exitFullscreen");
                    Reach.call(a, "switchMode", false);
                });
            }
        } finally {
            plays.run();
            country.run();
        }
    }

    /** Where layout put a view across the window: its lift and zoom while highlighted left out. */
    private static int layoutX(View v) {
        int x = 0;
        for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) x += p.getLeft();
        return x;
    }

    /** The left menu's Recent entry, once the menu has loaded. */
    private static Group recent(MainActivity a) {
        @SuppressWarnings("unchecked") List<Group> groups = (List<Group>) Reach.field(a, "groups");
        for (Group g : groups) if (g.type == Group.RECENT) return g;
        return null;
    }

    /** Where the list and the preview are on screen, and their sizes. */
    private static String places(MainActivity a) {
        StringBuilder b = new StringBuilder();
        for (String name : new String[]{"midPane", "previewSlot", "channelList"}) {
            View v = (View) Reach.field(a, name);
            int[] at = new int[2];
            v.getLocationOnScreen(at);
            b.append(name).append(' ').append(at[0]).append(',').append(at[1]).append(' ').append(v.getWidth()).append('x').append(v.getHeight()).append("; ");
        }
        return b.toString();
    }

    /** How far the menu reaches over the list (negative: it ends before the list). */
    private static int menuOver(MainActivity a) {
        int[] menu = new int[2], list = new int[2];
        View pane = (View) Reach.field(a, "leftPane"), mid = (View) Reach.field(a, "midPane");
        pane.getLocationOnScreen(menu);
        mid.getLocationOnScreen(list);
        return menu[0] + pane.getWidth() - list[0];
    }

    /** What each menu entry on screen shows. */
    private static List<String> labels(MainActivity a) {
        ListView menu = Reach.leftMenu(a);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < menu.getChildCount(); i++) out.add(label(menu.getChildAt(i)).getText().toString());
        return out;
    }

    private static TextView label(View row) {
        return (TextView) ((ViewGroup) row).getChildAt(0);
    }

    /** The entries whose icon is wider than the room it has. */
    private static String cutIcons(MainActivity a) {
        ListView menu = Reach.leftMenu(a);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < menu.getChildCount(); i++) {
            TextView t = label(menu.getChildAt(i));
            float wide = t.getPaint().measureText(t.getText().toString());
            if (wide > t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight()) b.append(t.getText()).append(' ');
        }
        return b.toString();
    }

    /** The TV and Radio buttons showing, by what they say. */
    private static String modes(MainActivity a) {
        List<String> out = new ArrayList<>();
        for (String name : new String[]{"modeTv", "modeRadio"}) {
            TextView b = (TextView) Reach.field(a, name);
            if (b.getVisibility() == View.VISIBLE) out.add(b.getText().toString());
        }
        return String.join(", ", out);
    }

    /** The text of every pill (a clickable text) showing in v. */
    private static void pills(View v, List<String> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && v.isClickable() && !(v instanceof android.widget.EditText)) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup && !(v instanceof ListView)) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) pills(((ViewGroup) v).getChildAt(i), out);
        }
    }

    private static boolean hasLetters(String s) {
        return s.codePoints().anyMatch(Character::isLetter);
    }
}
