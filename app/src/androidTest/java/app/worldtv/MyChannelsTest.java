package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.media3.common.util.UnstableApi;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * My channels is A to Z (owner, 2026-12-17), and the highlight stays on its channel when another one, added from the
 * companion website, files above it. The channels here are made up (nothing plays) and removed again.
 */
@UnstableApi
@RunWith(AndroidJUnit4.class)
public class MyChannelsTest {
    @Test
    @SuppressWarnings("unchecked")
    public void theListIsAToZAndAnAdditionKeepsTheHighlight() {
        List<Channel> made = new ArrayList<>();
        for (String name : new String[]{"Test zebra", "Test Mango", "Test apple"}) {
            made.add(Customs.make(false, name, "https://example.invalid/" + made.size(), null));
        }
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            try {
                scenario.onActivity(a -> {
                    Reach.call(Reach.field(a, "customs"), "addAll", made.subList(0, 2));
                    for (Group g : (List<Group>) Reach.field(a, "groups")) if (g.type == Group.CUSTOM) Reach.call(a, "openGroup", g);
                    Reach.channelList(a).requestFocus();
                    Reach.channelList(a).setSelection(position(a, "Test Mango"));
                });
                assertTrue("My channels never opened", Reach.waitFor(scenario, a -> "Test Mango".equals(highlighted(a))));
                scenario.onActivity(a -> {
                    Reach.call(Reach.field(a, "customs"), "addAll", Collections.singletonList(made.get(2)));
                    Reach.call(a, "customsChanged", false); // as the website does
                });
                assertTrue("the new one never showed", Reach.waitFor(scenario, a -> position(a, "Test apple") >= 0));
                List<String> names = Reach.read(scenario, a -> {
                    List<String> out = new ArrayList<>();
                    for (Channel c : shown(a)) if (c.name.startsWith("Test ")) out.add(c.name);
                    return out;
                });
                assertEquals("[Test apple, Test Mango, Test zebra]", names.toString());
                assertTrue("the highlight left its channel for " + Reach.read(scenario, MyChannelsTest::highlighted),
                        Reach.waitFor(scenario, a -> "Test Mango".equals(highlighted(a)), 3_000));
            } finally {
                scenario.onActivity(a -> {
                    for (Channel c : made) Reach.call(Reach.field(a, "customs"), "remove", c);
                });
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Channel> shown(MainActivity a) {
        return (List<Channel>) Reach.field(a, "shown");
    }

    /** Its row in the list, or -1. */
    private static int position(MainActivity a, String name) {
        for (int i = 0; i < shown(a).size(); i++) {
            if (shown(a).get(i).name.equals(name)) return i + ((List<?>) Reach.field(a, "shownCountries")).size();
        }
        return -1;
    }

    private static String highlighted(MainActivity a) {
        int i = Reach.channelList(a).getSelectedItemPosition() - ((List<?>) Reach.field(a, "shownCountries")).size();
        return i >= 0 && i < shown(a).size() ? shown(a).get(i).name : "row " + i;
    }
}
