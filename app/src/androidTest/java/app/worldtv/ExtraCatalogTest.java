package app.worldtv;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The TV catalog with Free-TV's and Famelack's channels merged in (owner, 2026-12-17), from lists kept on the device
 * as they were downloaded: entries as the real lists had them on 2026-12-17. Nothing is fetched: the lists are fresh.
 */
@RunWith(AndroidJUnit4.class)
public class ExtraCatalogTest {
    private static final String NOWHERE = "http://127.0.0.1:9/"; // a list that isn't kept can't be downloaded
    private File dir;

    @Before
    public void lists() throws IOException {
        dir = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(), "extra-catalog-test");
        cleanUp();
        assertTrue(dir.mkdirs());
        write("countries.json", "[{\"code\":\"UK\",\"name\":\"United Kingdom\",\"flag\":\"🇬🇧\"},{\"code\":\"AL\",\"name\":\"Albania\",\"flag\":\"🇦🇱\"},"
                + "{\"code\":\"AT\",\"name\":\"Austria\",\"flag\":\"🇦🇹\"},{\"code\":\"CZ\",\"name\":\"Czechia\",\"flag\":\"🇨🇿\"},"
                + "{\"code\":\"HR\",\"name\":\"Croatia\",\"flag\":\"🇭🇷\"},{\"code\":\"IE\",\"name\":\"Ireland\",\"flag\":\"🇮🇪\"}]");
        write("categories.json", "[{\"id\":\"news\",\"name\":\"News\"},{\"id\":\"general\",\"name\":\"General\"}]");
        write("channels.json", "["
                + "{\"id\":\"A2CNN.al\",\"name\":\"A2 CNN\",\"alt_names\":[],\"country\":\"AL\",\"categories\":[\"news\"],\"is_nsfw\":false,\"closed\":null},"
                + "{\"id\":\"Kanali7.al\",\"name\":\"Kanali 7\",\"alt_names\":[],\"country\":\"AL\",\"categories\":[\"news\"],\"is_nsfw\":false,\"closed\":null},"
                + "{\"id\":\"SkyNews.uk\",\"name\":\"Sky News\",\"alt_names\":[],\"country\":\"UK\",\"categories\":[\"news\"],\"is_nsfw\":false,\"closed\":null},"
                + "{\"id\":\"TVNova.cz\",\"name\":\"TV Nova\",\"alt_names\":[],\"country\":\"CZ\",\"categories\":[\"general\"],\"is_nsfw\":false,\"closed\":null}]");
        write("logos.json", "[]");
        write("streams.json", "[{\"channel\":\"A2CNN.al\",\"feed\":\"SD\",\"title\":\"A2 CNN\",\"url\":\"https://tv.a2news.com/live/smil:a2cnnweb.stream.smil/playlist.m3u8\","
                + "\"quality\":null,\"labels\":[],\"user_agent\":null,\"referrer\":null}]");
        write("feeds.json", "[]");
        write("blocklist.json", "[{\"channel\":\"SkyNews.uk\",\"reason\":\"dmca\",\"ref\":\"https://github.com/github/dmca\"},"
                + "{\"channel\":\"TVNova.cz\",\"reason\":\"dmca\",\"ref\":\"https://github.com/github/dmca\"}]");
        write(ExtraChannels.FREE_TV, "#EXTM3U\n"
                + "#EXTINF:-1 tvg-name=\"Kanali 7\" tvg-logo=\"https://i.imgur.com/rL2v9pM.png\" tvg-id=\"Kanali7.al\" tvg-country=\"AL\" group-title=\"Albania\",Kanali 7 Ⓢ\n"
                + "https://fe.tring.al/delta/105/out/u/1200_1.m3u8\n"
                + "#EXTINF:-1 tvg-name=\"Sky News\" tvg-logo=\"https://upload.wikimedia.org/wikipedia/en/thumb/5/57/Sky_News_logo.svg/960px-Sky_News_logo.svg.png\" tvg-id=\"SkyNews.uk\" tvg-chno=\"233\" tvg-country=\"GB\" group-title=\"UK\",Sky News Ⓖ\n"
                + "https://linear021-gb-hls1-prd-ak.cdn.skycdp.com/Content/HLS_001_hd/Live/channel(skynews)/index_mob.m3u8\n"
                + "#EXTINF:-1 tvg-name=\"TV Nova\" tvg-logo=\"https://upload.wikimedia.org/wikipedia/hr/c/c8/TVnova-logo.png\" tvg-id=\"TVNova.hr\" tvg-chno=\"38\" tvg-country=\"HR\" group-title=\"Croatia\",TV Nova\n"
                + "https://stream.agatin.hr:3727/live/tvnovalive.m3u8\n"
                + "#EXTINF:-1 tvg-name=\"Today FM\" tvg-logo=\"https://upload.wikimedia.org/wikipedia/commons/b/bf/Today_FM_Logo_2017.jpg\" tvg-id=\"todayfm.com\" tvg-chno=\"1\" tvg-country=\"IE\" group-title=\"Ireland\",Today FM\n"
                + "https://live-bauerie.sharp-stream.com/TDAAC\n"
                + "#EXTINF:-1 tvg-name=\"RTÉ One\" tvg-logo=\"https://i.imgur.com/8uZSZdS.png\" tvg-id=\"RTEOne.ie\" tvg-chno=\"1\" tvg-country=\"IE\" group-title=\"Ireland\",RTÉ One\n"
                + "https://live.rte.ie/live/a/channel1/channel1.isml/channel1.m3u8\n"
                + "#EXTINF:-1 tvg-name=\"Sportitalia LIVE24\" tvg-logo=\"https://i.imgur.com/hu56Ya5.png\" tvg-id=\"Sportitalia24.it\" tvg-chno=\"1\" group-title=\"VOD Italy\",Sportitalia LIVE24\n"
                + "https://di-g7ij0rwh.vo.lswcdn.net/sportitalia/silive24.smil/playlist.m3u8\n");
        write(ExtraChannels.FAMELACK, "["
                + "{\"nanoid\":\"0XGe5MeCqdcWxG\",\"name\":\"Dorf TV\",\"sources\":{\"streams\":[\"https://edge.cdn.dorftv.at/dorftv/live/llhls.m3u8\"]},\"languages\":[\"deu\"],\"country\":\"at\",\"isGeoBlocked\":false},"
                + "{\"nanoid\":\"IizLYzsxKE01t8\",\"name\":\"5 канал\",\"sources\":{\"youtube\":[\"https://www.youtube-nocookie.com/embed/S2ETBJ_eJOg\"]},\"languages\":[\"ukr\"],\"country\":\"ua\",\"isGeoBlocked\":false},"
                + "{\"nanoid\":\"famelackSky\",\"name\":\"Sky News HD\",\"sources\":{\"streams\":[\"https://elsewhere.example/sky.m3u8\"]},\"languages\":[\"eng\"],\"country\":\"gb\",\"isGeoBlocked\":false},"
                + "{\"nanoid\":\"famelackA2\",\"name\":\"A2 CNN\",\"sources\":{\"streams\":[\"https://tv.a2news.com/live/smil:a2cnnweb.stream.smil/playlist.m3u8\"]},\"country\":\"al\",\"isGeoBlocked\":false}]");
    }

    @After
    public void cleanUp() {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
        dir.delete();
    }

    private void write(String name, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private Map<String, Channel> load() throws IOException {
        TvRepository repo = new TvRepository();
        repo.load(dir, NOWHERE, false, m -> { });
        Map<String, Channel> byName = new HashMap<>();
        for (Channel c : repo.data().all) assertNull(c.name + " once", byName.put(c.name, c));
        return byName;
    }

    @Test
    public void theListsAddWhatIptvOrgHasNoStreamForAndKeepOutWhatItTookDown() throws IOException {
        Map<String, Channel> got = load();
        assertEquals("A2 CNN, Kanali 7, TV Nova (Croatia), Dorf TV: " + got.keySet(), 4, got.size());

        Channel a2 = got.get("A2 CNN");
        assertEquals("iptv-org's own, not again from Famelack", "A2CNN.al", a2.id);
        assertEquals(1, a2.sources.size());

        Channel kanali = got.get("Kanali 7");
        assertEquals("iptv-org's channel, with Free-TV's stream", "Kanali7.al", kanali.id);
        assertEquals("https://fe.tring.al/delta/105/out/u/1200_1.m3u8", kanali.sources.get(0).url);
        assertEquals("Albania", kanali.countryName);
        assertArrayEquals(new String[]{"news"}, kanali.categories);

        Channel nova = got.get("TV Nova");
        assertEquals("Croatia's, not the Czech one iptv-org took down", "HR", nova.country);
        assertEquals("freetv:HR:TV Nova", nova.id);

        Channel dorf = got.get("Dorf TV");
        assertEquals("famelack:0XGe5MeCqdcWxG", dorf.id);
        assertEquals("AT", dorf.country);
        assertEquals("Austria", dorf.countryName);
        assertArrayEquals(new String[]{"de"}, dorf.languages);

        for (String out : new String[]{"Sky News", "Sky News HD", "Today FM", "RTÉ One", "Sportitalia LIVE24", "5 канал"}) {
            assertFalse(out, got.containsKey(out));
        }
    }

    @Test
    public void withoutIptvOrgsBlocklistNothingIsAdded() throws IOException {
        assertTrue(new File(dir, "blocklist.json").delete()); // and it can't be downloaded
        Map<String, Channel> got = load();
        assertEquals("iptv-org's own only: " + got.keySet(), 1, got.size());
        assertNotNull(got.get("A2 CNN"));
    }

    @Test
    public void anUnreadableListLeavesTheOthersChannels() throws IOException {
        write(ExtraChannels.FAMELACK, "{\"tv\":[\"a new layout\"]}");
        Map<String, Channel> got = load();
        assertEquals("all but Famelack's: " + got.keySet(), 3, got.size());
        assertNotNull("Free-TV's", got.get("TV Nova"));
        assertNull(got.get("Dorf TV"));
        // Kept as it came and asked for again with the rest, not downloaded and merged anew at every start.
        assertTrue(TvRepository.fresh(new File(dir, ExtraChannels.FAMELACK)));
        assertFalse(TvRepository.due(dir));
    }

    @Test
    public void anUnreadableBlocklistAddsNothing() throws IOException {
        write("blocklist.json", "{not a list");
        Map<String, Channel> got = load();
        assertEquals("iptv-org's own only: " + got.keySet(), 1, got.size());
        assertNotNull(got.get("A2 CNN"));
    }
}
