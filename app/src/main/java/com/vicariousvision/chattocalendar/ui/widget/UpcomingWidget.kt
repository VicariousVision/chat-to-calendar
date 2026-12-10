package com.vicariousvision.chattocalendar.ui.widget

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.vicariousvision.chattocalendar.MainActivity
import com.vicariousvision.chattocalendar.R
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.WidgetRefresher
import com.vicariousvision.chattocalendar.ui.format.Formats
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Home-screen widget: today's and the next two days' events. Tap opens the app; + opens Paste. */
class UpcomingWidget : GlanceAppWidget() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun calendarRepository(): CalendarRepository
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val events = if (!granted) emptyList() else runCatching {
            val repo = EntryPointAccessors.fromApplication(context, Deps::class.java).calendarRepository()
            repo.eventsBetween(now.toLocalDate().atStartOfDay(zone).toInstant(), now.plusDays(DAYS).toInstant())
                .filter { it.allDay || it.end.isAfter(now.toInstant()) }
                .take(MAX_ROWS)
        }.getOrDefault(emptyList())

        provideContent {
            GlanceTheme {
                Content(granted, events, now.toLocalDate(), zone)
            }
        }
    }

    @Composable
    private fun Content(granted: Boolean, events: List<CalendarEvent>, today: LocalDate, zone: ZoneId) {
        val openApp = actionStartActivity<MainActivity>()
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp)
                .background(GlanceTheme.colors.widgetBackground).padding(12.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Upcoming",
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.defaultWeight().clickable(openApp),
                )
                Box(
                    GlanceModifier.size(36.dp).cornerRadius(18.dp).background(GlanceTheme.colors.primaryContainer)
                        .clickable(actionStartActivity(pasteIntent(LocalContext.current))),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        ImageProvider(R.drawable.ic_widget_add),
                        contentDescription = "Add from a message",
                        colorFilter = androidx.glance.ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                        modifier = GlanceModifier.size(20.dp),
                    )
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            when {
                !granted -> Hint("Open the app to allow calendar access.", openApp)
                events.isEmpty() -> Hint("Nothing in the next $DAYS days.", openApp)
                else -> LazyColumn {
                    items(events, itemId = { it.eventId * 31 + it.start.toEpochMilli() }) { e ->
                        EventRow(e, today, zone)
                    }
                }
            }
        }
    }

    @Composable
    private fun EventRow(e: CalendarEvent, today: LocalDate, zone: ZoneId) {
        val day = e.start.atZone(zone).toLocalDate().coerceAtLeast(today)
        val dayLabel = Formats.dayHeader(day, today)
        val time = if (e.allDay) "All day" else Formats.time(e.start.atZone(zone).toLocalTime())
        Row(
            GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.width(4.dp).height(32.dp).cornerRadius(2.dp).background(ColorProvider(androidx.compose.ui.graphics.Color(e.color)))) {}
            Spacer(GlanceModifier.width(8.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(e.title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                Text(
                    "$dayLabel · $time",
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
        }
    }

    @Composable
    private fun Hint(text: String, action: androidx.glance.action.Action) {
        Text(
            text,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            modifier = GlanceModifier.clickable(action),
        )
    }

    companion object {
        const val DAYS = 3L
        const val MAX_ROWS = 8
        const val ACTION_PASTE = "com.vicariousvision.chattocalendar.action.PASTE"

        private fun pasteIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_PASTE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

class UpcomingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingWidget()
}

@Singleton
class GlanceWidgetRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
) : WidgetRefresher {
    override suspend fun refresh() {
        runCatching { UpcomingWidget().updateAll(context) }
    }
}
