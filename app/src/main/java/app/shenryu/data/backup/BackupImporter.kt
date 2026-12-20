package app.shenryu.data.backup

import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.extensions.DynamicAnimeExtensionAdapter
import app.shenryu.parsers.extensions.DynamicMangaExtensionAdapter
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.parsers.extensions.ExtensionRepoClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

data class BackupPreview(
    val mangaCount: Int,
    val animeCount: Int,
    val readChaptersCount: Int,
    val watchedEpisodesCount: Int,
    val repoCount: Int,
) {
    companion object {
        fun fromArchive(archive: BackupArchive): BackupPreview {
            val readChapters = archive.manga.sumOf { entry -> entry.chapters.count { it.read } }
            val watchedEpisodes = archive.anime.sumOf { entry -> entry.episodes.count { it.seen } }
            val repoUrls = buildSet {
                archive.mangaRepos.forEach { if (it.baseUrl.isNotBlank()) add(it.baseUrl.trim()) }
                archive.animeStores.forEach { if (it.indexUrl.isNotBlank()) add(it.indexUrl.trim()) }
            }
            return BackupPreview(
                mangaCount = archive.manga.size,
                animeCount = archive.anime.size,
                readChaptersCount = readChapters,
                watchedEpisodesCount = watchedEpisodes,
                repoCount = repoUrls.size,
            )
        }
    }
}

data class BackupImportOptions(
    val syncToTrackers: Boolean = true,
    val importSourceMappings: Boolean = true,
    val importRepos: Boolean = true,
    val onlyFavorites: Boolean = false,
)

data class BackupImportProgress(
    val processed: Int,
    val total: Int,
    val currentTitle: String,
)

data class BackupImportResult(
    val syncedToTrackers: Int,
    val matchedLocally: Int,
    val reposAdded: Int,
    val skippedOrFailed: Int,
    val totalProcessed: Int,
)

@Serializable
data class ImportedLibraryEntry(
    val mediaType: String,
    val title: String,
    val url: String,
    val sourceId: Long,
    val thumbnailUrl: String? = null,
    val progress: Int = 0,
    val status: String = "CURRENT",
    val mediaId: Int? = null,
    val favorite: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

class BackupImporter(
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository,
    private val extensionRepoClient: ExtensionRepoClient,
    private val extensionManager: ExtensionManager,
    private val cacheStore: ShowCacheStore,
) {
    suspend fun import(
        archive: BackupArchive,
        options: BackupImportOptions,
        onProgress: (BackupImportProgress) -> Unit = {},
    ): BackupImportResult = withContext(Dispatchers.IO) {
        var reposAdded = 0
        if (options.importRepos) {
            val existingUrls = extensionRepoClient.getSavedRepos().map { it.url }.toSet()
            val candidateUrls = buildSet {
                archive.mangaRepos.forEach { if (it.baseUrl.isNotBlank()) add(it.baseUrl.trim().trimEnd('/')) }
                archive.animeStores.forEach { if (it.indexUrl.isNotBlank()) add(it.indexUrl.trim().trimEnd('/')) }
            }
            candidateUrls.forEach { url ->
                if (url.startsWith("http") && url !in existingUrls) {
                    extensionRepoClient.addRepo(url)
                    reposAdded++
                }
            }
        }

        val mangaEntries = if (options.onlyFavorites) archive.manga.filter { it.favorite } else archive.manga
        val animeEntries = if (options.onlyFavorites) archive.anime.filter { it.favorite } else archive.anime
        val total = mangaEntries.size + animeEntries.size

        val mangaParsersById = extensionManager.mangaParsers.value
            .filterIsInstance<DynamicMangaExtensionAdapter>()
            .associateBy { it.sourceId }
        val animeParsersById = extensionManager.animeParsers.value
            .filterIsInstance<DynamicAnimeExtensionAdapter>()
            .associateBy { it.sourceId }

        val canSyncAnilist = options.syncToTrackers && authRepository.isAnilistLoggedIn.first()
        val existingLocal = cacheStore.load<List<ImportedLibraryEntry>>(IMPORTED_LIBRARY_KEY).orEmpty()
        val localMap = existingLocal.associateBy { "${it.mediaType}:${it.sourceId}:${it.url}" }.toMutableMap()

        var processed = 0
        var syncedToTrackers = 0
        var matchedLocally = 0
        var skippedOrFailed = 0

        for (entry in mangaEntries) {
            processed++
            onProgress(BackupImportProgress(processed, total, entry.title))

            val progress = computeMangaProgress(entry)
            val status = resolveTargetStatus(entry.tracking, entry.status, progress)
            val media = resolveMedia(
                type = "MANGA",
                title = entry.title,
                tracking = entry.tracking,
            )

            localMap["MANGA:${entry.source}:${entry.url}"] = ImportedLibraryEntry(
                mediaType = "MANGA",
                title = entry.title,
                url = entry.url,
                sourceId = entry.source,
                thumbnailUrl = entry.thumbnailUrl,
                progress = progress,
                status = status,
                mediaId = media?.id,
                favorite = entry.favorite,
            )

            if (media != null && options.importSourceMappings) {
                mangaParsersById[entry.source]?.let { parser ->
                    parser.saveShowResponse(
                        mediaId = media.id,
                        response = ShowResponse(
                            name = entry.title,
                            link = entry.url,
                            coverUrl = entry.thumbnailUrl.orEmpty(),
                        ),
                    )
                }
            }

            if (media == null) {
                skippedOrFailed++
                continue
            }

            if (canSyncAnilist && shouldAdvanceTracker(media, progress)) {
                val ok = runCatching {
                    mediaRepository.saveListEntry(
                        media = media,
                        progress = progress,
                        status = status,
                    )
                }.getOrDefault(false)
                if (ok) syncedToTrackers++ else matchedLocally++
                delay(TRACKER_RATE_LIMIT_MS)
            } else {
                matchedLocally++
            }
        }

        for (entry in animeEntries) {
            processed++
            onProgress(BackupImportProgress(processed, total, entry.title))

            val progress = computeAnimeProgress(entry)
            val status = resolveTargetStatus(entry.tracking, entry.status, progress)
            val media = resolveMedia(
                type = "ANIME",
                title = entry.title,
                tracking = entry.tracking,
            )

            localMap["ANIME:${entry.source}:${entry.url}"] = ImportedLibraryEntry(
                mediaType = "ANIME",
                title = entry.title,
                url = entry.url,
                sourceId = entry.source,
                thumbnailUrl = entry.thumbnailUrl,
                progress = progress,
                status = status,
                mediaId = media?.id,
                favorite = entry.favorite,
            )

            if (media != null && options.importSourceMappings) {
                animeParsersById[entry.source]?.let { parser ->
                    parser.saveShowResponse(
                        mediaId = media.id,
                        response = ShowResponse(
                            name = entry.title,
                            link = entry.url,
                            coverUrl = entry.thumbnailUrl.orEmpty(),
                        ),
                    )
                }
            }

            if (media == null) {
                skippedOrFailed++
                continue
            }

            if (canSyncAnilist && shouldAdvanceTracker(media, progress)) {
                val ok = runCatching {
                    mediaRepository.saveListEntry(
                        media = media,
                        progress = progress,
                        status = status,
                    )
                }.getOrDefault(false)
                if (ok) syncedToTrackers++ else matchedLocally++
                delay(TRACKER_RATE_LIMIT_MS)
            } else {
                matchedLocally++
            }
        }

        cacheStore.save(IMPORTED_LIBRARY_KEY, localMap.values.toList())

        BackupImportResult(
            syncedToTrackers = syncedToTrackers,
            matchedLocally = matchedLocally,
            reposAdded = reposAdded,
            skippedOrFailed = skippedOrFailed,
            totalProcessed = total,
        )
    }

    private suspend fun resolveMedia(
        type: String,
        title: String,
        tracking: List<BackupTrackingEntry>,
    ): Media? {
        val anilistTrack = tracking.firstOrNull { it.syncId == SYNC_ANILIST && it.resolvedMediaId > 0L }
        if (anilistTrack != null) {
            runCatching {
                mediaRepository.getMedia(anilistTrack.resolvedMediaId.toInt(), isMal = false)
            }.getOrNull()?.let { return it }
        }

        val malTrack = tracking.firstOrNull { it.syncId == SYNC_MAL && it.resolvedMediaId > 0L }
        if (malTrack != null) {
            runCatching {
                mediaRepository.getMedia(malTrack.resolvedMediaId.toInt(), isMal = true)
            }.getOrNull()?.let { return it }
        }

        if (title.isBlank()) return null
        val searchResults = runCatching {
            mediaRepository.search(type = type, page = 1, perPage = 10, search = title)
        }.getOrNull()?.results.orEmpty()

        return pickBestSearchMatch(title, searchResults)
    }

    companion object {
        const val SYNC_MAL = 1
        const val SYNC_ANILIST = 2
        const val IMPORTED_LIBRARY_KEY = "imported_backup_library"
        private const val TRACKER_RATE_LIMIT_MS = 750L

        internal fun computeMangaProgress(entry: BackupMangaEntry): Int {
            val readChapters = entry.chapters.filter { it.read }
            val maxNumbered = readChapters.maxOfOrNull { it.chapterNumber.toInt() } ?: 0
            val chapterMax = if (maxNumbered > 0) maxNumbered else readChapters.size
            val trackerMax = entry.tracking.maxOfOrNull { it.lastProgress.toInt() } ?: 0
            return maxOf(chapterMax, trackerMax, 0)
        }

        internal fun computeAnimeProgress(entry: BackupAnimeEntry): Int {
            val seenEpisodes = entry.episodes.filter { it.seen }
            val maxNumbered = seenEpisodes.maxOfOrNull { it.episodeNumber.toInt() } ?: 0
            val episodeMax = if (maxNumbered > 0) maxNumbered else seenEpisodes.size
            val trackerMax = entry.tracking.maxOfOrNull { it.lastProgress.toInt() } ?: 0
            return maxOf(episodeMax, trackerMax, 0)
        }

        internal fun mapTrackerStatus(syncId: Int, statusCode: Int): String? {
            return when (syncId) {
                SYNC_ANILIST -> when (statusCode) {
                    1, 11 -> "CURRENT"
                    2 -> "COMPLETED"
                    3 -> "PAUSED"
                    4 -> "DROPPED"
                    5, 15 -> "PLANNING"
                    6, 16 -> "REPEATING"
                    else -> null
                }
                SYNC_MAL -> when (statusCode) {
                    1, 11 -> "CURRENT"
                    2 -> "COMPLETED"
                    3 -> "PAUSED"
                    4 -> "DROPPED"
                    6, 16 -> "PLANNING"
                    7, 17 -> "REPEATING"
                    else -> null
                }
                else -> when (statusCode) {
                    1, 11 -> "CURRENT"
                    2 -> "COMPLETED"
                    3 -> "PAUSED"
                    4 -> "DROPPED"
                    5, 6, 15, 16 -> "PLANNING"
                    7, 17 -> "REPEATING"
                    else -> null
                }
            }
        }

        internal fun selectBestTracker(tracking: List<BackupTrackingEntry>): BackupTrackingEntry? {
            return tracking.firstOrNull { it.syncId == SYNC_ANILIST && it.resolvedMediaId > 0L }
                ?: tracking.firstOrNull { it.syncId == SYNC_MAL && it.resolvedMediaId > 0L }
                ?: tracking.firstOrNull()
        }

        internal fun resolveTargetStatus(
            tracking: List<BackupTrackingEntry>,
            entryStatus: Int,
            progress: Int,
        ): String {
            val bestTracker = selectBestTracker(tracking)
            val mapped = bestTracker?.let { mapTrackerStatus(it.syncId, it.status) }
            if (mapped != null) return mapped
            return when {
                entryStatus == 2 && progress > 0 -> "COMPLETED"
                progress > 0 -> "CURRENT"
                else -> "PLANNING"
            }
        }

        internal fun shouldAdvanceTracker(media: Media, importedProgress: Int): Boolean {
            return importedProgress > (media.userProgress ?: 0) || media.userStatus.isNullOrBlank()
        }

        internal fun pickBestSearchMatch(queryTitle: String, candidates: List<Media>): Media? {
            if (candidates.isEmpty()) return null
            val normalizedQuery = normalizeTitle(queryTitle)
            return candidates.firstOrNull { media ->
                val names = listOfNotNull(
                    media.userPreferredName,
                    media.name,
                    media.nameRomaji,
                    media.nameMal,
                ) + media.synonyms
                names.any { normalizeTitle(it) == normalizedQuery }
            } ?: candidates.firstOrNull()
        }

        private fun normalizeTitle(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9]"), "")
    }
}
