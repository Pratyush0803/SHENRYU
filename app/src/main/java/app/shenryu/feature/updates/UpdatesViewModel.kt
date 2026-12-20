package app.shenryu.feature.updates

import android.content.Context
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import app.shenryu.core.model.Media
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.worker.VideoDownloadHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

enum class UpdatesChipFilter(val label: String) {
    ALL("All"),
    UNWATCHED("Unwatched"),
    UNREAD("Unread"),
    DOWNLOADED("Downloaded"),
}

enum class UpdatesFormatFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANGA("Manga"),
}

data class UpdateFeedItem(
    val media: Media,
    val releaseLabel: String,
    val sourceLabel: String,
    val timeLabel: String,
    val isToday: Boolean,
    val isCompleted: Boolean,
    val isDownloaded: Boolean,
)

data class UpdatesUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val chipFilter: UpdatesChipFilter = UpdatesChipFilter.ALL,
    val formatFilter: UpdatesFormatFilter = UpdatesFormatFilter.ALL,
    val items: List<UpdateFeedItem> = emptyList(),
    val error: String? = null,
)

class UpdatesViewModel(
    private val context: Context,
    private val authRepository: AuthRepository,
    private val mediaRepository: MediaRepository,
    private val extensionManager: ExtensionManager,
) : ViewModel() {

    private val refreshMutex = Mutex()
    private val _uiState = MutableStateFlow(UpdatesUiState())
    val uiState: StateFlow<UpdatesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.loadSessions()
            refresh(isInitial = true)
            authRepository.isAnilistLoggedIn
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    refresh(isInitial = false)
                }
        }
        viewModelScope.launch {
            mediaRepository.refreshEvents.collectLatest {
                refresh(isInitial = false)
            }
        }
    }

    fun selectChip(chip: UpdatesChipFilter) {
        _uiState.update { it.copy(chipFilter = chip) }
    }

    fun cycleFormatFilter() {
        _uiState.update { state ->
            val values = UpdatesFormatFilter.entries
            val next = values[(values.indexOf(state.formatFilter) + 1) % values.size]
            state.copy(formatFilter = next)
        }
    }

    @OptIn(UnstableApi::class)
    fun refresh(isInitial: Boolean = false) {
        viewModelScope.launch {
            refreshMutex.withLock {
                _uiState.update {
                    it.copy(
                        isLoading = isInitial && it.items.isEmpty(),
                        isRefreshing = !isInitial,
                        error = null,
                    )
                }
                runCatching {
                    val loggedIn = authRepository.isAnilistLoggedIn.first()
                    if (loggedIn) {
                        val forceUser = authRepository.userProfile.value == null
                        authRepository.loadSessions(forceRefresh = forceUser)
                    }
                    val downloadedTitles = runCatching {
                        VideoDownloadHelper.listDownloads(context)
                            .map { it.request.id.lowercase() }
                            .toSet()
                    }.getOrDefault(emptySet())

                    val animeSrcName = extensionManager.animeParsers.value.firstOrNull()?.name ?: "Anime Source"
                    val mangaSrcName = extensionManager.mangaParsers.value.firstOrNull()?.name ?: "Manga Source"

                    coroutineScope {
                        val recentDef = async { runCatching { mediaRepository.getRecentlyUpdated() }.getOrNull() }
                        val localDef = async { runCatching { mediaRepository.getLocalLibraryEntries() }.getOrNull() }
                        val uid = authRepository.userProfile.value?.id ?: 0
                        val animeListDef = async {
                            if (loggedIn && uid > 0) runCatching { mediaRepository.getUserListsOrNull(true, uid) }.getOrNull()
                            else null
                        }
                        val mangaListDef = async {
                            if (loggedIn && uid > 0) runCatching { mediaRepository.getUserListsOrNull(false, uid) }.getOrNull()
                            else null
                        }

                        val recentList = recentDef.await()
                        val animeMap = animeListDef.await()
                        val mangaMap = mangaListDef.await()
                        val localList = localDef.await() ?: emptyList()
                        val prevItems = _uiState.value.items
                        val remoteFailed = loggedIn && (uid == 0 || animeMap == null || mangaMap == null)

                        if (loggedIn && (uid == 0 || (animeMap == null && mangaMap == null)) && prevItems.isNotEmpty() && localList.isEmpty()) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    error = "Couldn't refresh AniList right now",
                                )
                            }
                            return@coroutineScope
                        }

                        val nowSec = System.currentTimeMillis() / 1000L
                        val feedByKey = linkedMapOf<String, UpdateFeedItem>()

                        val recentByKey = recentList.orEmpty().associateBy { "${it.isAnime}:${it.id}" }
                        val prevRemoteAnime = prevItems.filter { it.media.isAnime && it.media.id > 0 }.map { it.media }
                        val prevRemoteManga = prevItems.filter { it.media.isManga && it.media.id > 0 }.map { it.media }
                        val remoteAnime = animeMap?.values?.flatten()
                            ?.takeIf { it.isNotEmpty() || prevRemoteAnime.isEmpty() }
                            ?: prevRemoteAnime
                        val remoteManga = mangaMap?.values?.flatten()
                            ?.takeIf { it.isNotEmpty() || prevRemoteManga.isEmpty() }
                            ?: prevRemoteManga
                        val libraryPool = (remoteAnime + remoteManga + localList)
                            .distinctBy { "${it.isAnime}:${it.id}" }

                        if (libraryPool.isEmpty() && prevItems.isNotEmpty() && (remoteFailed || recentList == null)) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    error = "Couldn't refresh updates right now",
                                )
                            }
                            return@coroutineScope
                        }

                        for (media in libraryPool) {
                            val key = "${media.isAnime}:${media.id}"
                            val recentMatch = recentByKey[key]
                            val prevItem = prevItems.firstOrNull { "${it.media.isAnime}:${it.media.id}" == key }
                            val isAnime = media.isAnime
                            val unit = if (isAnime) "EP" else "Ch."
                            val latestNum = (
                                recentMatch?.anime?.nextAiringEpisode?.minus(1)
                                    ?: media.anime?.nextAiringEpisode?.minus(1)
                                    ?: ((media.userProgress ?: 0) + 1)
                                ).coerceAtLeast(1)
                            val updatedSec = media.userUpdatedAt ?: 0L
                            val ageHours = if (updatedSec > 0L) ((nowSec - updatedSec) / 3600L).coerceAtLeast(1L) else Long.MAX_VALUE
                            val isToday = recentMatch != null || ageHours < 24L || (recentList == null && prevItem?.isToday == true)
                            val timeText = when {
                                recentMatch != null -> "Today"
                                recentList == null && prevItem != null -> prevItem.timeLabel
                                updatedSec <= 0L -> "In Library"
                                ageHours < 24L -> "${ageHours}h ago"
                                else -> "${(ageHours / 24L).coerceAtLeast(1L)}d ago"
                            }
                            val titleLower = media.mainName().lowercase()
                            val downloaded = downloadedTitles.any { it.contains(titleLower) }
                            feedByKey[key] = UpdateFeedItem(
                                media = recentMatch?.let { media.copy(anime = it.anime ?: media.anime) } ?: media,
                                releaseLabel = if (isAnime) "EP ${latestNum.toString().padStart(2, '0')}" else "$unit $latestNum",
                                sourceLabel = if (isAnime) animeSrcName else mangaSrcName,
                                timeLabel = timeText,
                                isToday = isToday,
                                isCompleted = media.userStatus.equals("COMPLETED", ignoreCase = true),
                                isDownloaded = downloaded,
                            )
                        }

                        val sorted = feedByKey.values.sortedWith(
                            compareByDescending<UpdateFeedItem> { it.isToday }
                                .thenByDescending { it.media.userUpdatedAt ?: 0L },
                        )
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                items = sorted,
                                error = if (remoteFailed) "Some remote updates couldn't be refreshed" else null,
                            )
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, error = err.message ?: "Failed to refresh updates")
                    }
                }
            }
        }
    }
}
