# WorldTV

**Free live TV and radio from around the world, built for TV remotes: Google TV, Android TV and Amazon Fire TV.**

> **Roku TV user?** There is a separate native BrightScript/SceneGraph Roku build at **[hcallen/WorldTV-Roku](https://github.com/hcallen/WorldTV-Roku)**.

WorldTV is a lightweight Android TV app, inspired by Famelack, that plays public live TV channels and internet radio stations from every country. Search and browse by country and category, spin a 3D globe, or add your own stream links and playlists.

WorldTV hosts no video or audio; it only plays publicly listed streams. Some channels will be offline or blocked in your region.

![Search & browse showing Outdoor channels in the United States, with country, category and language filters, a live preview and the on-screen key hints](docs/screenshots/guide.jpg)

<table>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/globe.jpg" alt="The 3D globe, with the United States selected and the filters above it" width="100%"><br><b>Globe:</b> the arrow keys hop from country to country</td>
<td width="50%" valign="top"><img src="docs/screenshots/globe-zoom.jpg" alt="The globe zoomed in on Finland, with only countries that have News channels lit" width="100%"><br>It zooms in to fit the country; hold ▲ for filters, here News</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/tv-guide.jpg" alt="The Guide: channels down the side and their programs along a time line, with the one on now part filled in" width="100%"><br><b>Guide:</b> what's on now, how far along it is, and what's next</td>
<td width="50%" valign="top"><img src="docs/screenshots/tv-guide-later.jpg" alt="The Guide moved on to programs later in the day" width="100%"><br>◀ ▶ goes through the programs, up to three days ahead if you choose</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/search.jpg" alt="Searching for “japan”: the country Japan above matching channels, with country, category and language filters" width="100%"><br><b>Search &amp; browse:</b> a country above matching channels, narrowed by country, category and language</td>
<td width="50%" valign="top"><img src="docs/screenshots/radio.jpg" alt="Radio Search &amp; browse with France and Jazz chosen in the filters" width="100%"><br><b>Radio:</b> browse by country, genre or language</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/menu.jpg" alt="The left menu, with Search &amp; browse focused" width="100%"><br><b>Menu:</b> the TV / Radio switch has its own row; 🔍 and 🌍 sit beside the title</td>
<td width="50%" valign="top"><img src="docs/screenshots/streams.jpg" alt="Choosing which of a channel&#x27;s streams to watch, each with its name and quality" width="100%"><br><b>Several streams?</b> Choose the one you want</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/my-channels.jpg" alt="My channels, with an Add a channel row and channels imported from a playlist" width="100%"><br><b>My channels / My stations:</b> add your own links and playlists</td>
<td width="50%" valign="top"><img src="docs/screenshots/stats.jpg" alt="The Stats page with the yearly recap, a 14-day chart and habits" width="100%"><br><b>Stats:</b> a 14-day chart, streaks, countries and more</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/recap.jpg" alt="The yearly recap: time tuned in, days, streak, countries and month by month" width="100%"><br><b>Your year in WorldTV:</b> a recap of the year so far</td>
<td width="50%" valign="top"><img src="docs/screenshots/globe-explored.jpg" alt="The countries you&#x27;ve tuned in to, listed beside the globe with their ranks" width="100%"><br><b>Countries explored:</b> ▲ ▼ turns the globe; TV, radio or both</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/settings.jpg" alt="Settings, with its sections on the left and Playback open" width="100%"><br><b>Settings,</b> grouped into sections</td>
<td width="50%" valign="top"><img src="docs/screenshots/language.jpg" alt="Search &amp; browse in Japanese" width="100%"><br><b>14 menu languages</b>, with translated country names</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/captions.jpg" alt="Closed captions in full screen" width="100%"><br><b>Closed captions</b> when a channel includes them</td>
<td width="50%" valign="top"><img src="docs/screenshots/options.jpg" alt="Full-screen options over a test stream with captions, with stream health shown in a corner" width="100%"><br><b>Full-screen options (<code>Hold OK</code> / <code>Menu</code>):</b> add a stream, change channel, switch stream, groups, captions, quality, stream health and more</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/multiview.jpg" alt="Multi-view playing four live TV streams in a 2x2 grid" width="100%"><br><b>Multi-view:</b> watch up to 4 channels at once, steer sound with <code>◀ ▲ ▼ ▶</code></td>
<td width="50%" valign="top"><img src="docs/screenshots/stream-picker.jpg" alt="Change channel for one stream in multi-view, filtered to Sports channels from every country" width="100%"><br><b>Change channel (<code>OK</code>):</b> swap any stream in multi-view, with the same search and filters</td>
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
- **Live TV:** thousands of public channels from the [iptv-org](https://github.com/iptv-org/iptv) community list, by country or category.
- **Radio:** every station in the [radio-browser.info](https://www.radio-browser.info) directory, tens of thousands in all. Big countries load in pages, so the first stations appear within a second or two while the rest fill in.
- **Live preview** in the guide; press ▶ for full screen.
- **TV-style channel surfing:** in full screen, ▲/▼ or CH+/CH− change channel, with the channel name and details shown for a few seconds. Broken channels are skipped while surfing (you can turn this off).
- **Full-screen options (`Hold OK` or `Menu`):** **add a stream** (up to 4 at once), **change channel** with the same search, filters, groups and recent list as the guide, **switch stream**, put the channel in a **group**, go back to the **previous channel**, set the **sleep timer**, and choose **captions**, **quality**, **audio track** and **stream health**. BACK goes back one screen at a time.
- **Multi-view (up to 4 streams at once):** in full screen, hold `OK` → **Add stream** and pick a channel; repeat for a third and fourth.
  - `◀ ▲ ▼ ▶` moves the sound and the outline between streams, `OK` changes the channel of the active one, and `BACK` keeps only the active stream, without reloading it.
  - **Layout** switches between **Grid** (equal tiles) and **Focus** (one large stream with the others beside it). **Put in main view** enlarges a side stream.
  - Each stream has its own captions and quality. With several on screen, WorldTV plays a lower quality of the same stream where there is one, and goes back up if that doesn't work.
- **Radio "Now Playing" screen:** full-screen radio shows the station logo, live song/artist metadata (ICY/Shoutcast when broadcast), local clock and sleep timer countdown, with gentle pixel shift to protect OLED screens.
- **Sleep timer:** stop playback automatically after 15, 30, 45, 60 or 90 minutes, with a 1-minute warning and countdown badge.
- **Channels with several streams:** they can carry different programs or languages, so WorldTV asks which one to play each time you choose the channel (even the one already playing), with each one's name and quality. Your pick plays in the preview. While it plays, the info shown with OK names the stream on screen. Change it later with **Switch stream**. If a stream fails, the next one is tried, starting with those that worked the last time. Failed ones are marked, or left out of the choices and the count with **Hide streams that failed** on.
- **Fewer endless spinners:** a stream that is still loading after 15 seconds is given up (change this with **Give up on a stream after**). With the default or a longer wait, WorldTV moves on sooner when no data arrives at all: after 12 seconds, or half the wait if that is longer. A stream that stalls or breaks after it has been playing (for example when its live playlist stops updating for a moment) is reloaded at the live edge, up to three times in three minutes, before WorldTV gives up. The same happens when the picture freezes while the sound goes on.
- **Smoother live streams:** many live streams carry wrong clock stamps or number their programs inconsistently. WorldTV corrects both, so streams no longer stutter or jump when one program hands over to the next.
- **Stream health:** optional readings in a corner of each stream: playback state, resolution, frame rate, bitrate, codecs, audio, buffer, live delay, dropped frames and time spent buffering. Only values the stream reports are shown. Turn it on and pick the corner from the full-screen options or in Settings.
- **Closed captions:** shown over the picture when a channel's stream carries them (CEA-608/708 broadcast captions or subtitle tracks), larger in full screen. Off, on, or the same as the TV's own caption setting. The full-screen options offer the captions switch only on streams that have captions.
- **Opens where you left off:** the same list, channel, and multi-view streams. Or choose to start in TV or Radio.

### Finding things
- **🌍 Globe:** a 3D globe you steer with the arrow keys. Each press hops to the next country in that direction, and the globe turns and zooms to fit it, so even Malta or Luxembourg is easy to reach. Countries without channels are dimmed and skipped. Hold **▲** to reach the filters at the top: the country follows the globe (choose one and the globe turns to it), and a category or broadcast language lights up only the countries that have some.
- **📅 Guide (TV):** a full-screen program guide. Channels run down the side and their programs along a time line, with the part already shown filled in. The highlighted program's full title, times and minutes left are at the top, beside a small picture of what's playing. Filter it by country, category and language. OK plays the channel in the preview and OK again opens it in full screen; leaving full screen brings you back to where you were. Only streams with a published program guide are listed, about one channel in ten, most of them from the United States.
- **🔍 Search & browse (TV):** type a name, or leave the box empty and browse. Narrow the list by country, category and broadcast language, each with channel counts, in any combination: "bbc" in News, or Sports in Argentina. Typing a country or category name offers it as a filter. **Clear** empties the search box and every filter at once. Recent searches are in a drop-down; hold OK on one to remove it. The keyboard opens only when you press OK on the search box.
- **Search (radio):** by station or country name. Countries appear above the stations; open one to see all its stations.
- Accents are ignored, and codes and common names work too ("uk", "usa", "u.s.a.", "gbr", "turkey", "holland", "deutschland"), as do English country names in any menu language.
- **Radio genres & broadcast language:** choose a country and a genre such as Rock, Jazz or Talk. Choose **Broadcast language** in Search & browse or the playback picker. Filters persist between sessions, including radio genres by country.
- **Sort lists:** most popular (listener counts for radio, your own viewing for TV), most played by you, or A–Z.
- **📁 Groups:** hold OK on a channel or station to put it in one or more groups. A group remembers which of a channel's streams you added.
- **🕘 Recent:** the last channels and stations that actually played, five of each by default.
- **🎲 Random:** plays something from the list you're looking at, with its search and filters, and keeps picking until a stream plays.
- **TV and Radio** share the same menu, starting with Search & browse (the Guide is for TV only). Radio shows popular stations worldwide when no country or search is selected. Country and genre choices are in the filters above the results.

### Your own channels and stations
- **➕ My channels / My stations:** add a stream link (HLS `.m3u8`, `.mp3`, `.aac`…) or import a whole `.m3u` playlist, which brings in every channel with its name, logo and group. Radio `.pls` and `.m3u` files work too. Hold OK on one of your entries to remove it. You can also add them on the companion website, where typing is easier.

### Made for a remote
- **Full-width browsing:** the left menu folds away when you move into a list, so the list and a bigger preview fill the screen. Press ◀ to bring it back.
- **Nothing changes until you press OK:** moving through the menu only highlights entries; OK opens one, and ▶ goes into the list already showing.
- **Straight to full screen and back:** ▶ in a list goes full screen when something is playing, and ◀ returns to the list. ◀ again opens the menu.
- **On-screen help:** the keys listed under the preview change with where you are (menu, list, category chips, TV / Radio switch, search, My channels).
- **Playback badges** show the selected stream number, quality, region lock and sleep timer when available. They disappear with the controls.
- **Remote navigation** remembers your highlighted row when you move between the menu, channel list and preview or switch tabs in Change channel.
- **Clear cues:** solid blue marks what is active (TV or Radio, the chosen filter) and a ring marks where you are, so there is only ever one focus mark.
- **Hold ▲** in the menu to jump to the TV / Radio switch, or in a list to jump to its top.
- **Long names scroll** across when they don't fit, in lists, titles, Settings and the player.

### Stats, languages and updates
- **📊 Stats:**
  - a chart of the last 14 days, TV and radio stacked; your current and longest streak, daily average, and how your time splits between TV and radio
  - total and last-7-day time, and your most-watched channels and most-played stations: press OK on one to play it. Each stream of a channel is counted by itself
  - **Countries explored:** how many, your top countries, and OK shows them on the globe, ranked by combined TV and radio time. ▲ / ▼ goes through the list and turns the globe, and ▲ from the top chooses TV, radio or both; OK lists every stream and station you played in that country, and OK on one plays it
  - **Your year in WorldTV:** time tuned in, days you tuned in, longest streak, month by month, busiest month and day, and what you played most
  - **Streams that failed most**, with how often (press OK to try one again)

  Stats are stored on the TV. You can view them from the companion website and clear them in Settings.
- **14 menu languages:** English, Español, Français, Deutsch, Português, Italiano, 中文（简体）, 日本語, 한국어, हिन्दी, Tiếng Việt, ไทย, Bahasa Indonesia, or the device language. Country names are translated for every country and the lists re-sort in the new language.
- **Companion website:** while WorldTV is open, go to the address shown in **Settings → About & updates** (`http://<TV address>:8765/worldtv`) on a phone or computer on your home network. See your TV and radio stats, yearly recap, groups and Recent. Select a chart bar to see the times for one day or month. Change every setting, add your own channels and stations, download or restore a backup, and export diagnostics (crash reports, device information and a playback log with channel names, but never stream addresses).
- **Sync with another TV:** open **Backup & sync** on the companion website or **Sync & data** on the TV. Choose a TV on your home network and which setup to copy. The destination’s settings, groups, channels, Recent and stats are replaced. Choose **Allow** or **Decline** on the other TV before anything is copied.
- **Updates:** WorldTV checks GitHub a few seconds after it opens and shows a pop-up when a newer version is out. **Check for updates** in Settings does the same on demand. The prompt shows the release notes when available. Use **▲ / ▼** to scroll, **◀ / ▶** to choose **Install now** or **Later**, and **OK** to confirm. Installing downloads the new version and hands it to Android's installer, which asks you to confirm (and, the first time, to allow WorldTV to install apps). Updates keep your settings, groups, Recent, stats and your own channels.

## Install

One APK works on Google TV, Android TV and Amazon Fire TV. Every push to `main` builds it with GitHub Actions and publishes it under **Releases** as the version set in `app/build.gradle` (for example `v1.2.3`). The newest three versions are kept. The latest is always at the same link:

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

WorldTV appears in the TV's app row (on Fire TV, under **Your Apps & Games**). New versions install over the old one and keep your settings, groups, Recent, stats and your own channels.

## Remote controls

| Where | Button | Action |
|---|---|---|
| Channel list | OK on a channel | Play it in the preview |
| | ▶ (while something plays) | Full screen |
| | Hold OK (or Menu / Bookmark) | Add the channel to groups or remove it |
| | Hold OK in My channels / My stations | Remove the entry |
| | ▲ from the top of a list with chips | Jump to the chosen chip (◀ / ▶ to pick, OK to filter, ▼ back to the list) |
| | Hold ▲ | Jump to the top of the list |
| | ◀ (at the left edge) or BACK | Bring back the left menu |
| Left menu | ▲ / ▼ | Move the highlight (the list on the right stays as it is) |
| | OK | Open the highlighted entry and go into its list |
| | ▶ | Go into the list that's showing |
| | Hold ▲ | Jump to the TV / Radio switch; the menu highlight moves to its top (Search & browse, Groups, Recent, My channels, Guide, Globe, Stats, Settings…) |
| | BACK | Exit WorldTV |
| TV / Radio switch | OK on 📺 TV or 📻 Radio | Switch mode |
| | ▲ / ▼ | Up to 🔍 / 🌍 beside the title, down to the menu |
| 🔍 / 🌍 (beside the title) | OK | Search & browse / open the globe. The remote's Search key opens the keyboard straight away |
| Search & browse | OK on the search box, type, then ✓ | Search; ▼ goes to the chips and results |
| | OK on a chip | Choose a country, category or language, **Clear** the search and filters, or repeat a recent search |
| | OK on a country or category row | Apply it as a filter (TV) or open the country (radio); BACK closes the country drop-down |
| My channels / My stations | OK on Add a channel / Add a station | Open the form: type the name, then the link, then Save. ✓ (Next) on the keyboard moves to the next field; on Fire TV, BACK closes the keyboard and moves on too |
| Guide | ▲ / ▼ | Previous / next channel |
| | ◀ / ▶ | Previous / next program |
| | OK | Play the channel in the preview. OK again opens it in full screen; ◀ or BACK there returns to the Guide |
| | ▲ on the first channel | Go to the filters (country, category, language) |
| | Hold OK / Hold ▲ | Add the channel to groups or remove it / jump to the first channel |
| | BACK | Close the Guide |
| Globe | ◀ ▲ ▼ ▶ | Move to the next country in that direction |
| | Hold ▲ | Go to the filters (country, category, language); ◀ ▶ between them, OK to change one, ▼ or BACK back to the globe |
| | OK / BACK | Open the selected country / close the globe |
| Globe from Stats | ▲ / ▼ | Next country you've tuned in to; the globe turns to it |
| | OK / BACK | What you played there (OK plays one) / back to Stats |
| Settings | ▲ / ▼ in the section list | Show each section (Language, Start-up, Browsing, Playback, Sync & data, About & updates) |
| | ▶ or OK in the section list | Go into the section's settings |
| | OK | Change the highlighted setting, or open its list of choices. ◀ or BACK returns to the section list |
| Stats | ▲ / ▼ | Move between the rows you can select (the recap, channels, stations, Countries explored), scrolling through the rest |
| | OK | Play the channel or station; open the recap; show the countries on the globe |
| | BACK in the recap, or on the globe | Back to Stats |
| Settings (section list), Stats | BACK | Close the page |
| Update pop-up | ◀ / ▶, OK | Pick Install now or Later; BACK is Later |
| Full screen | ▲ / ▼, CH+ / CH− | Previous / next channel |
| | OK, ▶ | Show / hide channel info |
| | Hold OK (or Menu) | Open options (add stream, change channel, switch stream, groups, captions, quality, stream health, previous channel, audio track, sleep timer) |
| | Last channel / ⏮ (on remotes that have them) | Previous channel |
| | Bookmark (on remotes that have it) | Add the channel to groups or remove it |
| | ◀ or BACK | Back to the list |
| Multi-view (2–4 streams) | ◀ ▲ ▼ ▶ | Reveal the active stream, then move sound and focus between streams |
| | OK | Change the active stream's channel (Search & browse, Groups, Recent, Random) |
| | Hold OK (or Menu) | Open options for the active stream (add stream, change channel, switch stream, groups, watch this one full screen, remove, layout, captions, quality, stream health) |
| | CH+ / CH− | Change the channel on the active stream |
| | BACK | Exit multi-view (keeps the active stream in full screen) |
| Anywhere | Play/Pause | Stop / resume |

## Settings

Open **⚙ Settings** near the top of the left menu (hold ▲ in the menu, then ▼ a few times). Settings are grouped into sections, listed on the left; the chosen section's settings show on the right.

| Setting | Choices | Default |
|---|---|---|
| **Language** | | |
| Menu language | Device language, or one of the 14 languages above | Device language |
| **Start-up** | | |
| Start in | Where you left off, TV, Radio | Where you left off |
| **Browsing** | | |
| Sort lists | Most popular, Most played by you, A–Z | Most popular |
| Recently played (how many Recent shows, for TV and for radio) | Off, 5, 10, 20, 50 | 5 |
| Hide region-locked TV channels | On, Off | Off |
| Hide streams that failed (channels and stations that didn't play the last time, with any of their streams, and single streams of a channel that has others. They leave the list when you play something else and are tried again after a week. Groups, Recent and your own channels always show everything) | On, Off | Off |
| Clear failed streams (brings the hidden ones back) | Press OK twice | |
| **Playback** | | |
| Sound in the preview | On, Off (sound only in full screen) | On |
| Closed captions | Same as the TV, On, Off | Same as the TV |
| Sleep timer | Off, 15, 30, 45, 60, 90 minutes | Off |
| Channel info in full screen | 3, 5, 10 seconds | 5 seconds |
| Skip broken channels while surfing | On, Off | On |
| Give up on a stream after (the longest wait while a stream loads; with nothing arriving at all, it can give up sooner) | 10, 15, 25, 40 seconds | 15 seconds |
| Stream health | Hidden, Shown | Hidden |
| Stream health position | Top left, Top right, Bottom left, Bottom right | Top right |
| **Sync & data** | | |
| Sync with another TV | Press OK: copy your setup to or from another TV on your home network | |
| Refresh lists (how often the TV and radio lists are downloaded again) | Every 6 or 12 hours, daily, every 3 days, weekly | Weekly |
| Download the guide ahead (how far ahead the Guide lists programs; some channels publish less) | 6 or 12 hours, 1, 2 or 3 days | 1 day |
| Refresh lists now | Press OK: downloads the latest lists straight away | |
| Delete all groups / Clear stats / Clear recently played / Clear recent searches | Press OK twice | |
| **About & updates** | | |
| Check for updates | Press OK to check; OK again installs a newer version | |
| Companion website | Shows the address to open on a phone or computer | |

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
  Guide.java, GuideTimeline.java
                        program guide: where each stream's listings are, loading them, the time line
  GlobeView.java        3D globe (orthographic projection drawn on a Canvas)
  I18n.java             menu languages: European translations, translated country names, search aliases
  I18nAsia.java         Chinese, Japanese, Korean, Hindi, Vietnamese, Thai and Indonesian translations
  TvRepository.java     iptv-org channel list: download, cache, group by country/category
  RadioRepository.java  radio-browser.info client, paged loading
  ChannelGroups.java, Recents.java, Customs.java, Stats.java
                        groups, recently played, your own channels (and playlist import), watch time
  SettingsModel.java    the settings as the companion website shows them, from the app's own definition
  BackupServer.java, CompanionPage.java, BackupRestore.java, TvSync.java
                        companion website, backups, sync between TVs
  Diagnostics.java      playback log, crash reports and device information for export
  StreamHealth.java     stream health readings and corner placement
  StallWatch.java       when to keep waiting, reload or give up on a stream that buffers or freezes
  WholePictures.java    joins pictures some broadcasts send in two parts, which froze MediaTek TVs
  ArrowText.java, KeyHints.java
                        lines ▲ ▼ ◀ ▶ up with the text around them, draws the remote's keys in hints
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
- **Versions:** each release raises `versionName` (by one small step, or a larger one for a big update) and `versionCode` by 1. Pushing without changing the version replaces that version's release.
- **Privacy** — WorldTV stores settings, groups, Recent, stats and your channels on the TV. It connects to channel directories, logo and stream providers, and GitHub for updates. The Guide downloads program listings from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io while you use it. Radio searches go to radio-browser.info. While WorldTV is open, anyone on your home network can use the companion website without a PIN, including viewing stats and Recent, changing settings and downloading backups. TV-to-TV sync requires approval on the other TV.
- **Country names** follow the data sources, which use current official names (for example Turkiye and Czechia). Search also accepts the familiar names ("turkey", "czech republic").
- **Translations** live in [`I18n.java`](app/src/main/java/app/worldtv/I18n.java) and [`I18nAsia.java`](app/src/main/java/app/worldtv/I18nAsia.java); corrections are welcome.
- **Lists** are cached and downloaded again once a week by default (Settings → **Refresh lists**). **Refresh lists now** in Settings, or **Refresh** at the bottom of the menu, fetches them straight away.

## Credits

- TV channels: [iptv-org/iptv](https://github.com/iptv-org/iptv) and the [iptv-org API](https://github.com/iptv-org/api)
- Radio stations: [radio-browser.info](https://www.radio-browser.info)
- Program guide: [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz) and [epg.kanya.io](https://epg.kanya.io), found through the iptv-org API
- Country borders: [Natural Earth](https://www.naturalearthdata.com) 1:50m admin-0 countries (public domain), simplified for the globe
- Country names in other languages: Android's built-in locale data (CLDR)
- Playback: [AndroidX Media3 / ExoPlayer](https://developer.android.com/media/media3)

## License

WorldTV is released under the [PolyForm Noncommercial License 1.0.0](LICENSE.md). You're free to use, study, change and share it for any noncommercial purpose; selling it or using it commercially isn't permitted. The channel and station lists, logos and streams belong to their respective owners and sources (see **Credits**).
