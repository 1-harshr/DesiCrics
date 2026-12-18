package com.harsh.desicrics

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.ui.profile.EditProfileContent
import com.harsh.desicrics.ui.profile.ProfileFormState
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

/** Edit profile asks before dropping unsaved edits (#112), and doesn't offer a form it couldn't load (#93). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EditProfileBackTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        // Avatars look up the server address to load photos.
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    private val form = ProfileFormState(loading = false, name = "Rohan Iyer", city = "Pune")

    private fun show(state: ProfileFormState): () -> Int {
        var left = 0
        compose.setContent {
            DesiTheme(darkTheme = false) {
                EditProfileContent(state, isOnboarding = false, onUpdate = {}, onSave = {}, onBack = { left++ }, onChangePhoto = {})
            }
        }
        return { left }
    }

    @Test
    fun backWithNothingChangedLeaves() {
        val left = show(form)
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, left())
    }

    @Test
    fun backWithChangesAsksFirst() {
        val left = show(form.copy(name = "Rohan I", hasChanges = true))
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(0, left())
        compose.onNodeWithText("Discard your changes?").assertExists()
        compose.onNodeWithText("Discard").performClick()
        assertEquals(1, left())
    }

    @Test
    fun aProfileThatDidNotLoadShowsRetryNotAForm() {
        show(ProfileFormState(loading = false, loadFailed = true))
        compose.onNodeWithText("Your profile didn't load").assertExists()
        compose.onNodeWithText("Save").assertDoesNotExist()
    }
}
