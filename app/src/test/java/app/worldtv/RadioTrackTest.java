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
