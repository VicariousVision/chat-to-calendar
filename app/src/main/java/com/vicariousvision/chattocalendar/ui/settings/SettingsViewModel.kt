package com.vicariousvision.chattocalendar.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val calendars: List<CalendarInfo> = emptyList(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    calendars: CalendarRepository,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = combine(
        repo.settings,
        flow { emit(runCatching { calendars.calendars() }.getOrDefault(emptyList()).filter { it.isWritable }) },
    ) { s, c -> SettingsUiState(s, c) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setCalendar(id: Long) = viewModelScope.launch { repo.setDefaultCalendar(id) }
    fun setReminder(minutes: Int?) = viewModelScope.launch { repo.setDefaultReminder(minutes) }
    fun setDuration(minutes: Int) = viewModelScope.launch { repo.setDefaultDuration(minutes) }
}
