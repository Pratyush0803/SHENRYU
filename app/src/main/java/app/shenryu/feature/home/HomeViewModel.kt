package app.shenryu.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.core.model.UserProfile
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.ResolvedLibraryTab
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.discord.DiscordUser
import app.shenryu.data.mal.MalUser
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.data.repository.TrackerSyncManager
import app.shenryu.worker.VideoDownloadHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class LibrarySortMode(val label: String) {
    UPDATED("Recent"),
    TITLE("Title"),
    PROGRESS("Progress"),
    SCORE("Score"),
}

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val mediaTypeIndex: Int = 0, // 0 = Anime, 1 = Manga
    val searchQuery: String = "",
    val selectedCategoryKey: String = LocalLibraryState.KEY_CURRENT,
    val categoryTabs: List<ResolvedLibraryTab> = LocalLibraryStore.resolveTabs(LocalLibraryState()),
    val entryCategories: Map<String, Set<String>> = emptyMap(),
    val downloadedKeys: Set<String> = emptySet(),
    val sortMode: LibrarySortMode = LibrarySortMode.UPDATED,
    val isGridView: Boolean = true,
    val continueExpanded: Boolean = true,
    val selectedKeys: Set<String> = emptySet(),
    val isDeletingSelected: Boolean = false,
    val animeLibrary: List<Media> = emptyList(),
    val mangaLibrary: List<Media> = emptyList(),
    val animeContinue: List<Media> = emptyList(),
    val mangaContinue: List<Media> = emptyList(),
    val error: String? = null,
)

class HomeViewModel(
    private val context: Context,
    private val authRepository: AuthRepository,
    private val mediaRepository: MediaRepository,
    settingsStore: SettingsStore,
    val localLibraryStore: LocalLibraryStore,
    private val trackerSyncManager: TrackerSyncManager,
) : ViewModel() {

    val isAnilistLoggedIn: StateFlow<Boolean> = authRepository.isAnilistLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val userProfile: StateFlow<UserProfile?> = authRepository.userProfile
    val malUser: StateFlow<MalUser?> = authRepository.malUser
    val discordUser: StateFlow<DiscordUser?> = authRepository.discordUser
    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    private val refreshMutex = Mutex()
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localLibraryStore.stateFlow.collectLatest { libState ->
                val tabs = LocalLibraryStore.resolveTabs(libState)
                val memberships = libState.entries.mapValues { it.value.categoryIds }
                _uiState.update { state ->
                    val currentKey = if (tabs.any { it.key == state.selectedCategoryKey }) {
                        state.selectedCategoryKey
                    } else {
                        tabs.firstOrNull()?.key ?: LocalLibraryState.KEY_CURRENT
                    }
                    state.copy(
                        categoryTabs = tabs,
                        selectedCategoryKey = currentKey,
                        entryCategories = memberships,
                    )
                }
            }
        }
        viewModelScope.launch {
            authRepository.loadSessions()
            if (authRepository.isAnilistLoggedIn.first()) {
                runCatching { trackerSyncManager.syncPendingIfEnabledOnLogin() }
            }
            refresh(isInitial = true)
            authRepository.isAnilistLoggedIn
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { loggedIn ->
                    if (loggedIn) {
                        runCatching { trackerSyncManager.syncPendingIfEnabledOnLogin() }
                    }
                    refresh(isInitial = false)
                }
        }
        viewModelScope.launch {
            mediaRepository.refreshEvents.collectLatest {
                refresh(isInitial = false)
            }
        }
    }

    fun selectMediaType(index: Int) {
        _uiState.update {
            it.copy(
                mediaTypeIndex = index.coerceIn(0, 1),
                selectedKeys = emptySet(),
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(key: String) {
        _uiState.update { it.copy(selectedCategoryKey = key) }
    }

    fun toggleDisplayMode() {
        _uiState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun cycleSortMode() {
        _uiState.update { state ->
            val values = LibrarySortMode.entries
            val next = values[(values.indexOf(state.sortMode) + 1) % values.size]
            state.copy(sortMode = next)
        }
    }

    fun toggleContinueExpanded() {
        _uiState.update { it.copy(continueExpanded = !it.continueExpanded) }
    }

    fun toggleSelection(media: Media) {
        val key = LocalLibraryState.mediaKey(media.isAnime, media.id)
        _uiState.update { state ->
            val updated = state.selectedKeys.toMutableSet()
            if (!updated.add(key)) {
                updated.remove(key)
            }
            state.copy(selectedKeys = updated)
        }
    }

    fun selectAll(items: List<Media>) {
        val keys = items.mapTo(linkedSetOf()) { LocalLibraryState.mediaKey(it.isAnime, it.id) }
        _uiState.update { it.copy(selectedKeys = keys) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedKeys = emptySet()) }
    }

    fun removeSelected(items: List<Media>, removeFromTrackers: Boolean = true) {
        if (items.isEmpty()) {
            clearSelection()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingSelected = true) }
            runCatching {
                mediaRepository.deleteListEntries(items, removeFromTrackers = removeFromTrackers)
            }.onSuccess {
                _uiState.update { it.copy(selectedKeys = emptySet(), isDeletingSelected = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDeletingSelected = false,
                        error = err.message ?: "Failed to remove selected titles",
                    )
                }
            }
        }
    }

    fun refresh(isInitial: Boolean = false) {
        viewModelScope.launch {
            refreshMutex.withLock {
                _uiState.update {
                    it.copy(
                        isLoading = isInitial && it.animeLibrary.isEmpty() && it.mangaLibrary.isEmpty(),
                        isRefreshing = !isInitial,
                        error = null,
                    )
                }
                runCatching {
                    val loggedIn = authRepository.isAnilistLoggedIn.first()
                    if (loggedIn) {
                        authRepository.loadSessions(forceRefresh = false)
                    }
                    val localEntries = mediaRepository.getLocalLibraryEntries()
                    val downloaded = runCatching {
                        VideoDownloadHelper.listDownloads(context).mapTo(mutableSetOf()) { it.request.id.lowercase() }
                    }.getOrDefault(emptySet())
                    val uid = userProfile.value?.id ?: 0

                    if (loggedIn && uid > 0) {
                        coroutineScope {
                            val animeListsDef = async {
                                runCatching { mediaRepository.getUserListsOrNull(true, uid) }.getOrNull()
                            }
                            val mangaListsDef = async {
                                runCatching { mediaRepository.getUserListsOrNull(false, uid) }.getOrNull()
                            }
                            val aContDef = async {
                                runCatching { mediaRepository.getContinueMedia("ANIME", false) }.getOrNull()
                            }
                            val mContDef = async {
                                runCatching { mediaRepository.getContinueMedia("MANGA", false) }.getOrNull()
                            }

                            val animeListsMap = animeListsDef.await()
                            val mangaListsMap = mangaListsDef.await()
                            val aCont = aContDef.await()
                            val mCont = mContDef.await()

                            val prevState = _uiState.value
                            val animeMerged = if (animeListsMap != null) {
                                mergeLibrary(
                                    remoteLists = animeListsMap.values.flatten(),
                                    continueList = aCont.orEmpty(),
                                    localList = localEntries.filter { it.isAnime },
                                )
                            } else {
                                mergeLibrary(
                                    remoteLists = prevState.animeLibrary,
                                    continueList = aCont.orEmpty(),
                                    localList = localEntries.filter { it.isAnime },
                                )
                            }
                            val mangaMerged = if (mangaListsMap != null) {
                                mergeLibrary(
                                    remoteLists = mangaListsMap.values.flatten(),
                                    continueList = mCont.orEmpty(),
                                    localList = localEntries.filter { it.isManga },
                                )
                            } else {
                                mergeLibrary(
                                    remoteLists = prevState.mangaLibrary,
                                    continueList = mCont.orEmpty(),
                                    localList = localEntries.filter { it.isManga },
                                )
                            }
                            val refreshFailed = animeListsMap == null && mangaListsMap == null
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    downloadedKeys = downloaded,
                                    animeLibrary = animeMerged,
                                    mangaLibrary = mangaMerged,
                                    animeContinue = aCont?.takeIf { list -> list.isNotEmpty() || animeListsMap != null } ?: prevState.animeContinue,
                                    mangaContinue = mCont?.takeIf { list -> list.isNotEmpty() || mangaListsMap != null } ?: prevState.mangaContinue,
                                    error = if (refreshFailed) "Couldn't refresh AniList right now" else null,
                                )
                            }
                        }
                    } else if (!loggedIn) {
                        val localAnime = localEntries.filter { it.isAnime }
                        val localManga = localEntries.filter { it.isManga }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                downloadedKeys = downloaded,
                                animeLibrary = localAnime,
                                mangaLibrary = localManga,
                                animeContinue = localAnime.filter { m -> (m.userProgress ?: 0) > 0 },
                                mangaContinue = localManga.filter { m -> (m.userProgress ?: 0) > 0 },
                            )
                        }
                    } else {
                        val prevState = _uiState.value
                        val localAnime = localEntries.filter { it.isAnime }
                        val localManga = localEntries.filter { it.isManga }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                downloadedKeys = downloaded,
                                animeLibrary = if (prevState.animeLibrary.isNotEmpty()) mergeLibrary(prevState.animeLibrary, emptyList(), localAnime) else localAnime,
                                mangaLibrary = if (prevState.mangaLibrary.isNotEmpty()) mergeLibrary(prevState.mangaLibrary, emptyList(), localManga) else localManga,
                            )
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, error = err.message ?: "Failed to load library")
                    }
                }
            }
        }
    }

    private fun mergeLibrary(
        remoteLists: List<Media>,
        continueList: List<Media>,
        localList: List<Media>,
    ): List<Media> {
        val byId = linkedMapOf<Int, Media>()
        for (item in localList) byId[item.id] = item
        for (item in continueList) byId.putIfAbsent(item.id, item)
        for (item in remoteLists) byId.putIfAbsent(item.id, item)
        return byId.values.toList()
    }
}
