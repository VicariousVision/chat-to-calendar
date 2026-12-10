package com.vicariousvision.chattocalendar.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vicariousvision.chattocalendar.ui.components.CalendarPicker
import com.vicariousvision.chattocalendar.ui.components.ReminderPicker

@Composable
fun SettingsRoute(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    SettingsScreen(state, onBack, { vm.setCalendar(it) }, { vm.setReminder(it) }, { vm.setDuration(it) })
}

private val DURATIONS = listOf(15, 30, 45, 60, 90, 120)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onCalendar: (Long) -> Unit,
    onReminder: (Int?) -> Unit,
    onDuration: (Int) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Default calendar")
            CalendarPicker(state.calendars, state.settings.defaultCalendarId, onCalendar, Modifier.fillMaxWidth())

            Section("Default reminder")
            ReminderPicker(state.settings.defaultReminderMinutes, onReminder, Modifier.fillMaxWidth())

            Section("Default event length")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DURATIONS.forEach { m ->
                    FilterChip(
                        selected = state.settings.defaultDurationMinutes == m,
                        onClick = { onDuration(m) },
                        label = { Text(if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60}.5 h") },
                    )
                }
            }

            Section("About")
            Text(
                "Dates are read on your phone. Google ML Kit is used when available; " +
                    "otherwise built-in text rules. Events are saved to your phone's calendar " +
                    "and Google Calendar syncs them when you are online.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}
