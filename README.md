# TachiRedo

A free, open source Android reader for manga, comics and web novels.
Requires Android 8.0 or newer.

## Features

- **Sources built in**: hundreds of manga and novel sites, no extension needed. Extensions still work.
- **Reading**: manga and comic reader, web novels, read-aloud, local files, OPDS catalogues.
- **Library**: categories, updates, history, tracking services, suggestions, source migration.
- **Downloads and backup**: offline chapters, scheduled backups, optional upload to your own Telegram bot.
- **Network**: HTTP and SOCKS proxy.
- **Look**: ink, vermilion and paper theme, floating navigation, continue-reading widget.

Most built-in sources start turned off. Turn them on under **Browse → filter**.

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
