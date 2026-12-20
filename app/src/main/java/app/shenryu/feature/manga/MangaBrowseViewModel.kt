package app.shenryu.feature.manga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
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

data class MangaBrowseUiState(
    val trendingManga: List<Media> = emptyList(),
    val trendingNovels: List<Media> = emptyList(),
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

class MangaBrowseViewModel(
    private val mediaRepository: MediaRepository,
    private val extensionManager: ExtensionManager,
    settingsStore: SettingsStore,
) : ViewModel() {

    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    val trustedSourceNames: StateFlow<List<String>> = extensionManager.mangaParsers
        .map { list -> list.map { it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trustedSourceIcons: StateFlow<List<Any?>> = extensionManager.mangaParsers
        .map { list -> list.map { it.iconDrawable } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(MangaBrowseUiState())
    val uiState: StateFlow<MangaBrowseUiState> = _uiState.asStateFlow()

    init {
        loadAll(initial = true)
    }

    fun openSourceCatalog(sourceIndex: Int, query: String = "") {
        val parser = extensionManager.mangaParsers.value.getOrNull(sourceIndex) ?: return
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
            mediaRepository.search(type = "MANGA", page = 1, perPage = 5, search = title)?.results?.firstOrNull()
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
            val include = _uiState.value.includeMyList
            runCatching {
                coroutineScope {
                    val trendingDef = async {
                        mediaRepository.search(
                            type = "MANGA",
                            perPage = 10,
                            sort = AnilistConstants.sortBy[2],
                            hd = true,
                        )?.results.orEmpty()
                    }
                    val novelsDef = async {
                        mediaRepository.search(
                            type = "MANGA",
                            perPage = 10,
                            sort = AnilistConstants.sortBy[2],
                            format = "NOVEL",
                        )?.results.orEmpty()
                    }
                    val popularDef = async {
                        mediaRepository.search(
                            type = "MANGA",
                            page = 1,
                            sort = AnilistConstants.sortBy[1],
                            onList = if (include) null else false,
                        )
                    }
                    val popRes = popularDef.await()
                    _uiState.update {
                        it.copy(
                            trendingManga = trendingDef.await(),
                            trendingNovels = novelsDef.await(),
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
                    it.copy(isLoading = false, isRefreshing = false, error = err.message ?: "Failed to load manga")
                }
            }
        }
    }

    fun toggleIncludeList(include: Boolean) {
        _uiState.update { it.copy(includeMyList = include, popular = emptyList(), isLoading = true) }
        viewModelScope.launch {
            val res = mediaRepository.search(
                type = "MANGA",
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

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoadingMore || !state.hasNextPage) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val res = mediaRepository.search(
                type = "MANGA",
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
