package app.shenryu.feature.reader

import kotlinx.coroutines.isActive

import app.shenryu.core.storage.ItemProgressStore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.MangaChapter
import app.shenryu.core.model.MangaImage
import app.shenryu.core.model.Media
import app.shenryu.core.storage.CurrentReaderSettings
import app.shenryu.core.storage.ReaderSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.repository.ProgressSyncUseCase
import app.shenryu.parsers.base.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MangaReaderUiState(
    val media: Media? = null,
    val chapters: List<MangaChapter> = emptyList(),
    val currentChapterIndex: Int = 0,
    val images: List<MangaImage> = emptyList(),
    val currentPage: Int = 0,
    val currentSettings: CurrentReaderSettings = CurrentReaderSettings(),
    val isLoading: Boolean = true,
    val askProgressUpdate: Boolean = false,
    val progressUpdatedForChapter: Boolean = false,
    val sourceName: String = "",
) {
    val currentChapter: MangaChapter? get() = chapters.getOrNull(currentChapterIndex)
}

class MangaReaderViewModel(
    private val positions: ItemProgressStore,
    private val settingsStore: SettingsStore,
    private val cacheStore: ShowCacheStore,
    private val progressSyncUseCase: ProgressSyncUseCase,
    private val sourceRegistry: SourceRegistry,
) : ViewModel() {

    val readerSettings: StateFlow<ReaderSettings> = settingsStore.readerSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReaderSettings())

    private val _uiState = MutableStateFlow(MangaReaderUiState())
    val uiState: StateFlow<MangaReaderUiState> = _uiState.asStateFlow()

    private var chapterJob: kotlinx.coroutines.Job? = null
    private var sessionJob: kotlinx.coroutines.Job? = null

    fun initFromHandoff(session: app.shenryu.feature.player.PlaybackSession) {
        val media = session.media
        val chapters = session.chapters
        val idx = session.chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))

        chapterJob?.cancel()
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            val global = settingsStore.getReaderSettings()
            var perMedia = cacheStore.load<CurrentReaderSettings>("${media.id}_reader_settings") ?: global.default
            if (global.autoDetectWebtoon && media.countryOfOrigin in listOf("KR", "CN")) {
                perMedia = perMedia.asWebtoon()
            }
            val parser = sourceRegistry.getMangaParser(media.selected?.let { sourceRegistry.resolveIndex(media, it) } ?: 0, media.isAdult)
            _uiState.update {
                it.copy(
                    media = media,
                    chapters = chapters,
                    currentChapterIndex = idx,
                    currentSettings = perMedia,
                    sourceName = parser.name,
                )
            }
            loadChapter(idx)
        }
    }

    fun loadChapter(index: Int) {
        val state = _uiState.value
        val media = state.media ?: return
        val chapter = state.chapters.getOrNull(index) ?: return
        val parser = sourceRegistry.getMangaParser(media.selected?.let { sourceRegistry.resolveIndex(media, it) } ?: 0, media.isAdult)

        chapterJob?.cancel()
        chapterJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentChapterIndex = index,
                    isLoading = true,
                    images = emptyList(),
                    askProgressUpdate = false,
                    progressUpdatedForChapter = false,
                )
            }
            val imgs = runCatching { parser.loadImages(chapter) }.getOrDefault(emptyList())
            val record = positions.getRecord(false, media.id)
            val imported = ItemProgressStore.getResumePosition(record, chapter.link, chapter.number)
            val savedPage = if (imported > 0) imported.toInt() else cacheStore.load<Int>("${media.id}_${chapter.number}_page") ?: 0
            if (!kotlinx.coroutines.currentCoroutineContext().isActive || _uiState.value.currentChapter != chapter) return@launch
            _uiState.update {
                it.copy(
                    images = imgs,
                    currentPage = savedPage.coerceIn(0, (imgs.size - 1).coerceAtLeast(0)),
                    isLoading = false,
                )
            }
        }
    }

    fun onPageChanged(page: Int) {
        val state = _uiState.value
        val media = state.media ?: return
        val chapter = state.currentChapter ?: return
        _uiState.update { it.copy(currentPage = page) }
        viewModelScope.launch {
            val incognito = settingsStore.getUiSettings().incognitoMode
            if (!incognito) {
                if (positions.saveResume(false, media.id, chapter.link, chapter.number, page.toLong())) {
                    cacheStore.remove("${media.id}_${chapter.number}_page")
                }
            }
            val isLastPage = state.images.isNotEmpty() && page >= state.images.lastIndex
            if (isLastPage && !state.progressUpdatedForChapter && !state.askProgressUpdate && !incognito) {
                val global = readerSettings.value
                if (media.isAdult && !global.updateForH) return@launch
                if (global.askIndividual) {
                    _uiState.update { it.copy(askProgressUpdate = true) }
                } else {
                    confirmProgressUpdate()
                }
            }
        }
    }

    fun confirmProgressUpdate() {
        val state = _uiState.value
        val media = state.media ?: return
        val ch = state.currentChapter ?: return
        _uiState.update { it.copy(askProgressUpdate = false, progressUpdatedForChapter = true) }
        viewModelScope.launch {
            progressSyncUseCase(media, ch.number, ch.link)
        }
    }

    fun dismissProgressPrompt() {
        _uiState.update { it.copy(askProgressUpdate = false, progressUpdatedForChapter = true) }
    }

    fun updateCurrentSettings(transform: (CurrentReaderSettings) -> CurrentReaderSettings) {
        val media = _uiState.value.media ?: return
        val updated = transform(_uiState.value.currentSettings)
        _uiState.update { it.copy(currentSettings = updated) }
        viewModelScope.launch {
            cacheStore.save("${media.id}_reader_settings", updated)
        }
    }


}
