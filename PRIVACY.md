# Privacy Policy — SHENRYU

**Effective Date:** December 20, 2026

SHENRYU is a free, open-source Android client for tracking anime, manga, and light novels. Your privacy is respected by design:

1. **No Telemetry, Ads, or Tracking**
   - SHENRYU does not collect analytics, crash telemetry, advertising identifiers, or usage data.
   - SHENRYU operates no backend servers of its own.

2. **Local Storage & Encryption**
   - Your **AniList**, **MyAnimeList**, and **Discord** authentication tokens are stored **only on your device** in private app storage, encrypted at rest using **Android Keystore (AES-256-GCM)**, and excluded from Android cloud backups and device transfers.
   - App preferences, reading/playback positions, and source selections remain strictly on your device.

3. **Third-Party Services You Connect To**
   - **AniList (`graphql.anilist.co`)**: Used for account login, watchlist/reading-list sync, discovery, and metadata when you sign in or browse.
   - **MyAnimeList (`api.myanimelist.net`)**: Used only when you explicitly connect your MyAnimeList account via OAuth2 (PKCE) to sync progress.
   - **Discord (`gateway.discord.gg`)**: Used only when you explicitly provide a token for Rich Presence updates.
   - **Optional Public Metadata Services**: Jikan (`api.jikan.moe`), Kitsu (`kitsu.io`), AniSkip (`api.aniskip.com`), and trace.moe (`api.trace.moe`) receive only the media IDs, episode numbers, or user-selected screenshots needed to fulfill your explicit requests.
   - **User-Installed Extensions**: Any third-party Mihon/Aniyomi-compatible extensions or repositories you choose to install and trust operate under their own terms and privacy practices.

4. **Data Deletion**
   - You can log out of AniList, MyAnimeList, or Discord anytime in **Settings / Profile**, clear local caches in **Settings → Clear Image & HTTP Cache**, or uninstall the app to remove all local data permanently.

5. **Contact**
   - For privacy questions or security reports, open an issue at: https://github.com/Pratyush0803/SHENRYU/issues
