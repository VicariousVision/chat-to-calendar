package com.vicariousvision.chattocalendar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.ui.navigation.AppNavHost
import com.vicariousvision.chattocalendar.ui.theme.ChatToCalendarTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var pendingShare: PendingShareRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only read the share on a fresh start, not when the activity is recreated on rotation.
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            ChatToCalendarTheme {
                AppNavHost(pendingShare = pendingShare)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        pendingShare.offer(if (subject.isNullOrBlank() || text.contains(subject)) text else "$subject\n$text")
    }
}
