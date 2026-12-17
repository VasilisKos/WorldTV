package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV menu and channels never loaded", Reach.waitFor(scenario,
                    a -> menu(a).getCount() > 0 && channelName(channels(a)) != null));
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            assertTrue("the left menu never laid out", Reach.waitFor(scenario,
                    a -> menu(a).isShown() && menu(a).getChildCount() > 0 && menu(a).getChildAt(0).getHeight() > 0));

            AtomicReference<Float> menuSize = new AtomicReference<>(), channelSize = new AtomicReference<>();
            AtomicReference<String> fit = new AtomicReference<>();
            scenario.onActivity(a -> {
                ListView m = menu(a);
                menuSize.set(label(m.getChildAt(0)).getTextSize());
                channelSize.set(channelName(channels(a)).getTextSize());
                View last = m.getChildAt(m.getChildCount() - 1);
                fit.set("last visible " + m.getLastVisiblePosition() + " of " + (m.getCount() - 1)
                        + ", bottom " + last.getBottom() + " of " + m.getHeight());
                if (m.getLastVisiblePosition() == m.getCount() - 1 && last.getBottom() <= m.getHeight()) fit.set("fits");
            });
            assertEquals("every TV menu entry should show without scrolling", "fits", fit.get());
            // Radio has as many entries (Popular worldwide for the Guide): they fit too.
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio menu never loaded", Reach.waitFor(scenario, a -> {
                ListView m = menu(a);
                return m.getCount() > 0 && ((Group) m.getItemAtPosition(m.getCount() - 4)).type == Group.POPULAR && m.getChildCount() > 0;
            }));
            SystemClock.sleep(500);
            scenario.onActivity(a -> {
                ListView m = menu(a);
                View last = m.getChildAt(m.getChildCount() - 1);
                fit.set(m.getLastVisiblePosition() == m.getCount() - 1 && last.getBottom() <= m.getHeight() ? "fits"
                        : "last visible " + m.getLastVisiblePosition() + " of " + (m.getCount() - 1) + ", bottom " + last.getBottom() + " of " + m.getHeight());
            });
            assertEquals("every radio menu entry should show without scrolling", "fits", fit.get());
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("menu entries (" + menuSize.get() + " px) are smaller than channel names (" + channelSize.get() + " px)",
                    menuSize.get() >= channelSize.get());

            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            AtomicReference<Float> settingsSize = new AtomicReference<>();
            scenario.onActivity(a -> {
                @SuppressWarnings("unchecked")
                List<TextView> nav = (List<TextView>) Reach.field(a, "settingsNavItems");
                settingsSize.set(nav.get(0).getTextSize());
            });
            assertEquals("the left menu and Settings' section list should use one text size",
                    settingsSize.get(), menuSize.get(), 0.01f);
        }
    }

    @Test
    public void theTvRadioSwitchIsTheTopOfTheLeftPane() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV menu never loaded", Reach.waitFor(scenario, a -> menu(a).getCount() > 0));
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            assertTrue("the left menu never took the highlight", Reach.waitFor(scenario, a -> menu(a).hasFocus()));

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
            scenario.onActivity(a -> focus.set(menu(a).hasFocus() ? "menu" : String.valueOf(a.getCurrentFocus())));
            assertEquals("▼ on the switch should go back to the menu", "menu", focus.get());
        }
    }

    @Test
    public void theMenuNamesLineUpAfterTheirIcons() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV menu never loaded", Reach.waitFor(scenario, a -> menu(a).getCount() > 0));
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            assertTrue("the left menu never laid out", Reach.waitFor(scenario,
                    a -> menu(a).getChildCount() == menu(a).getCount() && label(menu(a).getChildAt(0)).getLayout() != null));
            AtomicReference<String> starts = new AtomicReference<>();
            scenario.onActivity(a -> {
                ListView m = menu(a);
                float min = Float.MAX_VALUE, max = -1;
                StringBuilder all = new StringBuilder();
                for (int i = 0; i < m.getChildCount(); i++) {
                    TextView t = label(m.getChildAt(i));
                    CharSequence s = t.getText();
                    int letter = 0;
                    while (letter < s.length() && !Character.isLetter(s.charAt(letter))) letter++;
                    float x = t.getLeft() + t.getLayout().getPrimaryHorizontal(letter);
                    all.append(s).append(" @").append(x).append("; ");
                    min = Math.min(min, x);
                    max = Math.max(max, x);
                }
                starts.set(max - min <= 2 ? "lined up" : all.toString());
            });
            assertEquals("every menu name should start at the same place", "lined up", starts.get());
        }
    }

    private static void press(ActivityScenario<MainActivity> scenario, int key) {
        scenario.onActivity(a -> {
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        });
    }

    private static ListView menu(MainActivity a) {
        return (ListView) Reach.field(a, "leftList");
    }

    private static ListView channels(MainActivity a) {
        return (ListView) Reach.field(a, "channelList");
    }

    /** A menu row is the label followed by its count. */
    private static TextView label(View row) {
        return (TextView) ((ViewGroup) row).getChildAt(0);
    }

    /** The name of the first channel row on screen (country rows can come first), or null before one shows. */
    private static TextView channelName(ListView list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            Object holder = list.getChildAt(i).getTag();
            if (holder != null && holder.getClass().getSimpleName().equals("ChannelHolder")) {
                return (TextView) Reach.field(holder, "name");
            }
        }
        return null;
    }
}
