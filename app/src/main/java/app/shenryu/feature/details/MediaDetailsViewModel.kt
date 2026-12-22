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
import app.shenryu.core.storage.CustomCategory
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.MediaItemProgressRecord
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.base.SourceRegistry
import app.shenryu.parsers.extensions.DynamicAnimeExtensionAdapter
import app.shenryu.parsers.extensions.DynamicMangaExtensionAdapter
import app.shenryu.parsers.extensions.ExtensionManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val isInLibrary: Boolean = false,
    val assignedCategoryIds: Set<String> = emptySet(),
    val customCategories: List<CustomCategory> = emptyList(),
    val itemProgress: MediaItemProgressRecord = MediaItemProgressRecord(),
    val selectedItemKeys: Set<String> = emptySet(),
    val savedSourceHint: String? = null,
    val error: String? = null,
)

class MediaDetailsViewModel(
    private val mediaRepository: MediaRepository,
    private val authRepository: AuthRepository,
    private val sourceRegistry: SourceRegistry,
    private val extensionManager: ExtensionManager,
    settingsStore: SettingsStore,
    val localLibraryStore: LocalLibraryStore,
    private val itemProgressStore: ItemProgressStore,
) : ViewModel() {

    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    val isAnilistLoggedIn: StateFlow<Boolean> = authRepository.isAnilistLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val userProfile = authRepository.userProfile

    private val _uiState = MutableStateFlow(MediaDetailsUiState())
    val uiState: StateFlow<MediaDetailsUiState> = _uiState.asStateFlow()

    private var loadedMediaId: Int? = null
    private var progressObserverJob: Job? = null

    init {
        viewModelScope.launch {
            localLibraryStore.stateFlow.collectLatest { libState ->
                val media = _uiState.value.media
                val entry = media?.let { libState.entries[LocalLibraryState.mediaKey(it.isAnime, it.id)] }
                _uiState.update { state ->
                    state.copy(
                        customCategories = libState.customCategories,
                        assignedCategoryIds = entry?.categoryIds ?: emptySet(),
                        isInLibrary = entry != null || !media?.userStatus.isNullOrBlank(),
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(extensionManager.animeParsers, extensionManager.mangaParsers) { _, _ -> }
                .collect {
                    val media = _uiState.value.media ?: return@collect
                    val updatedNames = when {
                        media.isAnime -> sourceRegistry.getAnimeParsers(media.isAdult).map { it.name }
                        media.isNovel -> sourceRegistry.getNovelParsers().map { it.name }
                        else -> sourceRegistry.getMangaParsers(media.isAdult).map { it.name }
                    }
                    val (resolvedSelected, hint) = resolveSelectedForMedia(media, _uiState.value.selected)
                    val sourceChanged = resolvedSelected != _uiState.value.selected
                    if (updatedNames != _uiState.value.sourceNames || sourceChanged || hint != _uiState.value.savedSourceHint) {
                        val wasEmpty = if (media.isAnime) _uiState.value.episodes.isEmpty() else _uiState.value.chapters.isEmpty()
                        _uiState.update {
                            it.copy(
                                sourceNames = updatedNames,
                                selected = resolvedSelected,
                                media = media.copy(selected = resolvedSelected),
                                savedSourceHint = hint,
                            )
                        }
                        if (wasEmpty || sourceChanged) {
                            loadContentForCurrentSource(media.copy(selected = resolvedSelected), resolvedSelected)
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
                _uiState.update { it.copy(isLoadingDetails = false, error = "Media not found") }
                return@launch
            }
            progressObserverJob?.cancel()
            itemProgressStore.getRecord(base.isAnime, base.id)
            progressObserverJob = viewModelScope.launch {
                itemProgressStore.observeRecord(base.isAnime, base.id).collectLatest { record ->
                    _uiState.update { it.copy(itemProgress = record) }
                }
            }
            val rawSelected = mediaRepository.loadSelected(base)
            val (selected, savedSourceHint) = resolveSelectedForMedia(base, rawSelected)
            val libState = localLibraryStore.getState()
            val localEntry = libState.entries[LocalLibraryState.mediaKey(base.isAnime, base.id)]
            val sourceNames = when {
                base.isAnime -> sourceRegistry.getAnimeParsers(base.isAdult).map { it.name }
                base.isNovel -> sourceRegistry.getNovelParsers().map { it.name }
                else -> sourceRegistry.getMangaParsers(base.isAdult).map { it.name }
            }
            val mergedBase = (localEntry?.let {
                base.copy(
                    userStatus = base.userStatus ?: it.status,
                    userProgress = base.userProgress ?: it.progress,
                    userScore = if (base.userScore > 0) base.userScore else it.score,
                    userRepeat = if (base.userRepeat > 0) base.userRepeat else it.repeat,
                    notes = base.notes ?: it.notes,
                    isFav = base.isFav || it.isFav,
                )
            } ?: base).copy(selected = selected)

            _uiState.update {
                it.copy(
                    media = mergedBase,
                    selected = selected,
                    sourceNames = sourceNames,
                    savedSourceHint = savedSourceHint,
                    customCategories = libState.customCategories,
                    assignedCategoryIds = localEntry?.categoryIds ?: emptySet(),
                    isInLibrary = localEntry != null || !mergedBase.userStatus.isNullOrBlank(),
                )
            }
            val full = mediaRepository.getFullMediaDetails(mergedBase).copy(selected = selected)
            val latestEntry = localLibraryStore.getEntry(full.isAnime, full.id)
            _uiState.update {
                it.copy(
                    media = full,
                    isLoadingDetails = false,
                    assignedCategoryIds = latestEntry?.categoryIds ?: it.assignedCategoryIds,
                    isInLibrary = latestEntry != null || !full.userStatus.isNullOrBlank(),
                )
            }
            loadContentForCurrentSource(full, selected)
        }
    }

    private suspend fun resolveSelectedForMedia(
        media: Media,
        currentSelected: Selected,
    ): Pair<Selected, String?> {
        val mapping = if (currentSelected.manualOverride) null else mediaRepository.loadBackupSourceMapping(media.isAnime, media.id)
        val targetSourceId = mapping?.sourceId ?: currentSelected.sourceId
        val targetSourceName = mapping?.sourceName ?: currentSelected.sourceName
        if (targetSourceId == null && targetSourceName.isNullOrBlank()) {
            return currentSelected to null
        }

        if (media.isAnime) {
            val parsers = sourceRegistry.getAnimeParsers(media.isAdult)
            val matchedIdx = parsers.indexOfFirst {
                targetSourceId != null && (it as? DynamicAnimeExtensionAdapter)?.sourceId == targetSourceId
            }.takeIf { it >= 0 }
                ?: targetSourceName?.takeIf { targetSourceId == null }?.let { sName ->
                    parsers.indexOfFirst { it.name.equals(sName, ignoreCase = true) }
                }?.takeIf { it >= 0 }
            if (matchedIdx != null) {
                val parser = parsers[matchedIdx]
                parser.selectDub = currentSelected.preferDub
                if (mapping != null) {
                    val existingShow = parser.loadSavedShowResponse(media.id)
                    if (existingShow == null || existingShow.link != mapping.showUrl) {
                        parser.saveShowResponse(
                            mediaId = media.id,
                            response = ShowResponse(
                                name = mapping.title,
                                link = mapping.showUrl,
                                coverUrl = mapping.thumbnailUrl.orEmpty(),
                                extra = mapOf("title" to mapping.title),
                            ),
                            selected = true,
                        )
                    }
                }
                val updated = currentSelected.copy(
                    source = matchedIdx,
                    sourceId = targetSourceId,
                    sourceName = parser.name,
                )
                if (updated != currentSelected) {
                    mediaRepository.saveSelected(media.id, updated, isAnime = true)
                }
                return updated to null
            }
            return currentSelected.copy(source = -1) to (targetSourceName ?: targetSourceId?.let { "Extension #$it" })
        } else if (!media.isNovel) {
            val parsers = sourceRegistry.getMangaParsers(media.isAdult)
            val matchedIdx = parsers.indexOfFirst {
                targetSourceId != null && (it as? DynamicMangaExtensionAdapter)?.sourceId == targetSourceId
            }.takeIf { it >= 0 }
                ?: targetSourceName?.takeIf { targetSourceId == null }?.let { sName ->
                    parsers.indexOfFirst { it.name.equals(sName, ignoreCase = true) }
                }?.takeIf { it >= 0 }
            if (matchedIdx != null) {
                val parser = parsers[matchedIdx]
                if (mapping != null) {
                    val existingShow = parser.loadSavedShowResponse(media.id)
                    if (existingShow == null || existingShow.link != mapping.showUrl) {
                        parser.saveShowResponse(
                            mediaId = media.id,
                            response = ShowResponse(
                                name = mapping.title,
                                link = mapping.showUrl,
                                coverUrl = mapping.thumbnailUrl.orEmpty(),
                                extra = mapOf("title" to mapping.title),
                            ),
                            selected = true,
                        )
                    }
                }
                val updated = currentSelected.copy(
                    source = matchedIdx,
                    sourceId = targetSourceId,
                    sourceName = parser.name,
                )
                if (updated != currentSelected) {
                    mediaRepository.saveSelected(media.id, updated, isAnime = false)
                }
                return updated to null
            }
            return currentSelected.copy(source = -1) to (targetSourceName ?: targetSourceId?.let { "Extension #$it" })
        }
        return currentSelected to null
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index) }
    }

    fun selectSource(sourceIndex: Int) {
        val media = _uiState.value.media ?: return
        val sourceId: Long?
        val sourceName: String?
        when {
            media.isAnime -> {
                val p = sourceRegistry.getAnimeParsers(media.isAdult).getOrNull(sourceIndex)
                sourceId = (p as? DynamicAnimeExtensionAdapter)?.sourceId
                sourceName = p?.name
            }
            media.isNovel -> {
                val p = sourceRegistry.getNovelParsers().getOrNull(sourceIndex)
                sourceId = null
                sourceName = p?.name
            }
            else -> {
                val p = sourceRegistry.getMangaParsers(media.isAdult).getOrNull(sourceIndex)
                sourceId = (p as? DynamicMangaExtensionAdapter)?.sourceId
                sourceName = p?.name
            }
        }
        val updated = _uiState.value.selected.copy(
            source = sourceIndex,
            sourceId = sourceId,
            sourceName = sourceName,
            manualOverride = true,
        )
        val updatedMedia = media.copy(selected = updated)
        _uiState.update {
            it.copy(
                media = updatedMedia,
                selected = updated,
                selectedItemKeys = emptySet(),
                savedSourceHint = null,
            )
        }
        viewModelScope.launch {
            mediaRepository.saveSelected(media.id, updated, isAnime = media.isAnime)
            loadContentForCurrentSource(updatedMedia, updated)
        }
    }

    fun toggleItemSelection(itemKey: String) {
        _uiState.update { state ->
            val updated = state.selectedItemKeys.toMutableSet()
            if (!updated.add(itemKey)) updated.remove(itemKey)
            state.copy(selectedItemKeys = updated)
        }
    }

    fun selectAllItems(keys: List<String>) {
        _uiState.update { it.copy(selectedItemKeys = keys.toSet()) }
    }

    fun clearItemSelection() {
        _uiState.update { it.copy(selectedItemKeys = emptySet()) }
    }

    fun toggleSingleItemCompleted(
        link: String,
        number: String,
        currentlyCompleted: Boolean,
        allOrderedItems: List<Pair<String, String>>,
    ) {
        setItemsCompleted(
            targets = listOf(link to number),
            completed = !currentlyCompleted,
            allOrderedItems = allOrderedItems,
        )
    }

    fun setItemsCompleted(
        targets: List<Pair<String, String>>,
        completed: Boolean,
        allOrderedItems: List<Pair<String, String>>,
    ) {
        val media = _uiState.value.media ?: return
        if (targets.isEmpty()) {
            clearItemSelection()
            return
        }
        viewModelScope.launch {
            val updatedRecord = itemProgressStore.setItemsCompleted(
                isAnime = media.isAnime,
                mediaId = media.id,
                items = targets,
                completed = completed,
            )
            _uiState.update { it.copy(itemProgress = updatedRecord, selectedItemKeys = emptySet()) }
            syncProgressAfterItemChange(media, allOrderedItems, updatedRecord)
        }
    }

    fun markPreviousCompleted(
        targetKey: String,
        allOrderedItems: List<Pair<String, String>>,
        completed: Boolean = true,
    ) {
        val idx = allOrderedItems.indexOfFirst { "${it.first}#${it.second}" == targetKey }
        if (idx < 0) return
        setItemsCompleted(
            targets = allOrderedItems.subList(0, idx + 1),
            completed = completed,
            allOrderedItems = allOrderedItems,
        )
    }

    private suspend fun syncProgressAfterItemChange(
        media: Media,
        allOrderedItems: List<Pair<String, String>>,
        record: MediaItemProgressRecord,
    ) {
        val newProgress = ItemProgressStore.computeHighestCompletedNumber(
            items = allOrderedItems,
            record = record,
            fallbackProgress = media.userProgress,
        )
        val updatedMedia = media.copy(userProgress = newProgress)
        _uiState.update { it.copy(media = updatedMedia) }

        val localExists = localLibraryStore.getEntry(media.isAnime, media.id) != null
        val canRemoteSync = (authRepository.isAnilistLoggedIn.first() || authRepository.isMalLoggedIn.first()) && media.id > 0 &&
            (localExists || !media.userStatus.isNullOrBlank())
        if (canRemoteSync) {
            mediaRepository.saveListEntry(
                media = updatedMedia,
                progress = newProgress,
                status = media.userStatus ?: LocalLibraryState.KEY_CURRENT,
            )
        } else if (localExists) {
            localLibraryStore.addOrUpdateEntry(
                media = updatedMedia,
                progress = newProgress,
                pendingTrackerSync = true,
            )
            mediaRepository.notifyRefresh()
        }
    }

    fun togglePreferDub(dub: Boolean) {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(preferDub = dub)
        val updatedMedia = media.copy(selected = updated)
        _uiState.update { it.copy(media = updatedMedia, selected = updated) }
        viewModelScope.launch {
            mediaRepository.saveSelected(media.id, updated, media.isAnime)
            loadContentForCurrentSource(updatedMedia, updated)
        }
    }

    fun toggleReversed() {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(recyclerReversed = !_uiState.value.selected.recyclerReversed)
        _uiState.update { it.copy(selected = updated) }
        viewModelScope.launch { mediaRepository.saveSelected(media.id, updated, media.isAnime) }
    }

    fun setViewStyle(style: Int) {
        val media = _uiState.value.media ?: return
        val updated = _uiState.value.selected.copy(recyclerStyle = style)
        _uiState.update { it.copy(selected = updated) }
        viewModelScope.launch { mediaRepository.saveSelected(media.id, updated, media.isAnime) }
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
            val ok = mediaRepository.toggleFavorite(media)
            if (ok) {
                val nextFav = !media.isFav
                _uiState.update {
                    it.copy(
                        media = media.copy(isFav = nextFav),
                        isInLibrary = true,
                    )
                }
            }
        }
    }

    fun quickAddToLibrary(
        status: String = LocalLibraryState.KEY_CURRENT,
        categoryIds: Set<String>? = null,
    ) {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            val saved = mediaRepository.addToLibrary(media, status = status, categoryIds = categoryIds)
            _uiState.update {
                it.copy(
                    media = media.copy(
                        userStatus = saved.status,
                        userProgress = saved.progress,
                        isFav = saved.isFav,
                    ),
                    assignedCategoryIds = saved.categoryIds,
                    isInLibrary = true,
                )
            }
        }
    }

    fun setLibraryCategories(categoryIds: Set<String>, status: String? = null) {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            mediaRepository.setLibraryCategories(media, categoryIds, status)
            _uiState.update {
                it.copy(
                    media = if (status != null) media.copy(userStatus = status) else media,
                    assignedCategoryIds = categoryIds,
                    isInLibrary = true,
                )
            }
        }
    }

    fun createAndAssignCategory(name: String) {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            val created = localLibraryStore.createCategory(name) ?: return@launch
            val nextIds = _uiState.value.assignedCategoryIds + created.id
            mediaRepository.setLibraryCategories(media, nextIds, status = media.userStatus ?: LocalLibraryState.KEY_CURRENT)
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
                customLists = customLists,
            )
            if (ok) {
                val refreshed = mediaRepository.getFullMediaDetails(media)
                _uiState.update {
                    it.copy(
                        media = refreshed.copy(
                            userStatus = status ?: refreshed.userStatus,
                            userProgress = progress ?: refreshed.userProgress,
                            userScore = score ?: refreshed.userScore,
                            userRepeat = repeat ?: refreshed.userRepeat,
                            notes = notes ?: refreshed.notes,
                        ),
                        isInLibrary = true,
                    )
                }
            }
        }
    }

    fun deleteListEntry() {
        val media = _uiState.value.media ?: return
        viewModelScope.launch {
            val delivered = mediaRepository.deleteListEntry(media)
            val refreshed = media.copy(
                userStatus = null,
                userProgress = null,
                userScore = 0,
                userRepeat = 0,
                userListId = null,
                isFav = false,
            )
            _uiState.update {
                it.copy(
                    media = refreshed,
                    isInLibrary = false,
                    assignedCategoryIds = emptySet(),
                    error = if (delivered) null else "Removed locally. Tracker deletion queued for retry.",
                )
            }
        }
    }
}
