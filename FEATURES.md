# TachiRedo features

State on 15 Dec 2026. "Unreleased" items are not in beta.3.

Marks: ✅ done and checked on the virtual phone · 🟡 built or inherited, not re-checked · ❌ left


## New in v0.0.5
- ✅ Live sync over Cloudflare (free) or WebDAV: read, unread, add, remove and the page you stopped on, between phones and PC

## Reading
- 🟡 Manga and comic reader, four reading modes, zoom, crop, gestures, volume keys
- 🟡 Web novels
- 🟡 Read-aloud, offline neural voices (64-bit, about 140 MB)
- 🟡 Page bookmarks
- 🟡 Rub over an ad or banner to hide it
- 🟡 Downloads, auto-download, local CBZ files, OPDS
- 🟡 Flash on page change (for e-ink screens)

## Sources and search
- 🟡 Built-in Kotatsu sources plus Komikku/Mihon extensions
- 🟡 Source presets, pinning, automatic mirror switching
- 🟡 Global search, reliable sources first
- 🟡 Genre and author filters, saved searches, feeds
- ✅ Chapter count and newest chapter on search covers
- ✅ Hide 18+ option

## Home and Discover
- ✅ Continue reading, top picks, rising, completed
- 🟡 New titles each time the app is reopened (unreleased)
- ✅ Four layouts: Showcase, Detail view, Feed view, Feed list (unreleased, Detail checked)
- 🟡 Reorder and hide sections
- 🟡 Manhwa catalogue: bands, sort, tags, status, official English
- 🟡 Updates to status, popularity and chapters
- 🟡 Custom feeds, export and import
- 🟡 Series page, fan response, "Why", cover viewer with title save
- 🟡 Explore: suggestions from your genres, random pick
- 🟡 2 or 3 column grid

## Library
- 🟡 Categories, updates, history, statistics
- 🟡 Source migration, merged entries, related titles
- ✅ Scan and fix: approve each fix, no missing chapters
- ✅ Runs in background, notification shows current entry (unreleased)
- ✅ Selected entries or whole library; quick or full scan
- 🟡 Home screen widgets
- 🟡 Restores Kotatsu and Komikku/Mihon backups

## Tracking
- 🟡 MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Bangumi, MDList
- 🟡 Komga, Kavita, Suwayomi
- 🟡 ComicK, MangaBaka, Hardcover (unreleased; no account to test)
- 🟡 Automatic and whole-library tracking
- 🟡 Import library from tracker lists (unreleased; no account to test)
- 🟡 Discord Rich Presence

## Backup and sync
- 🟡 Scheduled backups
- 🟡 Backups to your Telegram bot
- ✅ Sync through a file, no key (unreleased; checked with a local file, not real Drive)
- 🟡 Sync with WebDAV or SyncYomi
- 🟡 Google Drive with your own key (optional)

## App
- 🟡 Aeon dark theme and others, pure black
- 🟡 Floating bottom bar with History
- 🟡 Proxy, DNS over HTTPS, image proxy, Cloudflare pass
- 🟡 App lock, screenshot protection, incognito
- 🟡 High refresh rate, off in battery saver
- 🟡 In-app updates: stable or beta

## New and fixed in v0.0.4
- New (beta): your own always-on sync server on Cloudflare's free plan, see `sync-server/`.
- PC: notices changes on a WebDAV server within about 15 seconds.
- PC: can be the first device on an empty WebDAV server.
- Phone: a sync with missing settings, or one that failed, no longer says it succeeded.
- Phone: clear messages for a wrong password and a wrong address.
- PC: Update library, Sync now, Coming up and Extensions buttons were pushed off screen.
- PC: an empty library caused by filters now has a working "Show all titles" button.

## New and fixed in v0.0.3
- PC: WebDAV sync, and a Sync now button in the top bar.
- PC: Update library button with progress.
- PC: library sorting and filters like the phone.
- PC: Scan and fix installs the extensions your phone titles need.
- PC as sync server: uses another port when 8765 is taken; chapters read on extension titles reach the phone.
- Phone: a new or empty sync file got none of the library.
- Phone: previous-title arrow on Home.
- PC: Home navigation bar centred.

## Fixed in v0.0.2
- PC: extensions list was empty after Keiyoushi changed its repository format.
- PC: titles appeared twice in the library after a sync.
- Google Drive sync reported success but other devices saw nothing.
- A second phone's first sync did not download the other phone's titles.
- Icons for TachiRedo extras.

## Added 16 Dec 2026 (v0.0.1)

- Paper look on PC and phone: white rounded panels, red accent, big cover on Home.
- Live resume between phones and the PC.
- Reader extras: page strip, bubble view, quote cards, scanlation compare, glossary, translation, music.
- Extras: binge queue, character lookup, where the anime ended, year in manga, private vault, time machine.
- Option to switch a title to another source when it will not load.

## Added 15 Dec 2026 (beta.4 to beta.14)
- ✅ Google Drive sync on phone and PC (sign-in built in, same file on both)
- ✅ Stop here keeps scan results; Pull and Push buttons on PC
- ✅ Reading time estimate (was already there)
- ✅ Ignore SSL errors option (Settings → Advanced)
- ✅ Press back twice to leave, incognito for 18+ (Settings → Security)
- ✅ No tracking for 18+ titles (Settings → Tracking)
- ✅ Daily suggestion notification and excluded genres (Explore → settings)
- ❌ Android 7: dropped in beta.6, it broke installed extensions (needs Android 8)
- ✅ Telegram sync on phone and PC: your own bot, its pinned file (not tried against a real bot)
- 🟡 PC: Mihon/Komikku extensions through a Suwayomi-Server you run yourself (Browse → Extensions): add repositories, install, browse, read. Written against the server's published API and a stand-in server; not yet tried against a real one. Titles from the phone are not matched to server sources yet.
- ✅ Cover repair on library update (web view, then other sources and other names), log of fixes and tracking, on phone and PC
- ✅ Lighter on battery: cover repair skipped on low battery or battery saver (10 per run), scans run 3 at a time
- ✅ PC redesign: dark reader look, icon rail, Home shelves (continue, because you read, recommended, popular), reader modes, title page tools (read marks, bookmarks, notes, sort, filter), library sort / filter / size / select several, downloads page, global search, Latest, statistics, backup, incognito (not run end to end)
- ❌ PC: ComicK / MangaBaka / Hardcover / Bangumi / Kavita trackers, WebDAV / SyncYomi, app lock, themes
- ✅ Scan and fix this entry, from the entry menu and the PC page
- ⏸ Drive sign-in: hidden for now (sync file stays)

- ✅ Animated Home: glowing turning carousel, gliding covers, springy taps
- ✅ PC app (first version): sources, search, library, reader, import of the phone's sync file

## Left
- ❌ PC: browser-check sources, text novels, tracker status/score, removals written back
- ❌ Motion on the Library and detail screens
- ❌ Its own sync server (use Drive, WebDAV or SyncYomi)

### Left out on purpose
- Community ratings and comments (your choice)
- Tadami: anime, video, achievements, novel fonts (your choice)

## To test on your phone
1. Telegram: make a bot with @BotFather, send it /start, then More → Settings → Data and storage → Sync → Telegram → paste the token → Sync now. Same token on the PC (Settings).
2. Tracker sign-ins: Settings → Tracking.
3. Telegram backup connect.
4. Battery and smoothness.
