package app.worldtv;

import android.net.Uri;

import androidx.media3.common.C;
import androidx.media3.common.util.Util;
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory;
import androidx.media3.exoplayer.upstream.ParsingLoadable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.TreeMap;

/**
 * Repairs common faults in live HLS playlists before ExoPlayer reads them. The first two make a stream stutter
 * or jump whenever one program hands over to the next (an EXT-X-DISCONTINUITY):
 * <ul>
 * <li>Wall-clock stamps (#EXT-X-PROGRAM-DATE-TIME) that drift from the segment lengths. ExoPlayer places each
 * refreshed playlist by its stamp, so a new program lands seconds off. They are removed, and ExoPlayer
 * lines refreshes up by segment number, as other players do. The stamp is still read, to notice feeds
 * that stopped updating long ago.</li>
 * <li>A discontinuity count (#EXT-X-DISCONTINUITY-SEQUENCE) that changes for the same segment from one
 * refresh to the next. ExoPlayer keeps one time mapping per count, so a wrong count puts a new program
 * on an old program's mapping, minutes away. The count is kept consistent here, by segment number, which
 * all quality levels of a stream share.</li>
 * </ul>
 * A third: a live window too short for the usual distance from its newest end (three target durations).
 * ExoPlayer then plays from the window's oldest segment, which leaves the window before the next refill of a
 * small multi-view buffer (BehindLiveWindowException). Such playlists get a start in the middle of the window.
 * One instance serves one stream (all of its playlists).
 */
@androidx.media3.common.util.UnstableApi
final class PlaylistRepair implements HlsPlaylistParserFactory {
    static final String STAMP = "#EXT-X-PROGRAM-DATE-TIME";
    static final String DISC_SEQ = "#EXT-X-DISCONTINUITY-SEQUENCE";
    static final String DISC = "#EXT-X-DISCONTINUITY";
    static final String MEDIA_SEQ = "#EXT-X-MEDIA-SEQUENCE";
    /** Segment numbers kept, a few windows' worth; older ones can no longer appear. */
    static final int KEEP = 300;

    private final HlsPlaylistParserFactory base = new DefaultHlsPlaylistParserFactory();
    /** Where the stream's own clock puts the end of its newest segment (Unix ms), or C.TIME_UNSET. */
    volatile long newestEndMs = C.TIME_UNSET;
    /** Discontinuity count of each segment number seen so far. */
    private final java.util.Map<String, TreeMap<Long, Long>> counts = new java.util.HashMap<>();

    /** Video variants share segment numbers. Separate audio and subtitle playlists
     * can use different numbers for the same time, especially across ad breaks. */
    private static String timeline(HlsMultivariantPlaylist master, Uri uri) {
        if (master != null) {
            for (HlsMultivariantPlaylist.Rendition r : master.audios) if (uri.equals(r.url)) return uri.toString();
            for (HlsMultivariantPlaylist.Rendition r : master.subtitles) if (uri.equals(r.url)) return uri.toString();
        }
        return "";
    }

    synchronized Repaired repairTrack(String playlist, String track) {
        return repair(playlist, counts.computeIfAbsent(track, ignored -> new TreeMap<>()));
    }

    @Override
    public ParsingLoadable.Parser<HlsPlaylist> createPlaylistParser() {
        return wrap(base.createPlaylistParser(), null);
    }

    @Override
    public ParsingLoadable.Parser<HlsPlaylist> createPlaylistParser(
            HlsMultivariantPlaylist multivariantPlaylist, HlsMediaPlaylist previousMediaPlaylist) {
        return wrap(base.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist), multivariantPlaylist);
    }

    private ParsingLoadable.Parser<HlsPlaylist> wrap(ParsingLoadable.Parser<HlsPlaylist> parser, HlsMultivariantPlaylist master) {
        return (Uri uri, InputStream in) -> {
            byte[] bytes = readAll(in);
            String original = new String(bytes, StandardCharsets.UTF_8);
            Repaired r = repairTrack(original, timeline(master, uri));
            if (r == null) return parser.parse(uri, new ByteArrayInputStream(bytes));
            String text = startInsideWindow(r.text);
            if (text == original) return parser.parse(uri, new ByteArrayInputStream(bytes));
            if (r.stamp != null) {
                try {
                    newestEndMs = Util.parseXsDateTime(r.stamp) + Math.round((r.secondsTotal - r.secondsBefore) * 1000);
                } catch (Exception ignored) {
                    // An unreadable stamp only means the feed's age is unknown.
                }
            }
            return parser.parse(uri, new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        };
    }

    static final String START = "#EXT-X-START";

    /**
     * A live media playlist with a start in the middle of its window, when the window can't hold three target
     * durations and one segment more and the playlist says nothing of where to start; otherwise the same one.
     */
    static String startInsideWindow(String playlist) {
        if (!playlist.startsWith("#EXTM3U") || playlist.contains("#EXT-X-ENDLIST") || playlist.contains(START)
                || playlist.contains("#EXT-X-SERVER-CONTROL")) return playlist;
        double target = 0, window = 0;
        for (String line : playlist.split("\n")) {
            String t = line.trim();
            try {
                if (t.startsWith("#EXT-X-TARGETDURATION:")) target = Double.parseDouble(t.substring(22).trim());
                else if (t.startsWith("#EXTINF:")) {
                    int comma = t.indexOf(',');
                    window += Double.parseDouble(t.substring(8, comma < 0 ? t.length() : comma).trim());
                }
            } catch (NumberFormatException e) {
                return playlist;
            }
        }
        if (target <= 0 || window <= 0 || 4 * target <= window) return playlist;
        int eol = playlist.indexOf('\n');
        String offset = String.format(java.util.Locale.ROOT, "%.3f", -window / 2);
        return eol < 0 ? playlist : playlist.substring(0, eol + 1) + START + ":TIME-OFFSET=" + offset + "\n"
                + playlist.substring(eol + 1);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    static final class Repaired {
        final String text, stamp;
        /** Seconds of segments listed before the first stamp, and in the whole playlist. */
        final double secondsBefore, secondsTotal;

        Repaired(String text, String stamp, double secondsBefore, double secondsTotal) {
            this.text = text;
            this.stamp = stamp;
            this.secondsBefore = secondsBefore;
            this.secondsTotal = secondsTotal;
        }
    }

    private static long number(String line, String tag, long fallback) {
        try {
            return Long.parseLong(line.substring(tag.length() + 1).trim());
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /**
     * The playlist without stamps and with a consistent discontinuity count, or null when it is not a media
     * playlist (a multivariant playlist, for one).
     *
     * @param counts discontinuity counts by segment number from earlier refreshes; updated
     */
    static Repaired repair(String playlist, TreeMap<Long, Long> counts) {
        if (!playlist.contains("#EXTINF")) return null;
        String[] lines = playlist.split("\n", -1);
        long mediaSeq = 0, serverCount = 0;
        int countLine = -1, tags = 0;
        boolean removedStamp = false;
        String stamp = null;
        double total = 0, before = 0;
        // Segment i (in order) has number mediaSeq + i and comes after tagsBefore[i] discontinuities.
        ArrayList<Integer> tagsBefore = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(STAMP)) {
                if (stamp == null && t.length() > STAMP.length() + 1) {
                    stamp = t.substring(STAMP.length() + 1).trim();
                    before = total;
                }
                removedStamp = true;
                lines[i] = null;
            } else if (t.startsWith(DISC_SEQ)) {
                serverCount = number(t, DISC_SEQ, 0);
                countLine = i;
            } else if (t.startsWith(MEDIA_SEQ)) {
                mediaSeq = number(t, MEDIA_SEQ, 0);
            } else if (t.equals(DISC)) {
                tags++;
            } else if (t.startsWith("#EXTINF:")) {
                int comma = t.indexOf(',');
                try {
                    total += Double.parseDouble(t.substring(8, comma < 0 ? t.length() : comma).trim());
                } catch (NumberFormatException ignored) {
                    // ExoPlayer reports a malformed segment itself.
                }
            } else if (!t.isEmpty() && !t.startsWith("#")) {
                tagsBefore.add(tags);
            }
        }
        // A stream that restarted its numbering: what was remembered no longer applies.
        if (!counts.isEmpty() && mediaSeq + tagsBefore.size() < counts.lastKey() - KEEP) counts.clear();
        long count = serverCount;
        for (int i = 0; i < tagsBefore.size(); i++) {
            Long known = counts.get(mediaSeq + i);
            if (known != null) {
                count = known - tagsBefore.get(i);
                break;
            }
        }
        // Only the last KEEP + 1 entries survive pruning, even on a long DVR playlist.
        for (int i = Math.max(0, tagsBefore.size() - KEEP - 1); i < tagsBefore.size(); i++)
            counts.put(mediaSeq + i, count + tagsBefore.get(i));
        while (!counts.isEmpty() && counts.firstKey() < counts.lastKey() - KEEP) counts.pollFirstEntry();

        // Return the original object so the parser can reuse its UTF-8 bytes.
        if (!removedStamp && countLine < 0 && count == 0) return new Repaired(playlist, null, before, total);
        StringBuilder out = new StringBuilder(playlist.length() + 40);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i] == null) continue;
            if (i == countLine) {
                out.append(DISC_SEQ).append(':').append(count);
                if (lines[i].endsWith("\r")) out.append('\r');
            } else {
                out.append(lines[i]);
            }
            if (i < lines.length - 1) out.append('\n');
            if (i == 0 && countLine < 0 && count != 0) out.append(DISC_SEQ).append(':').append(count).append('\n');
        }
        return new Repaired(out.toString(), stamp, before, total);
    }
}
