package app.shenryu.core.model

import app.shenryu.core.storage.TitleLanguage
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: Int,
    val username: String,
    val avatar: String? = null,
    val banner: String? = null,
    val episodesWatched: Int = 0,
    val chaptersRead: Int = 0,
    val adult: Boolean = false,
    val animeSectionOrder: List<String> = emptyList(),
    val mangaSectionOrder: List<String> = emptyList(),
    val animeCustomLists: List<String> = emptyList(),
    val mangaCustomLists: List<String> = emptyList(),
)

@Serializable
data class Selected(
    val window: Int = 0,
    val source: Int = 0,
    val preferDub: Boolean = false,
    val videoIndex: Int = 0,
    val server: String? = null,
    val recyclerStyle: Int? = null,
    val recyclerReversed: Boolean = false,
    val latest: Float = 0f,
    val chip: Int = 0,
    val readerDirection: Int? = null,
    val readerLayout: Int? = null,
    val readerDualPage: Int? = null,
    val sourceId: Long? = null,
    val sourceName: String? = null,
    val manualOverride: Boolean = false,
)

@Serializable
data class BackupSourceMapping(
    val sourceId: Long,
    val sourceName: String? = null,
    val showUrl: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val isAnime: Boolean,
)

@Serializable
data class Studio(
    val id: String,
    val name: String,
    val yearMedia: Map<String, List<Media>>? = null,
)

@Serializable
data class Author(
    val id: String,
    val name: String,
    val yearMedia: Map<String, List<Media>>? = null,
)

@Serializable
data class Character(
    val id: Int,
    val name: String? = null,
    val image: String? = null,
    val banner: String? = null,
    val role: String = "",
    val description: String? = null,
    val age: String? = null,
    val gender: String? = null,
    val dateOfBirth: FuzzyDate? = null,
    val roles: List<Media> = emptyList(),
)

@Serializable
data class AnimeInfo(
    val totalEpisodes: Int? = null,
    val episodeDuration: Int? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val nextAiringEpisode: Int? = null,
    val nextAiringEpisodeTime: Long? = null,
    val youtube: String? = null,
    val mainStudio: Studio? = null,
    val author: Author? = null,
    val op: List<String> = emptyList(),
    val ed: List<String> = emptyList(),
    val selectedEpisode: String? = null,
)

@Serializable
data class MangaInfo(
    val totalChapters: Int? = null,
    val author: Author? = null,
    val selectedChapter: String? = null,
)

@Serializable
data class Media(
    val id: Int,
    val idMal: Int? = null,
    val typeMal: String? = null,
    val name: String? = null,
    val nameRomaji: String = "",
    val userPreferredName: String = "",
    val cover: String? = null,
    val banner: String? = null,
    val relation: String? = null,
    val popularity: Int? = null,
    val isAdult: Boolean = false,
    val isFav: Boolean = false,
    val notify: Boolean = false,
    val userListId: Int? = null,
    val isListPrivate: Boolean = false,
    val notes: String? = null,
    val userProgress: Int? = null,
    val userStatus: String? = null,
    val userScore: Int = 0,
    val userRepeat: Int = 0,
    val userUpdatedAt: Long? = null,
    val userStartedAt: FuzzyDate = FuzzyDate(),
    val userCompletedAt: FuzzyDate = FuzzyDate(),
    val inCustomListsOf: Map<String, Boolean> = emptyMap(),
    val userFavOrder: Int? = null,
    val status: String? = null,
    val format: String? = null,
    val source: String? = null,
    val countryOfOrigin: String? = null,
    val meanScore: Int? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val description: String? = null,
    val synonyms: List<String> = emptyList(),
    val trailer: String? = null,
    val startDate: FuzzyDate? = null,
    val endDate: FuzzyDate? = null,
    val characters: List<Character> = emptyList(),
    val prequel: Media? = null,
    val sequel: Media? = null,
    val relations: List<Media> = emptyList(),
    val recommendations: List<Media> = emptyList(),
    val vrvId: String? = null,
    val crunchySlug: String? = null,
    val nameMal: String? = null,
    val shareLink: String? = null,
    val selected: Selected? = null,
    val idKitsu: String? = null,
    val cameFromContinue: Boolean = false,
    val anime: AnimeInfo? = null,
    val manga: MangaInfo? = null,
) {
    val isAnime: Boolean get() = anime != null
    val isManga: Boolean get() = manga != null
    val isNovel: Boolean get() = format.equals("NOVEL", ignoreCase = true)

    fun mainName(): String = nameMal ?: name ?: nameRomaji.ifBlank { userPreferredName }
    fun mangaName(): String = if (countryOfOrigin != "JP") mainName() else nameRomaji.ifBlank { userPreferredName }

    fun displayTitle(language: TitleLanguage = TitleLanguage.ENGLISH): String = when (language) {
        TitleLanguage.ENGLISH ->
            name?.takeIf { it.isNotBlank() }
                ?: nameMal?.takeIf { it.isNotBlank() }
                ?: userPreferredName.ifBlank { nameRomaji }
        TitleLanguage.ROMAJI ->
            nameRomaji.ifBlank { userPreferredName.ifBlank { name.orEmpty() } }
        TitleLanguage.ANILIST_PREFERRED ->
            userPreferredName.ifBlank { name ?: nameRomaji }
    }
}

@Serializable
data class SearchResults(
    val type: String,
    val isAdult: Boolean = false,
    val onList: Boolean? = null,
    val perPage: Int? = null,
    val search: String? = null,
    val sort: String? = null,
    val genres: List<String>? = null,
    val excludedGenres: List<String>? = null,
    val tags: List<String>? = null,
    val excludedTags: List<String>? = null,
    val format: String? = null,
    val seasonYear: Int? = null,
    val season: String? = null,
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val results: List<Media> = emptyList(),
)
