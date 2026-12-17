package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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
}
