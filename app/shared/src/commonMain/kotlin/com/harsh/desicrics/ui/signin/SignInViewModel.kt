package com.harsh.desicrics.ui.signin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harsh.desicrics.auth.PhoneCodeResult
import com.harsh.desicrics.auth.PhoneVerifier
import com.harsh.desicrics.auth.SocialProvider
import com.harsh.desicrics.auth.SocialSignIn
import com.harsh.desicrics.auth.SignInError
import com.harsh.desicrics.auth.toSignInError
import com.harsh.desicrics.data.SignInAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SignInMethod { GOOGLE, APPLE, PHONE, EMAIL }

/** Whether the email form signs into an existing account or creates one. */
enum class EmailMode { SIGN_IN, CREATE }

/** Firebase accepts 6; asking for 8 is a little safer and still easy to type on a phone. */
const val MIN_PASSWORD_LENGTH = 8

sealed interface PhoneStep {
    data object EnterNumber : PhoneStep
    data class EnterCode(val phoneNumber: String, val verificationId: String) : PhoneStep
}

/** Non-error feedback shown under the form. */
sealed interface SignInMessage {
    data class CodeSent(val phoneNumber: String) : SignInMessage
    /** A link to set a new password went to [email], if it has an account. */
    data class ResetSent(val email: String) : SignInMessage
}

data class SignInUiState(
    /** The method with a request in flight; everything is disabled until it finishes. */
    val inProgress: SignInMethod? = null,
    val error: SignInError? = null,
    val message: SignInMessage? = null,
    val phoneStep: PhoneStep = PhoneStep.EnterNumber,
    /** Null while the email form is closed. */
    val emailMode: EmailMode? = null,
    /**
     * Kept here rather than in the screen, so rotating the phone keeps what was typed (#69). The open form and
     * the email also outlast the app being killed in the background (#252); the password never leaves memory.
     */
    val email: String = "",
    val password: String = "",
) {
    // A password never goes into logs or crash reports by way of this state.
    override fun toString() = "SignInUiState(inProgress=$inProgress, error=$error, emailMode=$emailMode)"
}

class SignInViewModel(
    private val authRepository: SignInAuth,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SignInUiState(
            emailMode = savedState.get<String>(KEY_EMAIL_MODE)?.let { name -> EmailMode.entries.firstOrNull { it.name == name } },
            email = savedState[KEY_EMAIL] ?: "",
        ),
    )
    val state: StateFlow<SignInUiState> = _state

    init {
        // This ViewModel outlives the signed-in session, so once someone is in, nothing they typed (above all
        // the password) or saw is left for whoever opens the app after they sign out (#72).
        viewModelScope.launch { authRepository.authState.filterNotNull().collect { _state.value = SignInUiState() } }
        // Strings only, so the saved state fits in the Bundle Android keeps for a killed app.
        viewModelScope.launch {
            _state.map { it.emailMode to it.email }.distinctUntilChanged().collect { (mode, email) ->
                savedState[KEY_EMAIL_MODE] = mode?.name
                savedState[KEY_EMAIL] = email
            }
        }
    }

    fun signIn(provider: SocialProvider, socialSignIn: SocialSignIn) {
        val method = if (provider == SocialProvider.APPLE) SignInMethod.APPLE else SignInMethod.GOOGLE
        launchAuth(method) {
            // Null means the user closed the sign-in sheet.
            val result = socialSignIn.signIn(provider) ?: return@launchAuth
            // SessionViewModel picks up the new user from the auth state flow.
            authRepository.signIn(result.credential, result.displayName)
        }
    }

    fun sendPhoneCode(rawNumber: String, verifier: PhoneVerifier) {
        val phoneNumber = normalizePhoneNumber(rawNumber) ?: return showError(SignInError.PHONE_INVALID)
        launchAuth(SignInMethod.PHONE) {
            when (val result = verifier.sendCode(phoneNumber)) {
                is PhoneCodeResult.CodeSent -> _state.update {
                    it.copy(phoneStep = PhoneStep.EnterCode(phoneNumber, result.verificationId), message = SignInMessage.CodeSent(phoneNumber))
                }
                is PhoneCodeResult.AutoVerified -> authRepository.signIn(result.credential)
            }
        }
    }

    fun verifyPhoneCode(code: String) {
        val step = _state.value.phoneStep as? PhoneStep.EnterCode ?: return
        val digits = code.filter { it.isDigit() }
        if (digits.length != 6) return showError(SignInError.CODE_INCOMPLETE)
        // A wrong code leaves us on this step, so the user can retype without another SMS.
        launchAuth(SignInMethod.PHONE) { authRepository.signIn(authRepository.phoneCredential(step.verificationId, digits)) }
    }

    fun changePhoneNumber() = _state.update { it.copy(phoneStep = PhoneStep.EnterNumber, error = null, message = null) }

    fun openEmail() = _state.update { it.copy(emailMode = EmailMode.SIGN_IN, error = null, message = null) }

    fun setEmailMode(mode: EmailMode) = _state.update { it.copy(emailMode = mode, error = null, message = null) }

    /** Back to the first choice; the typed email stays for next time, the password doesn't. */
    fun closeEmail() = _state.update { it.copy(emailMode = null, password = "", error = null, message = null) }

    fun updateEmail(email: String) = _state.update { it.copy(email = email, error = it.error?.takeUnless { e -> e == SignInError.EMAIL_INVALID }) }

    fun updatePassword(password: String) = _state.update {
        it.copy(password = password, error = it.error?.takeUnless { e -> e == SignInError.PASSWORD_TOO_SHORT || e == SignInError.PASSWORD_EDGE_SPACE })
    }

    fun submitEmail() {
        val current = _state.value
        val mode = current.emailMode ?: return
        val password = current.password
        val email = normalizeEmail(current.email) ?: return showError(SignInError.EMAIL_INVALID)
        // An existing account may predate these rules, so only new passwords are checked here. A space at either
        // end is refused rather than dropped: signing in sends the password as typed, so it has to be the one saved,
        // and an older account whose password has such a space can still sign in (#266).
        if (mode == EmailMode.CREATE && password != password.trim()) return showError(SignInError.PASSWORD_EDGE_SPACE)
        if (mode == EmailMode.CREATE && password.length < MIN_PASSWORD_LENGTH) return showError(SignInError.PASSWORD_TOO_SHORT)
        if (password.isEmpty()) return
        launchAuth(SignInMethod.EMAIL) {
            when (mode) {
                EmailMode.SIGN_IN -> authRepository.signInWithEmail(email, password)
                EmailMode.CREATE -> authRepository.signUpWithEmail(email, password)
            }
        }
    }

    /** Emails a link to set a new password for the address in the form. */
    fun sendPasswordReset() {
        val email = normalizeEmail(_state.value.email) ?: return showError(SignInError.EMAIL_INVALID)
        launchAuth(SignInMethod.EMAIL) {
            authRepository.sendPasswordReset(email)
            _state.update { it.copy(message = SignInMessage.ResetSent(email)) }
        }
    }

    private fun launchAuth(method: SignInMethod, block: suspend () -> Unit) {
        if (_state.value.inProgress != null) return
        _state.update { it.copy(inProgress = method, error = null, message = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toSignInError()) }
            } finally {
                _state.update { it.copy(inProgress = null) }
            }
        }
    }

    private fun showError(error: SignInError) = _state.update { it.copy(error = error, message = null) }

    /** A light check that catches typos; Firebase has the final say. */
    private fun normalizeEmail(raw: String): String? = raw.trim().takeIf { EMAIL_PATTERN.matches(it) }

    /** Accepts "98765 43210", "+91 98765-43210", etc. Bare 10-digit numbers are treated as Indian. */
    private fun normalizePhoneNumber(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        return when {
            raw.trim().startsWith("+") && digits.length in 8..15 -> "+$digits"
            digits.length == 10 -> "+91$digits"
            else -> null
        }
    }
}

private const val KEY_EMAIL_MODE = "signin.emailMode"
private const val KEY_EMAIL = "signin.email"

private val EMAIL_PATTERN = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
