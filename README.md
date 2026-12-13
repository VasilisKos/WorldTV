# WorldTV

**Free live TV and radio from around the world, built for TV remotes: Google TV, Android TV and Amazon Fire TV.**

> **Roku TV user?** There is a separate native BrightScript/SceneGraph Roku build at **[hcallen/WorldTV-Roku](https://github.com/hcallen/WorldTV-Roku)**.

WorldTV is a lightweight Android TV app, inspired by Famelack, that plays public live TV channels and internet radio stations from every country. Search and browse by country and category, spin a 3D globe, or add your own stream links and playlists.

WorldTV hosts no video or audio; it only plays publicly listed streams. Some channels will be offline or blocked in your region.

![Search & browse showing News channels in the United States, with country and category chips, a live preview and the on-screen key hints](docs/screenshots/guide.jpg)

| | |
|---|---|
| ![The 3D globe, with the United States selected](docs/screenshots/globe.jpg) | ![The globe zoomed in on Finland](docs/screenshots/globe-zoom.jpg) |
| **Globe:** the arrow keys hop from country to country | It zooms in to fit the selected country |
| ![Searching for “japan”: the country Japan above matching channels, with country and category chips](docs/screenshots/search.jpg) | ![Radio stations in the United States, with genre chips](docs/screenshots/radio.jpg) |
| **Search & browse:** a country above matching channels, narrowed by country and category | **Radio:** over 12,000 stations in the US alone, with genre chips |
| ![The left menu, with Search & browse focused](docs/screenshots/menu.jpg) | ![The Random section of Settings: Random picks from, Random TV category and Random radio genre](docs/screenshots/random-settings.jpg) |
| **Menu:** the TV / Radio switch has its own row; 🔍 and 🌍 sit beside the title | **Random:** choose the country, TV category and radio genre |
| ![My channels, with an Add a channel row and channels imported from a playlist](docs/screenshots/my-channels.jpg) | ![The Stats page with the yearly recap, a 14-day chart and habits](docs/screenshots/stats.jpg) |
| **My channels / My stations:** add your own links and playlists | **Stats:** a 14-day chart, streaks, favorites and more |
| ![The yearly recap: time tuned in, days, streak, countries and month by month](docs/screenshots/recap.jpg) | ![The globe with the countries you've tuned in to highlighted](docs/screenshots/globe-explored.jpg) |
| **Your year in WorldTV:** a recap of the year so far | **Countries explored**, highlighted on the globe |
| ![Settings, with its sections on the left and Playback open](docs/screenshots/settings.jpg) | ![The guide in Japanese](docs/screenshots/language.jpg) |
| **Settings,** grouped into sections | **14 menu languages**, with translated country names |
| ![Closed captions in full screen](docs/screenshots/captions.jpg) | ![Full-screen quick options, with stream health shown in a corner](docs/screenshots/options.jpg) |
| **Closed captions** when a channel includes them | **Full-screen options (`Hold OK` / `Menu`):** change channel, switch between a channel's streams, captions, quality, stream health, add stream, sleep timer, audio |
| ![Multi-view playing four live TV streams in a 2x2 grid](docs/screenshots/multiview.jpg) | ![The multi-view stream picker filtered to Sports channels from every country](docs/screenshots/stream-picker.jpg) |
| **Multi-view:** watch up to 4 channels at once, steer sound with `◀ ▲ ▼ ▶` | **Stream picker (`OK`):** swap any pane's channel, filtered by category and country |
| ![Full-screen radio Now Playing display with live track metadata](docs/screenshots/radio-playing.jpg) | ![Random picks from country picker with jump by letter](docs/screenshots/random-country.jpg) |
| **Radio Now Playing:** station logo, live song info, clock & OLED shift | **Random country picker:** pick any country, with `← →` jump by letter |
| ![Wi-Fi Backup and restore screen with LAN address and TV-to-TV sync](docs/screenshots/backup.jpg) | ![The update pop-up offering a newer version](docs/screenshots/update.jpg) |
| **Backup & restore:** download/upload over Wi-Fi or sync directly from another TV | **Updates** from inside the app |

## Features

### Watching and listening
- **Live TV:** thousands of public channels from the [iptv-org](https://github.com/iptv-org/iptv) community list, by country or category.
- **Radio:** every station in the [radio-browser.info](https://www.radio-browser.info) directory, tens of thousands in all. Big countries load in pages, so the first stations appear within a second or two while the rest fill in.
- **Live preview** in the guide; press OK again for full screen.
- **TV-style channel surfing:** in full screen, ↑/↓ or CH+/CH− change channel, with the channel name and details shown for a few seconds. Optionally skips broken streams automatically while surfing.
- **Full-screen quick options (`Hold OK` or `Menu`):** without leaving full screen, **change channel** with the same picker as multi-view (search, category and country filters, favorites, recent, by country), jump back to the **previous channel**, **switch stream** when a channel has several, change **audio track**, toggle **closed captions**, pick the video **quality** (Automatic or a fixed resolution), show **stream health**, **add a stream** (up to 4 at once), set a **sleep timer**, or favorite the channel.
- **Multi-view (up to 4 streams at once):** in full screen, hold `OK` (or press `Menu`) → **Add stream**, then select a channel in the picker. Repeat for a third or fourth stream. Channels already on screen are hidden. Press **Back** to cancel without adding a pane. In multi-view, open the same menu and choose **Layout** to switch between **Grid** (equal tiles) and **Focus** (one large stream on the left with the others stacked on the right). WorldTV remembers your layout. In Focus, select a side stream and choose **Put in main view** to enlarge it. **Watch this one full screen** keeps only the active stream, without reloading it. Captions and quality are set per stream. The active stream’s outline fades after a short pause. Press an arrow to reveal it again, then use `◀ ▲ ▼ ▶` to move sound and focus between streams, `OK` to open the floating stream picker (List, Favorites, Recent, By country, Search, Random) while the other streams keep playing — its **Category** and **Country** filters search every TV channel, on their own or together (all Sports channels, everything from Japan, or Sports in Argentina), `Hold OK` or `Menu` for options (add/remove streams, favorite, random), and `BACK` to exit keeping the active channel. In the picker, hold ↑ to jump to the top of the list. **Random** in the picker keeps its search, category and country; the Random settings fill in whatever the picker leaves open. Adaptive streams automatically cap to 540p when 3–4 streams run together, and broken panes automatically skip to working streams.
- **Radio "Now Playing" screen:** full-screen radio shows the station logo, live song/artist metadata (ICY/Shoutcast when broadcast), local clock and sleep timer countdown, with gentle pixel shift to protect OLED screens.
- **Sleep timer:** stop playback automatically after 15, 30, 45, 60 or 90 minutes, with a 1-minute warning and countdown badge.
- **Automatic backup streams:** if a channel has more than one stream, the next one is tried when the first fails or stalls. Pick one yourself with **Switch stream** in the full-screen options; the info bar shows which one is playing ("Stream 2 of 3").
- **Fewer endless spinners:** a stream that is still loading after 10 seconds is given up (change this with **Give up on a stream after**). With a longer wait chosen, WorldTV still moves on after about half of it when no data arrives at all. A stream that stalls or breaks after it has been playing (for example when its live playlist stops updating for a moment) is reloaded at the live edge, up to three times in three minutes, before WorldTV gives up.
- **Smoother live streams:** many live streams carry wrong clock stamps or number their programs inconsistently. WorldTV corrects both, so streams no longer stutter or jump when one program hands over to the next.
- **Stream health:** optional readings in a corner of each stream: playback state, resolution, frame rate, bitrate, codecs, audio, buffer, live delay, dropped frames and time spent buffering. Only values the stream reports are shown. Turn it on and pick the corner from the full-screen options or in Settings.
- **Closed captions:** shown over the picture when a channel's stream carries them (CEA-608/708 broadcast captions or subtitle tracks), larger in full screen. Off, on, or the same as the TV's own caption setting. The full-screen options offer the captions switch only on streams that have captions.
- **Resume:** the last channel starts again when you open the app (optionally straight in full screen).

### Finding things
- **🌍 Globe:** a 3D globe you steer with the arrow keys. Each press hops to the next country in that direction, and the globe turns and zooms to fit it, so even Malta or Luxembourg is easy to reach. Countries without channels are dimmed and skipped.
- **🔍 Search & browse (TV):** one page for finding channels. Type a name, or leave the box empty and browse. Chips under the box choose **All countries** or one country from a drop-down, and a category (News, Sports, Movies…) with a channel count on each. The search, country and category combine, for example "bbc" in News, or Sports in Argentina. Typing a country or category name offers it as a row; OK applies it as a filter. Recent searches appear as chips; hold OK on one to remove it, or clear them all in Settings. The keyboard opens only when you press OK on the search box.
- **Search (radio):** by station or country name. Countries appear above the stations; open one to see all its stations.
- Accents are ignored, and codes and common names work too ("uk", "usa", "u.s.a.", "gbr", "turkey", "holland", "deutschland"), as do English country names in any menu language.
- **Radio genres & broadcast language:** a radio country's list has genre chips (Rock, Jazz, Talk, Christian & gospel…) with counts. You can also filter lists and Random by **Broadcast language** in Settings.
- **Sort lists:** most popular (listener counts for radio, your own viewing for TV), most played by you, or A–Z.
- **★ Favorites** (hold OK to add or remove), **🕘 Recent** (the last channels and stations that actually played), **🎲 Random channel / Random station** (keeps picking until a stream plays — from every country, the one you're on, or a specific country you pick, and optionally narrowed to a TV category or radio genre in Settings; countries with only radio or only TV are marked in the list), and **🔥 Popular worldwide** for radio.

### Your own channels and stations
- **➕ My channels / My stations:** add a stream link (HLS `.m3u8`, `.mp3`, `.aac`…) or import a whole `.m3u` playlist, which brings in every channel with its name, logo and group. Radio `.pls` and `.m3u` files work too. Hold OK on one of your entries to remove it.

### Made for a remote
- **Full-width browsing:** the left menu folds away when you move into a list, so the list and a bigger preview fill the screen. Press ← to bring it back.
- **Nothing changes until you press OK:** moving through the menu only highlights entries; OK opens one, and → goes into the list already showing.
- **Straight to full screen and back:** → in a list goes full screen when something is playing, and ← in full screen returns to the menu.
- **On-screen help:** the keys listed under the preview change with where you are (menu, list, category chips, TV / Radio switch, search, My channels).
- **Clear cues:** solid blue marks what is active (TV or Radio, the chosen filter) and a ring marks where you are, so there is only ever one focus mark.
- **Hold ↑** in the menu to jump to the TV / Radio switch, or in a list to jump to its top.
- **Long names scroll** across when they don't fit, in lists, titles, Settings and the player.

### Stats, languages and updates
- **📊 Stats:**
  - a chart of the last 14 days, TV and radio stacked; your current and longest streak, daily average, and how your time splits between TV and radio
  - total and last-7-day time, and your most-watched channels and most-played stations: press OK on one to play it
  - **Countries explored:** how many, your top countries, and OK shows them all highlighted on the globe
  - **Your year in WorldTV:** time tuned in, days you tuned in, longest streak, month by month, busiest month and day, and the year's favorites
  - **Streams that failed most**, with how often (press OK to try one again)

  Kept only on the TV; clear them in Settings.
- **14 menu languages:** English, Español, Français, Deutsch, Português, Italiano, 中文（简体）, 日本語, 한국어, हिन्दी, Tiếng Việt, ไทย, Bahasa Indonesia, or the device language. Country names are translated for every country and the lists re-sort in the new language.
- **Backup, restore & TV-to-TV sync:** in **Settings → Backup & data → Backup & restore**, WorldTV starts a temporary local Wi-Fi page (protected by a per-session 6-digit PIN shown on the TV) so you can download or upload a `.json` backup of your Settings, Favorites, My channels/stations, Recent and Stats from a phone or computer — or sync directly from another TV on the same Wi-Fi by typing its IP address and PIN.
- **Updates:** WorldTV checks GitHub a few seconds after it opens and shows a pop-up when a newer version is out. **Check for updates** in Settings does the same on demand. The prompt shows the release notes when available. Use **▲ / ▼** to scroll, **◀ / ▶** to choose **Install now** or **Later**, and **OK** to confirm. Installing downloads the new version and hands it to Android's installer, which asks you to confirm (and, the first time, to allow WorldTV to install apps). Updates keep your settings, favorites, Recent, stats and your own channels.

## Install

One APK works on Google TV, Android TV and Amazon Fire TV. Every push to `main` builds it with GitHub Actions and publishes it under **Releases** as the version set in `app/build.gradle` (for example `v1.1.15`). The newest three versions are kept. The latest is always at the same link:

```
https://github.com/hcallen/WorldTV/releases/latest/download/WorldTV.apk
```

It also has a short form that's easier to type with a remote: **`aftv.news/4461597`**, or just the code **`4461597`** in the Downloader app.

Once WorldTV is installed, later versions can be installed from inside the app (see **Updates** above).

### A. Downloader app (easiest)

**Google TV / Android TV**
1. Settings → System → About → click **Android TV OS build** 7 times to turn on Developer options.
2. Install **Downloader** (by AFTVnews) from the Play Store.
3. Settings → Apps → Security & restrictions → **Unknown sources** → allow **Downloader**.
4. Open Downloader, enter **4461597**, and choose **Install**.

**Amazon Fire TV**
1. Install **Downloader** (by AFTVnews) from the Amazon Appstore.
2. Settings → My Fire TV → **Developer options** → **Install unknown apps** → turn on **Downloader**. If Developer options is missing: Settings → My Fire TV → **About** → click your device's name 7 times.
3. Open Downloader, enter **4461597**, and choose **Install**.

### B. From a computer with ADB

**TV on Ethernet (or Wi-Fi):**
1. On the TV, turn on ADB:
   - Google TV: Settings → System → Developer options → **USB debugging**. This also enables ADB over the network.
   - Fire TV: Settings → My Fire TV → Developer options → **ADB debugging**.
2. Find the TV's IP address: Settings → Network & Internet (Google TV) or Settings → My Fire TV → About → Network (Fire TV).
3. On the computer: `adb connect <tv-ip>:5555`, then accept the **Allow USB debugging?** prompt on the TV.
4. `adb install -r WorldTV.apk`

**TV on Wi-Fi, using wireless debugging:**
1. On the TV: Developer options → **Wireless debugging** → **Pair device with pairing code**.
2. `adb pair <tv-ip>:<pair-port>` (enter the code), then `adb connect <tv-ip>:<port>`.
3. `adb install -r WorldTV.apk`

### C. From a phone
Send the APK with "Send Files to TV" (installed on both phone and TV), then open it on the TV.

WorldTV appears in the TV's app row (on Fire TV, under **Your Apps & Games**). New versions install over the old one and keep your settings, favorites, Recent, stats and your own channels.

## Remote controls

| Where | Button | Action |
|---|---|---|
| Channel list | OK on a channel | Play it in the preview |
| | OK on the playing channel | Full screen |
| | → (while something plays) | Full screen |
| | Hold OK (or Menu / Bookmark) | Add or remove a favorite |
| | Hold OK in My channels / My stations | Remove the entry |
| | ↑ from the top of a list with chips | Jump to the chosen chip (← / → to pick, OK to filter, ↓ back to the list) |
| | Hold ↑ | Jump to the top of the list |
| | ← (at the left edge) or BACK | Bring back the left menu |
| Left menu | ↑ / ↓ | Move the highlight (the list on the right stays as it is) |
| | OK | Open the highlighted entry and go into its list |
| | → | Go into the list that's showing |
| | Hold ↑ | Jump to the TV / Radio switch; the menu highlight moves to its top (Favorites, Recent, My channels, Search & browse, Globe, Stats, Settings…) |
| | BACK | Exit WorldTV |
| TV / Radio switch | OK on 📺 TV or 📻 Radio | Switch mode |
| | ↑ / ↓ | Up to 🔍 / 🌍 beside the title, down to the menu |
| 🔍 / 🌍 (beside the title) | OK | Search & browse / open the globe. The remote's Search key opens the keyboard straight away |
| Search & browse | OK on the search box, type, then ✓ | Search; ↓ goes to the chips and results |
| | OK on a chip | All countries, a country from the ▾ drop-down, a category, or a recent search |
| | OK on a country or category row | Apply it as a filter (TV) or open the country (radio); BACK closes the country drop-down |
| My channels / My stations | OK on Add a channel / Add a station | Open the form: type the name, then the link, then Save. ✓ (Next) on the keyboard moves to the next field; on Fire TV, BACK closes the keyboard and moves on too |
| Globe | ◀ ▲ ▼ ▶ | Move to the next country in that direction |
| | OK / BACK | Open the selected country / close the globe |
| Settings | ↑ / ↓ in the section list | Show each section (Language, Start-up, Browsing, Random, Playback, Backup & data, About & updates) |
| | → or OK in the section list | Go into the section's settings |
| | OK or ← / → | Change the highlighted setting (OK on Random picks from opens the country picker; ← / → inside it jumps by letter). ← on other rows, or BACK, returns to the section list |
| Stats | ↑ / ↓ | Move between the rows you can select (the recap, channels, stations, Countries explored), scrolling through the rest |
| | OK | Play the channel or station; open the recap; show the countries on the globe |
| | BACK in the recap, or on the globe | Back to Stats |
| Settings (section list), Stats | BACK | Close the page |
| Update pop-up | ← / →, OK | Pick Install now or Later; BACK is Later |
| Full screen | ↑ / ↓, CH+ / CH− | Previous / next channel |
| | OK, → | Show / hide channel info |
| | Hold OK (or Menu) | Open options (add stream, change channel, switch stream, captions, quality, random channel, stream health, previous channel, audio track, sleep timer, favorite) |
| | Last channel / ⏮ (on remotes that have them) | Previous channel |
| | Bookmark (on remotes that have it) | Add or remove a favorite |
| | ← | Back to the guide, with the menu open |
| | BACK | Back to the guide, in the list |
| Multi-view (2–4 streams) | ◀ ▲ ▼ ▶ | Reveal the active stream, then move sound and focus between streams |
| | OK | Open the stream picker for the active stream (List, Favorites, Recent, By country, Search, Random). ↓ from the search box reaches the **Category** and **Country** filters: OK shows the choices with channel counts |
| | Hold OK (or Menu) | Open options for the active stream (add stream, change channel, watch this one full screen, remove, layout, captions, quality, random, stream health, favorite) |
| | CH+ / CH− | Change the channel on the active stream |
| | BACK | Exit multi-view (keeps the active stream in full screen) |
| Anywhere | Play/Pause | Stop / resume |

## Settings

Open **⚙ Settings** near the top of the left menu (hold ↑ in the menu, then ↓ a few times). Settings are grouped into sections, listed on the left; the chosen section's settings show on the right.

| Setting | Choices | Default |
|---|---|---|
| **Language** | | |
| Menu language | Device language, or one of the 14 languages above | Device language |
| **Start-up** | | |
| Start in | Last used, TV, Radio | Last used |
| Resume the last channel | On, Off | On |
| Start in full screen (when resuming) | On, Off | Off |
| **Browsing** | | |
| Fold the menu while browsing | On, Off | On |
| Hide region-locked TV channels | On, Off | Off |
| Hide streams that failed (didn't play the last time; tried again after a week. Favorites, Recent and your own channels always show everything) | On, Off | Off |
| Broadcast language (only show and pick channels or stations in this language; Favorites, Recent and your own channels always show everything) | Any, or 34 broadcast languages | Any |
| Sort lists | Most popular, Most played by you, A–Z | Most popular |
| Recently played (how many Recent shows, for TV and for radio) | Off, 5, 10, 20, 50 | 10 |
| **Random** | | |
| Random picks from | All countries, The country you're on, or any specific country (press OK to pick) | All countries |
| Random TV category | Any, or any TV category (Animation, Movies, News, Sports…) | Any |
| Random radio genre | Any, or any radio genre (Rock, Jazz, News, Talk…) | Any |
| **Playback** | | |
| Sound in the preview | On, Off (sound only in full screen) | On |
| Closed captions | Same as the TV, On, Off | Same as the TV |
| Stream health | Hidden, Shown | Hidden |
| Stream health position | Top left, Top right, Bottom left, Bottom right | Top right |
| Give up on a stream after (the longest wait while a stream loads; with nothing arriving, about half as long) | 10, 15, 25, 40 seconds | 10 seconds |
| Channel info in full screen | 3, 5, 10 seconds | 5 seconds |
| Skip broken channels while surfing | On, Off | On |
| Sleep timer | Off, 15, 30, 45, 60, 90 minutes | Off |
| **Backup & data** | | |
| Backup & restore | Local Wi-Fi download/upload & TV-to-TV sync | |
| Refresh lists (how often the TV and radio lists are downloaded again) | Every 6 or 12 hours, daily, every 3 days, weekly | Weekly |
| Refresh lists now | Press OK: downloads the latest lists straight away | |
| Clear favorites / Clear stats / Clear recently played / Clear recent searches | Press OK twice | |
| **About & updates** | | |
| Check for updates | Press OK to check; OK again installs a newer version | |

## Build it yourself

Requirements: JDK 17 and the Android SDK (platform 35, build tools 35.0.0).

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # path to your Android SDK
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

Or open the folder in Android Studio and choose **Build → Build APK(s)**.

To sign with your own release key, create `~/.config/worldtv-signing/keystore.properties` (see **Notes** below). If you fork this repository, add your own key as the two repository secrets so GitHub Actions can publish releases, and point `UPDATE_API` in `MainActivity.java` at your repository.

## Project layout

```
app/src/main/java/app/worldtv/
  MainActivity.java     guide UI, playback, remote handling, search & browse, settings, stats page, updates
  GlobeView.java        3D globe (orthographic projection drawn on a Canvas)
  I18n.java             menu languages: European translations, translated country names, search aliases
  I18nAsia.java         Chinese, Japanese, Korean, Hindi, Vietnamese, Thai and Indonesian translations
  TvRepository.java     iptv-org channel list: download, cache, group by country/category
  RadioRepository.java  radio-browser.info client, paged loading
  Favorites.java, Recents.java, Customs.java, Stats.java, BackupServer.java
                        favorites, recently played, your own channels (and playlist import), watch time, Wi-Fi backup/sync
  StreamHealth.java     stream health readings and corner placement
  StallWatch.java       when to keep waiting, reload or give up on a buffering stream
  ArrowText.java        lines ← → ↑ ↓ up with the text around them
  PlaylistRepair.java   fixes live playlists' clock stamps and program numbering
  StreamOptions.java, SplitOutline.java, MultiLayout.java
                        per-stream captions and quality, the multi-view outline and layouts
  Channel.java, Group.java, Http.java, ImageLoader.java, Util.java
app/src/main/assets/countries.json   simplified country borders for the globe
docs/screenshots/                    images used in this README
.github/workflows/build.yml          builds the APK, publishes a release, keeps the newest three
```

## Notes

- **Signing:** releases are signed with a private key that is not in this repository. GitHub Actions gets it from the repository secrets `WORLDTV_KEYSTORE_BASE64` (the PKCS12 keystore, base64-encoded) and `WORLDTV_KEYSTORE_PASSWORD`, and refuses to publish without them. Local builds read `~/.config/worldtv-signing/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without a key, release builds fall back to the standard Android debug key: they install fine, but not over a copy signed with the release key.
- **Versions:** each release raises `versionName` by one small step (1.1.14 → 1.1.15) and `versionCode` by 1. Pushing without changing the version replaces that version's release.
- **Your data stays on the TV:** settings, favorites, Recent, stats and your own channels are stored on the device and survive updates. Nothing about you is sent anywhere; the network is used only for the channel lists, channel logos, the streams themselves, the update check on GitHub, and, only while **Backup & restore** is open, a page on your home Wi-Fi (or the other TV you sync from).
- **Country names** follow the data sources, which use current official names (for example Türkiye and Czechia). Search also accepts the familiar names ("turkey", "czech republic").
- **Translations** live in [`I18n.java`](app/src/main/java/app/worldtv/I18n.java) and [`I18nAsia.java`](app/src/main/java/app/worldtv/I18nAsia.java); corrections are welcome.
- **Lists** are cached and downloaded again once a week by default (Settings → **Refresh lists**). **Refresh lists now** in Settings, or **Refresh** at the bottom of the menu, fetches them straight away.

## Credits

- TV channels: [iptv-org/iptv](https://github.com/iptv-org/iptv) and the [iptv-org API](https://github.com/iptv-org/api)
- Radio stations: [radio-browser.info](https://www.radio-browser.info)
- Country borders: [Natural Earth](https://www.naturalearthdata.com) 1:50m admin-0 countries (public domain), simplified for the globe
- Country names in other languages: Android's built-in locale data (CLDR)
- Playback: [AndroidX Media3 / ExoPlayer](https://developer.android.com/media/media3)

## License

WorldTV is released under the [PolyForm Noncommercial License 1.0.0](LICENSE.md). You're free to use, study, change and share it for any noncommercial purpose; selling it or using it commercially isn't permitted. The channel and station lists, logos and streams belong to their respective owners and sources (see **Credits**).
