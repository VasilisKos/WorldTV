package app.worldtv;

import org.junit.Test;

import java.io.StringReader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The channels Free-TV/IPTV's playlist and Famelack's list add to iptv-org's (owner, 2026-12-17). */
public class ExtraChannelsTest {
    // Lines as Free-TV's playlist had them on 2026-12-17.
    private static final String RTE_ONE = "#EXTINF:-1 tvg-name=\"RTÉ One\" tvg-logo=\"https://upload.wikimedia.org/wikipedia/en/thumb/e/e4/RT%C3%89_One_2014.svg/500px-RT%C3%89_One_2014.svg.png\" tvg-id=\"RTEOne.ie\" tvg-chno=\"1\" tvg-country=\"IE\" group-title=\"Ireland\",RTÉ One\n"
            + "https://live.rte.ie/live/a/channel1/channel1.isml/channel1.m3u8\n";
    private static final String KANALI_7 = "#EXTINF:-1 tvg-name=\"Kanali 7\" tvg-logo=\"https://i.imgur.com/rL2v9pM.png\" tvg-id=\"Kanali7.al\" tvg-country=\"AL\" group-title=\"Albania\",Kanali 7 Ⓢ\n"
            + "https://fe.tring.al/delta/105/out/u/1200_1.m3u8\n";
    private static final String SPORTITALIA_VOD = "#EXTINF:-1 tvg-name=\"Sportitalia LIVE24\" tvg-logo=\"https://i.imgur.com/hu56Ya5.png\" tvg-id=\"Sportitalia24.it\" tvg-chno=\"1\" group-title=\"VOD Italy\",Sportitalia LIVE24\n"
            + "https://di-g7ij0rwh.vo.lswcdn.net/sportitalia/silive24.smil/playlist.m3u8\n";
    private static final String ENCUENTRO_YOUTUBE = "#EXTINF:-1 tvg-name=\"Encuentro Ⓨ\" tvg-logo=\"https://i.imgur.com/IyP2UIx.png\" tvg-id=\"Encuentro.ar\" tvg-chno=\"22.1\" tvg-country=\"AR\" group-title=\"Argentina\",Encuentro Ⓨ Ⓖ\n"
            + "https://www.youtube.com/user/encuentro/live\n";

    private static List<ExtraChannels.Entry> freeTv(String playlist) throws Exception {
        return ExtraChannels.freeTv(new StringReader("#EXTM3U\n" + playlist));
    }

    private static Channel streamed(String id, String name, String country, String url) {
        Channel c = new Channel(false, id, name);
        c.country = country;
        c.categories = new String[0];
        c.sources.add(new Channel.Source(url, null, null, null, null, false));
        return c;
    }

    /** iptv-org's catalog: RTÉ One and Kanali 7 are known channels without a stream; BBC One has one. */
    private static ExtraChannels catalog(Map<String, Channel> streamed) {
        Map<String, String[]> countries = new HashMap<>();
        countries.put("IT", new String[]{"Italy", "🇮🇹"});
        countries.put("IE", new String[]{"Ireland", "🇮🇪"});
        countries.put("UK", new String[]{"United Kingdom", "🇬🇧"});
        return new ExtraChannels(streamed, id -> {
            if (!id.equals("RTEOne.ie") && !id.equals("Kanali7.al")) return null;
            Channel c = new Channel(false, id, id.equals("RTEOne.ie") ? "RTE One" : "Kanali 7");
            c.country = id.equals("RTEOne.ie") ? "IE" : "AL";
            c.categories = new String[]{"general"};
            return c;
        }, countries);
    }

    @Test
    public void readsFreeTvsPlaylistWithoutItsMarksOnDemandGroupsOrFeedSuffix() throws Exception {
        List<ExtraChannels.Entry> got = freeTv(RTE_ONE + SPORTITALIA_VOD + KANALI_7 + ENCUENTRO_YOUTUBE
                + "#EXTINF:-1 tvg-id=\"Example.uk@SD\" tvg-country=\"GB\" group-title=\"UK\",Example Ⓖ\nhttps://example.org/a.m3u8\n");
        assertEquals("the on-demand group is left out", 4, got.size());
        assertEquals("RTÉ One", got.get(0).name);
        assertEquals("RTEOne.ie", got.get(0).id);
        assertEquals("IE", got.get(0).country);
        assertEquals(Arrays.asList("https://live.rte.ie/live/a/channel1/channel1.isml/channel1.m3u8"), got.get(0).urls);
        assertEquals("Ⓢ is no part of the name", "Kanali 7", got.get(1).name);
        assertFalse(got.get(1).geo);
        assertEquals("Encuentro", got.get(2).name);
        assertTrue("Ⓖ marks a stream blocked outside its country", got.get(2).geo);
        assertEquals("the feed after @ is no part of iptv-org's id", "Example.uk", got.get(3).id);

        List<ExtraChannels.Entry> comma = freeTv("#EXTINF:-1 tvg-name=\"Rai 1, Sicilia\" group-title=\"Italy\",Rai 1, Sicilia Ⓖ\nhttps://example.org/r.m3u8\n");
        assertEquals("a comma in the name is kept", "Rai 1, Sicilia", comma.get(0).name);
    }

    @Test
    public void aChannelIptvOrgKnowsWithoutAStreamGetsFreeTvsStreamUnderItsOwnIdAndName() throws Exception {
        Map<String, Channel> streamed = new LinkedHashMap<>();
        ExtraChannels extra = catalog(streamed);
        ExtraChannels.Entry e = freeTv(KANALI_7).get(0);
        e.name = "Kanali Shtatë"; // as a list may write it: iptv-org's name is kept
        Channel c = extra.add(e, "freetv:");
        assertNotNull(c);
        assertEquals("iptv-org's id, so its guide and saved groups match", "Kanali7.al", c.id);
        assertEquals("Kanali 7", c.name);
        assertArrayEquals(new String[]{"general"}, c.categories);
        assertEquals("iptv-org has no logo for it: Free-TV's", "https://i.imgur.com/rL2v9pM.png", c.logo);
        assertEquals(1, c.sources.size());
        assertEquals("https://fe.tring.al/delta/105/out/u/1200_1.m3u8", c.sources.get(0).url);
    }

    @Test
    public void aChannelTheCatalogStreamsAlreadyIsNotAddedAgain() throws Exception {
        Map<String, Channel> streamed = new LinkedHashMap<>();
        streamed.put("BBCOne.uk", streamed("BBCOne.uk", "BBC One", "UK", "https://example.org/bbc1/index.m3u8"));
        // Named otherwise than iptv-org's own entry for the id ("Kanali 7"), so only the id can tell.
        streamed.put("Kanali7.al", streamed("Kanali7.al", "K7", "AL", "https://example.org/k7.m3u8"));
        ExtraChannels extra = catalog(streamed);
        assertNull("its id has a stream", extra.add(freeTv(KANALI_7).get(0), "freetv:"));

        ExtraChannels.Entry sameStream = new ExtraChannels.Entry();
        sameStream.name = "BBC 1";
        sameStream.urls.add("HTTP://example.org/bbc1/index.m3u8?token=1");
        assertNull("the same stream, however written", extra.add(sameStream, "famelack:"));

        ExtraChannels.Entry sameName = new ExtraChannels.Entry();
        sameName.name = "BBC One HD";
        sameName.country = "gb";
        sameName.urls.add("https://elsewhere.example/bbc.m3u8");
        assertNull("the same name in the same country (GB is iptv-org's UK)", extra.add(sameName, "famelack:"));

        ExtraChannels.Entry otherCountry = new ExtraChannels.Entry();
        otherCountry.name = "BBC One";
        otherCountry.country = "us";
        otherCountry.urls.add("https://elsewhere.example/bbc-us.m3u8");
        Channel us = extra.add(otherCountry, "freetv:");
        assertNotNull("the same name in another country is another channel", us);
        assertEquals("with an id of its own", "freetv:US:BBC One", us.id);

        // Free-TV's Czech and Slovak channels as they came on 2026-12-17: one address, the channel in its query.
        streamed.put("CTSportPlus.cz", streamed("CTSportPlus.cz", "ČT sport Plus", "CZ", "https://sktv.mxnticek.eu/new/stream.php?ch=ctsportplus"));
        extra = catalog(streamed);
        ExtraChannels.Entry otherOnSameServer = new ExtraChannels.Entry();
        otherOnSameServer.name = "Prima Krimi";
        otherOnSameServer.country = "cz";
        otherOnSameServer.urls.add("https://sktv.mxnticek.eu/new/stream.php?ch=primakrimi");
        assertNotNull("a channel the query names is another stream", extra.add(otherOnSameServer, "freetv:"));
    }

    @Test
    public void aChannelInBothListsIsAddedOnceWithTheStreamsOfEach() throws Exception {
        ExtraChannels extra = catalog(new LinkedHashMap<>());
        Channel kanali = extra.add(freeTv(KANALI_7).get(0), "freetv:");
        assertNotNull(kanali);

        // Famelack names it without iptv-org's id, with another stream.
        ExtraChannels.Entry f = new ExtraChannels.Entry();
        f.ownId = "abc";
        f.name = "Kanali 7";
        f.country = "al";
        f.urls.add("https://other.example/kanali7.m3u8");
        assertNull("no second channel", extra.add(f, "famelack:"));
        assertEquals(2, kanali.sources.size());
        assertEquals("https://other.example/kanali7.m3u8", kanali.sources.get(1).url);
    }

    @Test
    public void onlyStreamsThePlayerCanOpenMakeAChannel() throws Exception {
        ExtraChannels extra = catalog(new LinkedHashMap<>());
        assertNull("a YouTube page", extra.add(freeTv(ENCUENTRO_YOUTUBE).get(0), "freetv:"));
        assertFalse(ExtraChannels.playable("https://youtu.be/abc"));
        assertFalse(ExtraChannels.playable("https://m.twitch.tv/somebody"));
        assertFalse(ExtraChannels.playable("rtmp://example.org/live"));
        assertTrue(ExtraChannels.playable("https://youtube.example.org/live.m3u8"));
        // Radio stations Free-TV listed among Ireland's and Hungary's channels on 2026-12-17: Radio has them.
        assertFalse(ExtraChannels.playable("https://live-bauerie.sharp-stream.com/TDAAC"));
        assertFalse(ExtraChannels.playable("https://onic.dublin.live.stream.broadcasting.news/stream-fm104"));
        assertFalse(ExtraChannels.playable("https://playerservices.streamtheworld.com/api/livestream-redirect/RADIONOVA.mp3"));
        assertFalse(ExtraChannels.playable("https://icast.connectmedia.hu/4747/mr7.aac"));
        assertFalse(ExtraChannels.playable("https://example.org/stream.mp3?type=.m3u8"));
        // Video, though "radio" is in the name: AirConnect's TV channel and a radio's TV stream.
        assertTrue(ExtraChannels.playable("https://tv.airconnectradio.com/live.m3u8"));
        assertTrue(ExtraChannels.playable("https://livestream2.bokradio.co.za/hls/Bok5c.m3u8"));
        assertTrue(ExtraChannels.playable("https://live-virginmedia.simplestreamcdn.com/s3/rewrite/virgin_one/index.m3u8"));

        // Famelack's Dorf TV (Austria), as its list had it on 2026-12-17.
        ExtraChannels.Entry dorf = new ExtraChannels.Entry();
        dorf.ownId = "0XGe5MeCqdcWxG";
        dorf.name = "Dorf TV";
        dorf.country = "at";
        dorf.languages = new String[]{"de"};
        dorf.urls.add("https://edge.cdn.dorftv.at/dorftv/live/llhls.m3u8");
        Channel c = extra.add(dorf, "famelack:");
        assertNotNull(c);
        assertEquals("famelack:0XGe5MeCqdcWxG", c.id);
        assertEquals("AT", c.country);
        assertArrayEquals(new String[]{"de"}, c.languages);
        assertEquals(0, c.categories.length);
    }

    @Test
    public void aFreeTvEntryWithoutACountryCodeTakesItsGroupsCountryOrItsCategory() throws Exception {
        ExtraChannels extra = catalog(new LinkedHashMap<>());
        List<ExtraChannels.Entry> got = freeTv(
                "#EXTINF:-1 tvg-name=\"Canale 21\" group-title=\"Italy\",Canale 21\nhttps://example.org/c21.m3u8\n"
                        + "#EXTINF:-1 tvg-name=\"World News\" group-title=\"News\",World News\nhttps://example.org/wn.m3u8\n");
        Channel italian = extra.add(got.get(0), "freetv:");
        assertEquals("IT", italian.country);
        assertEquals(0, italian.categories.length);
        Channel news = extra.add(got.get(1), "freetv:");
        assertEquals(TvRepository.UNSORTED, news.country);
        assertArrayEquals(new String[]{"news"}, news.categories);
    }

    // Free-TV's Sky News line on 2026-12-17: a channel iptv-org took down at its owner's request (its blocklist).
    private static final String SKY_NEWS = "#EXTINF:-1 tvg-name=\"Sky News\" tvg-logo=\"https://upload.wikimedia.org/wikipedia/en/thumb/5/57/Sky_News_logo.svg/960px-Sky_News_logo.svg.png\" tvg-id=\"SkyNews.uk\" tvg-chno=\"233\" tvg-country=\"GB\" group-title=\"UK\",Sky News Ⓖ\n"
            + "https://linear021-gb-hls1-prd-ak.cdn.skycdp.com/Content/HLS_001_hd/Live/channel(skynews)/index_mob.m3u8\n";

    @Test
    public void whatIptvOrgTookDownOrLeftOutStaysOutByIdAndByName() throws Exception {
        ExtraChannels extra = catalog(new LinkedHashMap<>());
        extra.refuse("SkyNews.uk", "UK", "Sky News");
        extra.refuse("TVNova.cz", "CZ", "TV Nova", "Nova");
        extra.refuse("Kanali7.al", null); // closed: its id only
        assertNull("by iptv-org's id", extra.add(freeTv(SKY_NEWS).get(0), "freetv:"));

        ExtraChannels.Entry byName = new ExtraChannels.Entry();
        byName.name = "Sky News HD";
        byName.country = "gb";
        byName.urls.add("https://elsewhere.example/sky.m3u8");
        assertNull("by its name in its country, without the id", extra.add(byName, "famelack:"));

        ExtraChannels.Entry byOtherName = new ExtraChannels.Entry();
        byOtherName.name = "Nova";
        byOtherName.country = "cz";
        byOtherName.urls.add("https://elsewhere.example/nova.m3u8");
        assertNull("by another of its names", extra.add(byOtherName, "famelack:"));

        assertNull("a closed channel's id isn't made again from its name", extra.add(freeTv(KANALI_7).get(0), "freetv:"));

        ExtraChannels.Entry elsewhere = new ExtraChannels.Entry();
        elsewhere.name = "Sky News";
        elsewhere.country = "au";
        elsewhere.urls.add("https://elsewhere.example/sky-au.m3u8");
        assertNotNull("the same name in another country is another channel", extra.add(elsewhere, "famelack:"));
    }

    @Test
    public void streamsOnlyApplesPlayersCanUnlockAreLeftOut() throws Exception {
        assertNull("RTÉ's FairPlay stream", catalog(new LinkedHashMap<>()).add(freeTv(RTE_ONE).get(0), "freetv:"));
    }

    @Test
    public void aStreamBlockedOutsideItsCountryIsTriedLast() {
        Channel c = new Channel(false, "x", "X");
        ExtraChannels.addSource(c, new Channel.Source("https://a.example/geo.m3u8", null, null, null, null, true));
        ExtraChannels.addSource(c, new Channel.Source("https://a.example/open.m3u8", null, null, null, null, false));
        ExtraChannels.addSource(c, new Channel.Source("https://a.example/open2.m3u8", null, null, null, null, false));
        assertEquals("https://a.example/open.m3u8", c.sources.get(0).url);
        assertEquals("https://a.example/open2.m3u8", c.sources.get(1).url);
        assertEquals("https://a.example/geo.m3u8", c.sources.get(2).url);
    }

    @Test
    public void keysMatchTheSameStreamAndNameHoweverWritten() {
        assertEquals(ExtraChannels.urlKey("https://Example.org/live/index.m3u8?t=1#x"), ExtraChannels.urlKey("http://example.org/live/index.m3u8/"));
        assertEquals(ExtraChannels.nameKey("IE", "RTÉ One HD"), ExtraChannels.nameKey("IE", "Rte One"));
        assertEquals(ExtraChannels.nameKey("TR", "Ekol TV (1080p)"), ExtraChannels.nameKey("TR", "Ekol"));
        assertFalse(ExtraChannels.nameKey("IE", "RTE One").equals(ExtraChannels.nameKey("IE", "RTE Two")));
        assertEquals("a word that only starts like a noise word stays", "PL:tvn24", ExtraChannels.nameKey("PL", "TVN 24 HD"));
        assertEquals("IT:canale21", ExtraChannels.nameKey("IT", "Canale 21 [Geo-blocked] (720p)"));
        assertEquals("non-Latin names keep their letters", "AE:العربية", ExtraChannels.nameKey("AE", "العربية HD"));
        assertEquals("a name of noise words only is kept as written", "US:live tv", ExtraChannels.nameKey("US", "Live TV"));
        assertEquals("UK", ExtraChannels.country("gb"));
        assertEquals(TvRepository.UNSORTED, ExtraChannels.country(""));
        assertEquals("a token on a media file isn't another stream", ExtraChannels.urlKey("https://a.example/live.m3u8?token=1"),
                ExtraChannels.urlKey("https://a.example/live.m3u8?token=2"));
        assertFalse("but a query that names the channel is", ExtraChannels.urlKey("https://a.example/stream.php?ch=a")
                .equals(ExtraChannels.urlKey("https://a.example/stream.php?ch=b")));
        assertEquals("weather", ExtraChannels.category("Weather"));
        assertNull(ExtraChannels.logo("https://example.org/logo.svg"));
        assertEquals("https://example.org/logo.svg.png", ExtraChannels.logo("https://example.org/logo.svg.png"));
    }
}
