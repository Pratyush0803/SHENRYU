package app.shenryu.core.navigation

import kotlinx.serialization.Serializable

sealed interface ShenryuRoute {
    @Serializable
    data object MainTabs : ShenryuRoute

    @Serializable
    data class Search(
        val type: String = "ANIME",
        val genre: String? = null,
        val tag: String? = null,
        val sortBy: String? = null,
        val season: String? = null,
        val seasonYear: Int? = null,
        val listOnly: Boolean = false,
        val isAdult: Boolean = false,
    ) : ShenryuRoute

    @Serializable
    data class GenreDirectory(val type: String = "ANIME") : ShenryuRoute

    @Serializable
    data class MediaDetails(
        val mediaId: Int,
        val isMal: Boolean = false,
        val cameFromContinue: Boolean = false,
        val initialTab: Int = 0,
    ) : ShenryuRoute

    @Serializable
    data class UserList(
        val userId: Int,
        val username: String,
        val isAnime: Boolean,
    ) : ShenryuRoute

    @Serializable
    data object Calendar : ShenryuRoute

    @Serializable
    data class CharacterDetails(val characterId: Int, val name: String? = null, val image: String? = null) : ShenryuRoute

    @Serializable
    data class AuthorDetails(val authorId: Int, val name: String? = null) : ShenryuRoute

    @Serializable
    data class StudioDetails(val studioId: Int, val name: String? = null) : ShenryuRoute

    @Serializable
    data object ImageSearch : ShenryuRoute

    @Serializable
    data class Extensions(val initialType: String? = null) : ShenryuRoute

    @Serializable
    data class SourceBrowse(
        val type: String = "ANIME",
        val sourceIndex: Int = 0,
        val initialQuery: String = "",
    ) : ShenryuRoute

    @Serializable
    data object Settings : ShenryuRoute

    @Serializable
    data object UiSettingsRoute : ShenryuRoute

    @Serializable
    data object PlayerSettingsRoute : ShenryuRoute

    @Serializable
    data object ReaderSettingsRoute : ShenryuRoute

    @Serializable
    data object NovelSettingsRoute : ShenryuRoute

    @Serializable
    data object Faq : ShenryuRoute
}
