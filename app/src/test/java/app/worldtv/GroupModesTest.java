package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Owner (2026-12-17): a group is TV's or Radio's, as the mode it was made in, and holds only those. Groups saved by
 * an older version (TV channels and radio stations mixed, no mode) are all kept: nothing anybody saved is lost.
 */
public class GroupModesTest {
    private static Channel tv(String id) {
        Channel c = new Channel(false, id, "TV " + id);
        c.sources.add(new Channel.Source("https://tv.example/" + id, null, null, null, null, false));
        return c;
    }

    private static Channel station(String id) {
        Channel c = new Channel(true, id, "FM " + id);
        c.sources.add(new Channel.Source("https://fm.example/" + id, null, null, null, null, false));
        return c;
    }

    private static JSONObject olderGroup(String name, Channel... channels) throws Exception {
        JSONArray list = new JSONArray();
        for (Channel c : channels) list.put(c.toJsonWithStream());
        return new JSONObject().put("name", name).put("channels", list); // no "radio": as older versions saved them
    }

    private static List<String> ids(List<Channel> list) {
        List<String> out = new ArrayList<>();
        for (Channel c : list) out.add(c.id);
        return out;
    }

    @Test
    public void groupsSavedByAnOlderVersionAreSplitByModeAndNothingIsLost() throws Exception {
        Channel a = tv("a"), d = tv("d"), b = station("b"), c = station("c");
        Channel tied = tv("e");
        tied.sources.add(new Channel.Source("https://tv.example/e2", null, null, null, null, false));
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        prefs.edit().putString("groups", new JSONArray()
                .put(olderGroup("Mixed", a, b, tied.withStream("https://tv.example/e2")))
                .put(olderGroup("Stations", c))
                .put(olderGroup("Channels", d))
                .put(olderGroup("Empty")).toString()).commit();

        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        assertEquals(Arrays.asList("Mixed", "Channels", "Empty"), g.names(false));
        assertEquals(Arrays.asList("Mixed", "Stations"), g.names(true));
        assertEquals(Arrays.asList("a", "e"), ids(g.list("Mixed", false)));
        assertEquals(1, g.list("Mixed", false).get(1).groupStream()); // still tied to the stream that was added
        assertEquals(Collections.singletonList("b"), ids(g.list("Mixed", true)));
        assertEquals(Collections.singletonList("c"), ids(g.list("Stations", true)));
        assertEquals(Collections.singletonList("d"), ids(g.list("Channels", false)));
        assertTrue(g.list("Empty", false).isEmpty());
        for (Channel x : new Channel[]{a, b, c, d, tied}) assertTrue(x.id + " lost its 📁", g.contains(x.key()));

        // Saved in the new form once; read again, it stays as it is.
        String saved = prefs.getString("groups", "");
        for (int i = 0; i < new JSONArray(saved).length(); i++) assertTrue(new JSONArray(saved).getJSONObject(i).has("radio"));
        ChannelGroups again = new ChannelGroups(prefs, "Favorites");
        assertEquals(saved, prefs.getString("groups", ""));
        assertEquals(g.names(false), again.names(false));
        assertEquals(g.names(true), again.names(true));
    }

    @Test
    public void favoritesOfTheOldestVersionsBecomeATvGroupAndARadioGroup() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        prefs.edit().putString("favorites", new JSONArray().put(tv("a").toJson()).put(station("b").toJson()).toString()).commit();
        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        assertEquals(Collections.singletonList("a"), ids(g.list("Favorites", false)));
        assertEquals(Collections.singletonList("b"), ids(g.list("Favorites", true)));
        assertFalse(prefs.contains("favorites"));
    }

    @Test
    public void aGroupMadeInTvHoldsOnlyTvAndRadiosIsItsOwn() {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        ChannelGroups g = new ChannelGroups(prefs, "Favorites");
        Channel a = tv("a"), b = station("b");
        assertTrue(g.add("News", false));
        assertEquals(Collections.singletonList("News"), g.names(false));
        assertTrue("Radio's has none of that name", g.names(true).isEmpty());
        assertFalse("a station can't go into TV's group", g.toggle("News", b, -1));
        assertTrue(g.list("News", false).isEmpty());

        assertTrue(g.add("news", true)); // Radio can have one of the same name
        assertFalse(g.add("NEWS", true));
        assertTrue(g.toggle("News", a, -1));
        assertTrue(g.toggle("News", b, -1));
        assertEquals(Collections.singletonList("a"), ids(g.list("News", false)));
        assertEquals(Collections.singletonList("b"), ids(g.list("news", true)));
        assertEquals(Collections.singletonList("News"), g.namesWith(a, -1));
        assertEquals(Collections.singletonList("news"), g.namesWith(b, -1));
        assertEquals(Collections.singletonList("a"), ids(g.everything(false)));
        assertEquals(Collections.singletonList("b"), ids(g.everything(true)));

        assertTrue(g.rename("news", "Talk", true));
        assertEquals(Collections.singletonList("News"), g.names(false)); // TV's kept its name
        g.delete("News", false);
        assertEquals(Collections.singletonList("Talk"), g.names(true)); // Radio's is still there
        assertTrue(g.names(false).isEmpty());
    }

    @Test
    public void backupsKeepEachGroupsModeAndOlderBackupsAreSplit() throws Exception {
        Fakes.MemoryPrefs source = new Fakes.MemoryPrefs();
        ChannelGroups g = new ChannelGroups(source, "Favorites");
        g.add("News", false);
        g.add("News", true);
        g.toggle("News", tv("a"), -1);
        g.toggle("News", station("b"), -1);
        Fakes.MemoryPrefs target = new Fakes.MemoryPrefs();
        new BackupRestore(target, new Stats(target)).apply(BackupServer.exportBackup(source));
        ChannelGroups copy = new ChannelGroups(target, "Favorites");
        assertEquals(Collections.singletonList("a"), ids(copy.list("News", false)));
        assertEquals(Collections.singletonList("b"), ids(copy.list("News", true)));

        // A backup from an older version: one group with both.
        Fakes.MemoryPrefs older = new Fakes.MemoryPrefs();
        new BackupRestore(older, new Stats(older)).apply(new JSONObject().put("app", "WorldTV").put("settings", new JSONObject())
                .put("groups", new JSONArray().put(olderGroup("Both", tv("a"), station("b")))).toString());
        ChannelGroups split = new ChannelGroups(older, "Favorites");
        assertEquals(Collections.singletonList("a"), ids(split.list("Both", false)));
        assertEquals(Collections.singletonList("b"), ids(split.list("Both", true)));
    }

    @Test
    public void aBackupMayHaveOneNameInTvAndInRadioButNotTwiceInOne() throws Exception {
        ChannelGroups.validateBackup(new JSONArray("[{'name':'News','radio':false,'channels':[]},{'name':'news','radio':true,'channels':[]}]"));
        try {
            ChannelGroups.validateBackup(new JSONArray("[{'name':'News','radio':true,'channels':[]},{'name':'news','radio':true,'channels':[]}]"));
            throw new AssertionError("two Radio groups of one name passed");
        } catch (org.json.JSONException expected) {
            // rejected, as it should be
        }
    }
}
