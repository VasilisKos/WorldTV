package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * Verifies {@link RadioTrack} parsing for iHeartRadio / Revma ICY metadata (e.g. 102.7 KIIS-FM / 102.7 KISS FM),
 * station liners / commercials, plain ICY/ID3 titles, and album artwork URL validation.
 */
public class RadioTrackTest {

    @Test
    public void parsesIHeartRadioSongTitleAndArtwork() {
        String raw = "Tate Mcrae - text=\"Housewife\" song_spot=\"M\" MediaBaseId=\"3269359\" "
                + "itunesTrackId=\"0\" amgTrackId=\"-1\" amgArtistId=\"0\" TAID=\"0\" TPID=\"440475016\" "
                + "cartcutId=\"0448801001\" amgArtworkURL=\"https://i.iheart.com/v3/catalog/track/440475016"
                + "?ops=fit(200,200),format(%22jpeg%22)\" length=\"00:03:28\" unsID=\"-1\" spotInstanceId=\"-1\"";
        RadioTrack t = RadioTrack.parse(raw, null, null);
        assertEquals("Tate Mcrae — Housewife", t.title);
        assertEquals("https://i.iheart.com/v3/catalog/track/440475016?ops=fit(200,200),format(%22jpeg%22)", t.artwork);
    }

    @Test
    public void parsesMultiArtistRevmaSongAndIgnoresStaleArtistField() {
        String raw = "Jay-Z / Rihanna / Kanye West - text=\"Run This Town\" song_spot=\"M\" "
                + "spotInstanceId=\"-1\" length=\"00:04:32\" MediaBaseId=\"1673583\" "
                + "amgArtworkURL=\"https://i.iheart.com/v3/catalog/track/29401746?ops=fit(200,200),format(%22jpeg%22)\"";
        RadioTrack t = RadioTrack.parse(raw, "Old Artist", null);
        assertEquals("Jay-Z / Rihanna / Kanye West — Run This Town", t.title);
        assertEquals("https://i.iheart.com/v3/catalog/track/29401746?ops=fit(200,200),format(%22jpeg%22)", t.artwork);
    }

    /**
     * Owner (2026-12-17): KIIS FM showed this whole string instead of the song. It is what the station sent for Billie
     * Eilish's Wildflower, word for word: the song's name and artist as title="…",artist="…", and the rest packed into
     * url="…", marked "F" rather than "M" but naming a recording in iHeartRadio's catalog (TPID).
     */
    @Test
    public void parsesTheCommaSeparatedFormAndASongMarkedF() {
        String raw = "title=\"Wildflower\",artist=\"BILLIE EILISH\",url=\"song_spot=\"F\" MediaBaseId=\"0\" "
                + "itunesTrackId=\"0\" amgTrackId=\"-1\" amgArtistId=\"0\" TAID=\"0\" TPID=\"270077609\" cartcutId=\"0\" "
                + "amgArtworkURL=\"https://i.iheart.com/v3/catalog/track/270077609?ops=fit(200,200),format(%22jpeg%22)\" "
                + "length=\"00:04:17\" unsID=\"-1\" spotInstanceId=\"6baa7bed-201f-414d-af73-485867f495eb\"\"";
        RadioTrack t = RadioTrack.parse(raw, null, null);
        assertEquals("BILLIE EILISH — Wildflower", t.title);
        assertEquals("https://i.iheart.com/v3/catalog/track/270077609?ops=fit(200,200),format(%22jpeg%22)", t.artwork);
    }

    /**
     * Owner (2026-12-17): the art for Bruno Mars's Risk It All on KIIS FM was hard to see: iHeartRadio named its
     * stand-in, a pale grey heart on white, as the art. That is no art: the station's logo shows instead. The string
     * is what the station sent, word for word.
     */
    @Test
    public void iHeartsStandInArtIsNoArt() {
        String raw = "Bruno Mars - text=\"Risk It All\" song_spot=\"M\" MediaBaseId=\"3206087\" itunesTrackId=\"0\" "
                + "amgTrackId=\"-1\" amgArtistId=\"0\" TAID=\"0\" TPID=\"383258012\" cartcutId=\"0445994001\" "
                + "amgArtworkURL=\"http://img.iheart.com/sca/imscale?w=195&img=http%3A//assets.iheart.com/default/Default-PlayerAlbumArt.png\" "
                + "length=\"00:03:18\" unsID=\"-1\" spotInstanceId=\"-1\"";
        RadioTrack t = RadioTrack.parse(raw, null, null);
        assertEquals("Bruno Mars — Risk It All", t.title);
        assertNull("the stand-in heart was kept as the song's art", t.artwork);
    }

    /** The same form for a spot that names no recording (every catalog number 0 or -1) is not a song. */
    @Test
    public void suppressesACommaSeparatedSpotWithoutARecording() {
        String raw = "title=\"KIIS FM\",artist=\"LA's #1 Hit Music Station\",url=\"song_spot=\"F\" MediaBaseId=\"0\" "
                + "itunesTrackId=\"0\" amgTrackId=\"-1\" TPID=\"0\" amgArtworkURL=\"\" length=\"00:00:30\" spotInstanceId=\"-1\"\"";
        RadioTrack t = RadioTrack.parse(raw, null, null);
        assertNull(t.title);
        assertNull(t.artwork);
    }

    @Test
    public void suppressesRevmaTalkLinersAndAds() {
        String liner = "LA's #1 Hit Music Station - text=\"102.7 KIIS FM\" song_spot=\"T\" MediaBaseId=\"0\" "
                + "amgArtworkURL=\"\" length=\"00:00:00\" spotInstanceId=\"-1\"";
        RadioTrack t = RadioTrack.parse(liner, null, null);
        assertNull("station liner should not appear as a song", t.title);
        assertNull("station liner should not keep album art", t.artwork);

        String ad = " - text=\"24-7 News - Sports\" song_spot=\"O\" MediaBaseId=\"0\"";
        RadioTrack o = RadioTrack.parse(ad, null, null);
        assertNull(o.title);
        assertNull(o.artwork);
    }

    @Test
    public void parsesPlainIcyAndSeparateArtistAndRejectsJunkOrNonHttpArt() {
        // Plain ICY "Artist - Song"
        RadioTrack plain = RadioTrack.parse("Daft Punk - Get Lucky", null, "https://cdn.example/art.jpg");
        assertEquals("Daft Punk - Get Lucky", plain.title);
        assertEquals("https://cdn.example/art.jpg", plain.artwork);

        // Separate ID3 artist + title
        RadioTrack id3 = RadioTrack.parse("Midnight Sun", "Zara Larsson", null);
        assertEquals("Zara Larsson — Midnight Sun", id3.title);
        assertNull(id3.artwork);

        // Artist already inside title -> not duplicated
        RadioTrack dup = RadioTrack.parse("Zara Larsson - Midnight Sun", "Zara Larsson", null);
        assertEquals("Zara Larsson - Midnight Sun", dup.title);

        // Bare separator placeholders dropped; non-HTTP or bare-scheme artwork rejected
        RadioTrack junk = RadioTrack.parse(" - ", null, "file:///etc/passwd");
        assertNull(junk.title);
        assertNull(junk.artwork);

        RadioTrack bareScheme = RadioTrack.parse("Song", null, "https://");
        assertEquals("Song", bareScheme.title);
        assertNull("bare scheme without host should be rejected", bareScheme.artwork);

        RadioTrack withSpaces = RadioTrack.parse("Song", null, "https://cdn.example/a b.jpg");
        assertNull("artwork URL with whitespace should be rejected", withSpaces.artwork);

        // Revma music spot with empty amgArtworkURL falls back to MediaMetadata artworkUri
        RadioTrack revmaFallback = RadioTrack.parse("Artist - text=\"Track\" song_spot=\"M\" amgArtworkURL=\"\"",
                null, "https://cdn.example/cover.jpg");
        assertEquals("Artist — Track", revmaFallback.title);
        assertEquals("https://cdn.example/cover.jpg", revmaFallback.artwork);

        // MediaMetadata wrapper falls back to displayTitle when title is absent
        androidx.media3.common.MediaMetadata meta = new androidx.media3.common.MediaMetadata.Builder()
                .setDisplayTitle("Fallback Title")
                .setArtist("Some Artist")
                .build();
        RadioTrack fromMeta = RadioTrack.from(meta);
        assertEquals("Some Artist — Fallback Title", fromMeta.title);
    }
}
