package app.worldtv;

import androidx.media3.common.MediaMetadata;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cleans radio stream track metadata (plain ICY/ID3 titles and iHeartRadio / Revma key-value StreamTitle strings)
 * into a display title and optional album artwork URL.
 */
final class RadioTrack {
    static final RadioTrack EMPTY = new RadioTrack(null, null);

    /** Matches key="value" attributes in iHeartRadio / Revma ICY StreamTitle strings. */
    private static final Pattern ATTR = Pattern.compile("([A-Za-z][A-Za-z0-9_]*)=\"([^\"]*)\"");
    /** Leading marker for the embedded song title in Revma metadata. */
    private static final Pattern TEXT_ATTR = Pattern.compile("(?:^|\\s)text=\"");

    final String title;
    final String artwork;

    RadioTrack(String title, String artwork) {
        this.title = title;
        this.artwork = artwork;
    }

    static RadioTrack from(MediaMetadata md) {
        if (md == null) return EMPTY;
        String title = md.title != null ? md.title.toString() : null;
        if ((title == null || title.trim().isEmpty()) && md.displayTitle != null) {
            title = md.displayTitle.toString();
        }
        String artist = md.artist != null ? md.artist.toString() : null;
        String artwork = md.artworkUri != null ? md.artworkUri.toString() : null;
        return parse(title, artist, artwork);
    }

    /** Parses raw title, artist and artwork URL into a clean display title and validated HTTP(S) artwork URL. */
    static RadioTrack parse(String rawTitle, String rawArtist, String rawArtwork) {
        String title = clean(rawTitle);
        String artist = clean(rawArtist);
        String artwork = httpUrl(rawArtwork);

        if (title != null && isRevma(title)) {
            return parseRevma(title, artwork);
        }
        if (title == null) return artwork != null ? new RadioTrack(null, artwork) : EMPTY;
        return new RadioTrack(combine(artist, title), artwork);
    }

    /** Revma / iHeartRadio sends {@code Artist - text="Song" song_spot="M" MediaBaseId="..." amgArtworkURL="..."}. */
    private static boolean isRevma(String s) {
        return TEXT_ATTR.matcher(s).find()
                && (s.contains("song_spot=\"") || s.contains("MediaBaseId=\"")
                || s.contains("amgArtworkURL=\"") || s.contains("cartcutId=\"")
                || s.contains("spotInstanceId=\""));
    }

    private static RadioTrack parseRevma(String raw, String fallbackArtwork) {
        Matcher textStart = TEXT_ATTR.matcher(raw);
        String prefix = textStart.find() ? raw.substring(0, textStart.start()) : "";
        String artist = stripTrailingSeparator(prefix);

        String song = null, spot = null, art = null;
        Matcher m = ATTR.matcher(raw);
        while (m.find()) {
            String key = m.group(1), val = m.group(2);
            if ("text".equals(key)) song = clean(val);
            else if ("song_spot".equals(key)) spot = val != null ? val.trim() : "";
            else if ("amgArtworkURL".equals(key)) art = httpUrl(val);
        }
        // Non-music spots ("T" talk/station liner, "O"/"A"/"S"/"B" commercials/promos) are not songs.
        if (spot != null && !spot.isEmpty() && !"M".equalsIgnoreCase(spot)) {
            return EMPTY;
        }
        String artwork = art != null ? art : fallbackArtwork;
        String display = combine(artist, song);
        if (display == null && artwork == null) return EMPTY;
        return new RadioTrack(display, artwork);
    }

    private static String combine(String artist, String song) {
        if (artist != null && song != null) {
            return song.toLowerCase(Locale.ROOT).contains(artist.toLowerCase(Locale.ROOT))
                    ? song : artist + " — " + song;
        }
        return song != null ? song : artist;
    }

    private static String stripTrailingSeparator(String s) {
        if (s == null) return null;
        String t = s.trim();
        while (t.endsWith("-") || t.endsWith("—") || t.endsWith("–")) {
            t = t.substring(0, t.length() - 1).trim();
        }
        return clean(t);
    }

    /** Trims and drops empty or bare separator placeholders like "-" or " - ". */
    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch != '-' && ch != '—' && ch != '–' && ch != '/' && !Character.isWhitespace(ch)) return t;
        }
        return null;
    }

    private static String httpUrl(String s) {
        if (s == null) return null;
        String t = s.trim();
        int prefix = t.startsWith("https://") ? 8 : t.startsWith("http://") ? 7 : 0;
        if (prefix == 0 || t.length() <= prefix) return null;
        for (int i = prefix; i < t.length(); i++) if (Character.isWhitespace(t.charAt(i))) return null;
        return t;
    }
}
