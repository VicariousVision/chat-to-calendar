package com.vicariousvision.chattocalendar.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.data.map { p ->
        val reminder = p[REMINDER]
        AppSettings(
            defaultCalendarId = p[CALENDAR],
            defaultReminderMinutes = when (reminder) {
                null -> AppSettings().defaultReminderMinutes
                NO_REMINDER -> null
                else -> reminder
            },
            defaultDurationMinutes = p[DURATION] ?: AppSettings().defaultDurationMinutes,
        )
    }

    override suspend fun setDefaultCalendar(id: Long) {
        store.edit { it[CALENDAR] = id }
    }

    override suspend fun setDefaultReminder(minutes: Int?) {
        store.edit { it[REMINDER] = minutes ?: NO_REMINDER }
    }

    override suspend fun setDefaultDuration(minutes: Int) {
        store.edit { it[DURATION] = minutes.coerceIn(5, 24 * 60) }
    }

    private companion object {
        val CALENDAR = longPreferencesKey("default_calendar_id")
        val REMINDER = intPreferencesKey("default_reminder_minutes")
        val DURATION = intPreferencesKey("default_duration_minutes")
        const val NO_REMINDER = -1
    }
}
