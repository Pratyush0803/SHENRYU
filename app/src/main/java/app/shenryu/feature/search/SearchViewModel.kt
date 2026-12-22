package app.shenryu.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.navigation.ShenryuRoute
import app.shenryu.data.anilist.AnilistConstants
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.extensions.ExtensionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val type: String = "ANIME",
    val query: String = "",
    val sort: String? = AnilistConstants.sortBy[1],
    val format: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val selectedGenres: List<String> = emptyList(),
    val excludedGenres: List<String> = emptyList(),
    val selectedTags: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val onList: Boolean? = null,
    val isAdult: Boolean = false,
    val adultAllowed: Boolean = false,
    val availableGenres: List<String> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val gridMode: Boolean = true,
    val results: List<Media> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val activeSourceIndex: Int? = null,
    val activeSourceName: String? = null,
    val sourceCatalog: List<ShowResponse> = emptyList(),
    val isLoadingSourceCatalog: Boolean = false,
    val sourceCatalogError: String? = null,
)

class SearchViewModel(
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository,
    private val extensionManager: ExtensionManager,
) : ViewModel() {

    val trustedAnimeSources: StateFlow<List<String>> = extensionManager.animeParsers
        .map { list -> list.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trustedMangaSources: StateFlow<List<String>> = extensionManager.mangaParsers
        .map { list -> list.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun openSourceCatalog(sourceIndex: Int, customQuery: String = _uiState.value.query) {
        val isAnime = _uiState.value.type == "ANIME"
        val parser = if (isAnime) {
            extensionManager.animeParsers.value.getOrNull(sourceIndex)
        } else {
            extensionManager.mangaParsers.value.getOrNull(sourceIndex)
        } ?: return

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
            val results = runCatching { parser.search(customQuery.trim()) }.getOrDefault(emptyList())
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
        _uiState.update {
            it.copy(
                activeSourceIndex = null,
                activeSourceName = null,
                sourceCatalog = emptyList(),
                isLoadingSourceCatalog = false,
                sourceCatalogError = null,
            )
        }
    }

    suspend fun findMatchingMedia(title: String): Media? {
        val type = _uiState.value.type
        return runCatching {
            mediaRepository.search(type = type, page = 1, perPage = 5, search = title)?.results?.let { app.shenryu.data.backup.BackupImporter.pickBestSearchMatch(title, it) }
        }.getOrNull()
    }

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var initialized = false
    private var generation = 0
    private var submitted: SearchUiState? = null
    private var searchJob: Job? = null

    fun initFromRoute(route: ShenryuRoute.Search) {
        if (initialized) return
        initialized = true
        val adultOk = authRepository.userProfile.value?.adult == true
        _uiState.update {
            it.copy(
                type = route.type,
                selectedGenres = listOfNotNull(route.genre),
                selectedTags = listOfNotNull(route.tag),
                sort = route.sortBy ?: AnilistConstants.sortBy[1],
                season = route.season,
                seasonYear = route.seasonYear,
                onList = if (route.listOnly) true else null,
                isAdult = adultOk && route.isAdult,
                adultAllowed = adultOk,
            )
        }
        loadMetadata()
        runSearch(immediate = true)
    }

    private fun loadMetadata() {
        viewModelScope.launch {
            val pair = mediaRepository.getGenresAndTags() ?: return@launch
            val state = _uiState.value
            val tags = if (state.isAdult) pair.second[true].orEmpty() else pair.second[false].orEmpty()
            _uiState.update { it.copy(availableGenres = pair.first, availableTags = tags) }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        runSearch(immediate = false)
    }

    fun toggleGridMode() {
        _uiState.update { it.copy(gridMode = !it.gridMode) }
    }

    fun applyFilters(
        type: String,
        sort: String?,
        format: String?,
        season: String?,
        seasonYear: Int?,
        selectedGenres: List<String>,
        excludedGenres: List<String>,
        selectedTags: List<String>,
        excludedTags: List<String>,
        onList: Boolean?,
        isAdult: Boolean,
    ) {
        _uiState.update {
            it.copy(
                type = type,
                sort = sort,
                format = format,
                season = season,
                seasonYear = seasonYear,
                selectedGenres = selectedGenres,
                excludedGenres = excludedGenres,
                selectedTags = selectedTags,
                excludedTags = excludedTags,
                onList = onList,
                isAdult = isAdult,
            )
        }
        loadMetadata()
        runSearch(immediate = true)
    }

    fun clearFilters() {
        _uiState.update {
            it.copy(
                sort = AnilistConstants.sortBy[1],
                format = null,
                season = null,
                seasonYear = null,
                selectedGenres = emptyList(),
                excludedGenres = emptyList(),
                selectedTags = emptyList(),
                excludedTags = emptyList(),
                onList = null,
                isAdult = false,
            )
        }
        runSearch(immediate = true)
    }

    fun runSearch(immediate: Boolean = true) {
        val request = ++generation
        submitted = null
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(380L)
            val s = _uiState.value
            _uiState.update { it.copy(isLoading = true, isLoadingMore = false, error = null) }
            val res = mediaRepository.search(
                type = s.type,
                page = 1,
                search = s.query.takeIf { it.isNotBlank() },
                sort = s.sort,
                genres = s.selectedGenres.takeIf { it.isNotEmpty() },
                excludedGenres = s.excludedGenres.takeIf { it.isNotEmpty() },
                tags = s.selectedTags.takeIf { it.isNotEmpty() },
                excludedTags = s.excludedTags.takeIf { it.isNotEmpty() },
                format = s.format,
                isAdult = s.isAdult,
                onList = s.onList,
                seasonYear = s.seasonYear,
                season = s.season,
            )
            if (request != generation) return@launch
            submitted = s
            _uiState.update {
                it.copy(
                    results = res?.results.orEmpty(),
                    page = res?.page ?: 1,
                    hasNextPage = res?.hasNextPage == true,
                    isLoading = false,
                    error = if (res == null) "No response from AniList" else null,
                )
            }
        }
    }

    fun loadNextPage() {
        val request = generation
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasNextPage) return
        val s = submitted?.copy(page = state.page) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val res = mediaRepository.search(
                type = s.type,
                page = s.page + 1,
                search = s.query.takeIf { it.isNotBlank() },
                sort = s.sort,
                genres = s.selectedGenres.takeIf { it.isNotEmpty() },
                excludedGenres = s.excludedGenres.takeIf { it.isNotEmpty() },
                tags = s.selectedTags.takeIf { it.isNotEmpty() },
                excludedTags = s.excludedTags.takeIf { it.isNotEmpty() },
                format = s.format,
                isAdult = s.isAdult,
                onList = s.onList,
                seasonYear = s.seasonYear,
                season = s.season,
            )
            if (request != generation) return@launch
            _uiState.update { cur ->
                cur.copy(
                    results = (cur.results + res?.results.orEmpty()).distinctBy { it.id },
                    page = res?.page ?: cur.page,
                    hasNextPage = res?.hasNextPage == true,
                    isLoadingMore = false,
                )
            }
        }
    }
}
