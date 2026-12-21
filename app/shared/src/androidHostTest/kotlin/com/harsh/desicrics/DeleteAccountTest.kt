package com.harsh.desicrics

import androidx.lifecycle.ViewModelStore
import com.harsh.desicrics.data.Analytics
import com.harsh.desicrics.data.PushTokens
import com.harsh.desicrics.data.SessionAuth
import com.harsh.desicrics.data.SignOut
import com.harsh.desicrics.data.TeamRepository
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.ui.profile.ProfileUiState
import com.harsh.desicrics.ui.profile.ProfileViewModel
import com.harsh.desicrics.ui.profile.SettingsResult
import com.harsh.desicrics.util.AppInfo
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Deleting an account takes the login with it, or deletes nothing and asks for a fresh sign-in (#179). */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteAccountTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** Every view model a test makes, cleared before Main is reset so none of their work runs into the next test. */
    private val store = ViewModelStore()

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val steps = CopyOnWriteArrayList<String>()
    private val signedOut = CompletableDeferred<Unit>()

    private val auth = object : SessionAuth {
        override suspend fun signOut() {
            steps += "sign out"
            signedOut.complete(Unit)
        }

        override suspend fun deleteFirebaseUser(): Boolean {
            steps += "delete login"
            return true
        }
    }

    /** The server answers DELETE /me with [status]. */
    private fun viewModel(status: HttpStatusCode): ProfileViewModel {
        val http = HttpClient(MockEngine { request ->
            if (request.method == HttpMethod.Delete && request.url.encodedPath == "/me") steps += "server delete"
            respond("", status)
        })
        val config = ApiConfig("http://test")
        val teams = TeamRepository(DesiCricsApi(http, { "token" }, config), config, Analytics.None)
        return ProfileViewModel(teams, SignOut(auth, {}, PushTokens.None), AppInfo("test"))
            .also { store.put("vm${store.keys().size}", it) }
    }

    private suspend fun ProfileViewModel.awaitState(check: (ProfileUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    @Test
    fun deletingClearsTheServerThenTheLoginThenSignsOut() = runTest {
        viewModel(HttpStatusCode.NoContent).deleteAccount()
        withContext(Dispatchers.Default) { withTimeout(5_000) { signedOut.await() } }
        assertEquals(listOf("server delete", "delete login", "sign out"), steps)
    }

    @Test
    fun anOldSignInIsAskedToSignInAgainAndNothingIsDeleted() = runTest {
        val vm = viewModel(HttpStatusCode.Forbidden)
        vm.deleteAccount()
        vm.awaitState { it.result != null }
        assertEquals(SettingsResult.DELETE_NEEDS_SIGN_IN, vm.state.value.result)
        assertEquals(listOf("server delete"), steps)
    }

    @Test
    fun noConnectionSaysSoAndStaysSignedIn() = runTest {
        val vm = viewModel(HttpStatusCode.ServiceUnavailable)
        vm.deleteAccount()
        vm.awaitState { it.result != null }
        assertEquals(SettingsResult.DELETE_FAILED, vm.state.value.result)
        assertTrue("sign out" !in steps)
    }
}
