package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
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
 * Owner (2026-12-17): on the Groups page, Open in multi-view and Edit show only their icons, like the filters, until
 * one is highlighted: then it shows its name. The group's own pill keeps its name.
 */
@RunWith(AndroidJUnit4.class)
public class GroupPillsTest {
    private static final String GROUP = "Pill test";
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
    public void multiViewAndEditShowOnlyTheirIconsUntilHighlighted() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> {
                ChannelGroups groups = (ChannelGroups) Reach.field(a, "channelGroups");
                groups.add(GROUP, false);
                for (Channel c : Reach.singleStreamChannels(a, 2)) groups.toggle(GROUP, c, -1); // two: multi-view can open
                for (Object g : (java.util.List<?>) Reach.field(a, "groups")) if (((Group) g).type == Group.GROUPS) Reach.call(a, "openGroup", g);
                Reach.call(a, "chooseGroup", GROUP, false);
            });
            scenario.onActivity(a -> {
                LinearLayout row = (LinearLayout) Reach.call(a, "filterRow", false);
                TextView group = chip(row, "group"), multi = chip(row, "multi"), edit = chip(row, "edit");
                assertTrue("the group's pill lost its name: " + group.getText(), group.getText().toString().contains(GROUP));
                for (TextView pill : new TextView[]{multi, edit}) {
                    String name = pill.getContentDescription().toString();
                    assertEquals("not only its icon: " + name, name.substring(0, name.indexOf(' ')), pill.getText().toString());
                }
                assertTrue("Edit can't take the highlight", edit.requestFocus());
            });
            assertTrue("the highlighted pill shows no name", Reach.waitFor(scenario, a ->
                    chip((LinearLayout) Reach.call(a, "filterRow", false), "edit").getText().toString().contains(I18n.t("Edit"))));
            scenario.onActivity(a -> {
                LinearLayout row = (LinearLayout) Reach.call(a, "filterRow", false);
                TextView multi = chip(row, "multi"), edit = chip(row, "edit");
                assertFalse("Open in multi-view shows its name unhighlighted", multi.getText().toString().contains(I18n.t("Open in multi-view")));
                assertTrue(multi.requestFocus());
                assertTrue("highlighted, Open in multi-view shows no name", multi.getText().toString().contains(I18n.t("Open in multi-view")));
                assertFalse("Edit kept its name after the highlight left", edit.getText().toString().contains(I18n.t("Edit")));
            });
        }
    }

    private static TextView chip(LinearLayout row, String tag) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (tag.equals(v.getTag())) return (TextView) v;
        }
        assertNotNull("no " + tag + " pill", null);
        return null;
    }
}
