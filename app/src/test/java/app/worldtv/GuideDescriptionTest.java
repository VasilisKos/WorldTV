package app.worldtv;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Owner (2026-12-17): Discovery's and Destination America's descriptions looked cut off. Their guide (tvguide.com's,
 * through epg.kanya.io) stops every description at 200 characters, often mid-word: WorldTV ends those on their
 * last whole word with "…", and shows no description where the guide only says "no info available". The texts
 * are real ones from that guide.
 */
public class GuideDescriptionTest {
    private static final String CUT = "Two brothers take on their roommates in a contest of shopping, restoring, repurposing and reselling "
            + "skills, and the boys go with industrial pieces, while the girls embrace Boho chic, and the winners g";
    private static final String CUT_AFTER_COMMA = "A mother and daughter from Colorado have decided to purchase a tropical vacation retreat, and they are "
            + "on the hunt for a remarkable getaway on Florida's Palm Island, a neighborhood in Miami Beach, Fla";

    @Test
    public void aDescriptionStoppedAtTheGuidesLimitEndsOnAWholeWord() {
        assertEquals(200, CUT.length());
        assertEquals("Two brothers take on their roommates in a contest of shopping, restoring, repurposing and reselling "
                + "skills, and the boys go with industrial pieces, while the girls embrace Boho chic, and the winners…", Guide.tidyDescription(CUT));
        assertEquals(200, CUT_AFTER_COMMA.length());
        assertEquals("A mother and daughter from Colorado have decided to purchase a tropical vacation retreat, and they are "
                + "on the hunt for a remarkable getaway on Florida's Palm Island, a neighborhood in Miami Beach…", Guide.tidyDescription(CUT_AFTER_COMMA));
        String oneShorter = CUT.substring(1); // 199: the guide's limit with its trailing space taken off
        assertEquals(199, oneShorter.length());
        assertEquals("wo brothers take on their roommates in a contest of shopping, restoring, repurposing and reselling "
                + "skills, and the boys go with industrial pieces, while the girls embrace Boho chic, and the winners…", Guide.tidyDescription(oneShorter));
    }

    @Test
    public void whatEndsWholeIsLeftAsItIs() {
        String sentence = CUT.substring(0, 199) + ".";
        assertEquals(sentence, Guide.tidyDescription(sentence));
        String shortOne = "Sifu Sonny Mannon comes by to teach Will techniques in the ancient art of Chinese"; // shorter than the limit
        assertEquals(shortOne, Guide.tidyDescription(shortOne));
        String longer = CUT + " and more"; // a guide without that limit
        assertEquals(longer, Guide.tidyDescription(longer));
    }

    @Test
    public void noInfoAvailableIsNoDescription() {
        assertEquals("", Guide.tidyDescription("no info available"));
        assertEquals("", Guide.tidyDescription("No info available"));
    }

    @Test
    public void theGuideAsReadEndsCutDescriptionsWhole() throws Exception {
        long start = 1797202800000L; // 2026-12-13 23:00 UTC
        String xml = "<?xml version=\"1.0\"?><tv>"
                + "<programme start=\"20261213230000 +0000\" stop=\"20261214000000 +0000\" channel=\"DestinationAmerica.us@SD\">"
                + "<title>Flea Market Flip</title><desc>" + CUT.replace("&", "&amp;") + "</desc></programme>"
                + "<programme start=\"20261214000000 +0000\" stop=\"20261214010000 +0000\" channel=\"DestinationAmerica.us@SD\">"
                + "<title>Paid Programming</title><desc>no info available</desc></programme></tv>";
        Map<String, Guide.Program[]> s = Guide.parseXmltv(new java.io.ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)),
                Collections.singleton("DestinationAmerica.us@SD"), start, start + 6 * 3_600_000L);
        Guide.Program[] p = s.get("DestinationAmerica.us@SD");
        assertEquals(2, p.length);
        assertEquals(Guide.tidyDescription(CUT), p[0].description);
        assertEquals("", p[1].description);
    }
}
