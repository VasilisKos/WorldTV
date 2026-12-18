package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Hold OK on a real channel with several streams (owner, 2026-12-16): a group holds the stream chosen, not the
 * channel, and several streams of one channel can be in the same group, each added and taken out by itself.
 */
@RunWith(AndroidJUnit4.class)
public class GroupStreamsTest {
    /** Puts back what playing real channels changed (Recent, Stats, the last channel), once the activity has closed. */
    private Runnable putBack;

    @Before
    public void keepPlays() {
        putBack = Reach.keepPlays();
    }

    @After
    public void putBackPlays() {
        putBack.run();
    }

    private static final String GROUP = "Stream test";

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void holdOkAddsTheStreamChosenAndSeveralStreamsOfOneChannel() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Channel ch = threeStreamsAndTheTestGroup(scenario);
            List<Integer> streams = ch.streams(-1);
            int first = streams.get(0), third = streams.get(2);
            try {
                // Hold OK on a channel with several streams asks which one first.
                scenario.onActivity(a -> Reach.call(a, "showGroupsOf", ch, -1, null, null));
                assertTrue("Hold OK should ask which stream first: " + title(scenario), title(scenario).startsWith("📡"));
                choose(scenario, String.valueOf(third), null);
                assertTrue("then its groups: " + title(scenario), title(scenario).startsWith("📁"));
                assertTrue(choose(scenario, null, GROUP).startsWith("☐"));
                scenario.onActivity(a -> {
                    assertEquals(Collections.singletonList(GROUP), groups(a).namesWith(ch, third));
                    assertEquals(Collections.emptyList(), groups(a).namesWith(ch, first));
                });

                // Another stream of the same channel isn't in the group yet, and goes in beside the first.
                scenario.onActivity(a -> Reach.call(a, "showGroupsOf", ch, first, null, null));
                assertTrue("another stream of it should show as not in the group",
                        choose(scenario, null, GROUP).startsWith("☐"));
                assertEquals(Arrays.asList(third, first), tiedStreams(scenario));

                // The first one added shows as in the group, with its stream; OK takes out only that one.
                scenario.onActivity(a -> Reach.call(a, "showGroupsOf", ch, third, null, null));
                String label = choose(scenario, null, GROUP);
                assertTrue("the stream added should show as in the group: " + label,
                        label.startsWith("☑") && label.contains(ch.streamNumber(third)));
                assertEquals(Collections.singletonList(first), tiedStreams(scenario));
            } finally {
                scenario.onActivity(a -> {
                    groups(a).delete(GROUP, false);
                    Reach.call(a, "hideListPicker");
                });
            }
        }
    }

    /**
     * With two streams of a channel in a group: the one playing is the row marked ▶ (found by its address, though
     * the copy playing may list the streams in another order), it is what WorldTV comes back to, and multi-view
     * counts the two as one channel.
     */
    @Test
    public void theStreamPlayingIsTheRowMarkedTheOneResumedAndOneChannelForMultiView() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Channel ch = threeStreamsAndTheTestGroup(scenario);
            int first = ch.streams(-1).get(0), third = ch.streams(-1).get(2);
            Object[] was = new Object[2];
            AtomicReference<Runnable> last = new AtomicReference<>();
            try {
                AtomicReference<String> result = new AtomicReference<>();
                scenario.onActivity(a -> {
                    groups(a).toggle(GROUP, ch, third);
                    groups(a).toggle(GROUP, ch, first);
                    List<Channel> rows = groups(a).list(GROUP, false);
                    Object pane = Reach.call(a, "active");
                    android.content.SharedPreferences state = (android.content.SharedPreferences) Reach.field(a, "statePrefs");
                    was[0] = Reach.field(pane, "channel");
                    was[1] = Reach.field(pane, "sourceIndex");
                    last.set(Reach.keep(state, "last"));
                    // The third stream plays, from a copy of the channel listing its streams the other way round.
                    Channel reversed = new Channel(false, ch.id, ch.name);
                    for (int i = ch.sources.size() - 1; i >= 0; i--) reversed.sources.add(ch.sources.get(i));
                    Reach.set(pane, "channel", reversed);
                    Reach.set(pane, "sourceIndex", reversed.sources.indexOf(ch.sources.get(third)));
                    String marks = Reach.call(a, "playingRow", rows.get(0)) + " " + Reach.call(a, "playingRow", rows.get(1));
                    // Played from its row in the group, it is saved with its stream for next time.
                    Reach.set(pane, "channel", rows.get(0));
                    Reach.set(pane, "sourceIndex", third);
                    Reach.call(a, "saveLast");
                    try {
                        Channel back = Channel.fromJsonWithStream(new org.json.JSONObject(state.getString("last", "{}")));
                        result.set(marks + " | " + back.groupStream() + " row " + Reach.call(a, "indexOf", rows, back)
                                + " | " + Reach.call(a, "channelCount", rows));
                    } catch (org.json.JSONException e) {
                        throw new AssertionError(e);
                    }
                });
                assertEquals("▶ on the third stream's row only | resumes the third stream, its row | one channel",
                        "true false | " + third + " row 0 | 1", result.get());
            } finally {
                scenario.onActivity(a -> {
                    Object pane = Reach.call(a, "active");
                    Reach.set(pane, "channel", was[0]);
                    Reach.set(pane, "sourceIndex", was[1]);
                    if (last.get() != null) last.get().run();
                    groups(a).delete(GROUP, false);
                });
            }
        }
    }

    /**
     * TV, and a real channel with three streams or more (BBC News if it has them): with the test's group made.
     */
    private static Channel threeStreamsAndTheTestGroup(ActivityScenario<MainActivity> scenario) {
        Reach.tv(scenario);
        AtomicReference<Channel> found = new AtomicReference<>();
        scenario.onActivity(a -> {
            for (Channel c : Reach.channels(a, c -> c.streams(-1).size() >= 3, Integer.MAX_VALUE)) {
                if (found.get() == null || c.name.equals("BBC News")) found.set(c);
            }
            groups(a).add(GROUP, false);
        });
        assertNotNull("no channel with three streams", found.get());
        return found.get();
    }

    private static ChannelGroups groups(MainActivity a) {
        return (ChannelGroups) Reach.field(a, "channelGroups");
    }

    private static String title(ActivityScenario<MainActivity> scenario) {
        AtomicReference<String> t = new AtomicReference<>();
        scenario.onActivity(a -> t.set(String.valueOf(((TextView) Reach.field(a, "listPickerTitle")).getText())));
        return t.get();
    }

    /** OK on the pop-up's row with this value (or this group name); returns the row's label. */
    @SuppressWarnings("unchecked")
    private static String choose(ActivityScenario<MainActivity> scenario, String value, String group) {
        AtomicReference<String> label = new AtomicReference<>();
        scenario.onActivity(a -> {
            List<String[]> items = (List<String[]>) Reach.field(a, "listPickerItems");
            ListView list = (ListView) Reach.field(a, "listPickerList");
            for (int i = 0; i < items.size(); i++) {
                String[] row = items.get(i);
                if (value != null ? !row[0].equals(value) : !row[2].equals(group)) continue;
                label.set(row[1]);
                list.performItemClick(list.getChildAt(i - list.getFirstVisiblePosition()), i, i);
                return;
            }
            throw new AssertionError("no row " + (value != null ? value : group) + " in " + title(scenario));
        });
        SystemClock.sleep(300);
        return label.get();
    }

    private static List<Integer> tiedStreams(ActivityScenario<MainActivity> scenario) {
        AtomicReference<List<Integer>> out = new AtomicReference<>();
        scenario.onActivity(a -> {
            List<Integer> l = new java.util.ArrayList<>();
            for (Channel c : groups(a).list(GROUP, false)) l.add(c.groupStream());
            out.set(l);
        });
        return out.get();
    }
}
