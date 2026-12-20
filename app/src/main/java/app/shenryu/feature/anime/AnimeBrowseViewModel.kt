package app.shenryu.feature.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.core.model.SearchResults
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.anilist.AnilistConstants
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.extensions.ExtensionManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnimeBrowseUiState(
    val selectedSeasonIdx: Int = 1,
    val seasons: List<Pair<String, Int>> = AnilistConstants.currentSeasons(),
    val trending: List<Media> = emptyList(),
    val recentlyUpdated: List<Media> = emptyList(),
    val popular: List<Media> = emptyList(),
    val hasNextPage: Boolean = false,
    val currentPage: Int = 1,
    val includeMyList: Boolean = true,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val activeSourceIndex: Int? = null,
    val activeSourceName: String? = null,
    val sourceCatalog: List<ShowResponse> = emptyList(),
    val isLoadingSourceCatalog: Boolean = false,
    val sourceCatalogError: String? = null,
)

class AnimeBrowseViewModel(
    private val mediaRepository: MediaRepository,
    private val extensionManager: ExtensionManager,
    settingsStore: SettingsStore,
) : ViewModel() {

    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    val trustedSourceNames: StateFlow<List<String>> = extensionManager.animeParsers
        .map { list -> list.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trustedSourceIcons: StateFlow<List<Any?>> = extensionManager.animeParsers
        .map { list -> list.map { it.iconDrawable } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(AnimeBrowseUiState())
    val uiState: StateFlow<AnimeBrowseUiState> = _uiState.asStateFlow()

    init {
        loadAll(initial = true)
    }

    fun openSourceCatalog(sourceIndex: Int, query: String = "") {
        val parser = extensionManager.animeParsers.value.getOrNull(sourceIndex) ?: return
        _uiState.update {
            it.copy(
                activeSourceIndex = sourceIndex,
                activeSourceName = parser.name,
                sourceCatalog = emptyList(),
                isLoadingSourceCatalog = true,
                sourceCatalogError = null,
            )
        }
        viewModelScope.launch {
            val results = runCatching { parser.search(query) }.getOrDefault(emptyList())
            val errMsg = if (results.isEmpty()) parser.statusMessage.value.takeIf { it.isNotBlank() } else null
            _uiState.update {
                it.copy(
                    sourceCatalog = results,
                    isLoadingSourceCatalog = false,
                    sourceCatalogError = errMsg,
                )
            }
        }
    }

    fun dismissSourceCatalog() {
        _uiState.update { it.copy(activeSourceIndex = null, activeSourceName = null, sourceCatalog = emptyList(), isLoadingSourceCatalog = false, sourceCatalogError = null) }
    }

    suspend fun findMatchingMedia(title: String): Media? {
        return runCatching {
            mediaRepository.search(type = "ANIME", page = 1, perPage = 5, search = title)?.results?.firstOrNull()
        }.getOrNull()
    }

    fun loadAll(initial: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial && it.popular.isEmpty(),
                    isRefreshing = !initial,
                    error = null,
                )
            }
            val state = _uiState.value
            val (season, year) = state.seasons[state.selectedSeasonIdx]
            runCatching {
                coroutineScope {
                    val trendingDef = async {
                        mediaRepository.search(
                            type = "ANIME",
                            perPage = 12,
                            sort = AnilistConstants.sortBy[2],
                            season = season,
                            seasonYear = year,
                            hd = true,
                        )?.results.orEmpty()
                    }
                    val updatedDef = async { mediaRepository.getRecentlyUpdated(smaller = true) }
                    val popularDef = async {
                        mediaRepository.search(
                            type = "ANIME",
                            page = 1,
                            sort = AnilistConstants.sortBy[1],
                            onList = if (state.includeMyList) null else false,
                        )
                    }
                    val popRes = popularDef.await()
                    _uiState.update {
                        it.copy(
                            trending = trendingDef.await(),
                            recentlyUpdated = updatedDef.await(),
                            popular = popRes?.results.orEmpty(),
                            hasNextPage = popRes?.hasNextPage == true,
                            currentPage = popRes?.page ?: 1,
                            isLoading = false,
                            isRefreshing = false,
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = err.message ?: "Failed to load anime")
                }
            }
        }
    }

    fun selectSeason(index: Int) {
        if (index !in _uiState.value.seasons.indices || index == _uiState.value.selectedSeasonIdx) return
        _uiState.update { it.copy(selectedSeasonIdx = index) }
        val (season, year) = _uiState.value.seasons[index]
        viewModelScope.launch {
            val trending = mediaRepository.search(
                type = "ANIME",
                perPage = 12,
                sort = AnilistConstants.sortBy[2],
                season = season,
                seasonYear = year,
                hd = true,
            )?.results.orEmpty()
            _uiState.update { it.copy(trending = trending) }
        }
    }

    fun toggleIncludeList(include: Boolean) {
        _uiState.update { it.copy(includeMyList = include, popular = emptyList(), isLoading = true) }
        viewModelScope.launch {
            val res = mediaRepository.search(
                type = "ANIME",
                page = 1,
                sort = AnilistConstants.sortBy[1],
                onList = if (include) null else false,
            )
            _uiState.update {
                it.copy(
                    popular = res?.results.orEmpty(),
                    hasNextPage = res?.hasNextPage == true,
                    currentPage = res?.page ?: 1,
                    isLoading = false,
                )
            }
        }
    }

    fun loadNextPopularPage() {
        val state = _uiState.value
        if (state.isLoadingMore || !state.hasNextPage) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val res: SearchResults? = mediaRepository.search(
                type = "ANIME",
                page = state.currentPage + 1,
                sort = AnilistConstants.sortBy[1],
                onList = if (state.includeMyList) null else false,
            )
            _uiState.update { cur ->
                cur.copy(
                    popular = (cur.popular + res?.results.orEmpty()).distinctBy { it.id },
                    hasNextPage = res?.hasNextPage == true,
                    currentPage = res?.page ?: cur.currentPage,
                    isLoadingMore = false,
                )
            }
        }
    }
}
