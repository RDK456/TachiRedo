# TachiRedo

A free, open source reader for manga, comics and web novels, for Android and Windows.
The phone app needs Android 8.0 or newer.

**[Download](https://github.com/RDK456/TachiRedo/releases)** - latest stable: v0.0.2. Most phones need the `arm64-v8a` APK.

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
| **Sync your way** | Google Drive, your own Telegram bot, WebDAV, a file, or the PC as a home server. |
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
- Google Drive, Telegram bot, sync file, WebDAV, SyncYomi, or the PC as a home server.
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
