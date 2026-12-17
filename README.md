# TachiRedo

A free, open source reader for manga, comics and web novels, for Android and Windows.
The phone app needs Android 8.0 or newer.

**[Download](https://github.com/RDK456/TachiRedo/releases)** - latest stable: v0.0.5 for Android, [v0.0.6 for Windows](https://github.com/RDK456/TachiRedo/releases/tag/pc-v0.0.6). Most phones need the `arm64-v8a` APK.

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

## What makes TachiRedo different

| | |
|---|---|
| **One app for phone and PC** | A real Windows app with the same library, look and sync. |
| **Live resume** | Stop on page 8 on your phone, carry on from page 8 on the PC or another phone. |
| **Extensions on Windows** | Mihon/Komikku extensions run inside the PC app. |
| **Two source systems in one** | Kotatsu's built-in sites and Mihon/Komikku extensions, side by side. |
| **Self-healing library** | A title whose source died moves to a working one; Scan and fix repairs covers. |
| **Sync your way** | Google Drive, your own Telegram bot, live sync on your free Cloudflare server, WebDAV, a file, or the PC as a home server. |
| **I have 10 minutes** | Picks something you can finish in the time you have. |
| **Where the anime ended** | Finds where to pick up the manga after the show. |
| **Who is in this?** | Character names and faces for any title. |
| **Find a page from a screenshot** | Saw a panel somewhere? Find the title (Windows). |
| **Time machine** | Go back to how your library was on an earlier day. |
| **Your year in manga** | A recap of what you read. |

## Features

### Look
- Paper theme on phone and PC: white rounded panels, red accent, big cover on Home.
- Dark themes, pure black and accent colours in Settings.

### Home, Discover, Explore
- Continue reading, top fan picks, rising by popularity band, recently completed.
- Reading chart for the last two weeks.
- Manhwa catalogue: band, sort, tags, year, status, official English.
- Custom feeds (export and import), similar titles, "Not interested".
- Suggestions from your library's genres, random pick, daily suggestion.
- Save titles as Planned, Reading, Finished or Dropped.

### Sources
- Hundreds of manga and novel sites built in. Mihon/Komikku extensions work, on the PC too.
- Missing extensions your library needs can install by themselves.
- Global search, source presets and filters, hide 18+ sources.
- Switch a title to a working source by itself when it will not load.
- Local CBZ files and OPDS catalogues.

### Reader
- Scroll or paged, left to right or right to left, zoom, crop, gestures.
- Web novels, read-aloud, offline neural voices.
- Page bookmarks, page strip, speech bubble view, quote cards.
- Compare the same chapter from another scanlation.
- Translate a page, with your own glossary for names.
- Music while reading; keys, gamepad, headset and watch page turns.
- Hide ads and banners inside chapters.

### Library
- Categories, updates, history, statistics, downloads.
- Scan and fix: repair covers, move dead entries to a working source, fix chapter numbering.
- Source migration, merged entries, home screen widgets.
- Restores Kotatsu and Komikku/Mihon backups.

### Tracking
- MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Bangumi, MDList, Komga, Kavita, Suwayomi.
- ComicK, MangaBaka and Hardcover; import your library from tracker lists.
- Matches titles by their alternate names; automatic and whole-library tracking.

### Sync and backup
- **Live resume:** stop on one phone, carry on from that page on another phone or the PC.
- Google Drive, Telegram bot, Cloudflare, sync file, WebDAV, SyncYomi, or the PC as a home server.
- Optional encryption for the sync file.
- Scheduled backups, optional upload to your Telegram bot, time machine for older states.
- Share a link to the exact chapter and page.

### Extras
- "I have 10 minutes" and a binge queue.
- Character lookup, and where the anime adaptation ended.
- Your year in manga.
- Private vault: PIN-hide titles (hides them, does not encrypt them).
- Find a title from a screenshot of a page; shrink downloads to save space.

### App
- History in the navigation, app lock, incognito, screenshot protection.
- Proxy, DNS over HTTPS, Cloudflare pass, high refresh rate.
- In-app updates on phone and PC: stable only, or betas too.

Some features are new and have had little testing on real devices; see [FEATURES.md](FEATURES.md) and report anything that breaks.

Not in TachiRedo: Kotatsu-Redo's community ratings and comments.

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
