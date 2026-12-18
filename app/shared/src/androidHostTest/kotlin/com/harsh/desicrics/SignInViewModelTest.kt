package com.harsh.desicrics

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

/** The email form against a fake Firebase: what's left behind after signing in, and resetting a password. */
@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private class FakeAuth : SignInAuth {
        override val authState = MutableStateFlow<AuthUser?>(null)
        val resets = mutableListOf<String>()

        private fun signedIn() = AuthUser("u1", null, "rohan@example.com", null, null).also { authState.value = it }

        override suspend fun signIn(credential: AuthCredential, displayNameHint: String?) = signedIn()
        override suspend fun signInWithEmail(email: String, password: String) = signedIn()
        override suspend fun signUpWithEmail(email: String, password: String) = signedIn()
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
        val vm = SignInViewModel(auth)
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
        val vm = SignInViewModel(FakeAuth())
        vm.fill(EmailMode.CREATE)
        vm.submitEmail()
        assertEquals(SignInUiState(), vm.state.value)
    }

    @Test
    fun forgotPasswordSendsALinkToTheTypedEmail() = runTest {
        val auth = FakeAuth()
        val vm = SignInViewModel(auth)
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
        val vm = SignInViewModel(auth)
        vm.openEmail()
        vm.sendPasswordReset()
        assertEquals(SignInError.EMAIL_INVALID, vm.state.value.error)
        assertEquals(emptyList(), auth.resets)
    }
}
