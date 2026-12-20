package app.shenryu.data.anilist

import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.MangaInfo
import app.shenryu.core.model.Media
import app.shenryu.core.model.UserProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GraphQlEnvelope<T>(
    @SerialName("data") val data: T? = null,
)

@Serializable
data class ViewerData(
    @SerialName("Viewer") val viewer: ApiUser? = null,
)

@Serializable
data class UserData(
    @SerialName("User") val user: ApiUser? = null,
)

@Serializable
data class MediaData(
    @SerialName("Media") val media: ApiMedia? = null,
)

@Serializable
data class PageData(
    @SerialName("Page") val page: ApiPage? = null,
)

@Serializable
data class MediaListCollectionData(
    @SerialName("MediaListCollection") val mediaListCollection: ApiMediaListCollection? = null,
)

@Serializable
data class GenreCollectionData(
    @SerialName("GenreCollection") val genreCollection: List<String>? = null,
)

@Serializable
data class MediaTagCollectionData(
    @SerialName("MediaTagCollection") val mediaTagCollection: List<ApiMediaTag>? = null,
)

@Serializable
data class CharacterData(
    @SerialName("Character") val character: ApiCharacter? = null,
)

@Serializable
data class StudioData(
    @SerialName("Studio") val studio: ApiStudio? = null,
)

@Serializable
data class StaffData(
    @SerialName("Staff") val staff: ApiStaff? = null,
)

@Serializable
data class ApiUser(
    val id: Int,
    val name: String? = null,
    val avatar: ApiUserAvatar? = null,
    val bannerImage: String? = null,
    val options: ApiUserOptions? = null,
    val mediaListOptions: ApiMediaListOptions? = null,
    val favourites: ApiFavourites? = null,
    val statistics: ApiUserStatisticTypes? = null,
) {
    fun toDomain(): UserProfile = UserProfile(
        id = id,
        username = name.orEmpty(),
        avatar = avatar?.medium ?: avatar?.large,
        banner = bannerImage,
        episodesWatched = statistics?.anime?.episodesWatched ?: 0,
        chaptersRead = statistics?.manga?.chaptersRead ?: 0,
        adult = options?.displayAdultContent ?: false,
        animeSectionOrder = mediaListOptions?.animeList?.sectionOrder.orEmpty(),
        mangaSectionOrder = mediaListOptions?.mangaList?.sectionOrder.orEmpty(),
        animeCustomLists = mediaListOptions?.animeList?.customLists.orEmpty(),
        mangaCustomLists = mediaListOptions?.mangaList?.customLists.orEmpty(),
    )
}

@Serializable
data class ApiUserAvatar(val large: String? = null, val medium: String? = null)

@Serializable
data class ApiUserOptions(
    val displayAdultContent: Boolean? = null,
    val airingNotifications: Boolean? = null,
    val profileColor: String? = null,
)

@Serializable
data class ApiUserStatisticTypes(
    val anime: ApiUserStatistics? = null,
    val manga: ApiUserStatistics? = null,
)

@Serializable
data class ApiUserStatistics(
    val count: Int? = null,
    val meanScore: Float? = null,
    val minutesWatched: Int? = null,
    val episodesWatched: Int? = null,
    val chaptersRead: Int? = null,
    val volumesRead: Int? = null,
)

@Serializable
data class ApiFavourites(
    val anime: ApiMediaConnection? = null,
    val manga: ApiMediaConnection? = null,
)

@Serializable
data class ApiMediaListOptions(
    val rowOrder: String? = null,
    val animeList: ApiMediaListTypeOptions? = null,
    val mangaList: ApiMediaListTypeOptions? = null,
)

@Serializable
data class ApiMediaListTypeOptions(
    val sectionOrder: List<String>? = null,
    val splitCompletedSectionByFormat: Boolean? = null,
    val customLists: List<String>? = null,
)

@Serializable
data class ApiPage(
    val pageInfo: ApiPageInfo? = null,
    val media: List<ApiMedia>? = null,
    val airingSchedules: List<ApiAiringSchedule>? = null,
    val recommendations: List<ApiRecommendation>? = null,
)

@Serializable
data class ApiPageInfo(
    val total: Int? = null,
    val perPage: Int? = null,
    val currentPage: Int? = null,
    val lastPage: Int? = null,
    val hasNextPage: Boolean? = null,
)

@Serializable
data class ApiAiringSchedule(
    val id: Int? = null,
    val airingAt: Int? = null,
    val timeUntilAiring: Int? = null,
    val episode: Int? = null,
    val mediaId: Int? = null,
    val media: ApiMedia? = null,
)

@Serializable
data class ApiRecommendation(
    val id: Int? = null,
    val rating: Int? = null,
    val mediaRecommendation: ApiMedia? = null,
)

@Serializable
data class ApiRecommendationConnection(
    val nodes: List<ApiRecommendation>? = null,
)

@Serializable
data class ApiMedia(
    val id: Int,
    val idMal: Int? = null,
    val title: ApiMediaTitle? = null,
    val type: String? = null,
    val format: String? = null,
    val status: String? = null,
    val description: String? = null,
    val startDate: FuzzyDate? = null,
    val endDate: FuzzyDate? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val countryOfOrigin: String? = null,
    val source: String? = null,
    val trailer: ApiMediaTrailer? = null,
    val coverImage: ApiCoverImage? = null,
    val bannerImage: String? = null,
    val genres: List<String>? = null,
    val synonyms: List<String>? = null,
    val meanScore: Int? = null,
    val popularity: Int? = null,
    val tags: List<ApiMediaTag>? = null,
    val relations: ApiMediaConnection? = null,
    val characters: ApiCharacterConnection? = null,
    val staffPreview: ApiStaffConnection? = null,
    val studios: ApiStudioConnection? = null,
    val isFavourite: Boolean? = null,
    val isAdult: Boolean? = null,
    val nextAiringEpisode: ApiAiringSchedule? = null,
    val externalLinks: List<ApiExternalLink>? = null,
    val mediaListEntry: ApiMediaList? = null,
    val recommendations: ApiRecommendationConnection? = null,
    val siteUrl: String? = null,
) {
    fun toDomain(preferExtraLargeCover: Boolean = false): Media {
        val isAnime = type == "ANIME"
        val isManga = type == "MANGA"
        return Media(
            id = id,
            idMal = idMal,
            popularity = popularity,
            name = title?.english,
            nameRomaji = title?.romaji.orEmpty(),
            userPreferredName = title?.userPreferred ?: title?.english ?: title?.romaji.orEmpty(),
            cover = if (preferExtraLargeCover) coverImage?.extraLarge ?: coverImage?.large else coverImage?.large,
            banner = bannerImage,
            status = status?.replace('_', ' '),
            format = format?.replace('_', ' '),
            countryOfOrigin = countryOfOrigin,
            isFav = isFavourite ?: false,
            isAdult = isAdult ?: false,
            isListPrivate = mediaListEntry?.private ?: false,
            userListId = mediaListEntry?.id,
            userProgress = mediaListEntry?.progress,
            userScore = mediaListEntry?.score?.toInt() ?: 0,
            userStatus = mediaListEntry?.status,
            userRepeat = mediaListEntry?.repeat ?: 0,
            notes = mediaListEntry?.notes,
            inCustomListsOf = mediaListEntry?.customLists.orEmpty(),
            userStartedAt = mediaListEntry?.startedAt ?: FuzzyDate(),
            userCompletedAt = mediaListEntry?.completedAt ?: FuzzyDate(),
            meanScore = meanScore,
            genres = genres.orEmpty(),
            startDate = startDate,
            endDate = endDate,
            shareLink = siteUrl,
            anime = if (isAnime) AnimeInfo(
                totalEpisodes = episodes,
                episodeDuration = duration,
                season = season,
                seasonYear = seasonYear,
                nextAiringEpisode = nextAiringEpisode?.episode?.minus(1),
                nextAiringEpisodeTime = nextAiringEpisode?.airingAt?.toLong(),
            ) else null,
            manga = if (isManga) MangaInfo(
                totalChapters = chapters,
            ) else null,
        )
    }
}

@Serializable
data class ApiMediaTitle(
    val romaji: String = "",
    val english: String? = null,
    val native: String? = null,
    val userPreferred: String = "",
)

@Serializable
data class ApiCoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
    val medium: String? = null,
    val color: String? = null,
)

@Serializable
data class ApiMediaTrailer(
    val id: String? = null,
    val site: String? = null,
    val thumbnail: String? = null,
)

@Serializable
data class ApiMediaTag(
    val id: Int? = null,
    val name: String = "",
    val rank: Int? = null,
    val isMediaSpoiler: Boolean? = null,
    val isAdult: Boolean? = null,
)

@Serializable
data class ApiExternalLink(
    val url: String? = null,
    val site: String = "",
)

@Serializable
data class ApiMediaList(
    val id: Int? = null,
    val status: String? = null,
    val score: Float? = null,
    val progress: Int? = null,
    val repeat: Int? = null,
    val private: Boolean? = null,
    val notes: String? = null,
    val customLists: Map<String, Boolean>? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
    val updatedAt: Long? = null,
    val media: ApiMedia? = null,
)

@Serializable
data class ApiMediaListCollection(
    val lists: List<ApiMediaListGroup>? = null,
    val user: ApiUser? = null,
)

@Serializable
data class ApiMediaListGroup(
    val entries: List<ApiMediaList>? = null,
    val name: String? = null,
    val isCustomList: Boolean? = null,
)

@Serializable
data class ApiMediaConnection(
    val pageInfo: ApiPageInfo? = null,
    val edges: List<ApiMediaEdge>? = null,
    val nodes: List<ApiMedia>? = null,
)

@Serializable
data class ApiMediaEdge(
    val node: ApiMedia? = null,
    val relationType: String? = null,
    val characterRole: String? = null,
    val staffRole: String? = null,
    val favouriteOrder: Int? = null,
)

@Serializable
data class ApiCharacterConnection(
    val edges: List<ApiCharacterEdge>? = null,
)

@Serializable
data class ApiCharacterEdge(
    val node: ApiCharacter? = null,
    val role: String? = null,
)

@Serializable
data class ApiCharacter(
    val id: Int,
    val name: ApiCharacterName? = null,
    val image: ApiCharacterImage? = null,
    val description: String? = null,
    val gender: String? = null,
    val dateOfBirth: FuzzyDate? = null,
    val age: String? = null,
    val media: ApiMediaConnection? = null,
)

@Serializable
data class ApiCharacterName(
    val full: String? = null,
    val native: String? = null,
    val userPreferred: String? = null,
)

@Serializable
data class ApiCharacterImage(
    val large: String? = null,
    val medium: String? = null,
)

@Serializable
data class ApiStaffConnection(
    val edges: List<ApiStaffEdge>? = null,
)

@Serializable
data class ApiStaffEdge(
    val role: String? = null,
    val node: ApiStaff? = null,
)

@Serializable
data class ApiStaff(
    val id: Int,
    val name: ApiStaffName? = null,
    val staffMedia: ApiMediaConnection? = null,
)

@Serializable
data class ApiStaffName(val userPreferred: String? = null)

@Serializable
data class ApiStudioConnection(
    val nodes: List<ApiStudio>? = null,
)

@Serializable
data class ApiStudio(
    val id: Int,
    val name: String? = null,
    val siteUrl: String? = null,
    val media: ApiMediaConnection? = null,
)
