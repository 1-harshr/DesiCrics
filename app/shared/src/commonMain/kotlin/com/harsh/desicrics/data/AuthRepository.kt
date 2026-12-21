package com.harsh.desicrics.data

import com.harsh.desicrics.data.api.IdTokenProvider
import dev.gitlive.firebase.auth.AuthCredential
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseAuthInvalidUserException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AuthUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val phone: String?,
    val photoUrl: String?,
)

/** What the sign-in screen needs from Firebase Auth, so its logic can be tested without Firebase. */
interface SignInAuth {
    val authState: Flow<AuthUser?>
    suspend fun signIn(credential: AuthCredential, displayNameHint: String? = null): AuthUser
    suspend fun signInWithEmail(email: String, password: String): AuthUser
    suspend fun signUpWithEmail(email: String, password: String): AuthUser
    suspend fun sendPasswordReset(email: String)
    fun phoneCredential(verificationId: String, code: String): AuthCredential
}

class AuthRepository(private val auth: FirebaseAuth) : IdTokenProvider, SignInAuth, SessionAuth {

    val currentUser: AuthUser? get() = auth.currentUser?.toAuthUser()

    override val authState: Flow<AuthUser?> = auth.authStateChanged.map { it?.toAuthUser() }

    /**
     * Name the sign-in provider handed over outside the Firebase user. Apple shares it only once,
     * so it's kept here to prefill onboarding.
     */
    var displayNameHint: String? = null
        private set

    override suspend fun signIn(credential: AuthCredential, displayNameHint: String?): AuthUser {
        this.displayNameHint = displayNameHint
        return checkNotNull(auth.signInWithCredential(credential).user) { "Sign-in returned no user" }.toAuthUser()
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthUser {
        displayNameHint = null
        return checkNotNull(auth.signInWithEmailAndPassword(email, password).user) { "Sign-in returned no user" }.toAuthUser()
    }

    /** Creates an email account and signs into it. Addresses aren't verified for now. */
    override suspend fun signUpWithEmail(email: String, password: String): AuthUser {
        displayNameHint = null
        return checkNotNull(auth.createUserWithEmailAndPassword(email, password).user) { "Sign-up returned no user" }.toAuthUser()
    }

    /**
     * Emails a link to set a new password. An address with no account is treated as sent, so the form never
     * tells a stranger which emails have accounts (Firebase does the same with enumeration protection on).
     */
    override suspend fun sendPasswordReset(email: String) {
        try {
            auth.sendPasswordResetEmail(email)
        } catch (e: FirebaseAuthInvalidUserException) {
            // No account for this email.
        }
    }

    /** Builds the credential for an SMS code sent by [com.harsh.desicrics.auth.PhoneVerifier]. */
    override fun phoneCredential(verificationId: String, code: String): AuthCredential =
        PhoneAuthProvider(auth).credential(verificationId, code)

    /** Firebase ID token the DesiCrics server uses to identify the user. */
    override suspend fun idToken(forceRefresh: Boolean): String? = auth.currentUser?.getIdToken(forceRefresh)

    override suspend fun signOut() = auth.signOut()

    /**
     * Deletes the Firebase account after the server has cleared the user's data. Firebase refuses if the
     * sign-in is old, but the server only clears the data of an old sign-in when it can delete the login
     * itself, so the caller just signs out then.
     */
    override suspend fun deleteFirebaseUser(): Boolean = try {
        auth.currentUser?.delete()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /**
     * Firebase reports missing fields as empty strings on some sign-in methods (a Google account has phone
     * ""), so blanks count as missing. Otherwise a Google user's "verified" empty phone blocks onboarding.
     */
    private fun FirebaseUser.toAuthUser() = AuthUser(
        uid = uid,
        displayName = displayName?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() },
        phone = phoneNumber?.takeIf { it.isNotBlank() },
        photoUrl = photoURL?.takeIf { it.isNotBlank() },
    )
}
