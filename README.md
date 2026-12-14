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
<td width="50%" valign="top"><img src="docs/screenshots/language.jpg" alt="Search &amp; browse in Japanese" width="100%"><br><b>13 menu languages</b>, with translated country names</td>
</tr>
<tr>
<td width="50%" valign="top"><img src="docs/screenshots/captions.jpg" alt="Closed captions in full screen" width="100%"><br><b>Closed captions</b> when a channel includes them</td>
<td width="50%" valign="top"><img src="docs/screenshots/options.jpg" alt="Full-screen options over a test stream with captions, with stream health shown in a corner" width="100%"><br><b>Full-screen options (<code>Hold OK</code> / <code>Menu</code>):</b> add a stream, change channel, quality, captions, switch stream, groups, stream health and more</td>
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
- **Live TV:** thousands of public channels from [iptv-org](https://github.com/iptv-org/iptv).
- **Radio:** tens of thousands of stations from [radio-browser.info](https://www.radio-browser.info), with song info when the station sends it.
- **Live preview:** Press OK to preview a channel or station. Press OK again or ▶ for full screen.
- **Channel surfing:** ▲ / ▼ or CH+ / CH− in full screen, skipping broken channels.
- **Multi-view:** up to 4 channels at once, as a grid or with one large. Sound follows the one you select.
- **Several streams per channel:** choose which one to play, and switch at any time.
- **Automatic recovery:** stalled or frozen streams are reloaded, and failed ones are replaced by the channel's next stream.
- **Hide streams that failed:** leave out what didn't work the last time.
- **Closed Captions** lets you change text size and placement while watching or in Settings.
- **Quality and audio track** can be changed while watching when the stream offers a choice.
- **Automatic quality** adapts to the connection and steps down after buffering when possible. Choose a resolution or bitrate under Quality to set it manually.
- **Even volume** (optional): loud and quiet channels and stations play at about the same volume.
- **Sleep timer:** stops playback after 15 to 90 minutes.
- **Stream health:** optional resolution, bitrate, buffer and other readings in a corner you choose, while watching or in Settings.
- **Opens where you left off,** or always in TV or Radio.

### Finding things
- **🔍 Search & browse:** by name, country, category and broadcast language, in any combination.
- **Filter counts:** each country, category and radio genre shows how many channels or stations it would list.
- **📅 Guide (TV)** shows what’s on now and next, with program descriptions when available. Full-screen channel info also shows the current program’s description and stays up long enough to read it.
- **Guide filters** show only channels with current or upcoming listings. Counts update as schedules load.
- **🌍 Globe:** hop from country to country on a 3D globe, with the same filters.
- **📁 Groups:** sort channels and stations into your own lists.
- **🕘 Recent:** the last channels and stations you played.
- **🎲 Random:** plays something from the list you're looking at.
- **➕ My channels / My stations:** add stream links or import whole `.m3u` playlists.
- **Sorting:** most popular, most played by you, or A–Z.

### Made for a remote
- **Key hints** on screen show what each button does where you are.
- **Update progress:** a small pop-up shows while the channel list, stations, guide or app is updating, never over full-screen video.
- **Nothing changes by accident:** moving only highlights; OK chooses.
- **More room for the list:** the menu folds away while you browse.

### Stats, languages and more
- **📊 Stats:** a 14-day chart, streaks, most-played channels, countries explored and a recap of your year, all kept on the TV.
- **13 menu languages:** English, Español, Français, Deutsch, Português, Italiano, 中文（简体）, 日本語, 한국어, हिन्दी, Tiếng Việt, ไทย and Bahasa Indonesia.
- **Companion website:** stats, groups, settings, your own channels and backups, from a phone or computer on your home network. The address is in **Settings → About & updates**.
- **Sync with another TV:** copy your whole setup to or from another TV on your home network, once the other TV allows it.
- **Updates:** WorldTV tells you when a new version is out and installs it when you choose. Your settings and lists are kept.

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
| Channel list | OK on a channel or station | Play it in the preview. Press OK again on the same stream for full screen |
| | ▶ (while something plays) | Full screen |
| | Hold OK (or Menu / Bookmark) | Add the channel to groups or remove it |
| | Hold OK in My channels / My stations | Remove the entry |
| | ▲ from the top of a list with chips | Jump to the chosen chip (◀ / ▶ to pick, OK to filter, ▼ back to the list) |
| | Hold ▲ | Jump to the top of the list |
| | ◀ (at the left edge) or BACK | Bring back the left menu |
| Left menu | ▲ / ▼ | Move the highlight (the list on the right stays as it is) |
| | OK | Open the highlighted entry and go into its list |
| | ▶ | Go into the list that's showing |
| | Hold ▲ | Jump to the TV / Radio switch; the menu highlight moves to its top (Search & browse, Guide, Globe, Recent, Groups, My channels, Stats, Settings…) |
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
| | Hold OK (or Menu) | Open options (add stream, change channel, quality, captions, switch stream, groups, stream health, previous channel, audio track, sleep timer) |
| | Last channel / ⏮ (on remotes that have them) | Previous channel |
| | Bookmark (on remotes that have it) | Add the channel to groups or remove it |
| | ◀ or BACK | Back to the list |
| Multi-view (2–4 streams) | ◀ ▲ ▼ ▶ | Reveal the active stream, then move sound and focus between streams |
| | OK | Change the active stream's channel (Search & browse, Groups, Recent, Random) |
| | Hold OK (or Menu) | Open options for the active stream (add stream, change channel, quality, captions, switch stream, groups, watch this one full screen, remove, layout, stream health) |
| | CH+ / CH− | Change the channel on the active stream |
| | BACK | Exit multi-view (keeps the active stream in full screen) |
| Anywhere | Play/Pause | Stop / resume |

## Settings

Open **⚙ Settings** near the top of the left menu (hold ▲ in the menu, then ▼ a few times). Settings are grouped into sections, listed on the left; the chosen section's settings show on the right.

| Setting | Choices | Default |
|---|---|---|
| **Language** | | |
| Menu language | Device language, or one of the 13 languages above | Device language |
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
| Even volume | On, Off (evens out loud and quiet channels and stations) | Off |
| Sleep timer | Off, 15, 30, 45, 60, 90 minutes | Off |
| Channel info in full screen (longer when it shows a program description, up to 30 seconds, so there's time to read it) | 3, 5, 10 seconds | 5 seconds |
| Skip broken channels while surfing | On, Off | On |
| Give up on a stream after (the longest wait while a stream loads; with nothing arriving at all, it can give up sooner) | 10, 15, 25, 40 seconds | 15 seconds |
| Stream health | Hidden, Shown | Hidden |
| Stream health position | Top left, Top right, Bottom left, Bottom right | Top right |
| Closed captions: Show captions | Same as the TV, On, Off | Same as the TV |
| Closed captions: Size | 50%, 75%, 100%, 125%, 150% | 100% |
| Closed captions: Placement | Top, Middle, Bottom | Bottom |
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
  BusyNote.java         the pop-up that says what is being updated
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
- **Privacy** — WorldTV stores settings, groups, Recent, stats and your channels on the TV. It connects to channel directories, logo and stream providers, and GitHub for updates. WorldTV downloads listings from iptv-org, i.mjh.nz (on GitHub) and epg.kanya.io for the Guide and full-screen channel info. Radio searches go to radio-browser.info. While WorldTV is open, anyone on your home network can use the companion website without a PIN, including viewing stats and Recent, changing settings and downloading backups. TV-to-TV sync requires approval on the other TV.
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
