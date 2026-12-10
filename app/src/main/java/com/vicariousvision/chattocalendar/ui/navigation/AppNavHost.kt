package com.vicariousvision.chattocalendar.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.ui.components.CalendarPermissionGate
import com.vicariousvision.chattocalendar.ui.review.ReviewRoute
import com.vicariousvision.chattocalendar.ui.review.ReviewViewModel
import com.vicariousvision.chattocalendar.ui.settings.SettingsRoute
import com.vicariousvision.chattocalendar.ui.upcoming.UpcomingRoute

object Routes {
    const val UPCOMING = "upcoming"
    /** New event: from a share, a paste, or by hand (manual=true). */
    const val REVIEW = "review?${ReviewViewModel.ARG_MANUAL}={${ReviewViewModel.ARG_MANUAL}}"
    /** Change an existing event. */
    const val EDIT = "edit/{${ReviewViewModel.ARG_EVENT_ID}}"
    const val SETTINGS = "settings"

    fun review(manual: Boolean = false) = if (manual) "review?${ReviewViewModel.ARG_MANUAL}=true" else "review"
    fun edit(eventId: Long) = "edit/$eventId"
}

/** One-off navigation asks from outside Compose (the widget's + button). */
class NavRequests {
    val paste = mutableIntStateOf(0)
    fun openPaste() { paste.intValue++ }
}

@Composable
fun AppNavHost(pendingShare: PendingShareRepository, navRequests: NavRequests) {
    val nav = rememberNavController()
    val pending by pendingShare.pending.collectAsStateWithLifecycle()
    val pasteAsk by navRequests.paste

    CalendarPermissionGate {
        // A new share always opens Review. Runs after NavHost has set its graph.
        LaunchedEffect(pending) {
            if (pending != null && nav.currentDestination?.route != Routes.REVIEW) {
                nav.navigate(Routes.review()) { launchSingleTop = true }
            }
        }
        LaunchedEffect(pasteAsk) {
            if (pasteAsk > 0 && nav.currentDestination?.route != Routes.REVIEW) {
                nav.navigate(Routes.review()) { launchSingleTop = true }
            }
        }

        NavHost(navController = nav, startDestination = Routes.UPCOMING) {
            composable(Routes.UPCOMING) {
                UpcomingRoute(
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onPaste = { text ->
                        if (text.isNullOrBlank()) nav.navigate(Routes.review()) else pendingShare.offer(text)
                    },
                    onNewEvent = { nav.navigate(Routes.review(manual = true)) },
                    onEdit = { id -> nav.navigate(Routes.edit(id)) },
                )
            }
            composable(
                Routes.REVIEW,
                arguments = listOf(
                    navArgument(ReviewViewModel.ARG_MANUAL) { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                ReviewRoute(
                    onClose = { if (!nav.popBackStack()) nav.navigate(Routes.UPCOMING) },
                    onSaved = {
                        nav.navigate(Routes.UPCOMING) { popUpTo(Routes.UPCOMING) { inclusive = true } }
                    },
                )
            }
            composable(
                Routes.EDIT,
                arguments = listOf(navArgument(ReviewViewModel.ARG_EVENT_ID) { type = NavType.LongType }),
            ) {
                ReviewRoute(
                    onClose = { nav.popBackStack() },
                    onSaved = { nav.popBackStack() },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsRoute(onBack = { nav.popBackStack() })
            }
        }
    }
}
