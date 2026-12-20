package app.shenryu.feature.userlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.data.repository.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UserListUiState(
    val lists: Map<String, List<Media>> = emptyMap(),
    val selectedTabIndex: Int = 0,
    val sortOrder: String? = null,
    val gridMode: Boolean = true,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class UserListViewModel(
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UserListUiState())
    val uiState: StateFlow<UserListUiState> = _uiState.asStateFlow()

    private var currentIsAnime = true
    private var currentUserId = 0

    init {
        viewModelScope.launch {
            mediaRepository.refreshEvents.collectLatest {
                if (currentUserId != 0) load(currentIsAnime, currentUserId, _uiState.value.sortOrder)
            }
        }
    }

    fun load(isAnime: Boolean, userId: Int, sortOrder: String? = _uiState.value.sortOrder) {
        currentIsAnime = isAnime
        currentUserId = userId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, sortOrder = sortOrder, error = null) }
            runCatching {
                mediaRepository.getUserLists(isAnime, userId, sortOrder)
            }.onSuccess { map ->
                _uiState.update {
                    it.copy(
                        lists = map,
                        selectedTabIndex = it.selectedTabIndex.coerceIn(0, (map.size - 1).coerceAtLeast(0)),
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, error = err.message ?: "Failed to load list") }
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTabIndex = index) }
    }

    fun toggleGridMode() {
        _uiState.update { it.copy(gridMode = !it.gridMode) }
    }
}
