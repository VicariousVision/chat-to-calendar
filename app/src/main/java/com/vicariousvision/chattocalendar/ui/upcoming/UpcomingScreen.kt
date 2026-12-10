package com.vicariousvision.chattocalendar.ui.upcoming

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.ui.components.AppListItem
import com.vicariousvision.chattocalendar.ui.format.Formats
import kotlinx.coroutines.launch

@Composable
fun UpcomingRoute(
    onOpenSettings: () -> Unit,
    onPaste: (String?) -> Unit,
    onNewEvent: () -> Unit,
    onEdit: (Long) -> Unit,
    vm: UpcomingViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    UpcomingScreen(
        state = state,
        onOpenSettings = onOpenSettings,
        onPaste = {
            scope.launch {
                val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString()
                onPaste(text)
            }
        },
        onNewEvent = onNewEvent,
        onEdit = onEdit,
        onDelete = vm::delete,
        onDeleteOne = vm::deleteOccurrence,
        onLoadMore = vm::loadMore,
        onDismissError = vm::dismissError,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(
    state: UpcomingUiState,
    onOpenSettings: () -> Unit,
    onPaste: () -> Unit,
    onNewEvent: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (CalendarEvent) -> Unit,
    onDeleteOne: (CalendarEvent) -> Unit,
    onLoadMore: () -> Unit,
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
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFloatingActionButton(onClick = onNewEvent) {
                    Icon(Icons.Outlined.Add, contentDescription = "New event")
                }
                ExtendedFloatingActionButton(
                    onClick = onPaste,
                    icon = { Icon(Icons.Outlined.ContentPaste, null) },
                    text = { Text("Paste message") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { CircularProgressIndicator() }
            state.days.isEmpty() -> EmptyState(state, onLoadMore, Modifier.padding(pad))
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 160.dp),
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
                item(key = "more") { LoadMore(state, onLoadMore) }
            }
        }
    }

    selected?.let { e ->
        EventSheet(
            event = e,
            clashing = e.eventId in state.clashingIds,
            onDismiss = { selected = null },
            onEdit = { selected = null; onEdit(e.eventId) },
            onDelete = { onDelete(e); selected = null },
            onDeleteOne = { onDeleteOne(e); selected = null },
        )
    }
}

@Composable
private fun LoadMore(state: UpcomingUiState, onLoadMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        when {
            state.loadingMore -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            state.canLoadMore -> OutlinedButton(onClick = onLoadMore) { Text("Show the next 30 days") }
            else -> Text(
                "That's the next year.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EventCard(e: CalendarEvent, clashing: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(Color(e.color)))
            AppListItem(
                headline = { Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supporting = {
                    val time = if (e.allDay) "All day" else Formats.timeRange(e.start, e.end)
                    Text(listOfNotNull(time, e.location).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                overline = { Text(e.calendarName, maxLines = 1) },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (e.isRecurring) Icon(Icons.Outlined.Repeat, "Repeats", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (clashing) Icon(Icons.Outlined.WarningAmber, "Clashes with another event", tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventSheet(
    event: CalendarEvent,
    clashing: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeleteOne: () -> Unit,
) {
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
            if (event.isRecurring) Text("Repeats", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (clashing) Text("Overlaps another event.", color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                FilledTonalButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Text("  Edit")
                }
                TextButton(onClick = {
                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
                    val intent = Intent(Intent.ACTION_VIEW, uri)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start.toEpochMilli())
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.toEpochMilli())
                    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
                }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp)); Text("  Open")
                }
                TextButton(onClick = { confirm = true }) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Text("  Delete")
                }
            }
        }
    }
    if (confirm) {
        if (event.isRecurring) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Delete repeating event?") },
                text = { Text("\"${event.title}\" repeats. Delete only this one, or every repeat?") },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { confirm = false; onDeleteOne() }) { Text("This event") }
                        TextButton(onClick = { confirm = false; onDelete() }) { Text("All events") }
                        TextButton(onClick = { confirm = false }) { Text("Cancel") }
                    }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Delete event?") },
                text = { Text("\"${event.title}\" will be removed from ${event.calendarName}.") },
                confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun EmptyState(state: UpcomingUiState, onLoadMore: () -> Unit, modifier: Modifier = Modifier) {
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
        Text("Nothing in the next ${state.daysAhead} days", style = MaterialTheme.typography.titleMedium)
        Text(
            "Share a WhatsApp message or screenshot to Chat to Calendar, or tap Paste message.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.canLoadMore) OutlinedButton(onClick = onLoadMore) { Text("Look further ahead") }
    }
}
