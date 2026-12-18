package com.harsh.desicrics

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.filter
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.model.TeamSide
import com.harsh.desicrics.simple.SimpleNewMatchContent
import com.harsh.desicrics.simple.SimplePreviewForm
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Simple mode's new match page. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SimpleNewMatchTest {

    @get:Rule
    val compose = createComposeRule()

    /** A last name typed but not entered still joins the team on Start (#120). */
    @Test
    fun aTypedNameIsAddedOnStart() {
        val started = mutableListOf<Map<TeamSide, String>>()
        compose.setContent {
            DesiTheme(reduceMotion = true) {
                SimpleNewMatchContent(SimplePreviewForm, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, { started += it }, {})
            }
        }
        compose.onAllNodesWithText("Add a player").filter(hasSetTextAction())[1].performTextInput("Xavier")
        compose.onNodeWithText("Start match").performScrollTo().performClick()
        assertEquals(listOf(mapOf(TeamSide.B to "Xavier")), started)
        // Nothing typed: nothing extra to add.
        compose.onNodeWithText("Start match").performClick()
        assertEquals(mapOf(), started.last())
    }
}
