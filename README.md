# TachiRedo

A free, open source reader for manga, comics and web novels, for Android and Windows.
The phone app needs Android 8.0 or newer.

**[Download](https://github.com/RDK456/TachiRedo/releases)** - the phone app is stable (`v0.0.1`); the Windows app is still in beta. Most phones need the `arm64-v8a` APK.

| Home | Rising | Discover |
|:---:|:---:|:---:|
| <img src="docs/screenshots/home.jpg" width="240" alt="Home with top fan picks"> | <img src="docs/screenshots/rising.jpg" width="240" alt="Rising titles by popularity band"> | <img src="docs/screenshots/discover.jpg" width="240" alt="Discover with filters"> |

| Series | Search your sources |
|:---:|:---:|
| <img src="docs/screenshots/series.jpg" width="240" alt="Series page with fan response"> | <img src="docs/screenshots/search.jpg" width="240" alt="Search across sources"> |

Covers shown belong to their owners.

## Features

### Home and Discover
- Continue reading, top fan picks, rising by popularity band, recently completed.
- Browse a manhwa catalogue by band, sort, tag, status and official English.
- Updates to status, popularity and chapters.
- Save titles into Planned, Reading, Finished or Dropped.
- Similar titles, sharing, "Not interested".
- Custom feeds with several tags and years; export and import them.
- Arrange the Home sections your way.
- Four layouts: Showcase, Detail view, Feed view, Feed list.

### Explore
- Suggestions from your library's genres, worked out on the phone.
- Random pick, local files, bookmarks, downloads.

### Sources
- Hundreds of manga and novel sites built in, no extension needed. Extensions still work.
- Source presets; global search asks reliable sources first.
- Chapter count and newest chapter on search covers; one tap hides 18+ sources.
- Local files and OPDS catalogues.

### Reading
- Manga and comic reader, web novels, read-aloud.
- Page bookmarks.
- Rub over an ad or banner to hide it for good.
- Offline neural voices for read-aloud (64-bit phones, about 140 MB).
- Offline downloads.

### Library
- Categories, updates, history, statistics.
- Tracking services, related titles and recommendations, source migration.
- Scan and fix the library: repair covers, move dead entries to a working source.
- Automatic and whole-library tracking.
- ComicK, MangaBaka and Hardcover too; import your library from tracker lists.
- Restores Kotatsu and Komikku/Mihon backups.
- Sync with Google Drive (sign in once, no key to load; the phone and the Windows app share one file), a Telegram bot, a sync file, WebDAV or SyncYomi.
- Scheduled backups, optional upload to your own Telegram bot (finds the chat for you).
- Library shelf and continue-reading widgets.

### App
- Aeon dark theme and more, floating navigation with History.
- HTTP and SOCKS proxy.
- High refresh rate, off in battery saver.
- Updates in-app: stable only, or betas too (About).

All built-in sources are on. Turn off any under **Browse -> filter**.

Not in TachiRedo: Kotatsu-Redo's community ratings and comments.

## Windows app

A desktop app with the same library, sync and look. Download the `-windows-setup.exe` (or the zip) from the releases page.

- Home with continue reading, suggestions and recommendations; Explore shelves that change each visit.
- Library with the phone's filter, sort and display options and categories.
- Reader: scroll, or pages left to right or right to left; zoom, page-turn motion, key and click turns.
- Scan and fix, cover repair and tracking by every alternate name, with a log. **Stop here** keeps what was found so far.
- Extensions run inside the app: set them up once in Settings → Browse → Extensions.
- Pull and Push buttons for Telegram or Google Drive sync, plus automatic sync after you read.
- Settings in the phone's sections, with interface size, accent colours, full screen and monitor choice.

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
