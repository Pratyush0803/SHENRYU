package app.shenryu.data.repository

import app.shenryu.core.model.Author
import app.shenryu.core.model.Character
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.Media
import app.shenryu.core.model.SearchResults
import app.shenryu.core.model.Selected
import app.shenryu.core.model.Studio
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.anilist.AnilistMutations
import app.shenryu.data.anilist.AnilistQueries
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
) {
    private val _refreshEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val refreshEvents: SharedFlow<Unit> = _refreshEvents.asSharedFlow()

    fun notifyRefresh() {
        _refreshEvents.tryEmit(Unit)
    }

    suspend fun getMedia(id: Int, isMal: Boolean = false): Media? {
        if (id < 0) return cacheStore.load<Media>("source_media_$id")
        return anilistQueries.getMedia(id, isMal)
    }

    suspend fun getFullMediaDetails(media: Media): Media {
        if (media.id < 0) return media
        return anilistQueries.getMediaDetails(media)
    }

    suspend fun saveSourceMedia(media: Media) {
        if (media.id < 0) cacheStore.save("source_media_${media.id}", media)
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

    suspend fun getCharacterDetails(id: Int): Character? = anilistQueries.getCharacterDetails(id)
    suspend fun getStudioDetails(id: Int): Studio? = anilistQueries.getStudioDetails(id)
    suspend fun getAuthorDetails(id: Int): Author? = anilistQueries.getAuthorDetails(id)
    suspend fun searchByImage(imageBytes: ByteArray): TraceMoeApi.SearchResult? =
        traceMoeApi.searchImage(imageBytes)

    suspend fun toggleFavorite(isAnime: Boolean, mediaId: Int): Boolean =
        anilistMutations.toggleFav(isAnime, mediaId)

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
        val ok = anilistMutations.editList(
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
            notifyRefresh()
        }
        return ok
    }

    suspend fun deleteListEntry(media: Media): Boolean {
        val listId = media.userListId ?: return false
        val ok = anilistMutations.deleteList(listId)
        if (ok) {
            malClient.deleteList(media.isAnime, media.idMal)
            notifyRefresh()
        }
        return ok
    }

    suspend fun loadSelected(media: Media): Selected {
        cacheStore.load<Selected>("${media.id}-select")?.let { return it }
        val general = settingsStore.getGeneralSettings()
        val initial = Selected(
            source = if (media.isAdult) 0 else if (media.isAnime) general.defaultAnimeSource else general.defaultMangaSource,
            preferDub = general.preferDub,
        )
        saveSelected(media.id, initial)
        return initial
    }

    suspend fun saveSelected(mediaId: Int, selected: Selected) {
        cacheStore.save("$mediaId-select", selected)
    }
}
