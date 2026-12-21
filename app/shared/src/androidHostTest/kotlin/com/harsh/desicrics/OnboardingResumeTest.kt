package com.harsh.desicrics

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.designsystem.theme.DesiTheme
import com.harsh.desicrics.ui.onboarding.OnboardingActions
import com.harsh.desicrics.ui.onboarding.OnboardingContent
import com.harsh.desicrics.ui.onboarding.OnboardingStep
import com.harsh.desicrics.ui.onboarding.OnboardingUiState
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

/** Onboarding resumed without a connection loads the saved profile again rather than going on with blanks (#213). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class OnboardingResumeTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        // Avatars look up the server address to load photos.
        startKoin { modules(module { single { ApiConfig("http://localhost") } }) }
    }

    @After
    fun tearDown() = stopKoin()

    private val notLoaded = ProfileFormState(loading = false, loadFailed = true)
    private val state = OnboardingUiState(step = OnboardingStep.PHOTO, claimable = emptyList())

    @Test
    fun aSavedProfileThatDidNotLoadOffersRetry() {
        var retried = 0
        compose.setContent {
            DesiTheme(darkTheme = false) {
                OnboardingContent(notLoaded, state, OnboardingActions(onRetry = { retried++ }), profileSaved = true)
            }
        }
        compose.onNodeWithText("Your profile didn't load").assertExists()
        compose.onNodeWithText("Add a photo").assertDoesNotExist()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun aNewPlayerStillGetsTheSteps() {
        // No profile yet: a new user's blanks are what onboarding starts from anyway.
        compose.setContent {
            DesiTheme(darkTheme = false) {
                OnboardingContent(notLoaded, state.copy(step = OnboardingStep.ABOUT), OnboardingActions())
            }
        }
        compose.onNodeWithText("Your profile didn't load").assertDoesNotExist()
    }
}
