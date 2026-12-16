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
            byte[] bytes = read(in);
            String original = new String(bytes, StandardCharsets.UTF_8);
            Repaired r = repairTrack(original, timeline(master, uri));
            if (r == null) return parser.parse(uri, new ByteArrayInputStream(bytes));
            String text = startInsideWindow(r);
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

    static final String START = "#EXT-X-START", TARGET = "#EXT-X-TARGETDURATION:";

    /**
     * A live media playlist with a start in the middle of its window, when the window can't hold three target
     * durations and one segment more and the playlist says nothing of where to start; otherwise the same one.
     */
    static String startInsideWindow(Repaired r) {
        String playlist = r.text;
        if (r.startGiven || r.target <= 0 || r.secondsTotal <= 0 || 4 * r.target <= r.secondsTotal) return playlist;
        int eol = playlist.indexOf('\n');
        String offset = String.format(java.util.Locale.ROOT, "%.3f", -r.secondsTotal / 2);
        return eol < 0 ? playlist : playlist.substring(0, eol + 1) + START + ":TIME-OFFSET=" + offset + "\n"
                + playlist.substring(eol + 1);
    }

    /** No playlist is this long: six hours of two-second segments take about 1 MB. */
    static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final byte[] HEADER = "#EXTM3U".getBytes(StandardCharsets.US_ASCII);
    /** Blank lines and spaces before the header, as ExoPlayer's parser skips them too; more than this and it isn't a playlist. */
    private static final int MAX_LEADING_SPACE = 1024;

    /**
     * The whole playlist. An address that sends something else (a broken catalog entry that is really an endless
     * radio or video stream) is refused after its first bytes, as ExoPlayer's own parser does, instead of being
     * read until memory runs out.
     */
    static byte[] read(InputStream in) throws IOException {
        int most = 3 + MAX_LEADING_SPACE + HEADER.length;
        java.io.PushbackInputStream src = new java.io.PushbackInputStream(in, most);
        byte[] head = app.worldtv.Util.readStart(src, 3 + HEADER.length);
        int from = head.length >= 3 && (head[0] & 255) == 0xEF && (head[1] & 255) == 0xBB && (head[2] & 255) == 0xBF ? 3 : 0;
        while (true) { // more is read only while all of it so far is blank, up to the limit
            while (from < head.length && head[from] >= 0 && Character.isWhitespace(head[from])) from++;
            if (from + HEADER.length <= head.length) break;
            byte[] more = app.worldtv.Util.readStart(src, Math.min(most, from + HEADER.length) - head.length);
            if (more.length == 0) break;
            byte[] longer = java.util.Arrays.copyOf(head, head.length + more.length);
            System.arraycopy(more, 0, longer, head.length, more.length);
            head = longer;
        }
        for (int i = 0; i < HEADER.length; i++) {
            if (from + i >= head.length || head[from + i] != HEADER[i]) {
                throw androidx.media3.common.ParserException.createForMalformedManifest(
                        "Input does not start with the #EXTM3U header.", null);
            }
        }
        src.unread(head);
        return app.worldtv.Util.readAll(src, MAX_BYTES);
    }

    static final class Repaired {
        final String text, stamp;
        /** Seconds of segments listed before the first stamp, and in the whole playlist. */
        final double secondsBefore, secondsTotal;
        /** Its target duration in seconds; 0 when it gives none. */
        final double target;
        /** Where to start playing is settled: it has ended, says so itself, or its lengths can't be read. */
        final boolean startGiven;

        Repaired(String text, String stamp, double secondsBefore, double secondsTotal, double target, boolean startGiven) {
            this.text = text;
            this.stamp = stamp;
            this.secondsBefore = secondsBefore;
            this.secondsTotal = secondsTotal;
            this.target = target;
            this.startGiven = startGiven;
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
        double total = 0, before = 0, target = 0;
        boolean startGiven = !playlist.startsWith("#EXTM3U");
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
                    startGiven = true; // ExoPlayer reports a malformed segment itself.
                }
            } else if (t.startsWith(TARGET)) {
                try {
                    target = Double.parseDouble(t.substring(TARGET.length()).trim());
                } catch (NumberFormatException ignored) {
                    startGiven = true;
                }
            } else if (t.startsWith("#EXT-X-ENDLIST") || t.startsWith(START) || t.startsWith("#EXT-X-SERVER-CONTROL")) {
                startGiven = true;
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
        if (!removedStamp && countLine < 0 && count == 0) return new Repaired(playlist, null, before, total, target, startGiven);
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
        return new Repaired(out.toString(), stamp, before, total, target, startGiven);
    }
}
