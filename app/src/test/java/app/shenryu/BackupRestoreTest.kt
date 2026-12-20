package app.shenryu

import app.shenryu.core.model.Media
import app.shenryu.data.backup.BackupAnimeEntry
import app.shenryu.data.backup.BackupArchive
import app.shenryu.data.backup.BackupChapterEntry
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupEpisodeEntry
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.backup.BackupMangaEntry
import app.shenryu.data.backup.BackupPreview
import app.shenryu.data.backup.BackupRepoEntry
import app.shenryu.data.backup.BackupSourceEntry
import app.shenryu.data.backup.BackupStoreEntry
import app.shenryu.data.backup.BackupTrackingEntry
import app.shenryu.data.backup.LegacyBackupArchive
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream

@OptIn(ExperimentalSerializationApi::class)
class BackupRestoreTest {

    private val protoBuf = ProtoBuf { encodeDefaults = false }
    private val decoder = BackupDecoder(context = null, protoBuf = protoBuf)

    @Test
    fun `BackupDecoder decodes gzipped modern protobuf archive and computes preview counts`() {
        val original = BackupArchive(
            manga = listOf(
                BackupMangaEntry(
                    source = 101L,
                    url = "/manga/solo-leveling",
                    title = "Solo Leveling",
                    chapters = listOf(
                        BackupChapterEntry(url = "/c1", name = "Ch 1", read = true, chapterNumber = 1f),
                        BackupChapterEntry(url = "/c2", name = "Ch 2", read = true, chapterNumber = 12f),
                        BackupChapterEntry(url = "/c3", name = "Ch 3", read = false, chapterNumber = 13f),
                    ),
                    tracking = listOf(
                        BackupTrackingEntry(syncId = 2, mediaId = 105398L, status = 2, lastProgress = 200f),
                    ),
                ),
            ),
            anime = listOf(
                BackupAnimeEntry(
                    source = 202L,
                    url = "/anime/frieren",
                    title = "Frieren",
                    episodes = listOf(
                        BackupEpisodeEntry(url = "/e1", name = "Ep 1", seen = true, episodeNumber = 1f),
                        BackupEpisodeEntry(url = "/e2", name = "Ep 2", seen = true, episodeNumber = 28f),
                    ),
                    tracking = listOf(
                        BackupTrackingEntry(syncId = 1, mediaId = 52991L, status = 11, lastProgress = 15f),
                    ),
                ),
            ),
            isLegacy = false,
            mangaRepos = listOf(BackupRepoEntry(baseUrl = "https://example.com/manga/repo")),
            animeStores = listOf(BackupStoreEntry(indexUrl = "https://example.com/anime/index.json")),
        )

        val protoBytes = protoBuf.encodeToByteArray(BackupArchive.serializer(), original)
        val gzipped = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(protoBytes) }
            out.toByteArray()
        }

        val decoded = decoder.decodeBytes(gzipped)
        assertEquals(1, decoded.manga.size)
        assertEquals(1, decoded.anime.size)
        assertEquals("Solo Leveling", decoded.manga.first().title)
        assertEquals("Frieren", decoded.anime.first().title)

        val preview = BackupPreview.fromArchive(decoded)
        assertEquals(1, preview.mangaCount)
        assertEquals(1, preview.animeCount)
        assertEquals(2, preview.readChaptersCount)
        assertEquals(2, preview.watchedEpisodesCount)
        assertEquals(2, preview.repoCount)
    }

    @Test
    fun `BackupDecoder detects and converts legacy protobuf archive format`() {
        val legacy = LegacyBackupArchive(
            anime = listOf(
                BackupAnimeEntry(
                    source = 555L,
                    url = "/anime/bleach",
                    title = "Bleach",
                    episodes = listOf(
                        BackupEpisodeEntry(url = "/e10", name = "Ep 10", seen = true, episodeNumber = 10f),
                    ),
                ),
            ),
            animeSources = listOf(BackupSourceEntry(name = "TestAnime", sourceId = 555L)),
            mangaRepos = listOf(BackupRepoEntry(baseUrl = "https://example.com/legacy/repo")),
        )

        val bytes = protoBuf.encodeToByteArray(LegacyBackupArchive.serializer(), legacy)
        assertTrue(decoder.isLegacyBackup(bytes))

        val converted = decoder.decodeBytes(bytes)
        assertEquals(1, converted.anime.size)
        assertEquals("Bleach", converted.anime.first().title)
        assertEquals(1, converted.mangaRepos.size)
    }

    @Test
    fun `BackupDecoder rejects json or empty inputs`() {
        try {
            decoder.decodeBytes("{\"invalid\":true}".toByteArray())
            fail("Expected IOException for JSON backup")
        } catch (_: IOException) {
        }

        try {
            decoder.decodeBytes(byteArrayOf())
            fail("Expected IOException for empty backup")
        } catch (_: IOException) {
        }
    }

    @Test
    fun `BackupImporter computes progress and maps tracker IDs and statuses accurately`() {
        val manga = BackupMangaEntry(
            source = 1L,
            url = "/m",
            title = "Berserk",
            chapters = listOf(
                BackupChapterEntry(read = true, chapterNumber = 45f),
                BackupChapterEntry(read = false, chapterNumber = 99f),
            ),
            tracking = listOf(
                BackupTrackingEntry(syncId = 1, mediaId = 2L, status = 6, lastProgress = 10f),
                BackupTrackingEntry(syncId = 2, mediaIdInt = 30002, status = 3, lastProgress = 120f),
            ),
        )
        assertEquals(120, BackupImporter.computeMangaProgress(manga))

        val bestTracker = BackupImporter.selectBestTracker(manga.tracking)!!
        assertEquals(BackupImporter.SYNC_ANILIST, bestTracker.syncId)
        assertEquals(30002L, bestTracker.resolvedMediaId)
        assertEquals("PAUSED", BackupImporter.mapTrackerStatus(bestTracker.syncId, bestTracker.status))

        assertEquals("CURRENT", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 1))
        assertEquals("CURRENT", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 11))
        assertEquals("COMPLETED", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 2))
        assertEquals("DROPPED", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 4))
        assertEquals("PLANNING", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 5))
        assertEquals("REPEATING", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 16))
        assertEquals("PLANNING", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_MAL, 6))
        assertEquals("REPEATING", BackupImporter.mapTrackerStatus(BackupImporter.SYNC_MAL, 7))
        assertNull(BackupImporter.mapTrackerStatus(BackupImporter.SYNC_ANILIST, 999))

        val unnumberedAnime = BackupAnimeEntry(
            source = 2L,
            url = "/a",
            title = "Special",
            episodes = listOf(
                BackupEpisodeEntry(seen = true, episodeNumber = -1f),
                BackupEpisodeEntry(seen = true, episodeNumber = 0f),
            ),
        )
        assertEquals(2, BackupImporter.computeAnimeProgress(unnumberedAnime))

        val mediaWithHigherProgress = Media(id = 1, userProgress = 20, userStatus = "CURRENT")
        assertFalse(BackupImporter.shouldAdvanceTracker(mediaWithHigherProgress, 15))
        assertTrue(BackupImporter.shouldAdvanceTracker(mediaWithHigherProgress, 25))
        assertTrue(BackupImporter.shouldAdvanceTracker(Media(id = 2, userProgress = 10, userStatus = null), 5))
    }
}
