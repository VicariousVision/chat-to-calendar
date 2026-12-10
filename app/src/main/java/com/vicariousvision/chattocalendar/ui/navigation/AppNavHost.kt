package com.vicariousvision.chattocalendar.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.ui.components.CalendarPermissionGate
import com.vicariousvision.chattocalendar.ui.review.ReviewRoute
import com.vicariousvision.chattocalendar.ui.settings.SettingsRoute
import com.vicariousvision.chattocalendar.ui.upcoming.UpcomingRoute

object Routes {
    const val UPCOMING = "upcoming"
    const val REVIEW = "review"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavHost(pendingShare: PendingShareRepository) {
    val nav = rememberNavController()
    val pending by pendingShare.pending.collectAsStateWithLifecycle()

    CalendarPermissionGate {
        // A new share (or paste) always opens Review. Runs after NavHost has set its graph.
        LaunchedEffect(pending) {
            if (pending != null && nav.currentDestination?.route != Routes.REVIEW) {
                nav.navigate(Routes.REVIEW) { launchSingleTop = true }
            }
        }

        NavHost(navController = nav, startDestination = Routes.UPCOMING) {
            composable(Routes.UPCOMING) {
                UpcomingRoute(
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onPaste = { text ->
                        if (text.isNullOrBlank()) nav.navigate(Routes.REVIEW) else pendingShare.offer(text)
                    },
                )
            }
            composable(Routes.REVIEW) {
                ReviewRoute(
                    onClose = { if (!nav.popBackStack()) nav.navigate(Routes.UPCOMING) },
                    onSaved = {
                        nav.navigate(Routes.UPCOMING) {
                            popUpTo(Routes.UPCOMING) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsRoute(onBack = { nav.popBackStack() })
            }
        }
    }
}
