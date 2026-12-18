package app.worldtv;

import java.util.Locale;

/** Classify each directory record on the download thread, before the list reaches the UI. */
final class RadioGenres {
    /** Radio genre buckets: key, label, then tag fragments that belong to it. */
    static final String[][] RADIO_GENRES = {
            {"news", "News", "news"},
            {"talk", "Talk", "talk", "podcast", "comedy"},
            {"sports", "Sports", "sport", "football", "soccer"},
            {"pop", "Pop", "pop"},
            {"hits", "Hits & top 40", "hits", "top 40", "top40", "chart", "contemporary"},
            {"rock", "Rock", "rock", "alternative", "indie", "grunge"},
            {"metal", "Metal", "metal"},
            {"country", "Country music", "country", "bluegrass", "americana"},
            {"oldies", "Oldies & classics", "oldies", "50s", "60s", "70s", "classic hits", "golden"},
            {"80s", "80s", "80s", "80er"},
            {"90s", "90s", "90s", "90er"},
            {"dance", "Dance & electronic", "dance", "electronic", "edm", "house", "techno", "trance", "dubstep", "electro"},
            {"hiphop", "Hip-hop & rap", "hip hop", "hiphop", "hip-hop", "rap"},
            {"rnb", "R&B & soul", "r&b", "rnb", "soul", "funk", "motown"},
            {"jazz", "Jazz", "jazz", "swing", "big band"},
            {"blues", "Blues", "blues"},
            {"classical", "Classical", "classical", "opera", "baroque", "symphon"},
            {"latin", "Latin", "latin", "salsa", "bachata", "reggaeton", "cumbia", "tejano", "mexican", "banda", "merengue"},
            {"reggae", "Reggae", "reggae", "dancehall", "ska"},
            {"christian", "Christian & gospel", "christian", "gospel", "worship", "catholic", "praise", "religio"},
            {"chill", "Chill & lounge", "chill", "lounge", "ambient", "relax", "easy listening", "smooth"},
            {"world", "World & folk", "world", "folk", "celtic", "african", "traditional"},
            {"kids", "Kids", "kids", "children"},
    };

    static int classify(String tags) {
        if (tags.isEmpty()) return 0;
        String lower = tags.toLowerCase(Locale.ROOT);
        int mask = 0;
        // No fragment contains a comma, so matches cannot cross tag boundaries.
        for (int i = 0; i < RADIO_GENRES.length; i++) {
            String[] genre = RADIO_GENRES[i];
            for (int j = 2; j < genre.length; j++) {
                if (lower.contains(genre[j])) {
                    mask |= 1 << i;
                    break;
                }
            }
        }
        return mask;
    }

    /** Each matching station counts once in every genre it belongs to. */
    static int[] count(Iterable<Channel> stations) {
        int[] counts = new int[RADIO_GENRES.length];
        for (Channel station : stations) countInto(counts, station);
        return counts;
    }

    /** Adds one station to {@code counts} without allocating a filtered list. */
    static void countInto(int[] counts, Channel station) {
        for (int mask = station.genreMask; mask != 0; mask &= mask - 1) {
            counts[Integer.numberOfTrailingZeros(mask)]++;
        }
    }

    static boolean matches(int mask, String key) {
        if (key.isEmpty()) return mask == 0;
        while (mask != 0) {
            if (RADIO_GENRES[Integer.numberOfTrailingZeros(mask)][0].equals(key)) return true;
            mask &= mask - 1;
        }
        return false;
    }
}
