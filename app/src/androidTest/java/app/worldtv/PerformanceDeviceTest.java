package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.database.DataSetObserver;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * On-device verification of the UI and data performance optimizations: targeted channel row refreshes on playback
 * and group changes, zero-allocation TV filter counts matching filtered lists, incremental Guide updates on file
 * arrival without full rebuilds, and unchanged pending logo requests staying attached.
 */
@RunWith(AndroidJUnit4.class)
public class PerformanceDeviceTest {
    private final List<Runnable> putBack = new ArrayList<>();

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @After
    public void restore() {
        for (int i = putBack.size() - 1; i >= 0; i--) putBack.get(i).run();
        putBack.clear();
    }

    /** Switching playback or toggling a group updates only affected visible rows without notifying the whole adapter. */
    @Test
    public void playbackAndGroupChangesRefreshOnlyAffectedRowsWithoutRebuildingList() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "recents"));
            putBack.add(Reach.keep(prefs, "groups"));
            putBack.add(Reach.keep(prefs, "last"));

            AtomicInteger adapterNotifies = new AtomicInteger();
            AtomicInteger unaffectedWrites = new AtomicInteger();
            AtomicReference<String> row0Name = new AtomicReference<>(), row1Name = new AtomicReference<>();
            AtomicReference<String> starBefore = new AtomicReference<>(), starAfterAdd = new AtomicReference<>(), starAfterRemove = new AtomicReference<>();
            int[] checked = new int[3];

            scenario.onActivity(a -> {
                ListView list = (ListView) Reach.field(a, "channelList");
                BaseAdapter adapter = (BaseAdapter) Reach.field(a, "channelAdapter");
                @SuppressWarnings("unchecked")
                List<Channel> shown = (List<Channel>) Reach.field(a, "shown");
                assertTrue("need at least 4 visible channels", list.getChildCount() >= 4 && shown.size() >= 4);

                // Ensure row 0 starts outside all groups so 📁 transition is proven end-to-end
                ChannelGroups groups = (ChannelGroups) Reach.field(a, "channelGroups");
                groups.clear();
                Reach.call(a, "groupsChanged");

                // Play row 0 first so row 2 is unaffected across the 0 -> 1 switch.
                Reach.call(a, "play", shown, 0, false);
                DataSetObserver obs = new DataSetObserver() {
                    @Override public void onChanged() { adapterNotifies.incrementAndGet(); }
                };
                adapter.registerDataSetObserver(obs);
                TextView row2Name = (TextView) Reach.field(list.getChildAt(2).getTag(), "name");
                TextView row2Star = (TextView) Reach.field(list.getChildAt(2).getTag(), "star");
                TextWatcher watch = new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
                    @Override public void onTextChanged(CharSequence s, int st, int b, int c) { unaffectedWrites.incrementAndGet(); }
                    @Override public void afterTextChanged(Editable s) { }
                };
                row2Name.addTextChangedListener(watch);
                row2Star.addTextChangedListener(watch);
                try {
                    // 1. Switch playback from row 0 to row 1
                    Reach.call(a, "play", shown, 1, false);
                    checked[0] = list.getCheckedItemPosition();
                    row0Name.set(((TextView) Reach.field(list.getChildAt(0).getTag(), "name")).getText().toString());
                    row1Name.set(((TextView) Reach.field(list.getChildAt(1).getTag(), "name")).getText().toString());

                    // 2. Add & remove row 0 from a group (not row 2)
                    String groupName = "PerfTestGroup";
                    groups.add(groupName, false);
                    starBefore.set(((TextView) Reach.field(list.getChildAt(0).getTag(), "star")).getText().toString());
                    Reach.call(a, "addToGroup", groupName, shown.get(0), -1);
                    starAfterAdd.set(((TextView) Reach.field(list.getChildAt(0).getTag(), "star")).getText().toString());
                    groups.toggle(groupName, shown.get(0), -1);
                    Reach.call(a, "groupsChanged", shown.get(0).key());
                    starAfterRemove.set(((TextView) Reach.field(list.getChildAt(0).getTag(), "star")).getText().toString());

                    // 3. Play a channel NOT in shown -> checked position must clear (no stale activated row)
                    Channel outside = new Channel(false, "outside.perf", "Outside");
                    outside.sources.add(new Channel.Source("https://127.0.0.1:1/outside.m3u8", null, null, null, null, false));
                    Reach.call(a, "play", Collections.singletonList(outside), 0, false);
                    checked[1] = list.getCheckedItemPosition();
                    checked[2] = ((List<?>) Reach.field(a, "shownCountries")).size();

                    groups.delete(groupName, false);
                } finally {
                    adapter.unregisterDataSetObserver(obs);
                    row2Name.removeTextChangedListener(watch);
                    row2Star.removeTextChangedListener(watch);
                }
            });

            assertEquals("adapter notifyDataSetChanged should not fire on playback or group mark updates", 0, adapterNotifies.get());
            assertEquals("unaffected row 2 should not have its text rewritten", 0, unaffectedWrites.get());
            assertFalse("row 0 lost ▶", row0Name.get().startsWith("▶"));
            assertTrue("row 1 gained ▶", row1Name.get().startsWith("▶"));
            assertEquals("row 1 checked", checked[2] + 1, checked[0]);
            assertEquals("checked item cleared when playing outside list", ListView.INVALID_POSITION, checked[1]);
            assertEquals("row 0 started without 📁", "", starBefore.get());
            assertEquals("row 0 gained 📁", "📁", starAfterAdd.get());
            assertEquals("row 0 lost 📁 after removal", "", starAfterRemove.get());
        }
    }

    /** Zero-allocation TV filter counting agrees with independent catalog scan across countries and categories. */
    @Test
    public void countTvFilteredMatchesIndependentCatalogCountAcrossFilters() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "set_broadcastLang"));
            putBack.add(Reach.keep(prefs, "set_hideGeo"));
            putBack.add(Reach.keep(prefs, "set_hideFailed"));
            scenario.onActivity(a -> {
                prefs.edit().putString("set_broadcastLang", "any")
                        .putString("set_hideGeo", "off")
                        .putString("set_hideFailed", "off").commit();
                TvRepository repo = (TvRepository) Reach.field(a, "tv");
                TvRepository.Data d = repo.data();
                assertTrue("catalog loaded", d != null && !d.countries.isEmpty() && !d.categories.isEmpty());
                int checked = 0;
                for (int i = 0; i < Math.min(8, d.countries.size()); i++) {
                    String country = d.countries.get(i).id;
                    int expected = 0;
                    for (Channel c : d.all) if (country.equals(c.country)) expected++;
                    int fast = (int) Reach.call(a, "countTvFiltered", d, country, null, "", "any", null);
                    assertEquals("country " + country, expected, fast);
                    checked++;
                }
                for (int i = 0; i < Math.min(8, d.categories.size()); i++) {
                    String cat = d.categories.get(i).id;
                    int expected = 0;
                    for (Channel c : d.all) {
                        for (String cid : c.categories) {
                            if (cat.equals(cid)) { expected++; break; }
                        }
                    }
                    int fast = (int) Reach.call(a, "countTvFiltered", d, null, cat, "", "any", null);
                    assertEquals("category " + cat, expected, fast);
                    checked++;
                }
                // "Other" (empty category id: channels with no non-empty category)
                int expectedOther = 0;
                for (Channel c : d.all) {
                    boolean any = false;
                    for (String cid : c.categories) if (cid != null && !cid.isEmpty()) { any = true; break; }
                    if (!any) expectedOther++;
                }
                int fastOther = (int) Reach.call(a, "countTvFiltered", d, null, "", "", "any", null);
                assertEquals("Other category", expectedOther, fastOther);
                assertTrue(checked >= 10);
            });
        }
    }

    /** Program arrival processes only the arrived file incrementally instead of running full fillGuide() again. */
    @Test
    public void guideProgramArrivalUpdatesIncrementallyWithoutFullRebuild() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.openGuide(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "recents"));
            putBack.add(Reach.keep(prefs, "last"));
            putBack.add(Reach.keep(prefs, "stats"));
            int[] fills = new int[2];
            int[] guideNotifyOnZap = new int[1];
            AtomicReference<String> zapRow0 = new AtomicReference<>(), zapRow1 = new AtomicReference<>();
            AtomicReference<String> tunedName = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    Guide guide = (Guide) Reach.field(a, "guide");
                    List<Channel> rows = Reach.guideChannels(a);
                    assertTrue("guide has channels", rows.size() >= 2);
                    // Simulate an arriving guide file via arrivedFiles + onGuideDataArrived()
                    @SuppressWarnings("unchecked")
                    java.util.Collection<String> arrived = (java.util.Collection<String>) Reach.field(guide, "arrivedFiles");
                    List<String> files = guide.filesFor(((TvRepository) Reach.field(a, "tv")).data().all);
                    assertFalse(files.isEmpty());
                    fills[0] = (int) Reach.field(a, "guideFillCount");
                    arrived.add(files.get(0));
                    Reach.call(a, "onGuideDataArrived");
                    fills[1] = (int) Reach.field(a, "guideFillCount");

                    // Also verify zapping in Guide refreshes ▶ in place without notifyDataSetChanged on guideAdapter
                    ListView guideList = (ListView) Reach.field(a, "guideList");
                    guideList.setSelection(0);
                    BaseAdapter guideAdapter = (BaseAdapter) Reach.field(a, "guideAdapter");
                    DataSetObserver obs = new DataSetObserver() {
                        @Override public void onChanged() { guideNotifyOnZap[0]++; }
                    };
                    guideAdapter.registerDataSetObserver(obs);
                    try {
                        Reach.call(a, "play", rows, 0, false);
                        Reach.call(a, "play", rows, 1, false);
                        tunedName.set(rows.get(1).name);
                        int c0 = 0 - guideList.getFirstVisiblePosition();
                        int c1 = 1 - guideList.getFirstVisiblePosition();
                        if (c0 >= 0 && c0 < guideList.getChildCount()) {
                            zapRow0.set(((TextView) Reach.field(guideList.getChildAt(c0).getTag(), "name")).getText().toString());
                        }
                        if (c1 >= 0 && c1 < guideList.getChildCount()) {
                            zapRow1.set(((TextView) Reach.field(guideList.getChildAt(c1).getTag(), "name")).getText().toString());
                        }
                    } finally {
                        guideAdapter.unregisterDataSetObserver(obs);
                    }
                });
            } finally {
                scenario.onActivity(a -> Reach.call(a, "hideGuide"));
            }
            assertEquals("program arrival should not trigger a full fillGuide() rebuild", fills[0], fills[1]);
            assertEquals("zapping in Guide should not notifyDataSetChanged", 0, guideNotifyOnZap[0]);
            assertFalse("row 0 lost ▶ in Guide", zapRow0.get().startsWith("▶"));
            assertEquals("row 1 gained ▶ in Guide", "▶  " + tunedName.get(), zapRow1.get());
        }
    }

    /** Rebinding an ImageView with the same pending logo URL keeps its subscription without clearing or detaching. */
    @Test
    public void imageLoaderKeepsUnchangedPendingRequestWithoutDetaching() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicInteger onShownCalls = new AtomicInteger();
            boolean[] stillPending = new boolean[1];
            scenario.onActivity(a -> {
                java.io.File dir = new java.io.File(a.getCacheDir(), "perf-test-logos");
                dir.mkdirs();
                ImageLoader loader = new ImageLoader(dir);
                try {
                    loader.onShown = (iv, tile) -> onShownCalls.incrementAndGet();
                    ImageView iv = new ImageView(a);
                    String url = "https://192.0.2.1/slow-logo.png"; // TEST-NET-1: won't resolve immediately
                    String key = url + "@" + ImageLoader.TILE_PX;
                    @SuppressWarnings("unchecked")
                    PendingImages<ImageView> pending = (PendingImages<ImageView>) Reach.field(loader, "pending");
                    // Pre-register as already pending (simulates in-flight download on worker thread)
                    pending.attach(key, iv, "📺", null);
                    iv.setTag(key);

                    loader.load(url, iv, ImageLoader.TILE_PX, "📺");
                    loader.load(url, iv, ImageLoader.TILE_PX, "📺");

                    stillPending[0] = pending.start(key);
                } finally {
                    loader.shutdown();
                    dir.delete();
                }
            });
            assertEquals("unchanged pending logo rebind should not reset tile state via onShown", 0, onShownCalls.get());
            assertTrue("pending target must remain attached", stillPending[0]);
        }
    }

    /** Revma / iHeartRadio metadata (102.7 KISS / KIIS) shows clean song title + album art and reverts to logo on liners. */
    @Test
    public void iHeartRadioMetadataDisplaysCleanSongAndAlbumArtWithStationLogoFallback() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            putBack.add(Reach.keep(prefs, "recents"));
            putBack.add(Reach.keep(prefs, "last"));
            putBack.add(Reach.keep(prefs, "stats"));

            String artUrl = "https://i.iheart.com/v3/catalog/track/440475016?ops=fit(200,200),format(%22jpeg%22)";
            String stationLogo = "https://192.0.2.1/station-logo.png";
            String songMeta = "Tate Mcrae - text=\"Housewife\" song_spot=\"M\" MediaBaseId=\"3269359\" "
                    + "amgArtworkURL=\"" + artUrl + "\" length=\"00:03:28\" spotInstanceId=\"-1\"";
            String linerMeta = "LA's #1 Hit Music Station - text=\"102.7 KIIS FM\" song_spot=\"T\" MediaBaseId=\"0\" "
                    + "amgArtworkURL=\"\" length=\"00:00:00\" spotInstanceId=\"-1\"";

            AtomicReference<String> songText = new AtomicReference<>(), artTag = new AtomicReference<>(), linerTag = new AtomicReference<>();
            int[] visibilities = new int[2];
            scenario.onActivity(a -> {
                Channel kiss = new Channel(true, "kiss-test", "102.7 KIIS-FM");
                kiss.country = "US";
                kiss.countryName = "United States";
                kiss.logo = stationLogo;
                kiss.sources.add(new Channel.Source("https://127.0.0.1:1/kiss.aac", null, null, null, null, false));
                Reach.call(a, "play", Collections.singletonList(kiss), 0, true);
                Object pane = Reach.call(a, "active");

                // Music spot: clean title + album artwork tag on radioStageLogo
                Reach.call(pane, "onMediaMetadataChanged",
                        new androidx.media3.common.MediaMetadata.Builder().setTitle(songMeta).build());
                TextView trackView = (TextView) Reach.field(a, "radioStageTrack");
                ImageView stageLogo = (ImageView) Reach.field(a, "radioStageLogo");
                songText.set(trackView.getText().toString());
                visibilities[0] = trackView.getVisibility();
                artTag.set(String.valueOf(stageLogo.getTag()));

                // Station liner (song_spot="T"): song hidden (INVISIBLE to preserve layout) + reverts to station logo
                Reach.call(pane, "onMediaMetadataChanged",
                        new androidx.media3.common.MediaMetadata.Builder().setTitle(linerMeta).build());
                visibilities[1] = trackView.getVisibility();
                linerTag.set(String.valueOf(stageLogo.getTag()));

                Reach.call(a, "exitFullscreen");
            });

            assertEquals("♪  Tate Mcrae — Housewife", songText.get());
            assertEquals("music spot should make song visible", android.view.View.VISIBLE, visibilities[0]);
            assertEquals("album artwork should be loaded on radio stage", artUrl + "@400", artTag.get());
            assertEquals("station liner should hide song without shifting layout", android.view.View.INVISIBLE, visibilities[1]);
            assertEquals("station liner should revert to station logo", stationLogo + "@400", linerTag.get());
        }
    }

    /** Change channel pop-up mirrors Search & browse: filter icons stay visible, 🔍 expands on highlight, Random sits after Recent searches. */
    @Test
    public void changeChannelPopupKeepsFilterIconsVisibleAndExpandsSearchOnHighlight() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            SharedPreferences prefs = Reach.prefs("worldtv");
            SharedPreferences state = Reach.prefs("worldtv_state");
            putBack.add(Reach.keep(prefs, "recents"));
            putBack.add(Reach.keep(prefs, "last"));
            putBack.add(Reach.keep(prefs, "stats"));
            putBack.add(Reach.keep(state, "recentSearchesTv"));
            int[] collapsedVis = new int[3], expandedVis = new int[2], listTop = new int[2], alongRowVis = {-1, -1};
            List<String> tags = new ArrayList<>();
            AtomicReference<String> randomUnfocused = new AtomicReference<>(), randomFocused = new AtomicReference<>(),
                    browseTabText = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    @SuppressWarnings("unchecked")
                    List<Channel> shown = (List<Channel>) Reach.field(a, "shown");
                    Reach.call(a, "play", shown, 0, true);
                    Reach.call(a, "rememberSearch", "news", true);
                    Reach.call(a, "showSplitPicker", false);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> {
                    collapsedVis[0] = ((android.view.View) Reach.field(a, "splitPickerSearch")).getVisibility();
                    collapsedVis[1] = ((android.view.View) Reach.field(a, "splitPickerSearchChip")).getVisibility();
                    collapsedVis[2] = ((android.view.View) ((android.view.View) Reach.field(a, "splitPickerFilterRow")).getParent()).getVisibility();
                    android.view.ViewGroup tabs = (android.view.ViewGroup) Reach.field(a, "splitPickerTabs");
                    browseTabText.set(((TextView) tabs.getChildAt(0)).getText().toString());
                    int[] pos = new int[2];
                    ((android.view.View) Reach.field(a, "splitPickerList")).getLocationOnScreen(pos);
                    listTop[0] = pos[1];
                    // Highlighting 🔍 expands splitPickerSearch on the same row.
                    ((android.view.View) Reach.field(a, "splitPickerSearchChip")).requestFocus();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> {
                    expandedVis[0] = ((android.view.View) Reach.field(a, "splitPickerSearch")).getVisibility();
                    expandedVis[1] = ((android.view.View) Reach.field(a, "splitPickerSearchChip")).getVisibility();
                    int[] pos = new int[2];
                    ((android.view.View) Reach.field(a, "splitPickerList")).getLocationOnScreen(pos);
                    listTop[1] = pos[1];
                    android.view.ViewGroup row = (android.view.ViewGroup) Reach.field(a, "splitPickerFilterRow");
                    for (int i = 0; i < row.getChildCount(); i++) tags.add(String.valueOf(row.getChildAt(i).getTag()));
                    int rIdx = tags.indexOf("random");
                    if (rIdx >= 0) {
                        randomUnfocused.set(((TextView) row.getChildAt(rIdx)).getText().toString());
                        row.getChildAt(rIdx).requestFocus();
                    }
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> {
                    android.view.ViewGroup row = (android.view.ViewGroup) Reach.field(a, "splitPickerFilterRow");
                    int rIdx = tags.indexOf("random");
                    if (rIdx >= 0) randomFocused.set(((TextView) row.getChildAt(rIdx)).getText().toString());
                    // Along its row the box stays open; leaving the row folds it (owner, 2026-12-17).
                    alongRowVis[0] = ((android.view.View) Reach.field(a, "splitPickerSearch")).getVisibility();
                    ((android.view.View) Reach.field(a, "splitPickerList")).requestFocus();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> alongRowVis[1] = ((android.view.View) Reach.field(a, "splitPickerSearch")).getVisibility());
            } finally {
                scenario.onActivity(a -> {
                    Reach.call(a, "hideSplitPicker");
                    Reach.call(a, "exitFullscreen");
                });
            }
            assertEquals("pop-up search box collapsed while browsing", android.view.View.GONE, collapsedVis[0]);
            assertEquals("pop-up 🔍 icon chip visible while browsing", android.view.View.VISIBLE, collapsedVis[1]);
            assertEquals("pop-up filter icons stay visible while browsing", android.view.View.VISIBLE, collapsedVis[2]);
            assertTrue("pop-up Search & browse tab uses distinct 🔎 icon: " + browseTabText.get(),
                    browseTabText.get().startsWith("🔎"));
            assertEquals("pop-up search box expands when 🔍 highlighted", android.view.View.VISIBLE, expandedVis[0]);
            assertEquals("pop-up 🔍 chip hides while search box expanded", android.view.View.GONE, expandedVis[1]);
            assertEquals("expanding 🔍 must not shift the pop-up list vertically", listTop[0], listTop[1]);
            assertEquals("the pop-up's box folded while the highlight moved along its row", android.view.View.VISIBLE, alongRowVis[0]);
            assertEquals("the pop-up's box stayed open after the highlight left its row", android.view.View.GONE, alongRowVis[1]);
            int recentIdx = tags.indexOf("recent"), randomIdx = tags.indexOf("random");
            assertTrue("pop-up should include recent searches: " + tags, recentIdx >= 0);
            assertEquals("pop-up Random sits after Recent searches: " + tags, recentIdx + 1, randomIdx);
            assertEquals("🎲", randomUnfocused.get());
            assertEquals("🎲  Random", randomFocused.get());
        }
    }
}
