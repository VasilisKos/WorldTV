package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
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
import java.util.function.Predicate;

/**
 * The left pane: the TV / Radio switch is its top, with nothing above it to land on.
 * The left menu reads as easily as the rest of the browse screen: its entries are as large as Settings' section
 * list and no smaller than the channel names beside them, and every entry still fits on the screen without scrolling.
 */
@RunWith(AndroidJUnit4.class)
public class LeftMenuTest {

    /** Start on the browse screen: an earlier test may have left WorldTV in the Guide, which it would reopen over the menu. */
    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void leftMenuEntriesAreAsLargeAsSettingsAndChannelNamesAndAllFit() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenu(scenario, "the TV menu and channels never loaded", a -> channelName(a) != null,
                    "the left menu never laid out", a -> Reach.leftMenu(a).isShown() && Reach.leftMenu(a).getChildCount() > 0 && Reach.leftMenu(a).getChildAt(0).getHeight() > 0);

            AtomicReference<Float> menuSize = new AtomicReference<>(), channelSize = new AtomicReference<>();
            AtomicReference<String> fit = new AtomicReference<>();
            scenario.onActivity(a -> {
                menuSize.set(label(Reach.leftMenu(a).getChildAt(0)).getTextSize());
                channelSize.set(channelName(a).getTextSize());
                fit.set(fits(Reach.leftMenu(a)));
            });
            assertEquals("every TV menu entry should show without scrolling", "fits", fit.get());
            // Radio has as many entries (Popular worldwide for the Guide): they fit too.
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio menu never loaded", Reach.waitFor(scenario, a -> {
                ListView m = Reach.leftMenu(a);
                return m.getCount() > 0 && ((Group) m.getItemAtPosition(m.getCount() - 4)).type == Group.POPULAR && m.getChildCount() > 0;
            }));
            SystemClock.sleep(500);
            scenario.onActivity(a -> fit.set(fits(Reach.leftMenu(a))));
            assertEquals("every radio menu entry should show without scrolling", "fits", fit.get());
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("menu entries (" + menuSize.get() + " px) are smaller than channel names (" + channelSize.get() + " px)",
                    menuSize.get() >= channelSize.get());

            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            AtomicReference<Float> settingsSize = new AtomicReference<>();
            scenario.onActivity(a -> settingsSize.set(nav(a).get(0).getTextSize()));
            assertEquals("the left menu and Settings' section list should use one text size",
                    settingsSize.get(), menuSize.get(), 0.01f);
        }
    }

    @Test
    public void theTvRadioSwitchIsTheTopOfTheLeftPane() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenu(scenario, "the TV menu never loaded", a -> true, "the left menu never took the highlight", a -> Reach.leftMenu(a).hasFocus());

            AtomicReference<String> above = new AtomicReference<>();
            scenario.onActivity(a -> {
                View tv = (View) Reach.field(a, "modeTv");
                int[] at = new int[2];
                tv.getLocationOnScreen(at);
                int switchTop = at[1];
                ArrayList<View> landing = new ArrayList<>();
                ((View) Reach.field(a, "leftPane")).addFocusables(landing, View.FOCUS_UP);
                StringBuilder found = new StringBuilder();
                for (View v : landing) {
                    v.getLocationOnScreen(at);
                    if (at[1] + v.getHeight() <= switchTop) found.append(v).append(' ');
                }
                above.set(found.toString());
                tv.requestFocus();
            });
            assertEquals("nothing above the TV / Radio switch should take the highlight", "", above.get());

            press(scenario, KeyEvent.KEYCODE_DPAD_UP);
            AtomicReference<String> focus = new AtomicReference<>();
            scenario.onActivity(a -> focus.set(a.getCurrentFocus() == Reach.field(a, "modeTv") ? "switch" : String.valueOf(a.getCurrentFocus())));
            assertEquals("▲ on the switch should stay on it", "switch", focus.get());

            press(scenario, KeyEvent.KEYCODE_DPAD_DOWN);
            scenario.onActivity(a -> focus.set(Reach.leftMenu(a).hasFocus() ? "menu" : String.valueOf(a.getCurrentFocus())));
            assertEquals("▼ on the switch should go back to the menu", "menu", focus.get());
        }
    }

    @Test
    public void theMenuNamesLineUpAfterTheirIcons() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenu(scenario, "the TV menu never loaded", a -> true, "the left menu never laid out",
                    a -> Reach.leftMenu(a).getChildCount() == Reach.leftMenu(a).getCount() && label(Reach.leftMenu(a).getChildAt(0)).getLayout() != null);
            AtomicReference<String> starts = new AtomicReference<>();
            scenario.onActivity(a -> {
                List<TextView> labels = new ArrayList<>();
                for (int i = 0; i < Reach.leftMenu(a).getChildCount(); i++) labels.add(label(Reach.leftMenu(a).getChildAt(i)));
                starts.set(lineUp(labels));
            });
            assertEquals("every menu name should start at the same place", "lined up", starts.get());
        }
    }

    @Test
    public void theSettingsSectionNamesLineUpAfterTheirIcons() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            waitForSettings(scenario, nav -> nav.get(nav.size() - 1).getLayout() != null);
            AtomicReference<String> starts = new AtomicReference<>();
            scenario.onActivity(a -> {
                starts.set(lineUp(nav(a)));
                Reach.call(a, "hideSettings");
            });
            assertEquals("every Settings section name should start at the same place", "lined up", starts.get());
        }
    }

    /**
     * Settings' section list looks like the left menu: the same text, weight, row height, padding and gap, and the
     * open entry, highlighted, is drawn alike (its shade inside the highlight's ring).
     */
    @Test
    public void theSettingsSectionListLooksLikeTheLeftMenu() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openMenu(scenario, "the TV menu never loaded", a -> true, "the left menu never laid out",
                    a -> Reach.leftMenu(a).getChildCount() == Reach.leftMenu(a).getCount() && Reach.leftMenu(a).getChildAt(0).getHeight() > 0);
            AtomicReference<String> menuLook = new AtomicReference<>();
            AtomicReference<Bitmap> menuOpenLit = new AtomicReference<>();
            scenario.onActivity(a -> {
                View row = Reach.leftMenu(a).getChildAt(1);
                menuLook.set(look(label(row), row, Reach.leftMenu(a).getDividerHeight()));
                // The open entry while highlighted: the list's highlight behind it, the row's own shade over that.
                menuOpenLit.set(Reach.drawnOver(Reach.leftMenu(a), row.getBackground(), android.R.attr.state_selected, android.R.attr.state_activated));
                Reach.call(a, "showSettings");
            });
            waitForSettings(scenario, nav -> nav.get(1).getHeight() > 0);
            AtomicReference<String> settingsLook = new AtomicReference<>();
            AtomicReference<Bitmap> settingsOpenLit = new AtomicReference<>();
            scenario.onActivity(a -> {
                TextView item = nav(a).get(1);
                settingsLook.set(look(item, item, ((ViewGroup.MarginLayoutParams) item.getLayoutParams()).bottomMargin));
                // The open section while highlighted (a section is open while its entry is highlighted).
                settingsOpenLit.set(Reach.drawn(item.getBackground(),
                        new int[]{android.R.attr.state_focused, android.R.attr.state_activated}));
                Reach.call(a, "hideSettings");
            });
            assertEquals(menuLook.get(), settingsLook.get());
            Bitmap m = menuOpenLit.get(), st = settingsOpenLit.get();
            assertTrue("the open, highlighted entry's middle: menu " + Integer.toHexString(Reach.middle(m))
                    + ", Settings " + Integer.toHexString(Reach.middle(st)), Reach.near(Reach.middle(m), Reach.middle(st)));
            assertTrue("the open, highlighted entry's ring: menu " + Integer.toHexString(Reach.ring(m))
                    + ", Settings " + Integer.toHexString(Reach.ring(st)), Reach.near(Reach.ring(m), Reach.ring(st)));
        }
    }

    private static String look(TextView text, View row, int gap) {
        return "text " + Reach.look(text)
                + ", row " + row.getHeight() + " px (min " + row.getMinimumHeight() + "), padding " + row.getPaddingLeft() + " px, gap " + gap + " px";
    }

    /** "fits" when every entry shows without scrolling and the menu fills its list (see fills), else what doesn't. */
    private static String fits(ListView m) {
        View last = m.getChildAt(m.getChildCount() - 1);
        return m.getLastVisiblePosition() == m.getCount() - 1 && last.getBottom() <= m.getHeight() ? fills(m)
                : "last visible " + m.getLastVisiblePosition() + " of " + (m.getCount() - 1) + ", bottom " + last.getBottom() + " of " + m.getHeight();
    }

    /**
     * "fits" when the menu fills its list: rows of one height reaching the bottom (less than a pixel a row to spare,
     * from sharing the height out in whole pixels), each tall enough for its whole name.
     */
    private static String fills(ListView m) {
        View last = m.getChildAt(m.getChildCount() - 1);
        int spare = m.getHeight() - m.getPaddingBottom() - last.getBottom();
        if (spare >= m.getCount()) return spare + " px left empty below the menu";
        for (int i = 0; i < m.getChildCount(); i++) {
            View row = m.getChildAt(i);
            if (row.getHeight() != last.getHeight()) return "row " + i + " is " + row.getHeight() + " px, the last " + last.getHeight();
            TextView t = label(row);
            int needs = t.getLayout().getHeight() + t.getTotalPaddingTop() + t.getTotalPaddingBottom();
            if (needs > row.getHeight()) return t.getText() + " needs " + needs + " px in a " + row.getHeight() + " px row";
        }
        return "fits";
    }

    /**
     * Where each label's name starts, after its icon: "lined up" when all within 2 px, else each label and its x.
     * An icon the TV's font draws as a narrow text symbol instead of an emoji pulls its name to the left.
     */
    private static String lineUp(List<TextView> labels) {
        float min = Float.MAX_VALUE, max = -1;
        StringBuilder all = new StringBuilder();
        for (TextView t : labels) {
            // Each is the icon, spaces, then the name (an icon such as ℹ counts as a letter itself).
            CharSequence s = t.getText();
            int letter = Math.max(0, s.toString().indexOf(' '));
            while (letter < s.length() && s.charAt(letter) == ' ') letter++;
            float x = t.getLeft() + t.getLayout().getPrimaryHorizontal(letter);
            all.append(s).append(" @").append(x).append("; ");
            min = Math.min(min, x);
            max = Math.max(max, x);
        }
        return max - min <= 2 ? "lined up" : all.toString();
    }

    private static void press(ActivityScenario<MainActivity> scenario, int key) {
        scenario.onActivity(a -> {
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        });
    }

    /**
     * TV's left menu, loaded (and whatever else loaded says), then highlighted and laid out as laidOut says.
     * @param loaded more than the menu's entries to wait for; @param laidOut what to wait for once it has the highlight
     */
    private static void openMenu(ActivityScenario<MainActivity> scenario, String neverLoaded, Predicate<MainActivity> loaded,
                                 String neverLaidOut, Predicate<MainActivity> laidOut) {
        scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        assertTrue(neverLoaded, Reach.waitFor(scenario, a -> Reach.leftMenu(a).getCount() > 0 && loaded.test(a)));
        scenario.onActivity(a -> Reach.call(a, "focusLeft"));
        assertTrue(neverLaidOut, Reach.waitFor(scenario, laidOut));
    }

    /** Waits until Settings' section list has its entries, laid out as laidOut says. */
    private static void waitForSettings(ActivityScenario<MainActivity> scenario, Predicate<List<TextView>> laidOut) {
        assertTrue("Settings never laid out", Reach.waitFor(scenario, a -> !nav(a).isEmpty() && laidOut.test(nav(a))));
    }

    /** Settings' section list. */
    @SuppressWarnings("unchecked")
    private static List<TextView> nav(MainActivity a) {
        return (List<TextView>) Reach.field(a, "settingsNavItems");
    }

    /** A menu row is the label followed by its count. */
    private static TextView label(View row) {
        return (TextView) ((ViewGroup) row).getChildAt(0);
    }

    /** The name of the first channel row on screen (country rows can come first), or null before one shows. */
    private static TextView channelName(MainActivity a) {
        for (Object holder : Reach.channelHolders(a).values()) return (TextView) Reach.field(holder, "name");
        return null;
    }
}
