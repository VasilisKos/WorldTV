package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.Log;
import android.view.View;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

/**
 * Search & browse and the Change channel pop-up with real channels and stations: a search keeps to the filters
 * in use (a United States filter shows only United States channels), and the rows leave out the country and
 * category a filter already names (owner, 2026-12-16). A search offers no other countries or categories once
 * one is chosen, and what plays from the list changes channel through the filtered one.
 */
@RunWith(AndroidJUnit4.class)
public class FilteredSearchTest {
    private static final String TAG = "FilteredSearchTest";
    private static final String[] QUERIES = {"", "news", "fox", "bbc", "al jazeera", "tv", "a"};

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @SuppressWarnings("unchecked")
    @Test
    public void tvSearchesKeepToTheFiltersAndRowsLeaveOutWhatTheyName() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            String[] saved = new String[2];
            scenario.onActivity(a -> {
                saved[0] = (String) Reach.field(a, "browseCountry");
                saved[1] = (String) Reach.field(a, "browseCategory");
            });
            try {
                // No filters: rows say their country and categories.
                browse(scenario, null, null, "");
                rows(scenario, false, null, null);
                // A country: every search shows only its channels, which don't repeat it.
                for (String q : QUERIES) {
                    browse(scenario, "US", null, q);
                    rows(scenario, false, "US", null);
                }
                assertTrue("searching “news” found no United States channels", listed(scenario, "news") > 10);
                // A country and a category.
                for (String q : QUERIES) {
                    browse(scenario, "US", "news", q);
                    rows(scenario, false, "US", "news");
                }
                // A small category with a big country: the list starts from the category's channels worldwide, and
                // the country must still narrow it.
                for (String country : new String[]{"US", "UK"}) {
                    browse(scenario, country, "weather", "");
                    rows(scenario, false, country, "weather");
                }
                // A category alone: countries show again, the category doesn't.
                browse(scenario, null, "news", "");
                rows(scenario, false, null, "news");

                // Searching offers other countries and categories only while none is chosen.
                browse(scenario, null, null, "can");
                assertTrue("“can” should offer Canada without a country chosen", offered(scenario, false, Group.COUNTRY) > 0);
                browse(scenario, null, null, "sport");
                assertTrue("“sport” should offer Sports without a category chosen", offered(scenario, false, Group.CATEGORY) > 0);
                browse(scenario, "US", null, "can");
                assertEquals("with the United States chosen, “can” offered other countries", 0, offered(scenario, false, Group.COUNTRY));
                browse(scenario, "US", "news", "sport");
                assertEquals("with News chosen, “sport” offered other categories", 0, offered(scenario, false, Group.CATEGORY));

                // Something playing from the list changes channel through it as the filters change, not through
                // the list it started from; opening another list leaves it alone.
                browse(scenario, null, null, "");
                int[] us = {0};
                scenario.onActivity(a -> {
                    List<Channel> all = (List<Channel>) Reach.field(a, "shown");
                    while (!"US".equals(all.get(us[0]).country)) us[0]++;
                });
                Object[] was = Reach.playFromShown(scenario, us[0]);
                try {
                    browse(scenario, "US", null, "");
                    String[] follows = {""};
                    scenario.onActivity(a -> {
                        Object pane = Reach.call(a, "active");
                        List<Channel> list = (List<Channel>) Reach.field(pane, "playlist");
                        int at = (int) Reach.field(pane, "playIndex");
                        follows[0] = (list == Reach.field(a, "shown")) + " " + (at >= 0 && list.get(at) == Reach.field(pane, "channel"));
                        for (Group g : (List<Group>) Reach.field(a, "groups")) if (g.type == Group.RECENT) Reach.call(a, "openGroup", g);
                    });
                    assertEquals("channel up and down should go through the United States list now", "true true", follows[0]);
                    // A search that finds nothing there leaves it on the United States list, not an empty one.
                    browse(scenario, "US", null, "qqzzxq");
                    scenario.onActivity(a -> {
                        List<Channel> list = (List<Channel>) Reach.field(Reach.call(a, "active"), "playlist");
                        follows[0] = list.size() + " " + ((List<?>) Reach.field(a, "shown")).size();
                    });
                    assertTrue("a search with no results emptied the list channel up and down go through: " + follows[0],
                            follows[0].endsWith(" 0") && !follows[0].startsWith("0 "));
                    browse(scenario, "US", null, "");
                    scenario.onActivity(a -> {
                        Object pane = Reach.call(a, "active");
                        List<Channel> list = (List<Channel>) Reach.field(pane, "playlist");
                        follows[0] = String.valueOf(list != Reach.field(a, "shown") && list.size() > 100 && "US".equals(list.get(list.size() - 1).country));
                    });
                    assertEquals("opening Recent shouldn't change the list channel up and down go through", "true", follows[0]);
                } finally {
                    Reach.restorePane(scenario, was);
                }

                // The pop-up's search, with its own copy of the filters.
                for (String q : new String[]{"", "news", "bbc", "fra"}) {
                    String query = q;
                    scenario.onActivity(a -> {
                        Reach.set(a, "splitPickerRadio", false);
                        Reach.set(a, "splitPickerTab", 0);
                        Reach.set(a, "pickCountry", "UK"); // iptv-org's code for the United Kingdom
                        Reach.set(a, "pickCategory", null);
                        Reach.call(a, "setPickerQuery", query);
                        Reach.call(a, "refreshSplitPickerList");
                    });
                    rows(scenario, true, "UK", null);
                }
                assertEquals("the pop-up with the United Kingdom chosen offered other countries for “fra”", 0,
                        offered(scenario, true, Group.COUNTRY));
            } finally {
                scenario.onActivity(a -> {
                    Reach.set(a, "browseCountry", saved[0]);
                    Reach.set(a, "browseCategory", saved[1]);
                    Reach.call(a, "saveBrowse");
                    Reach.call(a, "setQuery", "");
                });
            }
        }
    }

    @SuppressWarnings("unchecked")
    @Test
    public void radioSearchesKeepToTheCountryAndGenre() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            assertTrue("the radio menu never loaded", Reach.waitFor(scenario, a -> !((List<?>) Reach.field(a, "radioCountries")).isEmpty()));
            String[] saved = new String[3];
            scenario.onActivity(a -> {
                RadioBrowse r = (RadioBrowse) Reach.field(a, "radioBrowse");
                saved[0] = r.country();
                saved[1] = r.genre();
                saved[2] = r.genreOf("US"); // each country keeps its own genre
            });
            try {
                for (String q : new String[]{"", "radio", "fm", "news"}) {
                    radio(scenario, "US", null, q);
                    rows(scenario, false, "US", null);
                    radio(scenario, "US", "news", q);
                    rows(scenario, false, "US", "news");
                }
                radio(scenario, null, null, "fra");
                assertTrue("“fra” should offer France without a country chosen", offered(scenario, false, Group.COUNTRY) > 0);
                radio(scenario, "US", null, "fra");
                assertEquals("with the United States chosen, “fra” offered other countries", 0, offered(scenario, false, Group.COUNTRY));

                // Radio results come in pages after a moment of "Loading…": what plays from the list moves on to
                // the new results once they come, never to the empty list in between.
                radio(scenario, "US", null, "");
                Object[] was = Reach.playFromShown(scenario, 0);
                try {
                    String[] now = {""};
                    scenario.onActivity(a -> {
                        RadioBrowse r = (RadioBrowse) Reach.field(a, "radioBrowse");
                        r.genre("news");
                        Reach.call(a, "runSearch", "");
                        now[0] = String.valueOf(((List<?>) Reach.field(Reach.call(a, "active"), "playlist")).size());
                    });
                    assertTrue("while loading, the list channel up and down go through was emptied", !"0".equals(now[0]));
                    radio(scenario, "US", "news", "");
                    scenario.onActivity(a -> now[0] = String.valueOf(
                            Reach.field(Reach.call(a, "active"), "playlist") == Reach.field(a, "shown")));
                    assertEquals("channel up and down should go through the new results", "true", now[0]);
                } finally {
                    Reach.restorePane(scenario, was);
                }
            } finally {
                scenario.onActivity(a -> {
                    RadioBrowse r = (RadioBrowse) Reach.field(a, "radioBrowse");
                    r.genre("US", saved[2]);
                    r.country(saved[0]);
                    r.genre(saved[1]);
                    Reach.call(a, "setQuery", "");
                });
            }
        }
    }

    /** Search & browse with these filters and this search typed. */
    private static void browse(ActivityScenario<MainActivity> scenario, String country, String category, String q) {
        scenario.onActivity(a -> {
            Reach.set(a, "browseCountry", country);
            Reach.set(a, "browseCategory", category);
            Reach.call(a, "openBrowse", false);
            Reach.call(a, "setQuery", q);
            Reach.call(a, "runSearch", q);
        });
        assertTrue("Search & browse never opened", Reach.waitFor(scenario,
                a -> ((Group) Reach.field(a, "currentGroup")).type == Group.SEARCH));
    }

    private static void radio(ActivityScenario<MainActivity> scenario, String country, String genre, String q) {
        scenario.onActivity(a -> {
            RadioBrowse r = (RadioBrowse) Reach.field(a, "radioBrowse");
            r.country(country);
            r.genre(genre);
            Reach.call(a, "openBrowse", false);
            Reach.call(a, "setQuery", q);
            Reach.call(a, "runSearch", q);
        });
        // The directory answers in pages: wait for the list to settle.
        int[] last = {-1};
        Reach.waitFor(scenario, a -> {
            int n = ((List<?>) Reach.field(a, "shown")).size();
            boolean same = n > 0 && n == last[0];
            last[0] = n;
            return same;
        }, 30_000);
    }

    /**
     * Every channel listed is from the country chosen and in the category chosen (null: any), and its row
     * names its country and categories only where no filter does.
     */
    @SuppressWarnings("unchecked")
    private static void rows(ActivityScenario<MainActivity> scenario, boolean pop, String country, String category) {
        List<String> wrong = new ArrayList<>();
        int[] checked = {0, 0, 0};
        scenario.onActivity(a -> {
            List<Channel> channels = (List<Channel>) Reach.field(a, pop ? "splitPickerChannels" : "shown");
            int folders = ((List<Group>) Reach.field(a, pop ? "splitPickerCountries" : "shownCountries")).size();
            BaseAdapter adapter = (BaseAdapter) Reach.field(a, pop ? "splitPickerAdapter" : "channelAdapter");
            ListView list = (ListView) Reach.field(a, pop ? "splitPickerList" : "channelList");
            Channel playing = (Channel) Reach.call(a, "current");
            for (int i = 0; i < channels.size(); i++) {
                Channel c = channels.get(i);
                if (playing != null && c.key().equals(playing.key())) continue; // the one playing always stays
                checked[0]++;
                if (country != null && !country.equals(c.country)) wrong.add(c.name + " is from " + c.country);
                if (category != null && !inCategory(c, category)) wrong.add(c.name + " isn't in " + category);
                if (i >= 40) continue; // the rows' text: the first ones are enough
                View row = adapter.getView(folders + i, null, list);
                String meta = String.valueOf(((TextView) Reach.field(row.getTag(), "meta")).getText());
                if (!c.countryName.isEmpty()) {
                    checked[1]++;
                    boolean shows = meta.contains(I18n.country(c.country, c.countryName));
                    if (shows != (country == null)) wrong.add(c.name + ": “" + meta + "” with country " + country);
                }
                if (!c.tags.isEmpty()) {
                    checked[2]++;
                    boolean shows = meta.contains(c.tags);
                    if (shows != (category == null)) wrong.add(c.name + ": “" + meta + "” with category " + category);
                }
            }
        });
        Log.i(TAG, (pop ? "pop-up " : "") + country + " / " + category + ": " + checked[0] + " listed, " + wrong.size() + " wrong");
        if (checked[0] == 0) return; // a search can rightly find nothing there (no United States Al Jazeera)
        assertTrue("no row had a country to check", checked[1] > 0);
        assertEquals("with " + country + " / " + category, "[]", wrong.subList(0, Math.min(10, wrong.size())).toString());
    }

    /** How many rows of this kind (other countries, categories) the search offers above the channels. */
    @SuppressWarnings("unchecked")
    private static int offered(ActivityScenario<MainActivity> scenario, boolean pop, int type) {
        int[] n = {0};
        scenario.onActivity(a -> {
            for (Group g : (List<Group>) Reach.field(a, pop ? "splitPickerCountries" : "shownCountries")) if (g.type == type) n[0]++;
        });
        return n[0];
    }

    @SuppressWarnings("unchecked")
    private static int listed(ActivityScenario<MainActivity> scenario, String q) {
        scenario.onActivity(a -> Reach.call(a, "runSearch", q));
        int[] n = {0};
        scenario.onActivity(a -> n[0] = ((List<Channel>) Reach.field(a, "shown")).size());
        return n[0];
    }

    /** A TV channel's category id, or a radio station's genre. */
    private static boolean inCategory(Channel c, String category) {
        if (c.radio) return RadioGenres.matches(c.genreMask, category);
        for (String id : c.categories) if (id.equals(category)) return true;
        return false;
    }
}
