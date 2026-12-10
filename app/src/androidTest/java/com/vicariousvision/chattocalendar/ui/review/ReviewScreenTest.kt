package com.vicariousvision.chattocalendar.ui.review

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.ui.theme.ChatToCalendarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class ReviewScreenTest {

    @get:Rule val compose = createComposeRule()

    private val calendar = CalendarInfo(3, "Personal", "me@gmail.com", 0xFF1B6B4F.toInt(), true, true)
    private val base = ReviewUiState(
        stage = ReviewStage.FORM,
        rawText = "Braai Saturday 3pm",
        calendars = listOf(calendar),
        calendarId = 3,
        forms = listOf(EventForm(title = "Braai", date = LocalDate.of(2026, 12, 12), start = LocalTime.of(15, 0), end = LocalTime.of(16, 0))),
    )

    private fun show(state: ReviewUiState, actions: ReviewActions = ReviewActions()) =
        compose.setContent { ChatToCalendarTheme { ReviewScreen(state, actions) } }

    @Test fun notAnEventShowsCardAndDiscardCloses() {
        var closed = false
        show(
            base.copy(rawText = "lol ok", notAnEvent = true, forms = listOf(EventForm(title = "Lol ok"))),
            ReviewActions(onClose = { closed = true }),
        )
        compose.onNodeWithTag("not_an_event").assertIsDisplayed()
        compose.onNodeWithTag("save_top").assertIsNotEnabled()
        compose.onNodeWithTag("discard").performClick()
        assertThat(closed).isTrue()
    }

    @Test fun duplicateWarningAndSaveAnyway() {
        val dup = CalendarEvent(5, "Braai", Instant.parse("2026-12-12T13:00:00Z"), Instant.parse("2026-12-12T14:00:00Z"), false, null, 3, "Personal", 0)
        show(base.copy(forms = listOf(base.form.copy(duplicates = listOf(dup)))))
        compose.onNodeWithTag("duplicate").assertIsDisplayed()
        compose.onNodeWithText("Already in your calendar").assertIsDisplayed()
        compose.onNodeWithText("Save anyway").performScrollTo().assertIsEnabled()
    }

    @Test fun severalEventsShowTabsAndCount() {
        var selected = -1
        val second = base.form.copy(title = "Standup", date = LocalDate.of(2026, 12, 14))
        show(base.copy(forms = listOf(base.form, second)), ReviewActions(onSelect = { selected = it }))
        compose.onNodeWithText("Review 2 events").assertIsDisplayed()
        compose.onNodeWithTag("event_tab_1").performClick()
        assertThat(selected).isEqualTo(1)
        compose.onNodeWithText("Save 2 of 2 events").performScrollTo().assertIsDisplayed()
    }

    @Test fun replacePromptAppears() {
        var replaced = false
        show(
            base.copy(edited = true, pendingReplacement = com.vicariousvision.chattocalendar.domain.model.SharedContent.Text("Gym")),
            ReviewActions(onReplace = { replaced = true }),
        )
        compose.onNodeWithText("Replace this event?").assertIsDisplayed()
        compose.onNodeWithText("Replace").performClick()
        assertThat(replaced).isTrue()
    }

    @Test fun inputStageOffersPasteScreenshotAndManual() {
        show(ReviewUiState())
        compose.onNodeWithTag("paste_input").assertIsDisplayed()
        compose.onNodeWithText("  Pick a screenshot", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Create an event by hand", substring = true).assertIsDisplayed()
    }
}
