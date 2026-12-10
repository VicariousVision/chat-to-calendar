package com.vicariousvision.chattocalendar.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vicariousvision.chattocalendar.domain.model.ParseSource
import com.vicariousvision.chattocalendar.ui.components.CalendarPicker
import com.vicariousvision.chattocalendar.ui.components.DatePickerSheet
import com.vicariousvision.chattocalendar.ui.components.ReminderPicker
import com.vicariousvision.chattocalendar.ui.components.TimePickerDialog
import com.vicariousvision.chattocalendar.ui.format.Formats

@Composable
fun ReviewRoute(onClose: () -> Unit, onSaved: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    ReviewScreen(
        state = state,
        onClose = onClose,
        onParse = vm::parse,
        onTitle = vm::setTitle,
        onDate = vm::setDate,
        onStart = vm::setStart,
        onEnd = vm::setEnd,
        onAllDay = vm::setAllDay,
        onLocation = vm::setLocation,
        onReminder = vm::setReminder,
        onCalendar = vm::setCalendar,
        onAttach = vm::setAttachMessage,
        onSave = vm::save,
        onDismissError = vm::dismissError,
    )
}

private enum class Dialog { DATE, START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    state: ReviewUiState,
    onClose: () -> Unit,
    onParse: (String) -> Unit,
    onTitle: (String) -> Unit,
    onDate: (java.time.LocalDate) -> Unit,
    onStart: (java.time.LocalTime) -> Unit,
    onEnd: (java.time.LocalTime) -> Unit,
    onAllDay: (Boolean) -> Unit,
    onLocation: (String) -> Unit,
    onReminder: (Int?) -> Unit,
    onCalendar: (Long) -> Unit,
    onAttach: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismissError: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<Dialog?>(null) }

    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it); onDismissError() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review event") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = state.canSave && state.hasMessage) {
                        if (state.saving) CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp)
                        else Text("Save")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.hasMessage) {
                PasteBox(onParse)
                return@Column
            }

            MessageCard(state)

            if (state.parsing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(4.dp))
                    Text("Reading the message…")
                }
            }

            AnimatedVisibility(state.conflicts.isNotEmpty()) { ConflictCard(state) }

            OutlinedTextField(
                value = state.title,
                onValueChange = onTitle,
                label = { Text("Title") },
                leadingIcon = { Icon(Icons.Outlined.Event, null) },
                singleLine = true,
                isError = state.title.isBlank(),
                modifier = Modifier.fillMaxWidth(),
            )

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                ListItem(
                    headlineContent = { Text("All day") },
                    leadingContent = { Icon(Icons.Outlined.Schedule, null) },
                    trailingContent = { Switch(checked = state.allDay, onCheckedChange = onAllDay) },
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(Formats.longDate(state.date)) },
                    supportingContent = { Text("Date") },
                    modifier = Modifier.clickable { dialog = Dialog.DATE },
                )
                if (!state.allDay) {
                    Row(Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(Formats.time(state.start)) },
                            supportingContent = { Text("Starts") },
                            modifier = Modifier.weight(1f).clickable { dialog = Dialog.START },
                        )
                        ListItem(
                            headlineContent = { Text(Formats.time(state.end)) },
                            supportingContent = { Text(if (!state.end.isAfter(state.start)) "Ends (next day)" else "Ends") },
                            modifier = Modifier.weight(1f).clickable { dialog = Dialog.END },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.location,
                onValueChange = onLocation,
                label = { Text("Location") },
                leadingIcon = { Icon(Icons.Outlined.Place, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            ReminderPicker(state.reminderMinutes, onReminder, Modifier.fillMaxWidth())
            CalendarPicker(state.calendars, state.calendarId, onCalendar, Modifier.fillMaxWidth())

            ListItem(
                headlineContent = { Text("Add message to notes") },
                leadingContent = { Icon(Icons.AutoMirrored.Outlined.Notes, null) },
                trailingContent = { Switch(checked = state.attachMessage, onCheckedChange = onAttach) },
            )

            Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
                Text("Save to calendar")
            }
        }
    }

    when (dialog) {
        Dialog.DATE -> DatePickerSheet(state.date, onDismiss = { dialog = null }, onPick = onDate)
        Dialog.START -> TimePickerDialog("Start time", state.start, onDismiss = { dialog = null }, onPick = onStart)
        Dialog.END -> TimePickerDialog("End time", state.end, onDismiss = { dialog = null }, onPick = onEnd)
        null -> Unit
    }
}

@Composable
private fun PasteBox(onParse: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var text by rememberSaveable { mutableStateOf("") }
    Text("Paste a message", style = MaterialTheme.typography.titleMedium)
    Text(
        "Tip: in WhatsApp, long-press a message, tap Share, then pick Chat to Calendar.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("e.g. Braai at Sipho's on Saturday 3pm") },
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { clipboard.getText()?.text?.let { text = it } }) {
            Icon(Icons.Outlined.ContentPaste, null)
            Text("  Paste")
        }
        Button(onClick = { onParse(text) }, enabled = text.isNotBlank()) { Text("Read message") }
    }
}

@Composable
private fun MessageCard(state: ReviewUiState) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        onClick = { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                state.rawText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
            val label = when (state.source) {
                ParseSource.ML_KIT -> "Date found by on-device ML"
                ParseSource.RULES -> "Date found by text rules"
                ParseSource.NONE -> "No date found. Please set it below."
            }
            AssistChip(onClick = {}, label = { Text(label) }, leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) })
        }
    }
}

@Composable
private fun ConflictCard(state: ReviewUiState) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, null)
                Text(
                    if (state.conflicts.size == 1) "Clashes with 1 event" else "Clashes with ${state.conflicts.size} events",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            state.conflicts.take(4).forEach { e ->
                Text("• ${e.title}  ${Formats.timeRange(e.start, e.end)}  (${e.calendarName})", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
