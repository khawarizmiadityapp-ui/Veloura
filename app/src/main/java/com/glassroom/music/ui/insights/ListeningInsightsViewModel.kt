package com.glassroom.music.ui.insights

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glassroom.music.domain.model.InsightsDateRange
import com.glassroom.music.domain.model.ListeningInsightsSnapshot
import com.glassroom.music.domain.repository.ListeningInsightsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Immutable
data class ListeningInsightsUiState(
    val selectedRange: InsightsDateRange = InsightsDateRange.LAST_7_DAYS,
    val isLoading: Boolean = true,
    val snapshot: ListeningInsightsSnapshot = ListeningInsightsSnapshot()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ListeningInsightsViewModel(
    private val repository: ListeningInsightsRepository
) : ViewModel() {

    private val _selectedRange = MutableStateFlow(InsightsDateRange.LAST_7_DAYS)

    val uiState: StateFlow<ListeningInsightsUiState> = _selectedRange
        .flatMapLatest { range ->
            repository.observeInsights(range).map { snapshot ->
                ListeningInsightsUiState(
                    selectedRange = range,
                    isLoading = false,
                    snapshot = snapshot
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ListeningInsightsUiState()
        )

    fun selectRange(range: InsightsDateRange) {
        _selectedRange.value = range
    }
}
