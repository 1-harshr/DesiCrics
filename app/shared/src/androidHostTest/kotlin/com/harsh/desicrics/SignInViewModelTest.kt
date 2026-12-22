package com.harsh.desicrics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.harsh.desicrics.auth.SignInError
import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.data.LinkPreviewRepository
import com.harsh.desicrics.data.SignInAuth
import com.harsh.desicrics.data.api.ApiConfig
import com.harsh.desicrics.data.api.DesiCricsApi
import com.harsh.desicrics.model.TeamSummary
import com.harsh.desicrics.ui.signin.SignInLink
import com.harsh.desicrics.ui.signin.EmailMode
import com.harsh.desicrics.ui.signin.SignInMessage
import com.harsh.desicrics.ui.signin.SignInUiState
import com.harsh.desicrics.ui.signin.SignInViewModel
import dev.gitlive.firebase.auth.AuthCredential
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The email form against a fake Firebase: what's left behind after signing in, and resetting a password. */
@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** Every view model a test makes, cleared before Main is reset so none of their work runs into the next test. */
    private val store = ViewModelStore()

    @AfterTest
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Paths the public lookups asked for; the mock engine may call from another thread. */
    private val lookups = ConcurrentLinkedQueue<String>()

    /** A server that knows one invite code and nothing else. */
    private val previews = LinkPreviewRepository(
        DesiCricsApi(
            HttpClient(MockEngine { request ->
                lookups += request.url.encodedPath
                if (request.url.encodedPath == "/public/join/QKELMG") {
                    respond(
                        json.encodeToString(TeamSummary.serializer(), TeamSummary("t1", "Wakad Warriors", "Pune", 11)),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                } else {
                    respond("", HttpStatusCode.NotFound)
                }
            }) { install(ContentNegotiation) { json(json) } },
            { null },
            ApiConfig("http://test"),
        ),
    )

    private fun viewModel(auth: SignInAuth = FakeAuth(), saved: SavedStateHandle = SavedStateHandle()) =
        SignInViewModel(auth, previews, saved).also { store.put("vm${store.keys().size}", it) }

    private suspend fun SignInViewModel.awaitState(check: (SignInUiState) -> Boolean) =
        withContext(Dispatchers.Default) { withTimeout(5_000) { state.first(check) } }

    private class FakeAuth : SignInAuth {
        override val authState = MutableStateFlow<AuthUser?>(null)
        val resets = mutableListOf<String>()
        val signUps = mutableListOf<String>()

        private fun signedIn() = AuthUser("u1", null, "rohan@example.com", null, null).also { authState.value = it }

        override suspend fun signIn(credential: AuthCredential, displayNameHint: String?) = signedIn()
        override suspend fun signInWithEmail(email: String, password: String) = signedIn()
        override suspend fun signUpWithEmail(email: String, password: String): AuthUser {
            signUps += password
            return signedIn()
        }
        override suspend fun sendPasswordReset(email: String) {
            resets += email
        }
        override fun phoneCredential(verificationId: String, code: String): AuthCredential = error("Not used")
    }

    private fun SignInViewModel.fill(mode: EmailMode) {
        openEmail()
        setEmailMode(mode)
        updateEmail("rohan@example.com")
        updatePassword("secret-password")
    }

    @Test
    fun signingInLeavesNothingForTheNextPerson() = runTest {
        val auth = FakeAuth()
        val vm = viewModel(auth)
        vm.fill(EmailMode.SIGN_IN)
        vm.submitEmail()
        assertEquals(SignInUiState(), vm.state.value)
        // Signed out again: the first choice, with an empty form.
        auth.authState.value = null
        assertNull(vm.state.value.emailMode)
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun creatingAnAccountClearsTheFormToo() = runTest {
        val vm = viewModel()
        vm.fill(EmailMode.CREATE)
        vm.submitEmail()
        assertEquals(SignInUiState(), vm.state.value)
    }

    @Test
    fun forgotPasswordSendsALinkToTheTypedEmail() = runTest {
        val auth = FakeAuth()
        val vm = viewModel(auth)
        vm.openEmail()
        vm.updateEmail("  rohan@example.com ")
        vm.sendPasswordReset()
        assertEquals(listOf("rohan@example.com"), auth.resets)
        assertEquals(SignInMessage.ResetSent("rohan@example.com"), vm.state.value.message)
        assertEquals(EmailMode.SIGN_IN, vm.state.value.emailMode)
    }

    @Test
    fun forgotPasswordAsksForAnEmailFirst() = runTest {
        val auth = FakeAuth()
        val vm = viewModel(auth)
        vm.openEmail()
        vm.sendPasswordReset()
        assertEquals(SignInError.EMAIL_INVALID, vm.state.value.error)
        assertEquals(emptyList(), auth.resets)
    }

    @Test
    fun aNewPasswordWithASpaceAtEitherEndIsRefused() = runTest {
        val auth = FakeAuth()
        val vm = viewModel(auth)
        vm.fill(EmailMode.CREATE)
        vm.updatePassword("Cricket2026 ")
        vm.submitEmail()
        assertEquals(SignInError.PASSWORD_EDGE_SPACE, vm.state.value.error)
        vm.updatePassword(" Cricket2026")
        assertNull(vm.state.value.error)
        vm.submitEmail()
        assertEquals(SignInError.PASSWORD_EDGE_SPACE, vm.state.value.error)
        assertEquals(emptyList(), auth.signUps)

        // A space in the middle is fine.
        vm.updatePassword("Cricket 2026")
        vm.submitEmail()
        assertEquals(listOf("Cricket 2026"), auth.signUps)
    }

    @Test
    fun signingInSendsThePasswordAsTyped() = runTest {
        // An account made before #266 may have a space at the end, and still has to get in.
        val vm = viewModel()
        vm.fill(EmailMode.SIGN_IN)
        vm.updatePassword("Cricket2026 ")
        vm.submitEmail()
        assertEquals(SignInUiState(), vm.state.value)
    }

    @Test
    fun theEmailFormAndEmailOutlastTheAppBeingKilled() = runTest {
        val saved = SavedStateHandle()
        val before = viewModel(saved = saved)
        before.openEmail()
        before.setEmailMode(EmailMode.CREATE)
        before.updateEmail("rohan@example.com")
        before.updatePassword("secret-password")

        // A new view model on the same saved state, as after Android kills the app in the background (#252).
        val after = viewModel(saved = saved)
        assertEquals(EmailMode.CREATE, after.state.value.emailMode)
        assertEquals("rohan@example.com", after.state.value.email)
        // The password is never written to the saved state.
        assertEquals("", after.state.value.password)
        assertTrue(saved.keys().none { saved.get<Any>(it) == "secret-password" })
    }

    @Test
    fun closingTheFormOrSigningInClearsWhatWasSaved() = runTest {
        val saved = SavedStateHandle()
        val vm = viewModel(saved = saved)
        vm.openEmail()
        vm.updateEmail("rohan@example.com")
        vm.closeEmail()
        assertNull(viewModel(saved = saved).state.value.emailMode)

        vm.fill(EmailMode.SIGN_IN)
        vm.submitEmail()
        assertEquals(SignInUiState(), viewModel(saved = saved).state.value)
    }

    @Test
    fun anInviteLinkNamesItsTeam() = runTest {
        val vm = viewModel()
        vm.showLink("/join/QKELMG")
        val named = vm.awaitState { (it.link as? SignInLink.JoinTeam)?.teamName != null }
        assertEquals(SignInLink.JoinTeam("QKELMG", "Wakad Warriors"), named.link)

        // The same link again (the screen coming back) doesn't look it up twice.
        vm.showLink("/join/QKELMG")
        assertEquals(listOf("/public/join/QKELMG"), lookups.toList())
    }

    @Test
    fun aLinkWhoseNamesCantLoadStillSaysWhatItsFor() = runTest {
        val vm = viewModel()
        vm.showLink("/m/nope")
        assertEquals(SignInLink.Match(), vm.state.value.link)

        vm.showLink("/join/WRONG1")
        assertEquals(SignInLink.JoinTeam("WRONG1"), vm.state.value.link)
        vm.showLink(null)
        assertNull(vm.state.value.link)
        vm.showLink("/somewhere/else")
        assertNull(vm.state.value.link)
    }

    @Test
    fun signingInForgetsTheLink() = runTest {
        val auth = FakeAuth()
        val vm = viewModel(auth)
        vm.showLink("/t/cup")
        assertEquals(SignInLink.Tournament(), vm.state.value.link)
        vm.fill(EmailMode.SIGN_IN)
        vm.submitEmail()
        assertNull(vm.state.value.link)
        // Signed out again with the link still waiting: it shows again.
        auth.authState.value = null
        vm.showLink("/t/cup")
        assertEquals(SignInLink.Tournament(), vm.state.value.link)
    }
}
