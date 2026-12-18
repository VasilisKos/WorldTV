package app.worldtv;

import org.json.JSONException;
import org.junit.Test;

import static org.junit.Assert.*;

public class GroupBackupTest {
    @Test public void damagedGroupsDoNotReplaceExistingSetup() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        new ChannelGroups(prefs, "Favorites").add("Original", false);
        prefs.edit().putString("set_example", "keep").apply();
        BackupRestore restore = new BackupRestore(prefs, new Stats(prefs));
        for (String groups : new String[]{
                "[{}]", "[{'name':'News'}]", "[{'name':'  ','channels':[]}]",
                "[{'name':'News','channels':[]},{'name':' news ','channels':[]}]",
                "[{'name':'News','channels':[null]}]",
                "[{'name':'News','channels':[{'id':'a','name':'A','sources':[{}]}]}]"}) {
            String backup = "{'app':'WorldTV','settings':{},'groups':" + groups + "}";
            assertThrows(groups, JSONException.class, () -> restore.apply(backup));
            assertEquals("keep", prefs.getString("set_example", ""));
            assertEquals(java.util.Collections.singletonList("Original"),
                    new ChannelGroups(prefs, "Favorites").names(false));
        }
    }

    @Test public void emptyGroupsAndPlayableChannelsRoundTrip() throws Exception {
        Fakes.MemoryPrefs source = new Fakes.MemoryPrefs();
        ChannelGroups groups = new ChannelGroups(source, "Favorites");
        groups.add("Empty", false);
        groups.add("News", false);
        Channel c = new Channel(false, "a", "Demo");
        c.sources.add(new Channel.Source("https://example.org/live", null, null, null, null, false));
        groups.toggle("News", c, -1);
        Fakes.MemoryPrefs target = new Fakes.MemoryPrefs();
        new BackupRestore(target, new Stats(target)).apply(BackupServer.exportBackup(source));
        ChannelGroups loaded = new ChannelGroups(target, "Favorites");
        assertTrue(loaded.names(false).contains("Empty"));
        assertEquals("Demo", loaded.list("News", false).get(0).name);
    }
}
