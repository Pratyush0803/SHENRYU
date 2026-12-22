package app.shenryu.feature.player

import kotlinx.coroutines.isActive

import app.shenryu.core.storage.ItemProgressStore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Episode
import app.shenryu.core.model.Media
import app.shenryu.core.model.Subtitle
import app.shenryu.core.model.Video
import app.shenryu.core.model.VideoContainer
import app.shenryu.core.storage.PlayerSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.data.metadata.AniSkipApi
import app.shenryu.data.repository.MediaRepository
import app.shenryu.data.repository.ProgressSyncUseCase
import app.shenryu.parsers.base.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VideoPlayerUiState(
    val media: Media? = null,
    val episodes: List<Episode> = emptyList(),
    val currentEpisodeIndex: Int = 0,
    val servers: List<VideoContainer> = emptyList(),
    val currentServerIndex: Int = 0,
    val currentVideoIndex: Int = 0,
    val currentSubtitleIndex: Int = -1,
    val aniSkipStamps: List<AniSkipApi.Stamp> = emptyList(),
    val savedPositionMs: Long = -1L,
    val isLoadingStreams: Boolean = false,
    val askProgressUpdate: Boolean = false,
    val progressUpdatedForCurrentEp: Boolean = false,
) {
    val currentEpisode: Episode? get() = episodes.getOrNull(currentEpisodeIndex)
    val currentServer: VideoContainer? get() = servers.getOrNull(currentServerIndex)
    val currentVideo: Video? get() = currentServer?.videos?.getOrNull(currentVideoIndex)
    val subtitles: List<Subtitle> get() = currentServer?.subtitles.orEmpty()
    val currentSubtitle: Subtitle? get() = subtitles.getOrNull(currentSubtitleIndex)
}

class VideoPlayerViewModel(
    private val positions: ItemProgressStore,
    private val settingsStore: SettingsStore,
    private val cacheStore: ShowCacheStore,
    private val mediaRepository: MediaRepository,
    private val progressSyncUseCase: ProgressSyncUseCase,
    private val sourceRegistry: SourceRegistry,
) : ViewModel() {

    val playerSettings: StateFlow<PlayerSettings> = settingsStore.playerSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerSettings())

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    private var switchJob: kotlinx.coroutines.Job? = null

    fun initFromHandoff(session: app.shenryu.feature.player.PlaybackSession) {
        switchJob?.cancel()
        val media = session.media
        val episodes = session.episodes
        val epIdx = session.episodeIndex.coerceIn(0, (episodes.size - 1).coerceAtLeast(0))
        val servers = session.containers
        val srvIdx = session.containerIndex.coerceIn(0, (servers.size - 1).coerceAtLeast(0))
        val vidIdx = session.videoIndex
        val subs = servers.getOrNull(srvIdx)?.subtitles.orEmpty()
        val engIdx = pickDefaultSubtitleIndex(subs)

        _uiState.value = VideoPlayerUiState(
            media = media,
            episodes = episodes,
            currentEpisodeIndex = epIdx,
            servers = servers,
            currentServerIndex = srvIdx,
            currentVideoIndex = vidIdx,
            currentSubtitleIndex = engIdx,
        )
        loadEpisodeMetadataAndPosition()
    }

    private fun loadEpisodeMetadataAndPosition() {
        val state = _uiState.value
        val media = state.media ?: return
        val ep = state.currentEpisode ?: return
        viewModelScope.launch {
            val record = positions.getRecord(true, media.id)
            val seconds = ItemProgressStore.getResumePosition(record, ep.link, ep.number)
            val saved = if (seconds > 0) seconds * 1000L else cacheStore.load<Long>("pos_${media.id}_${ep.number}") ?: 0L
            _uiState.update { if (it.currentEpisode == ep && it.media?.id == media.id) it.copy(savedPositionMs = saved) else it }
        }
    }

    fun loadAniSkip(durationSec: Long) {
        val state = _uiState.value
        val media = state.media ?: return
        val epNum = state.currentEpisode?.number?.toFloatOrNull()?.toInt() ?: return
        viewModelScope.launch {
            val settings = settingsStore.getPlayerSettings()
            if (!settings.timeStampsEnabled) return@launch
            val stamps = mediaRepository.loadAniSkipTimes(
                malId = media.idMal,
                episodeNum = epNum,
                durationSec = durationSec,
                useProxy = settings.useProxyForTimeStamps,
            )
            _uiState.update { it.copy(aniSkipStamps = stamps) }
        }
    }

    fun savePosition(positionMs: Long) {
        val state = _uiState.value
        val media = state.media ?: return
        val ep = state.currentEpisode ?: return
        viewModelScope.launch {
            if (settingsStore.getUiSettings().incognitoMode) return@launch
            if (settingsStore.getPlayerSettings().alwaysContinue) {
                if (positions.saveResume(true, media.id, ep.link, ep.number, positionMs / 1000)) {
                    cacheStore.remove("pos_${media.id}_${ep.number}")
                }
            }
        }
    }

    fun onPlaybackProgress(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val state = _uiState.value
        if (state.progressUpdatedForCurrentEp || state.askProgressUpdate) return
        val media = state.media ?: return
        val settings = playerSettings.value
        if (media.isAdult && !settings.updateForH) return

        val fraction = positionMs.toFloat() / durationMs.toFloat()
        if (fraction >= settings.watchPercentage) {
            viewModelScope.launch {
                if (settingsStore.getUiSettings().incognitoMode) return@launch
                if (settings.askIndividual) {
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
        val ep = state.currentEpisode ?: return
        _uiState.update { it.copy(askProgressUpdate = false, progressUpdatedForCurrentEp = true) }
        viewModelScope.launch {
            progressSyncUseCase(media, ep.number, ep.link)
        }
    }

    fun dismissProgressPrompt() {
        _uiState.update { it.copy(askProgressUpdate = false, progressUpdatedForCurrentEp = true) }
    }

    fun selectStream(serverIndex: Int, videoIndex: Int) {
        val subs = _uiState.value.servers.getOrNull(serverIndex)?.subtitles.orEmpty()
        val engIdx = pickDefaultSubtitleIndex(subs)
        _uiState.update {
            it.copy(
                currentServerIndex = serverIndex,
                currentVideoIndex = videoIndex,
                currentSubtitleIndex = engIdx,
            )
        }
    }

    fun selectSubtitle(index: Int) {
        _uiState.update { it.copy(currentSubtitleIndex = index) }
    }

    fun switchEpisode(delta: Int) {
        val state = _uiState.value
        val media = state.media ?: return
        val targetIndex = state.currentEpisodeIndex + delta
        val targetEp = state.episodes.getOrNull(targetIndex) ?: return
        val selectedSource = media.selected?.let { sourceRegistry.resolveIndex(media, it) } ?: 0

        switchJob?.cancel()
        switchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentEpisodeIndex = targetIndex,
                    isLoadingStreams = true,
                    aniSkipStamps = emptyList(),
                    progressUpdatedForCurrentEp = false,
                    askProgressUpdate = false,
                    savedPositionMs = -1L,
                )
            }
            val collected = mutableListOf<VideoContainer>()
            val parser = sourceRegistry.getAnimeParser(selectedSource, media.isAdult)
            parser.loadByVideoServers(targetEp.link, targetEp.extra) { container ->
                if (container.videos.isNotEmpty()) collected.add(container)
            }
            if (!isActive || _uiState.value.currentEpisode != targetEp) return@launch
            val subs = collected.firstOrNull()?.subtitles.orEmpty()
            val engIdx = pickDefaultSubtitleIndex(subs)
            _uiState.update {
                it.copy(
                    servers = collected,
                    currentServerIndex = 0,
                    currentVideoIndex = 0,
                    currentSubtitleIndex = engIdx,
                    isLoadingStreams = false,
                )
            }
            loadEpisodeMetadataAndPosition()
        }
    }

    private fun pickDefaultSubtitleIndex(subs: List<Subtitle>): Int {
        if (subs.isEmpty()) return -1
        val engIdx = subs.indexOfFirst { sub ->
            val lang = sub.language.trim()
            lang.contains("eng", ignoreCase = true) ||
                lang.equals("en", ignoreCase = true) ||
                lang.startsWith("en-", ignoreCase = true) ||
                lang.startsWith("en_", ignoreCase = true)
        }
        return if (engIdx >= 0) engIdx else 0
    }
}
