# SHENRYU

An open-source Android client for **AniList** and **MyAnimeList**, built with **Jetpack Compose** and **Material 3** in a custom **Washi Parchment & Sumi Ink / Dragon Gold** theme.

> **Note:** SHENRYU does not host, bundle, or distribute any anime, manga, or light novel media or built-in streaming/scraping sources. It is a tracker, player, and reader framework that supports user-installed external extensions.

---

## Features

- **AniList & MyAnimeList Sync**
  - AniList OAuth2 login, seasonal discovery, trending carousels, advanced search & filters, airing calendar, character/staff/studio pages, custom lists, and full list entry editing.
  - MyAnimeList OAuth2 (PKCE) progress and status synchronization.
- **Metadata & Scene Discovery**
  - Episode titles/thumbnails via **Kitsu**, filler tags via **Jikan**, OP/ED/Recap skip timestamps via **AniSkip**, and anime screenshot scene lookup.
- **Video Player (Media3 ExoPlayer)**
  - Compose overlay HUD, Picture-in-Picture (PiP), brightness/volume/double-tap seek gestures, AniSkip auto-skip & skip button, multi-server stream switching, playback speed control, and offline downloads.
  - External & embedded subtitle support (`VTT`, `ASS`/`SSA`, `SRT`) with automatic format detection and customizable caption styling.
- **Manga & Light Novel Readers**
  - **Manga Reader**: Paged (LTR / RTL / Vertical), Continuous Webtoon, Dual-Page spread, pinch-to-zoom, per-source image loader support, retry handling, and volume-key navigation.
  - **Light Novel Reader**: Supports `.epub`, `.mobi`, `.kf8`, `.fb2`, and `.cbz` files (including opening directly from external file managers) with Table of Contents and curated themes (`SHENRYU Washi`, `Forest`, `Ocean`, `Sunset`).
- **Source Browser & External Extensions**
  - Full source catalog browsing (`Popular`, `Latest`, `Search`, dynamic `FilterList`, paginated grid, and in-app `WebView` with Cloudflare handling) handing off directly into Watch/Read screens.
  - Supports installing, trusting, and displaying logos for external **Mihon** and **Aniyomi**-compatible extension APKs alongside `index.json` / `index.min.json` and Aniyomi v2 extension repositories.
- **Backup & Restore**
  - Import `.tachibk` / `.proto.gz` backups in **Settings** to restore extension repositories, local reading/watching history, and optionally sync matched progress to **AniList** & **MyAnimeList**.
- **Theme & Customization**
  - Defaults to **Washi Light**, with **Washi Light**, **Sumi Dark**, and **Follow System** options in Settings, adaptive dark-mode launcher icons, and a theme-aware splash screen.
- **Privacy & Security**
  - User OAuth tokens are encrypted at rest with **Android Keystore (AES-256-GCM)** and excluded from Android cloud backups.

---

## Tech Stack

- **UI**: Jetpack Compose, Material 3, Navigation Compose
- **DI & Async**: Koin, Kotlin Coroutines & Flow
- **Storage & Serialization**: Jetpack DataStore Preferences, Android Keystore (`AES/GCM/NoPadding`), `kotlinx.serialization` (JSON + Protobuf)
- **Networking & Media**: OkHttp (Brotli, Zstd, optional DNS-over-HTTPS), QuickJS (`quickjs-android`), Jsoup, Coil 3, AndroidX Media3 (ExoPlayer), WorkManager

---

## Building From Source

1. **Clone the repository**
   ```bash
   git clone https://github.com/Pratyush0803/SHENRYU.git
   cd SHENRYU
   ```

2. **Create your OAuth clients**
   - **AniList**: Register an app at [AniList Developer Settings](https://anilist.co/settings/developer) with Redirect URL `shenryu://anilist`.
   - **MyAnimeList** *(optional)*: Register an `android` app at [MAL API Config](https://myanimelist.net/apiconfig) with Redirect URL `shenryu://mal`.

3. **Configure `local.properties`** *(already gitignored)*
   ```properties
   ANILIST_CLIENT_ID=your_anilist_client_id
   MAL_CLIENT_ID=your_mal_client_id
   GITHUB_REPO=Pratyush0803/SHENRYU
   ```

4. **Prepare local resources**

   Compile with Android SDK 37.2. Use the private branding archive's drawable-nodpi artwork as shenryu_crest.png and shenryu_crest_dark.png alongside the two splash PNGs. Keep private assets out of Git. Legacy density PNGs have been replaced by XML launchers. CI builds on branches can generate placeholders.

5. **Run tests & build the APK**
   ```bash
   ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
   ```

---

## GitHub Actions CI

The workflow in [.github/workflows/android.yml](.github/workflows/android.yml) runs unit tests, builds APKs, and publishes GitHub Releases on version tags (`v*`). Add these repository secrets under **Settings → Secrets and variables → Actions** for CI builds:
- `ANILIST_CLIENT_ID`
- `MAL_CLIENT_ID`
- `BRANDING_ASSETS_TOKEN` *(optional GitHub token with read access to private `SHENRYU_ASSETS` repo; or `BRANDING_ASSETS_URL` / `BRANDING_ASSETS_B64` — required on release tags, with fallback placeholders on branches)*
- `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` *(required for signed release APKs on `v*` tags)*

---

## Credits & License

- UI structure, tracker workflows, video extractors, and reader/player design inspired by [Saikou](https://github.com/saikou-app/saikou).
- Manga extension loader, source browsing, and repository architecture inspired by [Mihon](https://github.com/mihonapp/mihon).
- Anime extension compatibility and backup schema support inspired by [Aniyomi](https://github.com/aniyomiorg/aniyomi).
- Licensed under the [GNU General Public License v3.0](LICENSE) — see [PRIVACY.md](PRIVACY.md) for privacy details.
