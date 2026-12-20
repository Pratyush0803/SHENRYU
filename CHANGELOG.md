# Changelog

All notable changes to **SHENRYU** are documented in this file.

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
