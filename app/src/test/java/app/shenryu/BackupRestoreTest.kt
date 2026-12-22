package app.shenryu

import app.shenryu.core.model.BackupSourceMapping
import app.shenryu.core.model.Media
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.MediaItemProgressRecord
import app.shenryu.data.backup.BackupAnimeEntry
import app.shenryu.data.backup.BackupArchive
import app.shenryu.data.backup.BackupChapterEntry
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupEpisodeEntry
import app.shenryu.data.backup.BackupImportOptions
import app.shenryu.data.backup.BackupImportProgress
import app.shenryu.data.backup.BackupImportResult
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.backup.BackupMangaEntry
import app.shenryu.data.backup.BackupPreview
import app.shenryu.data.backup.BackupRepoEntry
import app.shenryu.data.backup.BackupSourceEntry
import app.shenryu.data.backup.BackupStoreEntry
import app.shenryu.data.backup.BackupTrackingEntry
import app.shenryu.data.backup.LegacyBackupArchive
import app.shenryu.worker.BackupProgressNotifier
import app.shenryu.worker.BackupRestoreCoordinator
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

    @Test
    fun `BackupProgressNotifier throttles mid-stream progress notifications without dropping start or end`() {
        assertTrue(BackupProgressNotifier.shouldDispatchProgressUpdate(1, 50, nowMs = 10L, lastUpdateMs = 0L))
        assertFalse(BackupProgressNotifier.shouldDispatchProgressUpdate(2, 50, nowMs = 150L, lastUpdateMs = 10L))
        assertTrue(BackupProgressNotifier.shouldDispatchProgressUpdate(3, 50, nowMs = 310L, lastUpdateMs = 10L))
        assertTrue(BackupProgressNotifier.shouldDispatchProgressUpdate(50, 50, nowMs = 320L, lastUpdateMs = 310L))
    }

    @Test
    fun `BackupRestoreCoordinator stages archive on disk and tracks background lifecycle cleanly`() {
        val tempDir = java.nio.file.Files.createTempDirectory("shenryu_backup_coord").toFile()
        try {
            val archive = BackupArchive(
                manga = listOf(BackupMangaEntry(source = 1L, url = "/m1", title = "Vagabond")),
                anime = listOf(BackupAnimeEntry(source = 2L, url = "/a1", title = "Monster")),
            )
            val ready = java.util.concurrent.CountDownLatch(1)
            var enqueuedPath: String? = null
            var enqueuedOptions: BackupImportOptions? = null
            val coordinator = BackupRestoreCoordinator(
                backupDecoder = decoder,
                filesDirOverride = tempDir,
                enqueueWork = { path, options ->
                    enqueuedPath = path
                    enqueuedOptions = options
                    ready.countDown()
                },
            )

            coordinator.startRestore(
                archive = archive,
                rawBytes = null,
                options = BackupImportOptions(syncToTrackers = false, onlyFavorites = true),
            )

            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue(coordinator.state.value.isRunning)
            assertEquals(2, coordinator.state.value.progress?.total)
            assertTrue(java.io.File(enqueuedPath!!).exists())
            assertFalse(enqueuedOptions!!.syncToTrackers)
            assertTrue(enqueuedOptions!!.onlyFavorites)

            coordinator.updateProgress(BackupImportProgress(1, 2, "Vagabond"))
            assertEquals("Vagabond", coordinator.state.value.progress?.currentTitle)
            // clearResult must be a no-op while restore is running
            coordinator.clearResult()
            assertTrue(coordinator.state.value.isRunning)

            val expectedResult = BackupImportResult(
                totalProcessed = 2,
                syncedToTrackers = 0,
                matchedLocally = 2,
                reposAdded = 0,
                skippedOrFailed = 0,
            )
            coordinator.markCompleted(expectedResult)
            assertFalse(coordinator.state.value.isRunning)
            assertFalse(java.io.File(enqueuedPath!!).exists())
            assertEquals(expectedResult, coordinator.state.value.result)

            coordinator.clearResult()
            assertNull(coordinator.state.value.result)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `BackupImportOptions defaults to library favorites only and infers reading status without confusing publication completion`() {
        assertTrue(BackupImportOptions().onlyFavorites)

        val archive = BackupArchive(
            manga = listOf(
                BackupMangaEntry(
                    source = 1L,
                    url = "/in-lib",
                    title = "Solo Leveling",
                    favorite = true,
                    status = 2, // publication finished on source
                    chapters = listOf(
                        BackupChapterEntry(read = true, chapterNumber = 1f),
                        BackupChapterEntry(read = false, chapterNumber = 2f),
                    ),
                ),
                BackupMangaEntry(
                    source = 1L,
                    url = "/history-only",
                    title = "Dropped One-Shot",
                    favorite = false,
                    chapters = listOf(BackupChapterEntry(read = true, chapterNumber = 1f)),
                ),
            ),
            anime = listOf(
                BackupAnimeEntry(
                    source = 2L,
                    url = "/anime-lib",
                    title = "Cowboy Bebop",
                    favorite = true,
                    episodes = listOf(BackupEpisodeEntry(seen = true, episodeNumber = 1f)),
                ),
            ),
        )
        val preview = BackupPreview.fromArchive(archive)
        assertEquals(2, preview.mangaCount)
        assertEquals(1, preview.libraryMangaCount)
        assertEquals(1, preview.libraryAnimeCount)
        assertEquals(1, preview.libraryReadChaptersCount)
        assertEquals(2, preview.readChaptersCount)

        // Finished publication with unread chapters remaining -> CURRENT, not COMPLETED
        assertEquals(
            "CURRENT",
            BackupImporter.resolveTargetStatus(
                tracking = emptyList(),
                entryStatus = 2,
                progress = 1,
                totalParts = 200,
                completedParts = 1,
            ),
        )
        // All chapters read -> COMPLETED
        assertEquals(
            "COMPLETED",
            BackupImporter.resolveTargetStatus(
                tracking = emptyList(),
                entryStatus = 2,
                progress = 12,
                totalParts = 12,
                completedParts = 12,
            ),
        )
        // Category name fallback mapping
        assertEquals("PAUSED", BackupImporter.inferStatusFromCategoryNames(listOf("On Hold")))
        assertEquals("PLANNING", BackupImporter.inferStatusFromCategoryNames(listOf("Plan to Read")))
        assertEquals("CURRENT", BackupImporter.inferStatusFromCategoryNames(listOf("Currently Reading")))
        assertTrue(BackupImporter.isReservedCategoryName("Default"))
        assertFalse(BackupImporter.isReservedCategoryName("Manhwa"))
    }

    @Test
    fun `ItemProgressStore handles URL normalization, skipped chapters, and manual unread overrides`() {
        assertEquals(
            "/manga/solo-leveling/ch-5",
            ItemProgressStore.normalizeUrlKey("https://example.com/manga/solo-leveling/ch-5/"),
        )
        assertEquals("5", ItemProgressStore.normalizeNumberKey("05.0"))
        assertEquals("10.5", ItemProgressStore.normalizeNumberKey("10.5"))

        val record = MediaItemProgressRecord(
            readUrls = setOf("/m/ch-1", "/m/ch-2", "/m/ch-5"),
            readNumbers = setOf("1", "2", "5"),
            unreadOverrideUrls = setOf("/m/ch-3"),
            unreadOverrideNumbers = setOf("3", "4"),
            resumePositions = mapOf("/m/ch-3" to 14L),
        )

        // Chapters 1, 2, 5 are read; 3 & 4 explicitly marked unread despite fallbackProgress = 5
        assertTrue(ItemProgressStore.isCompleted(record, "https://site.org/m/ch-1/", "1", fallbackProgress = 5))
        assertTrue(ItemProgressStore.isCompleted(record, "/m/ch-5", "5", fallbackProgress = 5))
        assertFalse(ItemProgressStore.isCompleted(record, "/m/ch-3", "3", fallbackProgress = 5))
        assertFalse(ItemProgressStore.isCompleted(record, "/m/ch-4", "4", fallbackProgress = 5))
        assertEquals(14L, ItemProgressStore.getResumePosition(record, "https://site.org/m/ch-3", "3"))

        val ordered = listOf(
            "/m/ch-1" to "1",
            "/m/ch-2" to "2",
            "/m/ch-3" to "3",
            "/m/ch-4" to "4",
            "/m/ch-5" to "5",
        )
        assertEquals(5, ItemProgressStore.computeHighestCompletedNumber(ordered, record, fallbackProgress = 5))

        val mapping = BackupSourceMapping(
            sourceId = 123456L,
            sourceName = "MangaDex",
            showUrl = "/title/abc",
            title = "Solo Leveling",
            isAnime = false,
        )
        assertEquals(123456L, mapping.sourceId)
        assertEquals("MangaDex", mapping.sourceName)
    }
}
