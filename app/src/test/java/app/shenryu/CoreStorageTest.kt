package app.shenryu

import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.Media
import app.shenryu.core.network.DnsProvider
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.storage.AppGeneralSettings
import app.shenryu.core.storage.CustomCategory
import app.shenryu.core.storage.LocalLibraryEntry
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.MalTokenData
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.core.storage.TitleLanguage
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.repository.TrackerSyncManager
import app.shenryu.worker.LibraryReleaseChecker
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreStorageTest {

    @Test
    fun `UiSettings defaults to light theme`() {
        assertEquals(false, UiSettings().darkMode)
    }

    @Test
    fun `UiSettings round-trips through kotlinx serialization`() {
        val original = UiSettings(
            darkMode = true,
            animeDefaultView = 2,
            homeLayoutShow = listOf(true, true, false, true, false, false, true),
            animationSpeed = 1.5f,
        )
        val encoded = NetworkDefaults.json.encodeToString(original)
        val decoded = NetworkDefaults.json.decodeFromString<UiSettings>(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `PlayerSettings defaults match expected values`() {
        val defaults = PlayerSettings()
        assertEquals(0.8f, defaults.watchPercentage, 0.001f)
        assertEquals(10, defaults.seekTime)
        assertEquals(85, defaults.skipTime)
        assertTrue(defaults.timeStampsEnabled)
    }

    @Test
    fun `MalTokenData expiry detection respects 60s buffer`() {
        val now = 1_000_000L
        val valid = MalTokenData(expiresIn = 3600L, savedAtMs = now)
        assertFalse(valid.isExpired(now + 100_000L))
        assertTrue(valid.isExpired(now + 3600_000L))
    }

    @Test
    fun `DnsProvider fromId resolves known ids and falls back to NONE`() {
        assertEquals(DnsProvider.GOOGLE, DnsProvider.fromId(1))
        assertEquals(DnsProvider.CLOUDFLARE, DnsProvider.fromId(2))
        assertEquals(DnsProvider.ADGUARD, DnsProvider.fromId(3))
        assertEquals(DnsProvider.NONE, DnsProvider.fromId(99))
    }

    @Test
    fun `LocalLibraryStore resolveTabs places Current first, custom in order, and All last`() {
        val state = LocalLibraryState(
            customCategories = listOf(
                CustomCategory(id = "fav1", name = "Favorites"),
                CustomCategory(id = "read2", name = "Weekend"),
            ),
            categoryOrder = listOf(
                LocalLibraryState.KEY_ALL,
                LocalLibraryState.KEY_CURRENT,
                LocalLibraryState.customKey("read2"),
                LocalLibraryState.KEY_COMPLETED,
                LocalLibraryState.customKey("fav1"),
            ),
        )
        val resolved = LocalLibraryStore.resolveTabs(state)
        assertEquals(LocalLibraryState.KEY_CURRENT, resolved.first().key)
        assertEquals(LocalLibraryState.KEY_ALL, resolved.last().key)
        assertTrue(resolved.any { it.isCustom && it.label == "Weekend" })
        assertTrue(resolved.any { it.isCustom && it.label == "Favorites" })
        assertEquals(7, resolved.size)
    }

    @Test
    fun `LocalLibraryEntry toDomainMedia preserves status, progress, favorites and timestamps`() {
        val base = app.shenryu.core.model.Media(id = -42, name = "Offline Series", userPreferredName = "Offline Series")
        val entry = app.shenryu.core.storage.LocalLibraryEntry(
            media = base,
            status = LocalLibraryState.KEY_PAUSED,
            progress = 18,
            score = 88,
            repeat = 2,
            notes = "Paused on arc 2",
            isFav = true,
            categoryIds = setOf("custom1"),
            updatedAtMs = 1_700_000_000_000L,
        )
        val domain = entry.toDomainMedia()
        assertEquals(LocalLibraryState.KEY_PAUSED, domain.userStatus)
        assertEquals(18, domain.userProgress)
        assertEquals(88, domain.userScore)
        assertEquals(2, domain.userRepeat)
        assertEquals("Paused on arc 2", domain.notes)
        assertTrue(domain.isFav)
        assertEquals(1_700_000_000L, domain.userUpdatedAt)
    }

    @Test
    fun `AppGeneralSettings defaults enable English titles, auto sync and library notifications`() {
        val defaults = AppGeneralSettings()
        assertEquals(TitleLanguage.ENGLISH, defaults.titleLanguage)
        assertTrue(defaults.autoSyncTrackersOnLogin)
        assertTrue(defaults.notifyLibraryUpdates)
        assertEquals(0L, defaults.lastTrackerSyncMs)
    }

    @Test
    fun `Media displayTitle respects ENGLISH, ROMAJI and ANILIST_PREFERRED with fallbacks`() {
        val full = Media(
            id = 1,
            name = "Attack on Titan",
            nameRomaji = "Shingeki no Kyojin",
            userPreferredName = "Shingeki no Kyojin",
            nameMal = "Shingeki no Kyojin (MAL)",
        )
        assertEquals("Attack on Titan", full.displayTitle(TitleLanguage.ENGLISH))
        assertEquals("Shingeki no Kyojin", full.displayTitle(TitleLanguage.ROMAJI))
        assertEquals("Shingeki no Kyojin", full.displayTitle(TitleLanguage.ANILIST_PREFERRED))

        val missingEnglishWithMal = Media(
            id = 2,
            name = null,
            nameMal = "Jujutsu Kaisen",
            nameRomaji = "Jujutsu Kaisen Romaji",
            userPreferredName = "Jujutsu Kaisen Preferred",
        )
        assertEquals("Jujutsu Kaisen", missingEnglishWithMal.displayTitle(TitleLanguage.ENGLISH))

        val onlyPreferred = Media(
            id = 3,
            name = "",
            nameRomaji = "",
            userPreferredName = "Solo Leveling",
        )
        assertEquals("Solo Leveling", onlyPreferred.displayTitle(TitleLanguage.ENGLISH))
        assertEquals("Solo Leveling", onlyPreferred.displayTitle(TitleLanguage.ROMAJI))
        assertEquals("Solo Leveling", onlyPreferred.displayTitle(TitleLanguage.ANILIST_PREFERRED))
    }

    @Test
    fun `TrackerSyncManager never regresses higher remote progress`() {
        val local = LocalLibraryEntry(
            media = Media(id = 10, name = "Demo", anime = AnimeInfo(totalEpisodes = 24)),
            status = LocalLibraryState.KEY_CURRENT,
            progress = 8,
            score = 80,
            pendingTrackerSync = true,
        )
        val higherRemote = Media(
            id = 10,
            name = "Demo",
            userStatus = "CURRENT",
            userProgress = 12,
            userScore = 85,
        )
        assertFalse(TrackerSyncManager.shouldSyncEntryToRemote(higherRemote, local))

        val lowerRemote = higherRemote.copy(userProgress = 5)
        assertTrue(TrackerSyncManager.shouldSyncEntryToRemote(lowerRemote, local))

        val untrackedRemote = higherRemote.copy(userStatus = null, userProgress = 8)
        assertTrue(TrackerSyncManager.shouldSyncEntryToRemote(untrackedRemote, local))
    }

    @Test
    fun `LibraryReleaseChecker detects only strictly newer releases without duplicate alerts`() {
        val baseline = LibraryReleaseChecker.effectiveBaseline(lastNotifiedNumber = 12f, progress = 10)
        assertEquals(12f, baseline, 0.001f)
        assertFalse(LibraryReleaseChecker.isStrictlyNewerRelease(baseline, 12f))
        assertFalse(LibraryReleaseChecker.isStrictlyNewerRelease(baseline, 11f))
        assertTrue(LibraryReleaseChecker.isStrictlyNewerRelease(baseline, 13f))
        assertTrue(LibraryReleaseChecker.isStrictlyNewerRelease(baseline, 12.5f))

        assertTrue(
            LibraryReleaseChecker.notificationIdFor(true, 21) !=
                LibraryReleaseChecker.notificationIdFor(false, 21),
        )
    }
}
