<div align="center">

# TachiRedo

**One manga reader for your phone and your PC.** Same library, same look, live sync, and a library that repairs itself.

[![Release](https://img.shields.io/github/v/release/RDK456/TachiRedo?color=cc2229&label=latest)](https://github.com/RDK456/TachiRedo/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/RDK456/TachiRedo/total?color=cc2229)](https://github.com/RDK456/TachiRedo/releases)
![Platforms](https://img.shields.io/badge/Android%208%2B%20%C2%B7%20Windows-555)
[![License](https://img.shields.io/badge/license-GPL--3.0-555)](LICENSE)

**[Download for Android and Windows](https://github.com/RDK456/TachiRedo/releases/latest)**

<img src="docs/screenshots/pc-home.jpg" width="820" alt="TachiRedo on Windows: a large cover, library count and a reading chart on white cards">

</div>

## Get it

| | |
|---|---|
| **Phone** | Download `TachiRedo-<version>-arm64-v8a.apk` from [Releases](https://github.com/RDK456/TachiRedo/releases/latest). Most phones need `arm64-v8a`. Needs Android 8.0 or newer. |
| **Windows** | Download `TachiRedo-<version>-windows-setup.exe` and run it. Updates itself from inside the app. |

Free and open source. Your library stays on your devices; sync runs on a server you control.

## Why people switch

| | |
|---|---|
| **One app, two screens** | A real Windows app, not a web page. Same library, same look, same reading position. |
| **Live resume** | Stop on page 8 on your phone, carry on from page 8 on the PC. |
| **Two source systems in one** | Kotatsu's built-in sites and Mihon/Komikku extensions, side by side, on phone and PC. |
| **A library that repairs itself** | Dead source? It finds a working one and moves your title, read marks included. |
| **Clean up in a tap** | Find duplicate titles under any name and keep the copy that works. |
| **Sync your way** | Cloudflare (free, live), Google Drive, Telegram, WebDAV, your PC, or a file. |

## New and worth trying

| Library care | Find duplicates |
|:---:|:---:|
| <img src="docs/screenshots/android-needs-fixing.jpg" width="300" alt="Library with a line saying 2 titles have a missing source and a Scan and fix button"> | <img src="docs/screenshots/android-duplicates.jpg" width="300" alt="Duplicate titles screen: keeps the copy with a working source, offers to remove the other"> |
| A quiet line tells you when titles lost their source. One tap scans only those titles. | The same series under any of its names, in any category. Keeps the copy with a working source and the most chapters. |

| Speech bubble zoom | Built-in guide |
|:---:|:---:|
| <img src="docs/screenshots/android-bubble-zoom.jpg" width="300" alt="A speech bubble zoomed to fill the screen"> | <img src="docs/screenshots/android-guide-sources.jpg" width="300" alt="The guide's Sources page with Compare sources, Find a page and Move source"> |
| Tap a bubble to read it large. Tap away to go back. | Extras > How to use: paged by topic, with icons, on phone and PC. |

- **Compare with other sources:** long-press a page (V on Windows) to see the same chapter from another source side by side.
- **Moves keep your place:** when a title changes source, chapters are matched by their pictures, so read marks land on the right chapter.
- **Find a page from a screenshot:** saw a panel somewhere? Find the downloaded chapter it came from.
- **Five extension repositories preloaded** on both apps; extensions your library needs install by themselves.

## Quick start

1. **Install** the phone or Windows app from [Releases](https://github.com/RDK456/TachiRedo/releases/latest).
2. **Add sources:** Browse shows the built-in sites. Extensions are under Browse > Extensions (preloaded repositories, pick what you need).
3. **Add titles** to your library from Browse, Discover or Explore.
4. **Sync** (optional): choose a method in [Sync](#sync-how-it-works-and-how-to-set-it-up). Cloudflare takes about 3 minutes.
5. **Not sure what a button does?** Open **Extras > How to use**. It is paged by topic with pictures.

<img src="docs/screenshots/pc-guide.jpg" width="820" alt="The Windows guide: topic tabs and icon cards for each feature">

## Screenshots

### Windows

<img src="docs/screenshots/pc-home.jpg" width="820" alt="Windows Home: a large cover, library count and a reading chart on white cards">

| Library | Discover |
|:---:|:---:|
| <img src="docs/screenshots/pc-library.jpg" width="405" alt="Windows library grid"> | <img src="docs/screenshots/pc-discover.jpg" width="405" alt="Windows Discover catalogue"> |

| Explore | Title page |
|:---:|:---:|
| <img src="docs/screenshots/pc-explore.jpg" width="405" alt="Windows Explore recommendations"> | <img src="docs/screenshots/pc-details.jpg" width="405" alt="Windows title page with chapters"> |

| Extras | Settings |
|:---:|:---:|
| <img src="docs/screenshots/pc-extras.jpg" width="405" alt="Windows Extras tools"> | <img src="docs/screenshots/pc-settings.jpg" width="405" alt="Windows settings"> |

### Android

| Home | Library | Title page | History | More |
|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/android-home.jpg" width="160" alt="Android Home with a large cover and reading chart"> | <img src="docs/screenshots/android-library.jpg" width="160" alt="Android library grid"> | <img src="docs/screenshots/android-title.jpg" width="160" alt="Android title page"> | <img src="docs/screenshots/android-history.jpg" width="160" alt="Android reading history"> | <img src="docs/screenshots/android-more.jpg" width="160" alt="Android More screen with TachiRedo extras"> |

Covers shown belong to their owners.

## Everything it does

<details open>
<summary><b>Reader</b></summary>

- Scroll or paged, left to right or right to left, zoom, crop, gestures.
- Web novels, read-aloud, offline neural voices.
- Page bookmarks, page strip, speech bubble zoom, quote cards.
- Compare the same chapter from another source or scanlation.
- Translate a page, with your own glossary for names.
- Music while reading; keys, gamepad, headset and watch page turns.
- Hide ads and banners inside chapters.

</details>

<details>
<summary><b>Library and sources</b></summary>

- Categories, updates, history, statistics, downloads.
- Scan and fix: repair covers, move dead entries to a working source, fix chapter numbering.
- Find duplicates: by any name, keeps the working copy with the most chapters.
- Sub-categories: name one `Parent/Child`.
- Notes on page bookmarks, and downloads saved as WebP.
- Low-memory mode and a warning for blocked updates (Android).
- Home "For you": picks mixed from several of your sources.
- Home charts for manga, manhwa and manhua: trending, popular, mainstream, top rated, new, ongoing, completed, underground (from AniList).
- One copy of each chapter, mixing scanlators to fill gaps: per title, or for every title on Android.
- Leave titles out of scans; near-name matches are offered for you to approve.
- Pin titles to the top; search matches from every category together (Android).
- Rename chapters, prefer a scanlator, skip the first pages of new chapters (Android).
- Hundreds of manga and novel sites built in; Mihon/Komikku extensions work, on the PC too.
- Global search, source presets and filters, hide 18+ sources, local CBZ and OPDS.
- Source migration, merged entries, home screen widgets.
- Restores Kotatsu and Komikku/Mihon backups.

</details>

<details>
<summary><b>Home, Discover, Explore</b></summary>

- Continue reading, top fan picks, rising titles, recently completed, a two-week reading chart.
- Manhwa catalogue with band, sort, tags, year, status, official English.
- Custom feeds, similar titles, "Not interested", daily suggestion, random pick.
- Save titles as Planned, Reading, Finished or Dropped.

</details>

<details>
<summary><b>Tracking</b></summary>

- MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Bangumi, MDList, Komga, Kavita, Suwayomi.
- ComicK, MangaBaka and Hardcover; import your library from tracker lists.
- Matches titles by alternate names; automatic and whole-library tracking.
- Optional volume tracking for AniList and MyAnimeList (Android).

</details>

<details>
<summary><b>Sync and backup</b></summary>

- Live resume across phones and the PC.
- Google Drive, Telegram bot, Cloudflare, WebDAV, SyncYomi, sync file, or the PC as a home server.
- Optional encryption; scheduled backups; time machine for older states.
- Share a link to the exact chapter and page.

</details>

<details>
<summary><b>Extras</b></summary>

- "I have 10 minutes" and a binge queue; character lookup; where the anime adaptation ended.
- Your year in manga.
- Private vault: PIN-hide titles (hides them, does not encrypt them).
- Find a title from a screenshot; shrink downloads to save space.

</details>

<details>
<summary><b>App</b></summary>

- Paper theme with white rounded panels and a red accent; dark and pure black themes.
- App lock, incognito, screenshot protection, proxy, DNS over HTTPS, Cloudflare pass.
- In-app updates on phone and PC: stable only, or betas too.
- E-reader mode, incognito categories, automatic extension updates (Android).
- Retry all failed updates, chapter number on Resume, left-edge brightness, remove without asking (Android).

</details>

Some features are new and have had little testing on real devices; see [FEATURES.md](FEATURES.md) and report anything that breaks. Not in TachiRedo: Kotatsu-Redo's community ratings and comments.

## Sync: how it works and how to set it up

There is one shared copy of your library. Each device downloads it, merges in what you did there, and uploads the result.

- **What travels:** library titles (added and removed), read and unread chapters, the page you stopped on, bookmarks and history. Downloaded chapters do not.
- **Live, no button:** Cloudflare and WebDAV (including the PC as a server). With the apps open, a change reaches your other devices in about 10 to 30 seconds. The Sync button still works.
- **Other methods:** sync the device you read on first, then the other one, or let the automatic options do it.

### Which one?

| Method | Best for | You need | Live | Phone | Windows |
|---|---|---|:---:|:---:|:---:|
| [Cloudflare](#cloudflare-recommended-free-live) | Most people | A free Cloudflare account | Yes | Yes | Yes |
| [Google Drive](#google-drive) | No setup beyond signing in | A Google account | No | Yes | Yes |
| [Telegram](#telegram) | No Google | A free Telegram bot | No | Yes | Yes |
| [WebDAV](#webdav) | Nextcloud, a NAS, your own server | A WebDAV login | Yes | Yes | Yes |
| [PC as server](#pc-as-the-server-same-wi-fi) | No cloud at all | Phone and PC on one Wi-Fi | Yes | Yes | Yes |
| [Sync file](#sync-file) | No accounts | A file both devices can reach | No | Yes | Yes |
| SyncYomi | If you already run it | A SyncYomi server | No | Yes | No |

On the phone, everything is in **More → Data and storage → Sync**. On Windows, **Settings → Data → Sync**.
Start on the device that already has your library.

### Cloudflare (recommended, free, live)

Always on, works away from home, no PC needed. It runs on your own Cloudflare account, so nobody else holds your library.

**Step 1: create your server (once, about 3 minutes)**

[![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/RDK456/TachiRedo/tree/main/sync-server)

1. Press the button above.
2. Sign in to Cloudflare, or make a free account. No card needed.
3. Press **Deploy** and wait for it to finish.
4. Copy the address it gives you. It looks like `tachiredo-sync.yourname.workers.dev`.

**Step 2: connect the device that has your library**

1. Phone: More → Data and storage → Sync → Service → **Cloudflare (free, live)**. On Windows: Settings → Data → Sync → **Cloudflare (free, live)**.
2. **Server address**: paste the address from step 1.
3. **Username** and **Password**: make up your own. They are created by this first sync.
4. Press **Sync now**.

Do this right after deploying: the first username and password that sync own the server.

**Step 3: connect your other devices**

1. Choose **Cloudflare (free, live)** on each one.
2. Enter the same address, username and password.
3. Press **Sync now** once. From then on it syncs by itself.

**Check that it works:** open the app on both devices, mark a chapter read on one, and wait half a minute. It turns read on the other.

The free plan has a daily request limit. Over it, sync pauses until the next day. Nothing is charged.

### Google Drive
1. Phone: Sync → Service → **Google Drive** → sign in → **Sync now**.
2. PC: Settings → Data → Sync → **Google Drive** → **Sign in** with the same account.
3. PC: press **Sync now**.
4. Another phone: repeat step 1.

### Telegram
1. In Telegram, open **@BotFather**, send `/newbot`, copy the token it gives you.
2. Open your new bot and send it `/start`.
3. PC or phone: choose **Telegram** as the service and paste the token. Use the same token on every device (the PC can show a QR code for the phone).
4. **Sync now** on the phone first, then on the PC.

Keep the token private: anyone who has it can read your sync file.

### WebDAV
1. Phone: Sync → Service → **WebDAV**. Enter the server address (starting with `http://` or `https://`), username and password. Leave the folder as `komikku` unless you want another.
2. Phone: **Sync now**. This creates `komikku/backup.proto` on the server.
3. PC: Settings → Data → Sync → **WebDAV**. Enter the same four values. Press **Sync now**.
4. Another phone: repeat steps 1 and 2.

### PC as the server (same Wi-Fi)
1. PC: Settings → Data → Sync → turn on **This PC is the sync server**. Allow it on private networks if Windows asks.
2. It shows an address, a username and a password. The address looks like `http://192.168.1.5:8765`.
3. Phone: Sync → Service → **WebDAV** → enter those three exactly, including `http://` and the `:` before the numbers at the end → **Sync now**.
4. Keep TachiRedo open on the PC while phones sync.

### Sync file
1. First phone: Sync → Service → **Sync file** → **Create a sync file** (choose Drive or any folder) → **Sync now**.
2. Another phone: Service → **Sync file** → **Use a sync file I already have** → pick that file → **Sync now**.
3. PC: make the file reachable (for example with Google Drive for desktop), then Home → **Sync with phone** and pick it.

### Automatic sync and encryption
- Cloudflare and WebDAV need no settings for this: they are live while the app is open.
- Other methods on the phone: **Synchronization frequency** and **Create sync triggers** run them for you.
- PC: **Keep in sync automatically** syncs while the app is open.
- To encrypt, type the same **Sync passphrase** on every device. If you lose it, the sync file cannot be read.

### If something does not show up

| Problem | What to do |
|---|---|
| Nothing arrives | Check every device uses the same method, address or account, folder and passphrase. |
| "Wrong username or password" | They must match what the first device used, including capital letters. |
| "The server address must start with http://" | Write the address in full, like `http://192.168.1.5:8765`. |
| Works at home only | The PC server is for one Wi-Fi. Use Cloudflare to sync from anywhere. |
| App settings did not change | Live sync watches your library and reading. Press **Sync now** to send settings. |
| A title is missing on the PC | It needs the phone's extension: Settings → Browse → Extensions. |
| Still stuck | Update every device to the latest release, then press **Sync now**. |

## Windows app

Download the `-windows-setup.exe` (or the zip) from the releases page. Same library, sync and look as the phone. F11 toggles full screen. Extensions run inside the app: set them up once in Settings → Browse → Extensions.

## Help

- **Add sources**: Browse → filter to enable built-in ones; extensions live under Browse → Extensions.
- **Storage**: pick the folder under More → Settings → Data and storage.
- **Local files**: put `local/<title>/<chapter>.cbz` inside that folder.
- **Tracking**: sign in under More → Settings → Tracking.
- **Moving sources**: use Browse → Migrate.
- **Cloudflare or loading errors**: open the source in WebView, pass the check, retry.
- **Large update or download warning**: many requests at once can get you blocked by a site; update or download in smaller batches.

## Build

Needs JDK 17 and the Android SDK.

```sh
./gradlew assemblePreview
```

APKs land in `app/build/outputs/apk/preview/`. They are signed with a debug key; use your own key to distribute.

## Disclaimer

TachiRedo hosts no content and is not affiliated with any content provider or source.

## License

GPL-3.0, see [LICENSE](LICENSE). Parts from Komikku remain under Apache-2.0, see [LICENSE-APACHE-2.0](LICENSE-APACHE-2.0).

## Credits

TachiRedo is built on the work of others, with changes made in December 2026:

- [Komikku](https://github.com/komikku-app/komikku) (Apache-2.0), itself based on [Mihon](https://github.com/mihonapp/mihon), [TachiyomiSY](https://github.com/jobobby04/TachiyomiSY) and Tachiyomi
- [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) (GPL-3.0), for features
- [kotatsu-parsers-redo](https://github.com/clquwu/kotatsu-parsers-redo) (GPL-3.0), for the built-in sources
- [Aeon](https://github.com/zerodox9000-eng/Manhwa_pwa) (MIT), for the Discover ideas and look; its public catalogue is downloaded on request
