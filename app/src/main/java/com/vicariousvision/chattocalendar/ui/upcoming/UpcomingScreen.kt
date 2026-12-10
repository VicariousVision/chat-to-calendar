package com.vicariousvision.chattocalendar.ui.upcoming

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.ui.format.Formats

@Composable
fun UpcomingRoute(
    onOpenSettings: () -> Unit,
    onPaste: (String?) -> Unit,
    vm: UpcomingViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    UpcomingScreen(
        state = state,
        onOpenSettings = onOpenSettings,
        onPaste = { onPaste(clipboard.getText()?.text) },
        onDelete = vm::delete,
        onDismissError = vm::dismissError,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(
    state: UpcomingUiState,
    onOpenSettings: () -> Unit,
    onPaste: () -> Unit,
    onDelete: (Long) -> Unit,
    onDismissError: () -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf<CalendarEvent?>(null) }

    LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar(it); onDismissError() } }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Upcoming") },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPaste,
                icon = { Icon(Icons.Outlined.ContentPaste, null) },
                text = { Text("Paste message") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { CircularProgressIndicator() }
            state.days.isEmpty() -> EmptyState(Modifier.padding(pad))
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.days.forEach { day ->
                    item(key = "h-${day.date}") {
                        Text(
                            Formats.dayHeader(day.date, state.today),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(day.events, key = { "e-${it.eventId}-${it.start.toEpochMilli()}" }) { e ->
                        EventCard(e, clashing = e.eventId in state.clashingIds, onClick = { selected = e })
                    }
                }
            }
        }
    }

    selected?.let { e ->
        EventSheet(
            event = e,
            clashing = e.eventId in state.clashingIds,
            onDismiss = { selected = null },
            onDelete = { onDelete(e.eventId); selected = null },
        )
    }
}

@Composable
private fun EventCard(e: CalendarEvent, clashing: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(Color(e.color)))
            ListItem(
                headlineContent = { Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    val time = if (e.allDay) "All day" else Formats.timeRange(e.start, e.end)
                    Text(listOfNotNull(time, e.location).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                overlineContent = { Text(e.calendarName, maxLines = 1) },
                trailingContent = if (clashing) {
                    { Icon(Icons.Outlined.WarningAmber, "Clashes with another event", tint = MaterialTheme.colorScheme.error) }
                } else null,
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventSheet(event: CalendarEvent, clashing: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(event.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                if (event.allDay) "All day" else Formats.timeRange(event.start, event.end),
                style = MaterialTheme.typography.bodyLarge,
            )
            event.location?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(event.calendarName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (clashing) {
                Text("Overlaps another event.", color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = {
                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start.toEpochMilli())
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.toEpochMilli())
                    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
                }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp)); Text("  Open / edit")
                }
                TextButton(onClick = { confirm = true }) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Text("  Delete")
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete event?") },
            text = { Text("\"${event.title}\" will be removed from ${event.calendarName}. Recurring events lose every occurrence.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.EventAvailable, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text("Nothing in the next 30 days", style = MaterialTheme.typography.titleMedium)
        Text(
            "Share a WhatsApp message to Chat to Calendar, or tap Paste message.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
