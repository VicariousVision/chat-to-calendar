package com.vicariousvision.chattocalendar.di

import android.content.ContentResolver
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.vicariousvision.chattocalendar.data.calendar.CalendarProviderRepository
import com.vicariousvision.chattocalendar.data.ocr.MlKitImageTextReader
import com.vicariousvision.chattocalendar.data.parser.MlKitEntitySource
import com.vicariousvision.chattocalendar.data.settings.DataStoreSettingsRepository
import com.vicariousvision.chattocalendar.data.share.InMemoryPendingShareRepository
import com.vicariousvision.chattocalendar.domain.parser.LayeredMessageParser
import com.vicariousvision.chattocalendar.domain.parser.MessageParser
import com.vicariousvision.chattocalendar.domain.parser.RuleBasedDateTimeParser
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.ImageTextReader
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import com.vicariousvision.chattocalendar.domain.repository.WidgetRefresher
import com.vicariousvision.chattocalendar.ui.widget.GlanceWidgetRefresher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    fun contentResolver(@ApplicationContext context: Context): ContentResolver = context.contentResolver

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsStore

    @Provides
    @Singleton
    fun messageParser(mlKit: MlKitEntitySource, clock: Clock): MessageParser =
        LayeredMessageParser(mlKit, RuleBasedDateTimeParser(dayFirst = true), clock)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun calendarRepository(impl: CalendarProviderRepository): CalendarRepository

    @Binds
    abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun pendingShareRepository(impl: InMemoryPendingShareRepository): PendingShareRepository

    @Binds
    abstract fun imageTextReader(impl: MlKitImageTextReader): ImageTextReader

    @Binds
    abstract fun widgetRefresher(impl: GlanceWidgetRefresher): WidgetRefresher
}
