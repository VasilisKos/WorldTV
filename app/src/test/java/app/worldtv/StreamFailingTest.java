package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** A stream that failed counts by itself only while its channel has others (the Guide shows another one then). */
public class StreamFailingTest {
    @Test
    public void oneOfSeveralStreamsFailingCountsByItself() {
        Stats st = new Stats(new Fakes.MemoryPrefs());
        Channel two = Fakes.channel("two", "Two", "https://x.example/1", "https://x.example/2");
        st.tried(two);
        st.streamFailed(two, 0, null);
        st.worked(two, 1);
        assertTrue(st.oneOfSeveralFailing(two, 0));
        assertFalse("the one that plays", st.oneOfSeveralFailing(two, 1));
    }

    @Test
    public void aStreamLeftAloneIsNoLongerCountedByItself() {
        Stats st = new Stats(new Fakes.MemoryPrefs());
        Channel two = Fakes.channel("news", "News", "https://y.example/1", "https://y.example/2");
        st.tried(two);
        st.streamFailed(two, 0, null);
        // The list's next update drops the other stream: the one that failed is all the channel has.
        Channel one = Fakes.channel("news", "News", "https://y.example/1");
        assertTrue("still noted as failing", st.streamFailing(one, 0));
        assertFalse("but with nothing else to show, the channel is shown with it", st.oneOfSeveralFailing(one, 0));
    }

    /** A channel whose stream failed ten days ago, as Stats keeps it between starts (owner, 2026-12-17). */
    private static Stats failedTenDaysAgo(Channel ch) throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        Stats st = new Stats(prefs);
        st.tried(ch);
        st.failed(ch);
        st.save();
        JSONObject o = new JSONObject(prefs.getString("stats", "{}"));
        JSONArray chs = o.getJSONArray("ch");
        long tenDaysAgo = System.currentTimeMillis() - 10 * 24 * 3600 * 1000L;
        for (int i = 0; i < chs.length(); i++) chs.getJSONObject(i).put("lf", tenDaysAgo);
        prefs.edit().putString("stats", o.toString()).apply();
        return new Stats(prefs);
    }

    @Test
    public void howLongWhatFailedIsSkippedIsTheSettings() throws Exception {
        Channel ch = Fakes.channel("one", "One", "https://z.example/1");
        Stats st = failedTenDaysAgo(ch);
        assertFalse("a week by default: tried again after ten days", st.recentlyFailed(ch));
        assertFalse(st.hasFailing());

        int before = st.hiddenChanges();
        assertTrue("a change", st.skipFailedFor(30));
        assertTrue("30 days: still skipped", st.recentlyFailed(ch));
        assertTrue(st.hasFailing());
        assertTrue("lists worked out from what failed are worked out again", st.hiddenChanges() != before);
        int set = st.hiddenChanges();
        assertFalse("the same again changes nothing", st.skipFailedFor(30));
        assertTrue(st.hiddenChanges() == set);

        st.skipFailedFor(0);
        assertTrue("forever: still skipped", st.recentlyFailed(ch));
        assertTrue(st.hasFailing());

        st.forgetFailing();
        assertFalse("restored", st.recentlyFailed(ch));
        assertFalse(st.hasFailing());
    }

    @Test
    public void oneOfSeveralStreamsIsSkippedForAsLongToo() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        Stats st = new Stats(prefs);
        Channel two = Fakes.channel("two2", "Two", "https://w.example/1", "https://w.example/2");
        st.tried(two);
        st.streamFailed(two, 0, null);
        st.save();
        JSONObject o = new JSONObject(prefs.getString("stats", "{}"));
        JSONArray streams = o.getJSONArray("ch").getJSONObject(0).getJSONArray("s");
        streams.getJSONObject(0).put("lf", System.currentTimeMillis() - 100 * 24 * 3600 * 1000L);
        prefs.edit().putString("stats", o.toString()).apply();
        Stats again = new Stats(prefs);
        again.skipFailedFor(90);
        assertFalse("100 days ago is past 90 days", again.streamFailing(two, 0));
        again.skipFailedFor(0);
        assertTrue("forever", again.streamFailing(two, 0));
    }
}
