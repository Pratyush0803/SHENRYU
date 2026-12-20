package app.shenryu.data.backup

import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.BackupSourceMapping
import app.shenryu.core.model.MangaInfo
import app.shenryu.core.model.Media
import app.shenryu.core.model.Selected
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.ShowCacheStore
import kotlin.math.absoluteValue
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
    val libraryMangaCount: Int = mangaCount,
    val libraryAnimeCount: Int = animeCount,
    val libraryReadChaptersCount: Int = readChaptersCount,
    val libraryWatchedEpisodesCount: Int = watchedEpisodesCount,
    val categoryCount: Int = 0,
) {
    companion object {
        fun fromArchive(archive: BackupArchive): BackupPreview {
            val favManga = archive.manga.filter { it.favorite }
            val favAnime = archive.anime.filter { it.favorite }
            val readChapters = archive.manga.sumOf { entry -> entry.chapters.count { it.read } }
            val watchedEpisodes = archive.anime.sumOf { entry -> entry.episodes.count { it.seen } }
            val favReadChapters = favManga.sumOf { entry -> entry.chapters.count { it.read } }
            val favWatchedEpisodes = favAnime.sumOf { entry -> entry.episodes.count { it.seen } }
            val repoUrls = buildSet {
                archive.mangaRepos.forEach { if (it.baseUrl.isNotBlank()) add(it.baseUrl.trim()) }
                archive.animeStores.forEach { if (it.indexUrl.isNotBlank()) add(it.indexUrl.trim()) }
            }
            val categoryNames = buildSet {
                archive.categories.forEach { if (it.name.isNotBlank()) add(it.name.trim().lowercase()) }
                archive.animeCategories.forEach { if (it.name.isNotBlank()) add(it.name.trim().lowercase()) }
            }
            return BackupPreview(
                mangaCount = archive.manga.size,
                animeCount = archive.anime.size,
                readChaptersCount = readChapters,
                watchedEpisodesCount = watchedEpisodes,
                repoCount = repoUrls.size,
                libraryMangaCount = favManga.size,
                libraryAnimeCount = favAnime.size,
                libraryReadChaptersCount = favReadChapters,
                libraryWatchedEpisodesCount = favWatchedEpisodes,
                categoryCount = categoryNames.size,
            )
        }
    }
}

data class BackupImportOptions(
    val syncToTrackers: Boolean = true,
    val importSourceMappings: Boolean = true,
    val importRepos: Boolean = true,
    val onlyFavorites: Boolean = true,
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
    private val localLibraryStore: LocalLibraryStore,
    private val itemProgressStore: ItemProgressStore,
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

        val mangaParsersList = extensionManager.mangaParsers.value
        val animeParsersList = extensionManager.animeParsers.value
        val mangaSourceNames = archive.sources.associate { it.sourceId to it.name }
        val animeSourceNames = archive.animeSources.associate { it.sourceId to it.name }

        val mangaCategoryMap = importArchiveCategories(archive.categories)
        val animeCategoryMap = importArchiveCategories(archive.animeCategories)

        val canSyncAnilist = options.syncToTrackers && authRepository.isAnilistLoggedIn.first()
        val existingLocal = cacheStore.load<List<ImportedLibraryEntry>>(IMPORTED_LIBRARY_KEY).orEmpty()
        val localMap = existingLocal.associateBy { "${it.mediaType}:${it.sourceId}:${it.url}" }.toMutableMap()

        if (options.onlyFavorites) {
            val staleKeys = localMap.entries
                .filter { !it.value.favorite }
                .map { it.key }
            staleKeys.forEach { key ->
                localMap.remove(key)?.let { stale ->
                    val staleId = stale.mediaId ?: -((stale.url.hashCode().absoluteValue).coerceAtLeast(1))
                    val isAnime = stale.mediaType.equals("ANIME", ignoreCase = true)
                    val roomEntry = localLibraryStore.getEntry(isAnime, staleId)
                    if (roomEntry != null && !roomEntry.isFav) {
                        localLibraryStore.removeEntry(isAnime, staleId)
                    }
                }
            }
            for (nonFav in archive.manga.filter { !it.favorite }) {
                localMap.remove("MANGA:${nonFav.source}:${nonFav.url}")
                val fallbackId = -((nonFav.url.hashCode().absoluteValue).coerceAtLeast(1))
                val roomEntry = localLibraryStore.getEntry(false, fallbackId)
                if (roomEntry != null && !roomEntry.isFav) {
                    localLibraryStore.removeEntry(false, fallbackId)
                }
            }
            for (nonFav in archive.anime.filter { !it.favorite }) {
                localMap.remove("ANIME:${nonFav.source}:${nonFav.url}")
                val fallbackId = -((nonFav.url.hashCode().absoluteValue).coerceAtLeast(1))
                val roomEntry = localLibraryStore.getEntry(true, fallbackId)
                if (roomEntry != null && !roomEntry.isFav) {
                    localLibraryStore.removeEntry(true, fallbackId)
                }
            }
        }

        var processed = 0
        var syncedToTrackers = 0
        var matchedLocally = 0
        var skippedOrFailed = 0

        for (entry in mangaEntries) {
            processed++
            onProgress(BackupImportProgress(processed, total, entry.title))

            val progress = computeMangaProgress(entry)
            val resolvedCats = resolveEntryCategories(entry.categories, mangaCategoryMap)
            val status = resolveTargetStatus(
                tracking = entry.tracking,
                entryStatus = entry.status,
                progress = progress,
                categoryNames = resolvedCats.names,
                totalParts = entry.chapters.size,
                completedParts = entry.chapters.count { it.read },
            )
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

            val targetMediaId = media?.id ?: -((entry.url.hashCode().absoluteValue).coerceAtLeast(1))
            itemProgressStore.importBackupChapters(targetMediaId, entry.chapters)

            if (options.importSourceMappings) {
                val sourceName = mangaSourceNames[entry.source]
                mediaRepository.saveBackupSourceMapping(
                    isAnime = false,
                    mediaId = targetMediaId,
                    mapping = BackupSourceMapping(
                        sourceId = entry.source,
                        sourceName = sourceName,
                        showUrl = entry.url,
                        title = entry.title,
                        thumbnailUrl = entry.thumbnailUrl,
                        isAnime = false,
                    ),
                )
                val matchedIdx = mangaParsersList.indexOfFirst {
                    (it as? DynamicMangaExtensionAdapter)?.sourceId == entry.source
                }.takeIf { it >= 0 }
                    ?: sourceName?.let { sName ->
                        mangaParsersList.indexOfFirst { it.name.equals(sName, ignoreCase = true) }
                    }?.takeIf { it >= 0 }
                if (matchedIdx != null) {
                    val parser = mangaParsersList[matchedIdx]
                    parser.saveShowResponse(
                        mediaId = targetMediaId,
                        response = ShowResponse(
                            name = entry.title,
                            link = entry.url,
                            coverUrl = entry.thumbnailUrl.orEmpty(),
                            extra = mapOf("title" to entry.title),
                        ),
                        selected = true,
                    )
                    mediaRepository.saveSelected(
                        mediaId = targetMediaId,
                        selected = Selected(
                            source = matchedIdx,
                            sourceId = entry.source,
                            sourceName = parser.name,
                            manualOverride = false,
                        ),
                        isAnime = false,
                    )
                }
            }

            if (media == null) {
                val fallbackId = targetMediaId
                val fallbackMedia = Media(
                    id = fallbackId,
                    name = entry.title,
                    userPreferredName = entry.title,
                    cover = entry.thumbnailUrl,
                    userProgress = progress,
                    userStatus = status,
                    isFav = entry.favorite,
                    manga = MangaInfo(),
                )
                localLibraryStore.addOrUpdateEntry(
                    media = fallbackMedia,
                    status = status,
                    progress = progress,
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = true,
                )
                skippedOrFailed++
                continue
            }

            if (canSyncAnilist && shouldAdvanceTracker(media, progress)) {
                val synced = runCatching {
                    mediaRepository.syncRemoteEntry(
                        media = media,
                        progress = progress,
                        status = status,
                    )
                }.getOrDefault(false)
                localLibraryStore.addOrUpdateEntry(
                    media = media,
                    status = status,
                    progress = progress,
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = !synced,
                )
                if (synced) syncedToTrackers++ else matchedLocally++
                delay(TRACKER_RATE_LIMIT_MS)
            } else {
                val alreadyUpToDateRemotely = canSyncAnilist && !shouldAdvanceTracker(media, progress)
                localLibraryStore.addOrUpdateEntry(
                    media = media,
                    status = status,
                    progress = maxOf(progress, media.userProgress ?: 0),
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = !alreadyUpToDateRemotely,
                )
                matchedLocally++
            }
        }

        for (entry in animeEntries) {
            processed++
            onProgress(BackupImportProgress(processed, total, entry.title))

            val progress = computeAnimeProgress(entry)
            val resolvedCats = resolveEntryCategories(entry.categories, animeCategoryMap)
            val status = resolveTargetStatus(
                tracking = entry.tracking,
                entryStatus = entry.status,
                progress = progress,
                categoryNames = resolvedCats.names,
                totalParts = entry.episodes.size,
                completedParts = entry.episodes.count { it.seen },
            )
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

            val targetMediaId = media?.id ?: -((entry.url.hashCode().absoluteValue).coerceAtLeast(1))
            itemProgressStore.importBackupEpisodes(targetMediaId, entry.episodes)

            if (options.importSourceMappings) {
                val sourceName = animeSourceNames[entry.source]
                mediaRepository.saveBackupSourceMapping(
                    isAnime = true,
                    mediaId = targetMediaId,
                    mapping = BackupSourceMapping(
                        sourceId = entry.source,
                        sourceName = sourceName,
                        showUrl = entry.url,
                        title = entry.title,
                        thumbnailUrl = entry.thumbnailUrl,
                        isAnime = true,
                    ),
                )
                val matchedIdx = animeParsersList.indexOfFirst {
                    (it as? DynamicAnimeExtensionAdapter)?.sourceId == entry.source
                }.takeIf { it >= 0 }
                    ?: sourceName?.let { sName ->
                        animeParsersList.indexOfFirst { it.name.equals(sName, ignoreCase = true) }
                    }?.takeIf { it >= 0 }
                if (matchedIdx != null) {
                    val parser = animeParsersList[matchedIdx]
                    parser.saveShowResponse(
                        mediaId = targetMediaId,
                        response = ShowResponse(
                            name = entry.title,
                            link = entry.url,
                            coverUrl = entry.thumbnailUrl.orEmpty(),
                            extra = mapOf("title" to entry.title),
                        ),
                        selected = true,
                    )
                    mediaRepository.saveSelected(
                        mediaId = targetMediaId,
                        selected = Selected(
                            source = matchedIdx,
                            sourceId = entry.source,
                            sourceName = parser.name,
                            manualOverride = false,
                        ),
                        isAnime = true,
                    )
                }
            }

            if (media == null) {
                val fallbackId = targetMediaId
                val fallbackMedia = Media(
                    id = fallbackId,
                    name = entry.title,
                    userPreferredName = entry.title,
                    cover = entry.thumbnailUrl,
                    userProgress = progress,
                    userStatus = status,
                    isFav = entry.favorite,
                    anime = AnimeInfo(),
                )
                localLibraryStore.addOrUpdateEntry(
                    media = fallbackMedia,
                    status = status,
                    progress = progress,
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = true,
                )
                skippedOrFailed++
                continue
            }

            if (canSyncAnilist && shouldAdvanceTracker(media, progress)) {
                val synced = runCatching {
                    mediaRepository.syncRemoteEntry(
                        media = media,
                        progress = progress,
                        status = status,
                    )
                }.getOrDefault(false)
                localLibraryStore.addOrUpdateEntry(
                    media = media,
                    status = status,
                    progress = progress,
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = !synced,
                )
                if (synced) syncedToTrackers++ else matchedLocally++
                delay(TRACKER_RATE_LIMIT_MS)
            } else {
                val alreadyUpToDateRemotely = canSyncAnilist && !shouldAdvanceTracker(media, progress)
                localLibraryStore.addOrUpdateEntry(
                    media = media,
                    status = status,
                    progress = maxOf(progress, media.userProgress ?: 0),
                    isFav = entry.favorite,
                    categoryIds = resolvedCats.customCategoryIds.ifEmpty { null },
                    pendingTrackerSync = !alreadyUpToDateRemotely,
                )
                matchedLocally++
            }
        }

        cacheStore.save(IMPORTED_LIBRARY_KEY, localMap.values.toList())
        mediaRepository.notifyRefresh()

        BackupImportResult(
            syncedToTrackers = syncedToTrackers,
            matchedLocally = matchedLocally,
            reposAdded = reposAdded,
            skippedOrFailed = skippedOrFailed,
            totalProcessed = total,
        )
    }

    private suspend fun importArchiveCategories(
        categories: List<BackupCategoryEntry>,
    ): CategoryMapping {
        if (categories.isEmpty()) return CategoryMapping(emptyMap())
        val map = linkedMapOf<Long, Pair<String, String?>>()
        for (cat in categories.sortedBy { it.order }) {
            val cleanName = cat.name.trim()
            if (cleanName.isBlank()) continue
            val customId = if (isReservedCategoryName(cleanName)) {
                null
            } else {
                localLibraryStore.getOrCreateCategory(cleanName)?.id
            }
            val entry = cleanName to customId
            map[cat.order] = entry
            if (cat.id != 0L && cat.id !in map) {
                map[cat.id] = entry
            }
        }
        return CategoryMapping(map)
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
            entryStatus: Int = 0,
            progress: Int,
            categoryNames: List<String> = emptyList(),
            totalParts: Int = 0,
            completedParts: Int = 0,
        ): String {
            val bestTracker = selectBestTracker(tracking)
            val mapped = bestTracker?.let { mapTrackerStatus(it.syncId, it.status) }
            if (mapped != null) return mapped

            inferStatusFromCategoryNames(categoryNames)?.let { return it }

            return when {
                totalParts > 0 && completedParts >= totalParts && completedParts > 0 -> "COMPLETED"
                progress > 0 || completedParts > 0 -> "CURRENT"
                else -> "PLANNING"
            }
        }

        internal fun inferStatusFromCategoryNames(categoryNames: List<String>): String? {
            val normalized = categoryNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            if (normalized.isEmpty()) return null
            for (name in normalized) {
                when {
                    name.contains("reread") || name.contains("re-read") ||
                        name.contains("rewatch") || name.contains("re-watch") ||
                        name == "repeating" -> return "REPEATING"
                    name.contains("reading") || name.contains("watching") ||
                        name == "current" || name.contains("ongoing") -> return "CURRENT"
                    name.contains("complet") || name == "finished" || name == "done" -> return "COMPLETED"
                    name.contains("hold") || name.contains("pause") || name == "stalled" -> return "PAUSED"
                    name.contains("drop") -> return "DROPPED"
                    name.contains("plan") || name == "ptr" || name == "ptw" ||
                        name.contains("to read") || name.contains("to watch") || name == "backlog" -> return "PLANNING"
                }
            }
            return null
        }

        internal fun isReservedCategoryName(name: String): Boolean {
            val lower = name.trim().lowercase()
            return lower.isBlank() ||
                lower == "default" ||
                lower == "all" ||
                lower == "current" ||
                lower == "completed" ||
                lower == "paused" ||
                lower == "planning"
        }

        private data class CategoryMapping(
            val byKey: Map<Long, Pair<String, String?>>,
        )

        private data class ResolvedEntryCategories(
            val names: List<String>,
            val customCategoryIds: Set<String>,
        )

        private fun resolveEntryCategories(
            categoryRefs: List<Long>,
            mapping: CategoryMapping,
        ): ResolvedEntryCategories {
            if (categoryRefs.isEmpty()) return ResolvedEntryCategories(emptyList(), emptySet())
            val names = mutableListOf<String>()
            val ids = linkedSetOf<String>()
            for (ref in categoryRefs) {
                val resolved = mapping.byKey[ref] ?: continue
                names.add(resolved.first)
                resolved.second?.let { ids.add(it) }
            }
            return ResolvedEntryCategories(names, ids)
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
