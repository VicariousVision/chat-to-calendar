package com.vicariousvision.chattocalendar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.vicariousvision.chattocalendar.domain.model.SharedContent
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.ui.navigation.AppNavHost
import com.vicariousvision.chattocalendar.ui.navigation.NavRequests
import com.vicariousvision.chattocalendar.ui.theme.ChatToCalendarTheme
import com.vicariousvision.chattocalendar.ui.widget.UpcomingWidget
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var pendingShare: PendingShareRepository

    private val navRequests = NavRequests()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only read the intent on a fresh start, not when the activity is recreated on rotation.
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            ChatToCalendarTheme {
                AppNavHost(pendingShare = pendingShare, navRequests = navRequests)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when {
            intent == null -> Unit
            intent.action == UpcomingWidget.ACTION_PASTE -> navRequests.openPaste()
            intent.action != Intent.ACTION_SEND -> Unit
            intent.type?.startsWith("image/") == true -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { pendingShare.offer(SharedContent.Image(it.toString())) }
            }
            intent.type?.startsWith("text/") == true -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                pendingShare.offer(if (subject.isNullOrBlank() || text.contains(subject)) text else "$subject\n$text")
            }
        }
    }
}
