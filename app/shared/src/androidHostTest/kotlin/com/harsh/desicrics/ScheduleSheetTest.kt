package com.harsh.desicrics

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.ui.tournament.ScheduleSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Setting a fixture's time: an hour the field marks as wrong can't be saved as some other time (#204). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ScheduleSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val saved = mutableListOf<Long?>()

    private fun openTimeStep() {
        // A week from now, so the day can be picked and no time on it has gone by.
        val nextWeek = System.currentTimeMillis() + 7 * 24 * 60 * 60 * 1000L
        compose.setContent {
            DesiTheme(darkTheme = false) { ScheduleSheet(nextWeek, onSave = { saved += it }, onDismiss = {}) }
        }
        compose.onNodeWithText("Next: pick the time").performScrollTo().performClick()
    }

    // The time is two text fields, hour then minute.
    private fun typeHour(hour: String) = compose.onAllNodes(hasSetTextAction())[0].performTextReplacement(hour)

    @Test
    fun aValidTimeCanBeSaved() {
        openTimeStep()
        typeHour("8")
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, saved.size)
    }

    @Test
    fun anHourMarkedWrongCantBeSaved() {
        openTimeStep()
        typeHour("25")
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled().performClick()
        assertEquals(0, saved.size)
    }
}
