package com.harsh.desicrics

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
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
}
