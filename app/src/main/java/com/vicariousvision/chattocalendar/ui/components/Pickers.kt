package com.vicariousvision.chattocalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import com.vicariousvision.chattocalendar.domain.model.ReminderOption
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private const val CUSTOM = Int.MIN_VALUE

/**
 * The classic Material 3 list item. Material 3 1.5 moved the headline to a trailing lambda;
 * this wrapper keeps one place to switch when the old overload is removed.
 */
@Suppress("DEPRECATION")
@Composable
fun AppListItem(
    headline: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overline: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(),
) = androidx.compose.material3.ListItem(
    headlineContent = headline,
    modifier = modifier,
    overlineContent = overline,
    supportingContent = supporting,
    leadingContent = leading,
    trailingContent = trailing,
    colors = colors,
)

/** Reminder dropdown: presets plus "Custom…" for any number of minutes, hours or days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderPicker(minutes: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    val options = (ReminderOption.presets + listOfNotNull(minutes.takeIf { it !in ReminderOption.presets })) + CUSTOM

    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = ReminderOption.label(minutes),
            onValueChange = {},
            readOnly = true,
            label = { Text("Reminder") },
            leadingIcon = { Icon(Icons.Outlined.Notifications, null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { m ->
                DropdownMenuItem(
                    text = { Text(if (m == CUSTOM) "Custom…" else ReminderOption.label(m)) },
                    onClick = {
                        open = false
                        if (m == CUSTOM) custom = true else onChange(m)
                    },
                )
            }
        }
    }
    if (custom) {
        CustomReminderDialog(
            initial = minutes ?: 15,
            onDismiss = { custom = false },
            onConfirm = { custom = false; onChange(it) },
        )
    }
}

@Composable
private fun CustomReminderDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var amount by remember { mutableStateOf(initial.toString()) }
    var unit by remember { mutableIntStateOf(1) }
    val units = listOf("min" to 1, "hours" to 60, "days" to 1_440)
    val value = amount.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter(Char::isDigit).take(4) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(120.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    units.forEach { (name, mult) ->
                        FilterChip(selected = unit == mult, onClick = { unit = mult }, label = { Text(name) })
                    }
                }
                Text("before the event")
            }
        },
        confirmButton = {
            TextButton(enabled = value != null, onClick = { onConfirm((value ?: 0) * unit) }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Repeat dropdown: Does not repeat, daily, weekly on the event's day, weekdays, fortnightly, monthly, yearly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatPicker(value: Recurrence?, date: LocalDate, onChange: (Recurrence?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val presets = Recurrence.presets(date)
    val options = if (value != null && value !in presets) presets + value else presets
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = value?.label() ?: "Does not repeat",
            onValueChange = {},
            readOnly = true,
            label = { Text("Repeat") },
            leadingIcon = { Icon(Icons.Outlined.Repeat, null) },
            supportingText = if (value?.isCustom == true) {
                { Text("Set in another app. Kept as it is.") }
            } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { r ->
                DropdownMenuItem(
                    text = { Text(r?.label() ?: "Does not repeat") },
                    onClick = { open = false; onChange(r) },
                )
            }
        }
    }
}

/** Calendar dropdown with each calendar's colour dot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarPicker(
    calendars: List<CalendarInfo>,
    selectedId: Long?,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val selected = calendars.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected?.name ?: if (calendars.isEmpty()) "No writable calendar" else "Pick a calendar",
            onValueChange = {},
            readOnly = true,
            label = { Text("Calendar") },
            supportingText = selected?.accountName?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
            leadingIcon = selected?.let { { ColorDot(Color(it.color)) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            calendars.forEach { c ->
                DropdownMenuItem(
                    leadingIcon = { ColorDot(Color(c.color)) },
                    text = { Text(c.name) },
                    onClick = { open = false; onChange(c.id) },
                )
            }
        }
    }
}

@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerSheet(date: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(title: String, time: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val state = rememberTimePickerState(time.hour, time.minute, is24)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
