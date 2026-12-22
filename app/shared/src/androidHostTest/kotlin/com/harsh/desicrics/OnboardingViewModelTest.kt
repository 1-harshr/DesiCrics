package com.harsh.desicrics

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.CommunityRepository
import com.harsh.desicrics.data.OnboardingProgress
import com.harsh.desicrics.data.SocialRepository
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.PlayerSummary
import com.harsh.desicrics.ui.onboarding.OnboardingStep
import com.harsh.desicrics.ui.onboarding.OnboardingUiState
import com.harsh.desicrics.ui.onboarding.OnboardingViewModel
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Onboarding's steps: a count that holds still, and picking up where it was left after the app was closed. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class OnboardingViewModelTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("onboarding_test", Context.MODE_PRIVATE)
    private val progress = OnboardingProgress(SharedPreferencesSettings(prefs))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        prefs.edit().clear().commit()
    }

    /** Every view model a test makes, cleared before Main is reset so none of their work runs into the next test. */
    private val store = ViewModelStore()

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    /** By default a server that can't be reached: nothing to claim, nothing nearby. */
    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respond("", HttpStatusCode.InternalServerError) },
    ): OnboardingViewModel {
        val config = ApiConfig("http://test")
        val http = HttpClient(MockEngine(handler)) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val api = DesiCricsApi(http, { null }, config)
        return OnboardingViewModel(TeamRepository(api, config, Analytics.None), SocialRepository(api, config), CommunityRepository(api), saved, progress)
            .also { store.put("vm${store.keys().size}", it) }
    }

    private suspend fun OnboardingViewModel.awaitState(check: (OnboardingUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    private suspend fun OnboardingViewModel.awaitClaimChecked() =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first { it.stepsKnown } } }

    @Test
    fun theCountDoesntDropWhenTheCityIsSkipped() {
        // Step 3 with the claim check done, then the profile saved without a city: nothing to suggest.
        val before = OnboardingUiState(step = OnboardingStep.GAME, claimable = emptyList(), needsNotifications = true)
        val after = before.copy(step = OnboardingStep.PHOTO, suggestionsCity = "", suggestions = emptyList())
        assertEquals(before.steps.size, after.steps.size)
        assertTrue(OnboardingStep.FOLLOW in after.steps)
    }

    @Test
    fun theCountWaitsForTheClaimCheck() {
        assertFalse(OnboardingUiState().stepsKnown)
        assertTrue(OnboardingUiState(claimable = listOf(PlayerSummary("p1", "Rohan I.", "Mumbai", isPlaceholder = true))).stepsKnown)
    }

    @Test
    fun resumesAfterTheProfileWhereItWasLeft() = runTest {
        progress.start("u1")
        viewModel().apply {
            awaitClaimChecked()
            goTo(OnboardingStep.TEAM)
        }
        // The app was closed: a new screen with no saved state of its own.
        val reopened = viewModel()
        assertEquals(OnboardingStep.TEAM, reopened.state.value.step)
        reopened.awaitClaimChecked()
        reopened.back()
        // Nothing to claim, so back skips that step.
        assertEquals(OnboardingStep.PHOTO, reopened.state.value.step)
    }

    @Test
    fun startsOverBeforeTheProfileIsSaved() = runTest {
        progress.start("u1")
        viewModel().apply {
            awaitClaimChecked()
            goTo(OnboardingStep.CITY)
        }
        val reopened = viewModel()
        assertEquals(OnboardingStep.ABOUT, reopened.state.value.step)
        reopened.awaitClaimChecked()
    }

    @Test
    fun aResumedStepThatNoLongerShowsMovesOn() = runTest {
        // Closed on Claim after claiming: the claim isn't kept and there's nothing left to claim (#214).
        progress.start("u1")
        progress.saveStep(OnboardingStep.CLAIM.name)
        val vm = viewModel()
        vm.awaitClaimChecked()
        val state = vm.state.value
        assertEquals(OnboardingStep.TEAM, state.step)
        assertTrue(state.step in state.steps)
        vm.back()
        assertEquals(OnboardingStep.PHOTO, vm.state.value.step)
    }

    @Test
    fun askingAndWithdrawingAreSeparate() = runTest {
        // Tapping "Requested" opens a confirmation; only confirming it withdraws (#107).
        val sent = ConcurrentLinkedQueue<String>()
        val vm = viewModel { request ->
            if (request.url.encodedPath.endsWith("/join-requests")) {
                sent += request.method.value
                respond(
                    """{"id":"t1","name":"Kothrud Kings","city":"Pune","createdBy":"admin","members":[]}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                respond("", HttpStatusCode.InternalServerError)
            }
        }
        vm.awaitClaimChecked()
        vm.withdrawJoinRequest("t1")
        vm.askToJoin("t1")
        vm.awaitState { "t1" in it.requestedTeams && !it.working }
        // Asking again doesn't take it back, or notify the admins twice.
        vm.askToJoin("t1")
        vm.awaitState { !it.working }
        assertTrue("t1" in vm.state.value.requestedTeams)
        vm.withdrawJoinRequest("t1")
        vm.awaitState { "t1" !in it.requestedTeams && !it.working }
        assertEquals(listOf("POST", "DELETE"), sent.toList())
    }

    @Test
    fun anInviteLinkNamesItsTeamOnTheTeamStep() = runTest {
        // Opened from an invite link: the team step says which team the code is for (#254).
        val vm = viewModel { request ->
            if (request.url.encodedPath == "/public/join/QKELMG") {
                respond(
                    """{"id":"t1","name":"Wakad Warriors","city":"Pune","memberCount":11}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                respond("", HttpStatusCode.InternalServerError)
            }
        }
        vm.lookUpInvite(null)
        assertEquals(null, vm.state.value.invitedTo)
        vm.lookUpInvite("QKELMG")
        assertEquals("Wakad Warriors", vm.awaitState { it.invitedTo != null }.invitedTo)
    }
}
