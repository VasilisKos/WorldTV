# WorldTV

**Free live TV and radio from around the world, built for TV remotes: Google TV, Android TV and Amazon Fire TV.**

> **Roku TV user?** There is a separate native BrightScript/SceneGraph Roku build at **[hcallen/WorldTV-Roku](https://github.com/hcallen/WorldTV-Roku)**.

WorldTV is a lightweight Android TV app, inspired by [Famelack](https://famelack.com), that plays public live TV channels and internet radio stations from every country. Search and browse by country and category, spin a 3D globe, or add your own stream links and playlists.

> [!IMPORTANT]
> **WorldTV hosts no video or audio; it only plays publicly listed streams.**

![Search & browse showing Outdoor channels in the United States, with country, category and language filters, a live preview and the on-screen key hints](docs/screenshots/guide.jpg)

<table>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/globe.jpg" alt="The 3D globe, with the United States selected and the filters above it" width="100%"><br><b>Globe:</b> hop from country to country</td>
<td width="50%" valign="top"><img src="docs/screenshots/globe-zoom.jpg" alt="The globe zoomed in on Finland, with only countries that have News channels lit" width="100%"><br>It zooms in to fit the country, with the same filters, here News</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/tv-guide.jpg" alt="The Guide: channels down the side and their programs along a time line, with the one on now part filled in" width="100%"><br><b>Guide:</b> what's on now, how far along it is, and what's next</td>
<td width="50%" valign="top"><img src="docs/screenshots/tv-guide-later.jpg" alt="The Guide moved on to programs later in the day" width="100%"><br>Programs up to three days ahead</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/search.jpg" alt="Searching for “japan”: the country Japan above matching channels, with country, category and language filters" width="100%"><br><b>Search &amp; browse:</b> a country above matching channels, narrowed by country, category and language</td>
<td width="50%" valign="top"><img src="docs/screenshots/radio.jpg" alt="Radio Search &amp; browse with France and Jazz chosen in the filters" width="100%"><br><b>Radio:</b> browse by country, genre or language</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/menu.jpg" alt="The left menu open over the list of channels, with Search &amp; browse focused" width="100%"><br><b>Menu:</b> the TV / Radio switch has its own row</td>
<td width="50%" valign="top"><img src="docs/screenshots/streams.jpg" alt="Choosing which of a channel&#x27;s streams to watch, each with its name and quality" width="100%"><br><b>Several streams?</b> Choose the one you want</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/my-channels.jpg" alt="My channels, with an Add a channel row and channels imported from a playlist" width="100%"><br><b>My channels / My stations:</b> add your own links and playlists</td>
<td width="50%" valign="top"><img src="docs/screenshots/stats.jpg" alt="The Stats page with the yearly recap, a 14-day chart and habits" width="100%"><br><b>Stats:</b> a 14-day chart, streaks, countries and more</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/recap.jpg" alt="The yearly recap: time tuned in, days, streak, countries and month by month" width="100%"><br><b>Your year in WorldTV:</b> a recap of the year so far</td>
<td width="50%" valign="top"><img src="docs/screenshots/globe-explored.jpg" alt="The countries you&#x27;ve tuned in to, listed beside the globe with their ranks" width="100%"><br><b>Countries explored:</b> on the globe, for TV, radio or both</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/settings.jpg" alt="Settings, with its sections on the left and Playback open" width="100%"><br><b>Settings,</b> grouped into sections</td>
<td width="50%" valign="top"><img src="docs/screenshots/language.jpg" alt="Search &amp; browse in Japanese" width="100%"><br><b>14 menu languages</b>, with translated country names</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/captions.jpg" alt="Closed captions in full screen" width="100%"><br><b>Closed captions</b> in full screen</td>
<td width="50%" valign="top"><img src="docs/screenshots/options.jpg" alt="Full-screen options over a test stream with captions, with stream health shown in a corner" width="100%"><br><b>Full-screen options:</b> add a stream, change channel, quality, captions, switch stream, groups, stream health and more</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/multiview.jpg" alt="Multi-view playing four live TV streams in a 2x2 grid" width="100%"><br><b>Multi-view:</b> watch up to 4 channels at once</td>
<td width="50%" valign="top"><img src="docs/screenshots/stream-picker.jpg" alt="Change channel for one stream in multi-view, filtered to Sports channels from every country" width="100%"><br><b>Change channel:</b> swap any stream in multi-view, with the same search and filters</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/radio-playing.jpg" alt="Full-screen radio Now Playing display with live track metadata" width="100%"><br><b>Radio Now Playing:</b> station logo, live song info, clock &amp; OLED shift</td>
<td width="50%" valign="top"><img src="docs/screenshots/groups.jpg" alt="A group of channels, with the group drop-down and Edit button" width="100%"><br><b>Groups:</b> sort your channels and stations your way</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/website.jpg" alt="The companion website showing TV and radio stats and a 14-day chart" width="100%"><br><b>Companion website:</b> stats, groups, settings and backups from a phone or computer</td>
<td width="50%" valign="top"><img src="docs/screenshots/update.jpg" alt="The update pop-up offering a newer version" width="100%"><br><b>Updates</b> from inside the app</td>
</tr>
</table>

## Features

### Watching and listening
- **Live TV:** thousands of public channels from [iptv-org](https://github.com/iptv-org/iptv), [Free-TV](https://github.com/Free-TV/IPTV) and [Famelack](https://github.com/famelack/famelack-data), from news and sports to movies, music and local stations.
- **Radio:** tens of thousands of stations from [radio-browser.info](https://www.radio-browser.info). A Now Playing page shows the song with its album art, the station's logo and a clock.
- **Live preview:** watch or listen beside the list while you look for something else.
- **Channel surfing:** go up and down the list in full screen. Broken channels are skipped.
- **Multi-view:** up to 4 channels at once, in the layout you like, or a whole group with one press. They keep playing in the preview when you go back to the list.
- **Several streams per channel:** choose by name and quality, and switch any time.
- **Automatic recovery:** a stuck stream reloads or moves to the channel's next one. Streams that fail can be hidden from the lists.
- **Captions, quality and audio track:** change them while watching, and set how captions look.
- **Even volume:** evens out loud and quiet channels and stations.
- **Sleep timer:** stops playback after the time you set.
- **Stream health:** resolution, bitrate and buffer, in the corner you choose.
- **Opens where you left off,** or always in TV or Radio.

### Finding things
- **🔍 Search & browse** by name, country, category and language, with the number of channels for each choice. Your filters are remembered.
- **📅 Guide:** what's on now, how far along it is and what's next, up to three days ahead, with descriptions.
- **🌍 Globe:** spin a 3D globe and explore channels and stations country by country, with the same filters.
- **🔥 Popular worldwide:** the most listened-to radio stations.
- **📁 Groups:** your own TV and radio lists, such as news, kids or jazz, down to the exact stream you want.
- **🕘 Recent:** the channels and stations you played last.
- **🎲 Random:** a surprise from the filters you've chosen.
- **➕ My channels / My stations:** add stream links, or whole `.m3u` and `.pls` playlists.

### Made for a remote
- **Key hints** on screen, so you always know what each button does.
- **Jump by letter** through long lists, which are sorted A–Z.
- **More room for the list:** the menu folds to a slim row of icons while you browse.
- **Easy on the eyes:** clear white icons, and logos on a background that keeps them readable.
- **Light and fast:** an app of about 1 MB that runs well on small streaming sticks.

### Stats, languages and more
- **📊 Stats:** time watched and listened, data used, a 14-day chart, streaks, top channels, a globe of the countries you've explored and a yearly recap, all kept on the TV.
- **14 languages:** English, Español, Français, Deutsch, Português, Italiano, Ελληνικά, 中文（简体）, 日本語, 한국어, हिन्दी, Tiếng Việt, ไทย and Bahasa Indonesia.
- **Companion website:** change settings, add channels, see stats and groups, and save or restore backups from a phone or computer on your home network. Scan the QR code in **Settings → About & updates** to open it.
- **Sync with another TV:** copy your settings, groups and channels between TVs on your home network.
- **Updates** from inside the app, keeping your settings and lists.
- **Private:** no accounts, ads or tracking.

## Install

One APK works on Google TV, Android TV and Amazon Fire TV, with Android 7 (Fire OS 6) or newer. The latest version is always at the same link:

```
https://github.com/hcallen/WorldTV/releases/latest/download/WorldTV.apk
```

It also has a short form that's easier to type with a remote: **`aftv.news/4461597`**, or just the code **`4461597`** in the Downloader app.

Once WorldTV is installed, later versions can be installed from inside the app (see **Updates** above).

### A. Downloader app (easiest)

**Google TV / Android TV**
1. Settings → System → About ▶ click **Android TV OS build** 7 times to turn on Developer options.
2. Install **Downloader** (by AFTVnews) from the Play Store.
3. Settings → Apps → Security & restrictions → **Unknown sources** ▶ allow **Downloader**.
4. Open Downloader, enter **4461597**, and choose **Install**.

**Amazon Fire TV**
1. Install **Downloader** (by AFTVnews) from the Amazon Appstore.
2. Settings → My Fire TV → **Developer options** → **Install unknown apps** ▶ turn on **Downloader**. If Developer options is missing: Settings → My Fire TV → **About** ▶ click your device's name 7 times.
3. Open Downloader, enter **4461597**, and choose **Install**.

### B. From a computer with ADB

The computer and TV connect over your home network; no cable is needed.

**Network ADB (Fire TV and most Google TVs):**
1. On the TV, turn on ADB (enable Developer options first using the steps above):
   - Fire TV: Settings → My Fire TV → Developer options → **ADB debugging**.
   - Google TV / Android TV: Settings → System → Developer options → **USB debugging**. Despite the name, on TVs this also turns on ADB over the home network.
2. Find the TV's IP address: Settings → Network & Internet (Google TV) or Settings → My Fire TV → About → Network (Fire TV).
3. On the computer: `adb connect <tv-ip>:5555`, then accept the **Allow USB debugging?** prompt on the TV (it uses that name for network connections too).
4. `adb install -r WorldTV.apk`

**Wireless debugging (Android TV 11 or later on Wi-Fi, if `adb connect <tv-ip>:5555` is refused):**
1. On the TV: Developer options → **Wireless debugging** → turn it on, then **Pair device with pairing code**.
2. `adb pair <tv-ip>:<pair-port>` (enter the code), then `adb connect <tv-ip>:<port>` using the port shown on the Wireless debugging screen.
3. `adb install -r WorldTV.apk`

### C. From a phone
Send the APK with "Send Files to TV" (installed on both phone and TV), then open it on the TV.

WorldTV appears in the TV's app row (on Fire TV, under **Your Apps & Games**). New versions install over the old one and keep your settings, groups, Recent, stats and your own channels.

## Build it yourself

Requirements: JDK 17 and the Android SDK (platform 35, build tools 35.0.0).

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # path to your Android SDK
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

Or open the folder in Android Studio and choose **Build → Build APK(s)**.

To sign with your own release key, create `~/.config/worldtv-signing/keystore.properties` (see **Notes** below). If you fork this repository, add your own key (with the alias `worldtv`) as the two repository secrets so GitHub Actions can publish releases, and point `UPDATE_API` and `UPDATE_PAGE` in `MainActivity.java` at your repository.

## Privacy

- **No accounts, ads or tracking:** WorldTV collects no data about you.
- **Kept on the TV:** settings, groups, your channels, Recent, stats and diagnostics stay there unless you back up, sync or download them.
- **Over the internet:** channel lists come from iptv-org, Free-TV and Famelack (on GitHub) and radio-browser.info, which also receives radio searches. Streams, logos and song artwork come from their own servers, and updates from GitHub. Like any website, they can see your internet address.
- **Program guide:** listings for the Guide and the full-screen channel info come from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io.
- **On your home network:** while WorldTV is open, any device at home can use the companion website: see this TV's name, model, Android version and address, see stats and Recent, change settings, add channels and download backups.
- **Other TVs:** other TVs with WorldTV at home can see this TV's name, model and number of groups. They get or replace its setup only after you choose Allow on this TV.

## Notes

- **Signing:** releases are signed with a private key that is not in this repository. GitHub Actions gets it from the repository secrets `WORLDTV_KEYSTORE_BASE64` (the PKCS12 keystore, base64-encoded) and `WORLDTV_KEYSTORE_PASSWORD`, and refuses to publish without them. Local builds read `~/.config/worldtv-signing/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without a key, release builds fall back to the standard Android debug key: they install fine, but not over a copy signed with the release key.
- **Country names** in English follow the data sources (for example Turkiye). Search also accepts other familiar names ("turkey", "czechia", "holland").
- **Translations** live in [`I18n.java`](app/src/main/java/app/worldtv/I18n.java), [`I18nAsia.java`](app/src/main/java/app/worldtv/I18nAsia.java) and [`I18nGreek.java`](app/src/main/java/app/worldtv/I18nGreek.java); corrections are welcome.
- **Lists** are cached and downloaded again once a week by default (**Settings → Sync & data → Refresh lists**). **Refresh lists now**, in the same place, fetches them straight away. So does **Refresh channel list** or **Refresh stations** at the bottom of the menu, for the mode you're in.

## Credits

- TV channels: [iptv-org/iptv](https://github.com/iptv-org/iptv), the [iptv-org API](https://github.com/iptv-org/api), [Free-TV/IPTV](https://github.com/Free-TV/IPTV) and [Famelack](https://github.com/famelack/famelack-data)
- Radio stations: [radio-browser.info](https://www.radio-browser.info)
- Program guide: [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz) and epg.kanya.io, found through the iptv-org API
- Country borders: [Natural Earth](https://www.naturalearthdata.com) country shapes (public domain), simplified for the globe
- Country names in other languages: Android's built-in locale data (CLDR)
- Playback: [AndroidX Media3 / ExoPlayer](https://developer.android.com/media/media3)

## License

WorldTV is released under the [PolyForm Noncommercial License 1.0.0](LICENSE.md). You're free to use, study, change and share it for any noncommercial purpose; selling it or using it commercially isn't permitted. The channel and station lists, logos and streams belong to their respective owners and sources (see **Credits**).
