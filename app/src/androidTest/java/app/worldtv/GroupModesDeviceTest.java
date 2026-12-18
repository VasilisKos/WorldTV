package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Owner (2026-12-17): a group made in TV is TV's alone, and one made in Radio is Radio's. The Groups page of each
 * mode shows only its own, even when the other mode's group was the one open last.
 */
@RunWith(AndroidJUnit4.class)
public class GroupModesDeviceTest {
    private static final String TV_GROUP = "Mode test TV", RADIO_GROUP = "Mode test radio";
    private Runnable putBack;

    @Before
    public void keep() {
        Reach.startOnTheMenu();
        Runnable groups = Reach.keep(Reach.prefs("worldtv"), "groups"), open = Reach.keep(Reach.prefs("worldtv_state"), "group");
        putBack = () -> {
            groups.run();
            open.run();
        };
    }

    @After
    public void restore() {
        putBack.run();
    }

    @Test
    public void eachModesGroupsPageShowsOnlyItsOwnGroups() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> {
                ChannelGroups groups = (ChannelGroups) Reach.field(a, "channelGroups");
                assertTrue(groups.add(TV_GROUP, false));
                assertTrue(groups.add(RADIO_GROUP, true));
                Reach.call(a, "chooseGroup", TV_GROUP, false); // the TV group is the one open last
                assertTrue("TV's page doesn't show TV's group", groupPill(a).contains(TV_GROUP));
            });
            scenario.onActivity(a -> {
                Reach.call(a, "switchMode", true);
                for (Object g : (java.util.List<?>) Reach.field(a, "groups")) if (((Group) g).type == Group.GROUPS) Reach.call(a, "openGroup", g);
            });
            assertTrue("Radio's Groups page never opened", Reach.waitFor(scenario, a -> groupPill(a) != null));
            scenario.onActivity(a -> {
                String pill = groupPill(a);
                assertFalse("Radio shows TV's group: " + pill, pill.contains(TV_GROUP));
                ChannelGroups groups = (ChannelGroups) Reach.field(a, "channelGroups");
                boolean own = false;
                for (String n : groups.names(true)) own |= pill.contains("📁  " + n + "  ");
                assertTrue("Radio's page doesn't show one of Radio's groups: " + pill, own);
                assertFalse("Radio's groups include TV's", groups.names(true).contains(TV_GROUP));
                assertTrue("a Radio group can't have the name of a TV group", groups.add(TV_GROUP, true));
                assertTrue("the TV group went away", groups.names(false).contains(TV_GROUP));
                Reach.call(a, "switchMode", false);
            });
        }
    }

    /** The text of the group's pill on the main page's Groups row, or null when it isn't there. */
    private static String groupPill(MainActivity a) {
        LinearLayout row = (LinearLayout) Reach.call(a, "filterRow", false);
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if ("group".equals(v.getTag())) return ((TextView) v).getText().toString();
        }
        return null;
    }
}
