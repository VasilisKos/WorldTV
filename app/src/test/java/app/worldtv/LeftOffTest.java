package app.worldtv;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class LeftOffTest {
    @Test public void unchangedPanesSkipSerializationAndWritesButFocusChangesPersist() throws Exception {
        Fakes.MemoryPrefs prefs = new Fakes.MemoryPrefs();
        int[] encoded = {0};
        Channel extra = new Channel(false, "second", "Second") {
            @Override public JSONObject toJson() throws JSONException {
                encoded[0]++;
                return super.toJson();
            }
        };
        LeftOff first = snapshot(extra, 0);
        first.save(prefs, null);
        snapshot(extra, 0).save(prefs, first);
        assertEquals(1, encoded[0]);
        assertEquals(1, prefs.writes);
        snapshot(extra, 1).save(prefs, first);
        JSONObject saved = new JSONObject(prefs.getString("leftOff", ""));
        assertEquals(1, saved.getInt("active"));
        assertEquals("second", saved.getJSONArray("panes").getJSONObject(0).getString("id"));
        assertEquals(2, prefs.writes);
    }

    private LeftOff snapshot(Channel channel, int focus) {
        return new LeftOff("news", false, true, false, true, null, null,
                Collections.singletonList(channel), focus, -1);
    }
}
