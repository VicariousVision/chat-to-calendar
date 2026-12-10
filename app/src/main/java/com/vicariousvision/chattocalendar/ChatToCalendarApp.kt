package com.vicariousvision.chattocalendar

import android.app.Application
import com.vicariousvision.chattocalendar.data.parser.MlKitEntitySource
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ChatToCalendarApp : Application() {

    @Inject lateinit var mlKit: MlKitEntitySource

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Fetch the small ML Kit model while online, so sharing works offline later.
        // If this fails (no Play Services, no network) the rule parser still works.
        appScope.launch { mlKit.warmUp() }
    }
}
