package com.harsh.desicrics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.harsh.desicrics.auth.SignInError
import com.harsh.desicrics.data.AuthUser
import com.harsh.desicrics.data.SignInAuth
import com.harsh.desicrics.ui.signin.EmailMode
import com.harsh.desicrics.ui.signin.SignInMessage
import com.harsh.desicrics.ui.signin.SignInUiState
import com.harsh.desicrics.ui.signin.SignInViewModel
import dev.gitlive.firebase.auth.AuthCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

    private fun viewModel(auth: SignInAuth = FakeAuth(), saved: SavedStateHandle = SavedStateHandle()) =
        SignInViewModel(auth, saved).also { store.put("vm${store.keys().size}", it) }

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
}
