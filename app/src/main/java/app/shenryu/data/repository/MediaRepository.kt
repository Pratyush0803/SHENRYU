package app.shenryu.data.repository

import app.shenryu.core.model.Author
import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.BackupSourceMapping
import app.shenryu.core.model.Character
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.MangaInfo
import app.shenryu.core.model.Media
import app.shenryu.core.model.SearchResults
import app.shenryu.core.model.Selected
import app.shenryu.core.model.Studio
import app.shenryu.core.storage.LocalLibraryEntry
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.core.storage.TokenStore
import app.shenryu.data.anilist.AnilistMutations
import app.shenryu.data.anilist.AnilistQueries
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.backup.ImportedLibraryEntry
import kotlin.math.absoluteValue
import app.shenryu.data.mal.MalClient
import app.shenryu.data.metadata.AniSkipApi
import app.shenryu.data.metadata.JikanApi
import app.shenryu.data.metadata.KitsuApi
import app.shenryu.data.metadata.TraceMoeApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class MediaRepository(
    private val anilistQueries: AnilistQueries,
    private val anilistMutations: AnilistMutations,
    private val malClient: MalClient,
    private val kitsuApi: KitsuApi,
    private val jikanApi: JikanApi,
    private val aniSkipApi: AniSkipApi,
    private val traceMoeApi: TraceMoeApi,
    private val cacheStore: ShowCacheStore,
    private val settingsStore: SettingsStore,
    private val localLibraryStore: LocalLibraryStore,
    private val tokenStore: TokenStore,
) {
    val localLibraryStateFlow get() = localLibraryStore.stateFlow

    private val _refreshEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val refreshEvents: SharedFlow<Unit> = _refreshEvents.asSharedFlow()

    fun notifyRefresh() {
        _refreshEvents.tryEmit(Unit)
    }

    suspend fun getMedia(id: Int, isMal: Boolean = false): Media? {
        if (id < 0) {
            return localLibraryStore.getEntry(true, id)?.toDomainMedia()
                ?: localLibraryStore.getEntry(false, id)?.toDomainMedia()
                ?: cacheStore.load<Media>("source_media_$id")
        }
        return anilistQueries.getMedia(id, isMal)
    }

    suspend fun getFullMediaDetails(media: Media): Media {
        if (media.id < 0) {
            return localLibraryStore.getEntry(media.isAnime, media.id)?.toDomainMedia() ?: media
        }
        val remote = anilistQueries.getMediaDetails(media)
        val local = localLibraryStore.getEntry(media.isAnime, media.id) ?: return remote
        return remote.copy(
            userStatus = remote.userStatus ?: local.status,
            userProgress = maxOf(remote.userProgress ?: 0, local.progress).takeIf { it > 0 } ?: remote.userProgress,
            userScore = if (remote.userScore > 0) remote.userScore else local.score,
            userRepeat = if (remote.userRepeat > 0) remote.userRepeat else local.repeat,
            notes = remote.notes ?: local.notes,
            isFav = remote.isFav || local.isFav,
        )
    }

    suspend fun saveSourceMedia(media: Media) {
        if (media.id < 0) cacheStore.save("source_media_${media.id}", media)
    }

    suspend fun getLocalLibraryEntries(): List<Media> {
        val byKey = linkedMapOf<String, Media>()
        val localState = localLibraryStore.getState()
        for (entry in localState.entries.values) {
            val media = entry.toDomainMedia()
            byKey["${media.isAnime}:${media.id}"] = media
        }
        val imported = cacheStore.load<List<ImportedLibraryEntry>>(BackupImporter.IMPORTED_LIBRARY_KEY).orEmpty()
        for (entry in imported) {
            if (!entry.favorite) continue
            val isAnime = entry.mediaType.equals("ANIME", ignoreCase = true)
            val resolvedId = entry.mediaId ?: -((entry.url.hashCode().absoluteValue).coerceAtLeast(1))
            val mapKey = "$isAnime:$resolvedId"
            val existing = byKey[mapKey]
            val media = if (existing != null) {
                existing.copy(
                    userProgress = maxOf(existing.userProgress ?: 0, entry.progress),
                    userStatus = existing.userStatus ?: entry.status,
                    userUpdatedAt = existing.userUpdatedAt ?: (entry.updatedAtMs / 1000L),
                    isFav = existing.isFav || entry.favorite,
                )
            } else {
                Media(
                    id = resolvedId,
                    name = entry.title,
                    userPreferredName = entry.title,
                    cover = entry.thumbnailUrl,
                    userProgress = entry.progress,
                    userStatus = entry.status,
                    userUpdatedAt = entry.updatedAtMs / 1000L,
                    isFav = entry.favorite,
                    anime = if (isAnime) AnimeInfo() else null,
                    manga = if (!isAnime) MangaInfo() else null,
                ).also { created ->
                    if (created.id < 0) saveSourceMedia(created)
                }
            }
            byKey[mapKey] = media
        }
        return byKey.values.toList()
    }

    suspend fun loadKitsuEpisodes(media: Media): Map<String, Episode> =
        kitsuApi.getEpisodesDetails(media.id)?.second.orEmpty()

    suspend fun loadFillerEpisodes(malId: Int?): Map<String, Episode> =
        if (malId != null) jikanApi.getEpisodes(malId) else emptyMap()

    suspend fun loadAniSkipTimes(
        malId: Int?,
        episodeNum: Int?,
        durationSec: Long,
        useProxy: Boolean,
    ): List<AniSkipApi.Stamp> {
        if (malId == null || episodeNum == null || durationSec <= 0L) return emptyList()
        return aniSkipApi.getSkipTimes(malId, episodeNum, durationSec, useProxy)
    }

    suspend fun getHomeBanners(): Pair<String?, String?> = anilistQueries.getBannerImages()
    suspend fun getContinueMedia(type: String, planned: Boolean = false): List<Media> =
        anilistQueries.continueMedia(type, planned)

    suspend fun getFavoriteMedia(isAnime: Boolean): List<Media> = anilistQueries.favMedia(isAnime)
    suspend fun getRecommendations(): List<Media> = anilistQueries.recommendations()
    suspend fun getGenresAndTags() = anilistQueries.getGenresAndTags()
    suspend fun getGenreThumbnail(genre: String) = anilistQueries.getGenreThumbnail(genre)
    suspend fun getRecentlyUpdated(
        smaller: Boolean = true,
        greater: Long = 0L,
        lesser: Long = System.currentTimeMillis() / 1000L - 10_000L,
    ) = anilistQueries.recentlyUpdated(smaller, greater, lesser)

    suspend fun search(
        type: String,
        page: Int = 1,
        perPage: Int = 50,
        search: String? = null,
        sort: String? = null,
        genres: List<String>? = null,
        tags: List<String>? = null,
        format: String? = null,
        isAdult: Boolean = false,
        onList: Boolean? = null,
        excludedGenres: List<String>? = null,
        excludedTags: List<String>? = null,
        seasonYear: Int? = null,
        season: String? = null,
        hd: Boolean = false,
    ): SearchResults? = anilistQueries.search(
        type = type,
        page = page,
        perPage = perPage,
        search = search,
        sort = sort,
        genres = genres,
        tags = tags,
        format = format,
        isAdult = isAdult,
        onList = onList,
        excludedGenres = excludedGenres,
        excludedTags = excludedTags,
        seasonYear = seasonYear,
        season = season,
        hd = hd,
    )

    suspend fun getUserLists(isAnime: Boolean, userId: Int, sortOrder: String? = null): Map<String, List<Media>> =
        anilistQueries.getMediaLists(isAnime, userId, sortOrder)

    suspend fun getUserListsOrNull(isAnime: Boolean, userId: Int, sortOrder: String? = null): Map<String, List<Media>>? =
        anilistQueries.getMediaListsOrNull(isAnime, userId, sortOrder)

    suspend fun getCharacterDetails(id: Int): Character? = anilistQueries.getCharacterDetails(id)
    suspend fun getStudioDetails(id: Int): Studio? = anilistQueries.getStudioDetails(id)
    suspend fun getAuthorDetails(id: Int): Author? = anilistQueries.getAuthorDetails(id)
    suspend fun searchByImage(imageBytes: ByteArray): TraceMoeApi.SearchResult? =
        traceMoeApi.searchImage(imageBytes)

    suspend fun toggleFavorite(isAnime: Boolean, mediaId: Int): Boolean {
        if (mediaId < 0) return false
        return anilistMutations.toggleFav(isAnime, mediaId)
    }

    suspend fun toggleFavorite(media: Media): Boolean {
        val nextFav = !(localLibraryStore.getEntry(media.isAnime, media.id)?.isFav ?: media.isFav)
        var syncedRemotely = false
        if (media.id > 0 && !tokenStore.getAnilistToken().isNullOrBlank()) {
            syncedRemotely = runCatching { anilistMutations.toggleFav(media.isAnime, media.id) }.getOrDefault(false)
        }
        val prev = localLibraryStore.getEntry(media.isAnime, media.id)
        if (prev != null) {
            localLibraryStore.addOrUpdateEntry(
                media = media,
                isFav = nextFav,
                pendingTrackerSync = prev.pendingTrackerSync || !syncedRemotely,
            )
        } else {
            localLibraryStore.addOrUpdateEntry(
                media = media,
                status = media.userStatus ?: LocalLibraryState.KEY_CURRENT,
                isFav = nextFav,
                pendingTrackerSync = !syncedRemotely,
            )
        }
        notifyRefresh()
        return true
    }

    suspend fun addToLibrary(
        media: Media,
        status: String = LocalLibraryState.KEY_CURRENT,
        categoryIds: Set<String>? = null,
    ): LocalLibraryEntry {
        val prevProgress = localLibraryStore.getEntry(media.isAnime, media.id)?.progress ?: media.userProgress ?: 0
        var syncedRemotely = false
        if (media.id > 0 && !tokenStore.getAnilistToken().isNullOrBlank()) {
            syncedRemotely = runCatching {
                anilistMutations.editList(
                    mediaId = media.id,
                    status = status,
                    progress = prevProgress,
                )
            }.getOrDefault(false)
            if (syncedRemotely) {
                malClient.editList(
                    idMal = media.idMal,
                    isAnime = media.isAnime,
                    progress = prevProgress,
                    status = status,
                )
            }
        }
        val entry = localLibraryStore.addOrUpdateEntry(
            media = media,
            status = status,
            categoryIds = categoryIds,
            pendingTrackerSync = !syncedRemotely,
        )
        notifyRefresh()
        return entry
    }

    suspend fun setLibraryCategories(media: Media, categoryIds: Set<String>, status: String? = null) {
        val prev = localLibraryStore.getEntry(media.isAnime, media.id)
        val prog = prev?.progress ?: media.userProgress ?: 0
        var syncedRemotely = false
        if (status != null && media.id > 0 && !tokenStore.getAnilistToken().isNullOrBlank()) {
            syncedRemotely = runCatching {
                anilistMutations.editList(mediaId = media.id, status = status, progress = prog)
            }.getOrDefault(false)
            if (syncedRemotely) {
                malClient.editList(
                    idMal = media.idMal,
                    isAnime = media.isAnime,
                    progress = prog,
                    status = status,
                )
            }
        }
        val pending = when {
            status != null && !syncedRemotely -> true
            prev == null -> !syncedRemotely
            else -> prev.pendingTrackerSync
        }
        localLibraryStore.addOrUpdateEntry(
            media = media,
            status = status,
            categoryIds = categoryIds,
            pendingTrackerSync = pending,
        )
        notifyRefresh()
    }

    suspend fun syncRemoteEntry(
        media: Media,
        progress: Int? = null,
        score: Int? = null,
        repeat: Int? = null,
        notes: String? = null,
        status: String? = null,
        private: Boolean? = null,
        startedAt: FuzzyDate? = null,
        completedAt: FuzzyDate? = null,
        customLists: List<String>? = null,
    ): Boolean {
        if (media.id <= 0 || tokenStore.getAnilistToken().isNullOrBlank()) return false
        val ok = runCatching {
            anilistMutations.editList(
                mediaId = media.id,
                progress = progress,
                score = score,
                repeat = repeat,
                notes = notes,
                status = status,
                private = private,
                startedAt = startedAt,
                completedAt = completedAt,
                customLists = customLists,
            )
        }.getOrDefault(false)
        if (ok) {
            malClient.editList(
                idMal = media.idMal,
                isAnime = media.isAnime,
                progress = progress,
                score = score,
                status = status ?: media.userStatus ?: "CURRENT",
                rewatch = repeat,
                start = startedAt,
                end = completedAt,
            )
        }
        return ok
    }

    suspend fun saveListEntry(
        media: Media,
        progress: Int? = null,
        score: Int? = null,
        repeat: Int? = null,
        notes: String? = null,
        status: String? = null,
        private: Boolean? = null,
        startedAt: FuzzyDate? = null,
        completedAt: FuzzyDate? = null,
        customLists: List<String>? = null,
    ): Boolean {
        val syncedRemotely = syncRemoteEntry(
            media = media,
            progress = progress,
            score = score,
            repeat = repeat,
            notes = notes,
            status = status,
            private = private,
            startedAt = startedAt,
            completedAt = completedAt,
            customLists = customLists,
        )
        localLibraryStore.addOrUpdateEntry(
            media = media,
            status = status ?: media.userStatus ?: LocalLibraryState.KEY_CURRENT,
            progress = progress,
            score = score,
            repeat = repeat,
            notes = notes,
            pendingTrackerSync = !syncedRemotely,
        )
        notifyRefresh()
        return true
    }

    suspend fun deleteListEntry(media: Media): Boolean {
        return deleteListEntries(listOf(media), removeFromTrackers = true)
    }

    suspend fun deleteListEntries(
        items: Collection<Media>,
        removeFromTrackers: Boolean = true,
    ): Boolean {
        if (items.isEmpty()) return true
        localLibraryStore.removeEntries(items.map { it.isAnime to it.id })
        removeImportedEntries(items)
        if (removeFromTrackers && !tokenStore.getAnilistToken().isNullOrBlank()) {
            for (media in items) {
                val listId = media.userListId
                if (listId != null) {
                    val ok = runCatching { anilistMutations.deleteList(listId) }.getOrDefault(false)
                    if (ok) {
                        runCatching { malClient.deleteList(media.isAnime, media.idMal) }
                    }
                }
            }
        }
        notifyRefresh()
        return true
    }

    private suspend fun removeImportedEntries(items: Collection<Media>) {
        val existing = cacheStore.load<List<ImportedLibraryEntry>>(BackupImporter.IMPORTED_LIBRARY_KEY)
            ?: return
        val keysToRemove = items.map { media -> media.isAnime to media.id }.toSet()
        val filtered = existing.filterNot { entry ->
            val isAnime = entry.mediaType.equals("ANIME", ignoreCase = true)
            val resolvedId = entry.mediaId ?: -((entry.url.hashCode().absoluteValue).coerceAtLeast(1))
            (isAnime to resolvedId) in keysToRemove
        }
        if (filtered.size != existing.size) {
            cacheStore.save(BackupImporter.IMPORTED_LIBRARY_KEY, filtered)
        }
    }

    suspend fun saveBackupSourceMapping(isAnime: Boolean, mediaId: Int, mapping: BackupSourceMapping) {
        cacheStore.save("backup_source_${isAnime}_$mediaId", mapping)
    }

    suspend fun loadBackupSourceMapping(isAnime: Boolean, mediaId: Int): BackupSourceMapping? {
        return cacheStore.load("backup_source_${isAnime}_$mediaId")
    }

    suspend fun loadSelected(media: Media): Selected {
        cacheStore.load<Selected>("${media.isAnime}:${media.id}-select")?.let { return it }
        cacheStore.load<Selected>("${media.id}-select")?.let { return it }
        val general = settingsStore.getGeneralSettings()
        val initial = Selected(
            source = if (media.isAdult) 0 else if (media.isAnime) general.defaultAnimeSource else general.defaultMangaSource,
            preferDub = general.preferDub,
        )
        saveSelected(media.id, initial, isAnime = media.isAnime)
        return initial
    }

    suspend fun saveSelected(mediaId: Int, selected: Selected, isAnime: Boolean? = null) {
        cacheStore.save("$mediaId-select", selected)
        if (isAnime != null) {
            cacheStore.save("${isAnime}:$mediaId-select", selected)
        }
    }
}
