package app.shenryu.feature.player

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
import app.shenryu.data.discord.DiscordRpcClient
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
    val savedPositionMs: Long = 0L,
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
    private val settingsStore: SettingsStore,
    private val cacheStore: ShowCacheStore,
    private val mediaRepository: MediaRepository,
    private val progressSyncUseCase: ProgressSyncUseCase,
    private val discordRpcClient: DiscordRpcClient,
    private val sourceRegistry: SourceRegistry,
) : ViewModel() {

    val playerSettings: StateFlow<PlayerSettings> = settingsStore.playerSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerSettings())

    private val _uiState = MutableStateFlow(VideoPlayerUiState())
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    fun initFromHandoff() {
        val media = MediaSessionHandoff.activeAnimeMedia ?: return
        val episodes = MediaSessionHandoff.activeEpisodes
        val epIdx = MediaSessionHandoff.activeEpisodeIndex.coerceIn(0, (episodes.size - 1).coerceAtLeast(0))
        val servers = MediaSessionHandoff.activeContainers
        val srvIdx = MediaSessionHandoff.activeContainerIndex.coerceIn(0, (servers.size - 1).coerceAtLeast(0))
        val vidIdx = MediaSessionHandoff.activeVideoIndex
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
        updateDiscordPresence()
    }

    private fun loadEpisodeMetadataAndPosition() {
        val state = _uiState.value
        val media = state.media ?: return
        val ep = state.currentEpisode ?: return
        viewModelScope.launch {
            val saved = cacheStore.load<Long>("pos_${media.id}_${ep.number}") ?: 0L
            _uiState.update { it.copy(savedPositionMs = saved) }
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
                cacheStore.save("pos_${media.id}_${ep.number}", positionMs)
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
        val selectedSource = media.selected?.source ?: 0

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentEpisodeIndex = targetIndex,
                    isLoadingStreams = true,
                    aniSkipStamps = emptyList(),
                    progressUpdatedForCurrentEp = false,
                    askProgressUpdate = false,
                    savedPositionMs = 0L,
                )
            }
            val collected = mutableListOf<VideoContainer>()
            val parser = sourceRegistry.getAnimeParser(selectedSource, media.isAdult)
            parser.loadByVideoServers(targetEp.link, targetEp.extra) { container ->
                if (container.videos.isNotEmpty()) collected.add(container)
            }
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
            updateDiscordPresence()
        }
    }

    private fun updateDiscordPresence() {
        val media = _uiState.value.media ?: return
        val ep = _uiState.value.currentEpisode ?: return
        discordRpcClient.updatePresence(
            activityName = media.userPreferredName,
            details = "Episode ${ep.number}${ep.title?.let { " — $it" } ?: ""}",
            state = "Watching on SHENRYU",
            type = 3,
            largeImageUrl = media.cover,
            largeText = media.userPreferredName,
            startTimestamp = System.currentTimeMillis(),
        )
    }

    override fun onCleared() {
        discordRpcClient.close()
        super.onCleared()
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
