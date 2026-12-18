package com.harsh.desicrics

import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.simple.SimpleMatchActions
import com.harsh.desicrics.simple.SimpleMatchContent
import com.harsh.desicrics.simple.SimplePreviewActions
import com.harsh.desicrics.simple.simplePreviewUi
import com.harsh.desicrics.ui.match.Selection
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Simple mode's match screen: what the scorer sees and can do between balls. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SimpleMatchScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    /** Openers picked but no ball bowled yet: they show straight away, not "Pick" (#86). */
    @Test
    fun pickedOpenersShowBeforeTheFirstBall() {
        val ui = simplePreviewUi(emptyList()).copy(selection = Selection(strikerId = "a0", nonStrikerId = "a1", bowlerId = "b0"))
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(ui, SimplePreviewActions) } }
        compose.onNodeWithText("Rohan *").assertExists()
        compose.onNodeWithText("Aarav").assertExists()
        compose.onNodeWithText("Dev").assertExists()
    }

    private var undos = 0
    private val actions = SimpleMatchActions({}, {}, {}, {}, {}, {}, { _, _ -> }, { undos++ }, {}, {}, {}, {})

    /** Undo names the ball and asks before taking it back (#88). */
    @Test
    fun undoAsksFirstAndNamesTheBall() {
        compose.setContent { DesiTheme(reduceMotion = true) { SimpleMatchContent(simplePreviewUi(), actions) } }
        compose.onNodeWithText("Undo").performClick()
        assertEquals(0, undos)
        // The last of five balls: Rohan takes a single off Dev.
        compose.onNodeWithText("0.5 · Dev to Rohan, 1 run").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, undos)
        compose.onNodeWithText("0.5 · Dev to Rohan, 1 run").assertDoesNotExist()
        compose.onNodeWithText("Undo").performClick()
        compose.onAllNodesWithText("Undo").filter(hasClickAction())[1].performClick()
        assertEquals(1, undos)
    }
}
