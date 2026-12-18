package app.worldtv;

import android.os.SystemClock;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Owner (2026-12-17): choosing Refresh channel list in the left menu closed the menu, then opened it again with
 * Search & browse highlighted. The menu stays open with the highlight on Refresh while the list downloads and
 * after; in Radio, with Refresh stations, the same. Real lists, downloaded in full.
 */
@RunWith(AndroidJUnit4.class)
public class RefreshInPlaceTest {
    private static final long DOWNLOAD_MS = 240_000;

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void refreshChannelListLeavesTheMenuOpenOnRefresh() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 500));
            Object before = Reach.read(scenario, a -> Reach.call(Reach.field(a, "tv"), "data"));
            refreshFromTheMenu(scenario, a -> Reach.call(Reach.field(a, "tv"), "data") != before && !(Boolean) Reach.field(a, "tvLoading"));
            assertTrue("the channels are there after", Reach.read(scenario, a -> Reach.channelList(a).getCount() > 500));
        }
    }

    @Test
    public void refreshStationsLeavesTheMenuOpenOnRefresh() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio countries never loaded", Reach.waitFor(scenario,
                    a -> !((List<?>) Reach.field(a, "radioCountries")).isEmpty() && Reach.leftMenu(a).getCount() > 0, 60_000));
            Object before = Reach.read(scenario, a -> Reach.field(a, "radioCountries"));
            refreshFromTheMenu(scenario, a -> Reach.field(a, "radioCountries") != before);
            scenario.onActivity(a -> Reach.call(a, "switchMode", false));
        }
    }

    /** OK on the menu's Refresh entry; the menu, its entries and its highlight stay until {@code done} and after. */
    private static void refreshFromTheMenu(ActivityScenario<MainActivity> scenario, Predicate<MainActivity> done) {
        int refresh = Reach.read(scenario, a -> {
            ListView m = Reach.leftMenu(a);
            for (int i = 0; i < m.getCount(); i++) if (((Group) m.getItemAtPosition(i)).type == Group.REFRESH) return i;
            return -1;
        });
        assertTrue("no Refresh entry", refresh >= 0);
        scenario.onActivity(a -> {
            Reach.call(a, "focusLeft");
            Reach.leftMenu(a).setSelection(refresh);
        });
        assertTrue("the highlight never reached Refresh", Reach.waitFor(scenario, a -> {
            ListView m = Reach.leftMenu(a);
            return m.hasFocus() && m.getSelectedItemPosition() == refresh && m.getSelectedView() != null;
        }));
        scenario.onActivity(a -> {
            ListView m = Reach.leftMenu(a);
            m.performItemClick(m.getSelectedView(), refresh, m.getItemIdAtPosition(refresh));
        });

        List<String> moved = new ArrayList<>();
        long until = SystemClock.elapsedRealtime() + DOWNLOAD_MS;
        boolean finished = false;
        while (SystemClock.elapsedRealtime() < until) {
            String now = Reach.read(scenario, a -> where(a, refresh));
            if (!now.isEmpty() && !moved.contains(now)) moved.add(now);
            if (Reach.read(scenario, done::test)) {
                finished = true;
                break;
            }
            SystemClock.sleep(50);
        }
        assertTrue("the lists never came again", finished);
        SystemClock.sleep(1000); // what comes after the new lists
        String after = Reach.read(scenario, a -> where(a, refresh));
        if (!after.isEmpty()) moved.add("after: " + after);
        assertEquals("the menu and its highlight stayed on Refresh", "[]", moved.toString());
    }

    /** What is wrong with the menu now: empty when it is open, whole and highlighted on Refresh. */
    private static String where(MainActivity a, int refresh) {
        ListView m = Reach.leftMenu(a);
        if (m.getCount() <= refresh) return "the menu lost its entries";
        if ((Boolean) Reach.field(a, "leftCollapsed")) return "the menu folded";
        if (!m.hasFocus()) return "the highlight left the menu for " + a.getCurrentFocus();
        if (m.getSelectedItemPosition() != refresh) {
            Object g = m.getItemAtPosition(m.getSelectedItemPosition());
            return "the highlight moved to " + (g instanceof Group ? ((Group) g).label : "nothing");
        }
        return "";
    }
}
