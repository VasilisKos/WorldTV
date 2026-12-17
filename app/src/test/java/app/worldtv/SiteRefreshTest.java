package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;

/** The companion website asks again only for what changed, and choosing a stream writes only what changed. */
public class SiteRefreshTest {

    @Test
    public void onlyThePartThatChangedMovesItsRevision() {
        BackupServer.Revisions r = new BackupServer.Revisions(100);
        assertTrue("the first counts are news", r.counts(3, 2));
        assertEquals("100 100", r.status());

        r.stored("recents", 3, 2); // another channel played, already in Recent: Settings still count 3
        r.stored("groups", 3, 2); // a stream tied in a group: still 2 groups
        assertEquals("Settings show only the counts, which stayed", "100 100", r.status());

        r.stored("recents", 4, 2);
        assertEquals("one more in Recent", "101 100", r.status());
        r.stored("groups", 4, 3);
        assertEquals("one more group", "102 100", r.status());

        r.stored("custom", -1, -1);
        assertEquals("My channels only", "102 101", r.status());
        r.stored("set_lang", -1, -1);
        assertEquals("a setting", "103 101", r.status());
        r.stored("stats", -1, -1);
        assertEquals("nothing the website shows", "103 101", r.status());
        r.stored(null, -1, -1);
        assertEquals("everything was cleared", "104 102", r.status());

        r.settingsChanged(); // the sleep timer's minutes, an update found
        assertEquals(105, r.settings());
        assertEquals(102, r.channels());
    }

    @Test
    public void manyChangesBetweenTwoLooksCostTheWebsiteOneFetch() {
        BackupServer.Revisions r = new BackupServer.Revisions(10);
        r.counts(0, 0);
        // A setting changed from the options and its row redrawn; "Checking…" then "Up to date"; a channel added twice.
        r.stored("set_previewSound", -1, -1);
        r.settingsChanged();
        r.settingsChanged();
        r.stored("custom", -1, -1);
        r.stored("custom", -1, -1);
        assertEquals("one step each, however many changes came", "11 11", r.status());
        assertEquals("nothing since: the same, so no fetch", "11 11", r.status());
        r.settingsChanged();
        assertEquals("a change after the page looked is news again", "12 11", r.status());
    }

    @Test
    public void aStreamChoiceIsWrittenOnlyWhenItChanges() {
        LinkedHashMap<String, String> all = new LinkedHashMap<>();
        all.put("a", "https://one.example/a");
        all.put("b", "https://two.example/b");
        // Played again from a group, the stream noted already: nothing to write, the order stays.
        assertFalse(MainActivity.noteStreamChoice(all, "a", "https://one.example/a", false));
        assertEquals("[a, b]", all.keySet().toString());
        // Chosen again and the newest already: nothing to write either.
        assertFalse(MainActivity.noteStreamChoice(all, "b", "https://two.example/b", true));
        assertEquals("[a, b]", all.keySet().toString());
        // Chosen again, not the newest: it becomes the newest, so it is kept the longest.
        assertTrue(MainActivity.noteStreamChoice(all, "a", "https://one.example/a", true));
        assertEquals("[b, a]", all.keySet().toString());
        // Another stream, from a group too: noted.
        assertTrue(MainActivity.noteStreamChoice(all, "b", "https://three.example/b", false));
        assertEquals("https://three.example/b", all.get("b"));
        assertEquals("[a, b]", all.keySet().toString());
        // A channel not chosen before.
        assertTrue(MainActivity.noteStreamChoice(all, "c", "https://four.example/c", false));
        assertEquals("[a, b, c]", all.keySet().toString());
    }

    @Test
    public void streamChoicesKeepTheNewest200() {
        LinkedHashMap<String, String> all = new LinkedHashMap<>();
        for (int i = 0; i < 200; i++) all.put("k" + i, "https://x.example/" + i);
        assertTrue(MainActivity.noteStreamChoice(all, "new", "https://x.example/new", false));
        assertEquals(200, all.size());
        assertFalse("the oldest makes room", all.containsKey("k0"));
        assertTrue(all.containsKey("k1"));
        assertEquals("https://x.example/new", all.get("new"));
    }

    @Test
    public void theWebsitesAddressIsMadeFromTheAddressAlreadyLookedUp() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        BackupServer srv = new BackupServer(prefs, new BackupRestore(prefs, new Stats(prefs)), null, null);
        assertNull("not started: nothing to open", srv.address("192.168.1.20"));
        int port = srv.start(0);
        try {
            // The QR pop-up and This TV look this TV's address up once and pass it on: it isn't looked up again.
            assertEquals("http://192.168.1.20:" + port + "/worldtv", srv.address("192.168.1.20"));
            assertEquals("http://10.0.0.7:" + port + "/worldtv", srv.address("10.0.0.7"));
            assertNull("not on a network", srv.address(null));
        } finally {
            srv.stop();
        }
    }
}
