package app.shenryu.feature.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Book
import app.shenryu.core.model.Episode
import app.shenryu.core.model.FuzzyDate
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.Media
import app.shenryu.core.model.Selected
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.base.SourceRegistry
import app.shenryu.parsers.extensions.ExtensionManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaDetailsUiState(
    val media: Media? = null,
    val selected: Selected = Selected(),
    val activeTab: Int = 0, // 0 = Info, 1 = Watch / Read
    val isLoadingDetails: Boolean = true,
    val isLoadingContent: Boolean = false,
    val parserStatus: String = "",
    val sourceNames: List<String> = emptyList(),
    val episodes: Map<String, Episode> = emptyMap(),
    val chapters: Map<String, MangaChapter> = emptyMap(),
    val novelResults: List<ShowResponse> = emptyList(),
    val selectedBook: Book? = null,
    val searchResults: List<ShowResponse> = emptyList(),
    val isSearchingSource: Boolean = false,
    val extractedServers: List<VideoContainer> = emptyList(),
    val isExtractingVideos: Boolean = false,
    val activeEpisodeForSelector: Episode? = null,
    val error: String? = null,
)

class MediaDetailsViewModel(
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository,
    private val sourceRegistry: SourceRegistry,
    private val extensionManager: ExtensionManager,
    settingsStore: SettingsStore,
) : ViewModel() {

    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    val userProfile = authRepository.userProfile

    private val _uiState = MutableStateFlow(MediaDetailsUiState())
    val uiState: StateFlow<MediaDetailsUiState> = _uiState.asStateFlow()

    private var loadedMediaId: Int? = null

    init {
        viewModelScope.launch {
            combine(extensionManager.animeParsers, extensionManager.mangaParsers) { _, _ -> }
                .collect {
                    val media = _uiState.value.media ?: return@collect
                    val updatedNames = when {
                        media.isAnime -> sourceRegistry.getAnimeParsers(media.isAdult).map { it.name }
                        media.isNovel -> sourceRegistry.getNovelParsers().map { it.name }
                        else -> sourceRegistry.getMangaParsers(media.isAdult).map { it.name }
                    }
                    if (updatedNames != _uiState.value.sourceNames) {
                        val wasEmpty = if (media.isAnime) _uiState.value.episodes.isEmpty() else _uiState.value.chapters.isEmpty()
                        _uiState.update { it.copy(sourceNames = updatedNames) }
                        if (wasEmpty) {
                            loadContentForCurrentSource(media, _uiState.value.selected)
                        }
                    }
                }
        }
    }

    fun load(mediaId: Int, isMal: Boolean, initialTab: Int) {
        if (loadedMediaId == mediaId) return
        loadedMediaId = mediaId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetails = true, activeTab = initialTab, error = null) }
            val base = mediaRepository.getMedia(mediaId, isMal)
            if (base == null) {
                _uiState.update { it.copy(isLoadingDetails = false, error = "Media not found on AniList") }
                return@launch
            }
            val selected = mediaRepository.loadSelected(base)
            val sourceNames = when {
                base.isAnime -> sourceRegistry.getAnimeParsers(base.isAdult).map { it.name }
                base.isNovel -> sourceRegistry.getNovelParsers().map { it.name }
                else -> sourceRegistry.getMangaParsers(base.isAdult).map { it.name }
            }
            _uiState.update {
                it.copy(
                    media = base.copy(selected = selected),
                    selected = selected,
                    sourceNames = sourceNames,
                )
            }
            val full = mediaRepository.getFullMediaDetails(base).copy(selected = selected)
            _uiState.update { it.copy(media = full, isLoadingDetails = false) }
            loadContentForCurrentSource(full, selected)
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index) }
    }

    fun selectSource(sourceIndex: Int) {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(source = sourceIndex)
        val updatedMedia = media.copy(selected = updated)
        _uiState.update { it.copy(media = updatedMedia, selected = updated) }
        viewModelScope.launch {
            mediaRepository.saveSelected(media.id, updated)
            loadContentForCurrentSource(updatedMedia, updated)
        }
    }

    fun togglePreferDub(dub: Boolean) {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(preferDub = dub)
        val updatedMedia = media.copy(selected = updated)
        _uiState.update { it.copy(media = updatedMedia, selected = updated) }
        viewModelScope.launch {
            mediaRepository.saveSelected(media.id, updated)
            loadContentForCurrentSource(updatedMedia, updated)
        }
    }

    fun toggleReversed() {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(recyclerReversed = !_uiState.value.selected.recyclerReversed)
        _uiState.update { it.copy(selected = updated) }
        viewModelScope.launch { mediaRepository.saveSelected(media.id, updated) }
    }

    fun setViewStyle(style: Int) {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(recyclerStyle = style)
        _uiState.update { it.copy(selected = updated) }
        viewModelScope.launch { mediaRepository.saveSelected(media.id, updated) }
    }

    private fun loadContentForCurrentSource(media: Media, selected: Selected) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingContent = true, parserStatus = "Loading source...") }
            when {
                media.isAnime -> coroutineScope {
                    val parser = sourceRegistry.getAnimeParser(selected.source, media.isAdult)
                    parser.selectDub = selected.preferDub
                    val epsDef = async { sourceRegistry.loadEpisodesFromMedia(selected.source, media) }
                    val kitsuDef = async { kotlinx.coroutines.withTimeoutOrNull(8_000) { mediaRepository.loadKitsuEpisodes(media) }.orEmpty() }
                    val jikanDef = async { kotlinx.coroutines.withTimeoutOrNull(8_000) { mediaRepository.loadFillerEpisodes(media.idMal) }.orEmpty() }

                    val rawEps = epsDef.await()
                    _uiState.update {
                        it.copy(
                            episodes = rawEps,
                            isLoadingContent = false,
                            parserStatus = parser.statusMessage.value,
                        )
                    }

                    val kitsu = kitsuDef.await()
                    val filler = jikanDef.await()
                    if (kitsu.isNotEmpty() || filler.isNotEmpty()) {
                        val merged = rawEps.mapValues { (num, ep) ->
                            val k = kitsu[num]
                            val j = filler[num]
                            ep.copy(
                                title = ep.title ?: k?.title ?: j?.title,
                                description = ep.description ?: k?.description,
                                thumbnail = ep.thumbnail ?: k?.thumbnail,
                                isFiller = ep.isFiller || (j?.isFiller == true),
                            )
                        }
                        _uiState.update { stateNow ->
                            if (stateNow.media?.id == media.id && stateNow.selected.source == selected.source) {
                                stateNow.copy(episodes = merged)
                            } else {
                                stateNow
                            }
                        }
                    }
                }
                media.isNovel -> {
                    val parser = sourceRegistry.getNovelParser(selected.source)
                    val results = runCatching { parser.sortedSearch(media) }.getOrDefault(emptyList())
                    _uiState.update {
                        it.copy(
                            novelResults = results,
                            isLoadingContent = false,
                            parserStatus = parser.statusMessage.value,
                        )
                    }
                }
                else -> {
                    val parser = sourceRegistry.getMangaParser(selected.source, media.isAdult)
                    val chapters = sourceRegistry.loadChaptersFromMedia(selected.source, media)
                    _uiState.update {
                        it.copy(
                            chapters = chapters,
                            isLoadingContent = false,
                            parserStatus = parser.statusMessage.value,
                        )
                    }
                }
            }
        }
    }

    fun searchInSource(query: String) {
        val media = _uiState.value.media ?: return
        val selected = _uiState.value.selected
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingSource = true) }
            val results = when {
                media.isAnime -> sourceRegistry.getAnimeParser(selected.source, media.isAdult).search(query)
                media.isNovel -> sourceRegistry.getNovelParser(selected.source).search(query)
                else -> sourceRegistry.getMangaParser(selected.source, media.isAdult).search(query)
            }
            _uiState.update { it.copy(searchResults = results, isSearchingSource = false) }
        }
    }

    fun overrideSelectedShow(response: ShowResponse) {
        val media = _uiState.value.media ?: return
        val selected = _uiState.value.selected
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingContent = true) }
            when {
                media.isAnime -> {
                    val parser = sourceRegistry.getAnimeParser(selected.source, media.isAdult)
                    parser.saveShowResponse(media.id, response, selected = true)
                    val eps = sourceRegistry.loadEpisodes(parser, response.link, response.extra)
                    _uiState.update { it.copy(episodes = eps, isLoadingContent = false) }
                }
                media.isNovel -> {
                    loadBookDetails(response)
                    _uiState.update { it.copy(isLoadingContent = false) }
                }
                else -> {
                    val parser = sourceRegistry.getMangaParser(selected.source, media.isAdult)
                    parser.saveShowResponse(media.id, response, selected = true)
                    val chaps = sourceRegistry.loadChapters(parser, response)
                    _uiState.update { it.copy(chapters = chaps, isLoadingContent = false) }
                }
            }
        }
    }

    fun loadBookDetails(response: ShowResponse) {
        val selected = _uiState.value.selected
        viewModelScope.launch {
            val parser = sourceRegistry.getNovelParser(selected.source)
            val book = runCatching { parser.loadBook(response.link, response.extra) }.getOrNull()
            _uiState.update { it.copy(selectedBook = book) }
        }
    }

    fun dismissBookDialog() {
        _uiState.update { it.copy(selectedBook = null) }
    }

    fun extractEpisodeStreams(episode: Episode) {
        val media = _uiState.value.media ?: return
        val selected = _uiState.value.selected
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    activeEpisodeForSelector = episode,
                    extractedServers = emptyList(),
                    isExtractingVideos = true,
                )
            }
            val parser = sourceRegistry.getAnimeParser(selected.source, media.isAdult)
            parser.loadByVideoServers(episode.link, episode.extra) { container ->
                if (container.videos.isNotEmpty()) {
                    _uiState.update { cur ->
                        cur.copy(extractedServers = cur.extractedServers + container)
                    }
                }
            }
            _uiState.update { it.copy(isExtractingVideos = false) }
        }
    }

    fun dismissSelector() {
        _uiState.update { it.copy(activeEpisodeForSelector = null, isExtractingVideos = false) }
    }

    fun toggleFavorite() {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            if (mediaRepository.toggleFavorite(media.isAnime, media.id)) {
                _uiState.update { it.copy(media = media.copy(isFav = !media.isFav)) }
            }
        }
    }

    fun saveListEntry(
        progress: Int?,
        score: Int?,
        repeat: Int?,
        notes: String?,
        status: String?,
        private: Boolean,
        startedAt: FuzzyDate,
        completedAt: FuzzyDate,
        customLists: List<String>,
    ) {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            val ok = mediaRepository.saveListEntry(
                media = media,
                progress = progress,
                score = score,
                repeat = repeat,
                notes = notes,
                status = status,
                private = private,
                startedAt = startedAt,
                completedAt = completedAt,
                customLists = customLists.takeIf { it.isNotEmpty() },
            )
            if (ok) {
                val refreshed = mediaRepository.getFullMediaDetails(media)
                _uiState.update { it.copy(media = refreshed) }
            }
        }
    }

    fun deleteListEntry() {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            if (mediaRepository.deleteListEntry(media)) {
                val refreshed = mediaRepository.getFullMediaDetails(media)
                _uiState.update { it.copy(media = refreshed) }
            }
        }
    }
}
