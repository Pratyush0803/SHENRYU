package app.shenryu.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.core.model.UserProfile
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.data.discord.DiscordUser
import app.shenryu.data.mal.MalUser
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val animeBanner: String? = null,
    val mangaBanner: String? = null,
    val animeContinue: List<Media> = emptyList(),
    val animePlanned: List<Media> = emptyList(),
    val animeFav: List<Media> = emptyList(),
    val mangaContinue: List<Media> = emptyList(),
    val mangaPlanned: List<Media> = emptyList(),
    val mangaFav: List<Media> = emptyList(),
    val recommendations: List<Media> = emptyList(),
    val error: String? = null,
)

class HomeViewModel(
    private val authRepository: AuthRepository,
    private val mediaRepository: MediaRepository,
    settingsStore: SettingsStore,
) : ViewModel() {

    val isAnilistLoggedIn: StateFlow<Boolean> = authRepository.isAnilistLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val userProfile: StateFlow<UserProfile?> = authRepository.userProfile
    val malUser: StateFlow<MalUser?> = authRepository.malUser
    val discordUser: StateFlow<DiscordUser?> = authRepository.discordUser
    val uiSettings: StateFlow<UiSettings> = settingsStore.uiSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.loadSessions()
            isAnilistLoggedIn.collectLatest { loggedIn ->
                if (loggedIn) refresh(isInitial = true)
            }
        }
        viewModelScope.launch {
            mediaRepository.refreshEvents.collectLatest {
                if (isAnilistLoggedIn.value) refresh(isInitial = false)
            }
        }
    }

    fun refresh(isInitial: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = isInitial && it.animeContinue.isEmpty(),
                    isRefreshing = !isInitial,
                    error = null,
                )
            }
            runCatching {
                authRepository.loadSessions(forceRefresh = !isInitial)
                val show = uiSettings.value.homeLayoutShow
                coroutineScope {
                    val bannersDef = async { mediaRepository.getHomeBanners() }
                    val aContDef = async { if (show.getOrElse(0) { true }) mediaRepository.getContinueMedia("ANIME", false) else emptyList() }
                    val aPlanDef = async { if (show.getOrElse(1) { false }) mediaRepository.getContinueMedia("ANIME", true) else emptyList() }
                    val aFavDef = async { if (show.getOrElse(2) { false }) mediaRepository.getFavoriteMedia(true) else emptyList() }
                    val mContDef = async { if (show.getOrElse(3) { true }) mediaRepository.getContinueMedia("MANGA", false) else emptyList() }
                    val mPlanDef = async { if (show.getOrElse(4) { false }) mediaRepository.getContinueMedia("MANGA", true) else emptyList() }
                    val mFavDef = async { if (show.getOrElse(5) { false }) mediaRepository.getFavoriteMedia(false) else emptyList() }
                    val recDef = async { if (show.getOrElse(6) { true }) mediaRepository.getRecommendations() else emptyList() }

                    val banners = bannersDef.await()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            animeBanner = banners.first,
                            mangaBanner = banners.second,
                            animeContinue = aContDef.await(),
                            animePlanned = aPlanDef.await(),
                            animeFav = aFavDef.await(),
                            mangaContinue = mContDef.await(),
                            mangaPlanned = mPlanDef.await(),
                            mangaFav = mFavDef.await(),
                            recommendations = recDef.await(),
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = err.message ?: "Failed to load home")
                }
            }
        }
    }
}
