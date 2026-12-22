package app.shenryu.feature.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.AnimeInfo
import app.shenryu.core.model.Author
import app.shenryu.core.model.MangaInfo
import app.shenryu.core.model.Media
import app.shenryu.core.model.Selected
import app.shenryu.core.model.ShowResponse
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.base.BaseParser
import app.shenryu.parsers.base.SourceFilterItem
import app.shenryu.parsers.base.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class BrowseListingMode { POPULAR, LATEST, SEARCH }

data class SourceBrowseUiState(
    val mediaType: String = "ANIME",
    val sourceIndex: Int = 0,
    val sourceName: String = "",
    val iconDrawable: Any? = null,
    val hostUrl: String = "",
    val supportsLatest: Boolean = false,
    val listingMode: BrowseListingMode = BrowseListingMode.POPULAR,
    val query: String = "",
    val items: List<ShowResponse> = emptyList(),
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isOpeningItem: Boolean = false,
    val error: String? = null,
    val filters: List<SourceFilterItem> = emptyList(),
    val filterRevision: Int = 0,
)

class SourceBrowseViewModel(
    private val sourceRegistry: SourceRegistry,
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SourceBrowseUiState())
    val uiState: StateFlow<SourceBrowseUiState> = _uiState.asStateFlow()

    private var activeParser: BaseParser? = null

    fun init(type: String, sourceIndex: Int, initialQuery: String) {
        val isAnime = type.equals("ANIME", ignoreCase = true)
        val parser: BaseParser = if (isAnime) {
            sourceRegistry.getAnimeParser(sourceIndex, includeAdult = true)
        } else {
            sourceRegistry.getMangaParser(sourceIndex, includeAdult = true)
        }
        val alreadyLoadedSame = activeParser === parser && _uiState.value.items.isNotEmpty() && initialQuery.isBlank()
        if (alreadyLoadedSame) return

        activeParser = parser
        val startMode = if (initialQuery.isNotBlank()) BrowseListingMode.SEARCH else BrowseListingMode.POPULAR
        _uiState.update {
            SourceBrowseUiState(
                mediaType = if (isAnime) "ANIME" else "MANGA",
                sourceIndex = sourceIndex,
                sourceName = parser.name,
                iconDrawable = parser.iconDrawable,
                hostUrl = parser.hostUrl,
                supportsLatest = parser.supportsLatest,
                listingMode = startMode,
                query = initialQuery,
                filters = parser.getFilterItems(),
            )
        }
        loadFirstPage()
    }

    fun selectMode(mode: BrowseListingMode) {
        if (_uiState.value.listingMode == mode && _uiState.value.items.isNotEmpty()) return
        _uiState.update { it.copy(listingMode = mode) }
        loadFirstPage()
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun submitSearch(useFilters: Boolean = false) {
        _uiState.update { it.copy(listingMode = BrowseListingMode.SEARCH) }
        loadFirstPage(useFilters = useFilters)
    }

    fun resetFilters() {
        val parser = activeParser ?: return
        parser.resetFilters()
        _uiState.update {
            it.copy(
                filters = parser.getFilterItems(),
                filterRevision = it.filterRevision + 1,
            )
        }
    }

    fun bumpFilterRevision() {
        val parser = activeParser ?: return
        _uiState.update {
            it.copy(
                filters = parser.getFilterItems(),
                filterRevision = it.filterRevision + 1,
            )
        }
    }

    private var generation = 0
    private var submittedQuery = ""
    private var submittedFilters = false

    fun loadFirstPage(useFilters: Boolean = false) {
        val parser = activeParser ?: return
        val mode = _uiState.value.listingMode
        val query = _uiState.value.query.trim()
        val request = ++generation
        submittedQuery = query
        submittedFilters = useFilters || query.isBlank()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    error = null,
                    page = 1,
                    items = emptyList(),
                )
            }
            val result = when (mode) {
                BrowseListingMode.POPULAR -> parser.loadPopular(1)
                BrowseListingMode.LATEST -> parser.loadLatest(1)
                BrowseListingMode.SEARCH -> parser.searchPage(1, query, useFilters = useFilters || query.isBlank())
            }
            if (request != generation) return@launch
            val errMsg = if (result.items.isEmpty()) {
                parser.statusMessage.value.takeIf { it.isNotBlank() }
            } else {
                null
            }
            _uiState.update {
                it.copy(
                    items = result.items,
                    page = 1,
                    hasNextPage = result.hasNextPage,
                    isLoading = false,
                    error = errMsg,
                )
            }
        }
    }

    fun loadNextPage() {
        val st = _uiState.value
        val parser = activeParser ?: return
        if (st.isLoading || st.isLoadingMore || !st.hasNextPage) return

        val request = generation
        val nextPage = st.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = when (st.listingMode) {
                BrowseListingMode.POPULAR -> parser.loadPopular(nextPage)
                BrowseListingMode.LATEST -> parser.loadLatest(nextPage)
                BrowseListingMode.SEARCH -> parser.searchPage(nextPage, submittedQuery, useFilters = submittedFilters)
            }
            if (request != generation) return@launch
            val existingLinks = st.items.mapTo(HashSet()) { it.link }
            val merged = st.items + result.items.filter { existingLinks.add(it.link) }
            _uiState.update {
                it.copy(
                    items = merged,
                    page = nextPage,
                    hasNextPage = result.hasNextPage && result.items.isNotEmpty(),
                    isLoadingMore = false,
                )
            }
        }
    }

    fun openShow(show: ShowResponse, onResolved: (mediaId: Int) -> Unit) {
        val parser = activeParser ?: return
        val st = _uiState.value
        val isAnime = st.mediaType == "ANIME"
        val sourceId = when (parser) {
            is app.shenryu.parsers.extensions.DynamicAnimeExtensionAdapter -> parser.sourceId
            is app.shenryu.parsers.extensions.DynamicMangaExtensionAdapter -> parser.sourceId
            else -> null
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningItem = true) }
            val match = runCatching {
                mediaRepository.search(type = st.mediaType, page = 1, perPage = 5, search = show.name)
                    ?.results?.let { app.shenryu.data.backup.BackupImporter.pickBestSearchMatch(show.name, it) }
            }.getOrNull()

            val targetId = if (match != null) {
                val prev = mediaRepository.loadSelected(match)
                mediaRepository.saveSelected(match.id, prev.copy(source = st.sourceIndex, sourceName = parser.name, sourceId = sourceId, manualOverride = true), isAnime)
                parser.saveShowResponse(match.id, show, selected = true)
                match.id
            } else {
                val details = runCatching { parser.loadShowDetails(show) }.getOrNull()
                val rawHash = "${parser.saveName}:${show.link}".hashCode()
                val syntheticId = -((if (rawHash == Int.MIN_VALUE) 1 else abs(rawHash)).coerceAtLeast(1))
                val title = details?.title?.ifBlank { show.name } ?: show.name
                val cover = details?.coverUrl ?: show.coverUrl.url
                val media = Media(
                    id = syntheticId,
                    name = title,
                    nameRomaji = title,
                    userPreferredName = title,
                    cover = cover,
                    banner = details?.bannerUrl ?: cover,
                    description = details?.description,
                    genres = details?.genres.orEmpty(),
                    status = details?.status,
                    format = parser.name,
                    isAdult = parser.isNSFW,
                    selected = Selected(source = st.sourceIndex),
                    anime = if (isAnime) AnimeInfo(author = details?.author?.let { Author(id = "src", name = it) }) else null,
                    manga = if (!isAnime) MangaInfo(author = details?.author?.let { Author(id = "src", name = it) }) else null,
                )
                mediaRepository.saveSourceMedia(media)
                mediaRepository.saveSelected(syntheticId, Selected(source = st.sourceIndex, sourceName = parser.name, sourceId = sourceId, manualOverride = true), isAnime)
                parser.saveShowResponse(syntheticId, show, selected = true)
                syntheticId
            }

            _uiState.update { it.copy(isOpeningItem = false) }
            onResolved(targetId)
        }
    }
}
