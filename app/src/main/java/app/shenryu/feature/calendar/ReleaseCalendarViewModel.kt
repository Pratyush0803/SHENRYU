package app.shenryu.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shenryu.core.model.Media
import app.shenryu.data.repository.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CalendarUiState(
    val days: Map<String, List<Media>> = emptyMap(),
    val selectedTabIndex: Int = 1,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class ReleaseCalendarViewModel(
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startOfToday = cal.timeInMillis / 1000L
                val startSec = startOfToday - 86_400L
                val endSec = startOfToday + 6 * 86_400L
                val list = mediaRepository.getRecentlyUpdated(
                    smaller = false,
                    greater = startSec,
                    lesser = endSec,
                )
                val formatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                val grouped = linkedMapOf<String, MutableList<Media>>()
                list.forEach { media ->
                    val parts = media.relation?.split(",")
                    val ep = parts?.getOrNull(0)
                    val airingAt = parts?.getOrNull(1)?.toLongOrNull() ?: return@forEach
                    val dayLabel = formatter.format(Date(airingAt * 1000L))
                    val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(airingAt * 1000L))
                    val item = media.copy(relation = "Ep ${ep ?: "?"} • $timeLabel")
                    grouped.getOrPut(dayLabel) { mutableListOf() }.add(item)
                }
                grouped
            }.onSuccess { map ->
                _uiState.update {
                    it.copy(
                        days = map,
                        selectedTabIndex = it.selectedTabIndex.coerceIn(0, (map.size - 1).coerceAtLeast(0)),
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, error = err.message ?: "Failed to load calendar") }
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTabIndex = index) }
    }
}
