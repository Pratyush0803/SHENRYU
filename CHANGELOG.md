# Changelog

All notable changes to **SHENRYU** are documented in this file.

## [1.0.3] - 2026-12-22

### Improved
- **Safer Tracker Sync & Backup Restore**: Sync-disabled restores now stay strictly local, title-only matches require unique exact matches without unrelated fallbacks, and queued edits/deletions are scoped per provider (AniList & MyAnimeList) and signed-in account.
- **Better Data Integrity**: Transactional backup merging preserves higher local progress and categories, Room migrations are strictly enforced through schema v3, per-item progress updates save atomically, and backup archive staging runs off the UI thread with size caps.
- **Offline Downloads & Media Playback**: Saved episodes now play from the local download cache with episode metadata and scoped stream/subtitle headers, accurate completed download badges, and a declared foreground service type for reliable background downloads.
- **Cleaner Theme Settings**: Simplified app theming to **Washi Light** and **Sumi Dark** by removing the Follow System option; existing Follow System selections automatically fall back to Washi Light.

### Fixed
- Guarded automatic completion against rewinding higher tracker progress, rejected incomplete OAuth/token responses, validated AniList callback state, and checked HTTP/GraphQL errors before confirming updates.
- Fixed chapter/episode and search request race conditions, unified resume positions between Details and players/readers, handled fractional/special items accurately, paused novel position saves in Incognito, and only recorded release notifications after delivery.
- Retired legacy personal-token Discord Rich Presence, disabled OS auto-backup for app data, restricted update file sharing paths, cleared only Coil/HTTP caches off the UI thread, capped image search input size, and resolved all Android lint errors and warnings.
- Updated dependencies and release CI checks (lint, pinned actions, signature verification, and strict ABI-compatible updater matching).

## [1.0.2] - 2026-12-20

### Added
- **Redesigned Washi Light & Sumi Dark UI**: Overhauled Library, Browse, Updates, More, and Media Details with clean typography, floating navigation, Dragon Gold accents, and section chunking (`1–50`, `51–100`) for long anime and manga series.
- **Room SQLite Library & Custom Categories**: Migrated local library storage to AndroidX Room with custom category creation, reordering, assignment, and `Current`-first / `All`-last tab ordering.
- **English Title Preference & Offline-to-Tracker Sync**: Defaulted titles to English across the entire app (`Settings -> Title Language`) and added automatic login sync plus manual one-tap catch-up sync to AniList & MyAnimeList.
- **Background Backup Restore & Notifications**: Added Android 13+ notification permission prompting on launch, foreground WorkManager `.tachibk` / `.proto.gz` backup restore with live notification progress, library-only filtering by default, source/category restoration, and local release notifications for library updates.
- **Library & Chapter/Episode Multi-Select**: Added long-press multi-card removal in Library, unmistakable `READ` / `WATCHED` pill badges, one-tap completion toggles, and multi-select batch marking (`Mark Read/Watched`, `Mark Unread/Unwatched`, `Mark Previous`) in Details.

### Fixed
- Fixed system theme switching crashes, library pull-to-refresh retention, Updates tab refresh retention & header button alignment, and backup status/source restoration accuracy.
- Updated `quickjs-android` for 16 KB ELF page-size alignment on Android 15+ devices.

## [1.0.1] - 2026-12-20

### Fixed
- Fixed an immediate startup crash (`IllegalAccessError` in `WorkManagerInitializer` / Kotlin stdlib multifile facades) on release builds caused by scoped R8 package obfuscation.
- Hardened ProGuard/R8 keep rules for `app.shenryu.core` serialization models, `androidx.startup` / WorkManager, and dynamically loaded external extension dependencies (`okhttp3`, `jsoup`, `quickjs`, `injekt`, `kotlinx.serialization`).

## [1.0.0] - 2026-12-20

### Added
- **Auto In-App Updater & What's New**: Automatic GitHub Releases check on launch, in-app APK download with live progress + `FileProvider` install handoff, and automatic post-update **What's New** changelog dialog (also accessible in Settings).
- **Source Catalog Browser**: Dedicated extension source browsing (`Popular`, `Latest`, `Search`, dynamic `FilterList`, paginated grid, and in-app `WebView` with Cloudflare handling) handing off cleanly into Watch/Read details.
- **Extension Logos & Repo Support**: Displays APK icons for installed/active extensions and repository icons for `index.json`, `index.min.json`, and v2 extension repositories.
- **Backup & Restore**: Import `.tachibk` / `.proto.gz` backups from Settings to restore extension repositories, local reading/watching history, and optionally sync matched progress to AniList & MyAnimeList.
- **Video Subtitles & Player**: Media3 ExoPlayer with PiP, AniSkip auto-skip, speed/gesture controls, and external & embedded subtitle support (`VTT`, `ASS`/`SSA`, `SRT`) with automatic format sniffing.
- **Readers & Trackers**: Washi Light / Sumi Dark / Follow System themes, AniList & MAL OAuth2 PKCE sync, Discord Rich Presence, Manga Reader (Paged, Continuous Webtoon, Dual-Page), and Light Novel Reader (`.epub`, `.mobi`, `.kf8`, `.fb2`, `.cbz`).

### Fixed
- Preserved `SChapter`/`SEpisode` (`memo` JSON & metadata) across extension calls and routed extension manga pages through `HttpSource.getImage` for full source compatibility.
- Prevented Kitsu/Jikan enrichment timeouts from blocking episode lists on the Watch tab.
