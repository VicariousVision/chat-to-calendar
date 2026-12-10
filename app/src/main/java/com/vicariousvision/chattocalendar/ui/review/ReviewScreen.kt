package com.vicariousvision.chattocalendar.ui.review

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.ParseSource
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import com.vicariousvision.chattocalendar.ui.components.AppListItem
import com.vicariousvision.chattocalendar.ui.components.CalendarPicker
import com.vicariousvision.chattocalendar.ui.components.DatePickerSheet
import com.vicariousvision.chattocalendar.ui.components.ReminderPicker
import com.vicariousvision.chattocalendar.ui.components.RepeatPicker
import com.vicariousvision.chattocalendar.ui.components.TimePickerDialog
import com.vicariousvision.chattocalendar.ui.format.Formats
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** Everything the Review screen can ask for. Keeps [ReviewScreen] stateless and easy to test. */
data class ReviewActions(
    val onClose: () -> Unit = {},
    val onParse: (String) -> Unit = {},
    val onImage: (String) -> Unit = {},
    val onManual: () -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onStart: (LocalTime) -> Unit = {},
    val onEnd: (LocalTime) -> Unit = {},
    val onAllDay: (Boolean) -> Unit = {},
    val onLocation: (String) -> Unit = {},
    val onReminder: (Int?) -> Unit = {},
    val onRepeat: (Recurrence?) -> Unit = {},
    val onCalendar: (Long) -> Unit = {},
    val onAttach: (Boolean) -> Unit = {},
    val onSelect: (Int) -> Unit = {},
    val onInclude: (Int, Boolean) -> Unit = { _, _ -> },
    val onAddAnyway: () -> Unit = {},
    val onReplace: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDismissError: () -> Unit = {},
)

@Composable
fun ReviewRoute(onClose: () -> Unit, onSaved: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    ReviewScreen(
        state = state,
        actions = ReviewActions(
            onClose = onClose,
            onParse = vm::parse,
            onImage = vm::readImage,
            onManual = vm::startManual,
            onTitle = vm::setTitle,
            onDate = vm::setDate,
            onStart = vm::setStart,
            onEnd = vm::setEnd,
            onAllDay = vm::setAllDay,
            onLocation = vm::setLocation,
            onReminder = vm::setReminder,
            onRepeat = vm::setRecurrence,
            onCalendar = vm::setCalendar,
            onAttach = vm::setAttachMessage,
            onSelect = vm::select,
            onInclude = vm::setIncluded,
            onAddAnyway = vm::addAnyway,
            onReplace = vm::replaceWithPending,
            onKeep = vm::keepCurrent,
            onSave = vm::save,
            onDismissError = vm::dismissError,
        ),
    )
}

private enum class Dialog { DATE, START, END, DISCARD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(state: ReviewUiState, actions: ReviewActions) {
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<Dialog?>(null) }

    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it); actions.onDismissError() }
    }

    // Unsaved edits: ask before throwing them away.
    val close = { if (state.edited && !state.saved) dialog = Dialog.DISCARD else actions.onClose() }
    BackHandler(enabled = state.edited && !state.saved) { dialog = Dialog.DISCARD }

    val title = when {
        state.mode == ReviewMode.EDIT -> "Edit event"
        state.isMulti -> "Review ${state.forms.size} events"
        else -> "Review event"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = close) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
                },
                actions = {
                    if (state.stage == ReviewStage.FORM) {
                        TextButton(onClick = actions.onSave, enabled = state.canSave, modifier = Modifier.testTag("save_top")) {
                            if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Save")
                        }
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
            if (state.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(state.busyLabel)
                }
            }
            if (state.stage == ReviewStage.INPUT) {
                if (!state.busy && state.mode == ReviewMode.NEW) InputBox(actions)
                return@Column
            }

            if (state.rawText.isNotBlank()) MessageCard(state)

            if (state.notAnEvent && state.form.date == null) {
                NotAnEventCard(onDiscard = actions.onClose, onAddAnyway = actions.onAddAnyway)
                return@Column
            }

            if (state.isMulti) EventTabs(state, actions)
            if (state.mode == ReviewMode.EDIT && state.editingRecurring) RecurringNote()

            val f = state.form
            AnimatedVisibility(f.duplicates.isNotEmpty()) { DuplicateCard(f.duplicates) }
            AnimatedVisibility(f.conflicts.isNotEmpty()) { ConflictCard(f.conflicts) }

            OutlinedTextField(
                value = f.title,
                onValueChange = actions.onTitle,
                label = { Text("Title") },
                leadingIcon = { Icon(Icons.Outlined.Event, null) },
                singleLine = true,
                isError = f.title.isBlank(),
                modifier = Modifier.fillMaxWidth().testTag("title"),
            )

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                AppListItem(
                    headline = { Text("All day") },
                    leading = { Icon(Icons.Outlined.Schedule, null) },
                    trailing = { Switch(checked = f.allDay, onCheckedChange = actions.onAllDay) },
                )
                HorizontalDivider()
                AppListItem(
                    headline = {
                        Text(
                            f.date?.let(Formats::longDate) ?: "Pick a date",
                            color = if (f.date == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    supporting = { Text("Date") },
                    modifier = Modifier.clickable { dialog = Dialog.DATE }.testTag("date"),
                )
                if (!f.allDay) {
                    Row(Modifier.fillMaxWidth()) {
                        AppListItem(
                            headline = { Text(Formats.time(f.start)) },
                            supporting = { Text("Starts") },
                            modifier = Modifier.weight(1f).clickable { dialog = Dialog.START },
                        )
                        AppListItem(
                            headline = { Text(Formats.time(f.end)) },
                            supporting = { Text(if (!f.end.isAfter(f.start)) "Ends (next day)" else "Ends") },
                            modifier = Modifier.weight(1f).clickable { dialog = Dialog.END },
                        )
                    }
                }
            }

            RepeatPicker(f.recurrence, f.date ?: LocalDate.now(), actions.onRepeat, Modifier.fillMaxWidth())

            OutlinedTextField(
                value = f.location,
                onValueChange = actions.onLocation,
                label = { Text("Location") },
                leadingIcon = { Icon(Icons.Outlined.Place, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            ReminderPicker(f.reminderMinutes, actions.onReminder, Modifier.fillMaxWidth())
            CalendarPicker(state.calendars, state.calendarId, actions.onCalendar, Modifier.fillMaxWidth())

            if (state.mode == ReviewMode.NEW && state.rawText.isNotBlank()) {
                AppListItem(
                    headline = { Text("Add message to notes") },
                    leading = { Icon(Icons.AutoMirrored.Outlined.Notes, null) },
                    trailing = { Switch(checked = state.attachMessage, onCheckedChange = actions.onAttach) },
                )
            }

            val label = when {
                state.mode == ReviewMode.EDIT -> "Save changes"
                state.isMulti -> "Save ${state.included.size} of ${state.forms.size} events"
                state.hasDuplicates -> "Save anyway"
                else -> "Save to calendar"
            }
            Button(onClick = actions.onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth().testTag("save")) {
                Text(label)
            }
        }
    }

    val f = state.form
    when (dialog) {
        Dialog.DATE -> DatePickerSheet(f.date, onDismiss = { dialog = null }, onPick = actions.onDate)
        Dialog.START -> TimePickerDialog("Start time", f.start, onDismiss = { dialog = null }, onPick = actions.onStart)
        Dialog.END -> TimePickerDialog("End time", f.end, onDismiss = { dialog = null }, onPick = actions.onEnd)
        Dialog.DISCARD -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Discard changes?") },
            text = { Text("The event has not been saved.") },
            confirmButton = { TextButton(onClick = { dialog = null; actions.onClose() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Keep editing") } },
        )
        null -> Unit
    }

    if (state.pendingReplacement != null) {
        AlertDialog(
            onDismissRequest = actions.onKeep,
            title = { Text("Replace this event?") },
            text = { Text("You shared a new message. Your unsaved changes here will be lost.") },
            confirmButton = { TextButton(onClick = actions.onReplace) { Text("Replace") } },
            dismissButton = { TextButton(onClick = actions.onKeep) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun InputBox(actions: ReviewActions) {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { actions.onImage(it.toString()) }
    }
    Text("Paste a message", style = MaterialTheme.typography.titleMedium)
    Text(
        "Tip: in WhatsApp, long-press a message, tap Share, then pick Add to calendar. Screenshots work too.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("e.g. Braai at Sipho's on Saturday 3pm") },
        minLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("paste_input"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        FilledTonalButton(onClick = {
            scope.launch {
                clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString()?.let { text = it }
            }
        }) {
            Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Text("  Paste")
        }
        Button(onClick = { actions.onParse(text) }, enabled = text.isNotBlank()) { Text("Read message") }
    }
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth(),
    ) { Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)); Text("  Pick a screenshot") }
    OutlinedButton(onClick = actions.onManual, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.EditCalendar, null, Modifier.size(18.dp)); Text("  Create an event by hand")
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
            val label = when {
                state.notAnEvent -> "No date or time found"
                state.source == ParseSource.ML_KIT -> "Found by on-device ML"
                state.source == ParseSource.RULES -> "Found by text rules"
                else -> "Set the date below"
            }
            AssistChip(onClick = {}, label = { Text(label) }, leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) })
        }
    }
}

@Composable
private fun NotAnEventCard(onDiscard: () -> Unit, onAddAnyway: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().testTag("not_an_event"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.EventBusy, null, tint = MaterialTheme.colorScheme.primary)
                Text("This doesn't look like an event", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "No date or time was found in the message.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = onDiscard, modifier = Modifier.testTag("discard")) { Text("Discard") }
                OutlinedButton(onClick = onAddAnyway, modifier = Modifier.testTag("add_anyway")) { Text("Add it anyway") }
            }
        }
    }
}

@Composable
private fun EventTabs(state: ReviewUiState, actions: ReviewActions) {
    Text(
        "This message has ${state.forms.size} events. Untick any you don't want.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.forms.forEachIndexed { i, f ->
            val selected = i == state.current
            Card(
                onClick = { actions.onSelect(i) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier.fillMaxWidth().testTag("event_tab_$i"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
                    Checkbox(checked = f.include, onCheckedChange = { actions.onInclude(i, it) })
                    Column(Modifier.weight(1f)) {
                        Text(f.title.ifBlank { "(No title)" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                f.date?.let(Formats::longDate) ?: "No date",
                                if (f.allDay) "All day" else Formats.time(f.start),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (f.conflicts.isNotEmpty() || f.duplicates.isNotEmpty()) {
                        Icon(Icons.Outlined.WarningAmber, "Has a warning", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    FilterChip(selected = true, onClick = {}, label = { Text("Editing event ${state.current + 1} of ${state.forms.size}") })
}

@Composable
private fun RecurringNote() {
    AssistChip(
        onClick = {},
        label = { Text("Changes apply to every repeat. The date shown is the first one.") },
        leadingIcon = { Icon(Icons.Outlined.Repeat, null) },
    )
}

@Composable
private fun DuplicateCard(dups: List<CalendarEvent>) {
    WarningCard(
        icon = { Icon(Icons.Outlined.ContentCopy, null) },
        title = "Already in your calendar",
        events = dups,
        tag = "duplicate",
    )
}

@Composable
private fun ConflictCard(conflicts: List<CalendarEvent>) {
    WarningCard(
        icon = { Icon(Icons.Outlined.WarningAmber, null) },
        title = if (conflicts.size == 1) "Clashes with 1 event" else "Clashes with ${conflicts.size} events",
        events = conflicts,
        tag = "conflict",
    )
}

@Composable
private fun WarningCard(icon: @Composable () -> Unit, title: String, events: List<CalendarEvent>, tag: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon()
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            events.take(4).forEach { e ->
                val time = if (e.allDay) "All day" else Formats.timeRange(e.start, e.end)
                Text("• ${e.title}  $time  (${e.calendarName})", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
