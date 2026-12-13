package app.worldtv;

import android.content.SharedPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Shared by Search & browse and Change station. Keep the selected genre per country. */
final class RadioBrowse {
    private final SharedPreferences state;
    private String country;

    RadioBrowse(SharedPreferences state) {
        this.state = state;
        country = state.getString("radioCountry", null);
        if ("".equals(country)) country = null;
    }

    String country() { return country; }
    private String genreKey() { return "genre." + (country == null ? "*" : country); }
    String genre() { return state.getString(genreKey(), null); }

    void country(String code) {
        country = code;
        state.edit().putString("radioCountry", code == null ? "" : code).apply();
    }

    void genre(String key) {
        if (key == null) state.edit().remove(genreKey()).apply();
        else state.edit().putString(genreKey(), key).apply();
    }

    void clear() {
        genre(null);
        country(null);
        genre(null);
    }

    /** Snapshot the controls on the UI thread before starting a directory request. */
    Query query(String search, String language) {
        return new Query(country, genre(), search, language);
    }

    static final class Query {
        final String country, genre, search, language;
        private final String normalized;

        Query(String country, String genre, String search, String language) {
            this.country = country;
            this.genre = genre;
            this.search = search;
            this.language = language;
            normalized = Channel.norm(search);
        }

        List<Channel> filter(List<Channel> stations) {
            boolean byName = country != null && !normalized.isEmpty();
            if (!byName && genre == null) return stations;
            List<Channel> out = new ArrayList<>();
            for (Channel station : stations) {
                if (byName && !station.searchName().contains(normalized)) continue;
                if (genre != null && !RadioGenres.matches(station.genreMask, genre)) continue;
                out.add(station);
            }
            return out;
        }

        void load(RadioRepository radio, RadioRepository.PageListener listener) throws IOException {
            RadioRepository.PageListener page = added -> listener.onPage(filter(added));
            if (country != null) radio.byCountry(country, page);
            else if (!search.isEmpty()) radio.search(search, page);
            else page.onPage(language.equals("any") ? radio.popular() : radio.byLanguage(language));
        }
    }
}
