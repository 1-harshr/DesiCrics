package com.harsh.desicrics.auth

import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.FirebaseTooManyRequestsException
import dev.gitlive.firebase.auth.FirebaseAuthException
import dev.gitlive.firebase.auth.FirebaseAuthWeakPasswordException
import dev.gitlive.firebase.auth.FirebaseAuthUserCollisionException
import dev.gitlive.firebase.auth.code

/** Thrown when a sign-in method isn't configured for this build yet (e.g. no Google web client ID). */
class SignInNotConfiguredException(message: String) : IllegalStateException(message)

/** Everything that can go wrong while signing in. The UI picks the text for each one. */
enum class SignInError {
    PHONE_INVALID,
    CODE_INCOMPLETE,
    OFFLINE,
    TOO_MANY_ATTEMPTS,
    ACCOUNT_EXISTS,
    SMS_REGION,
    SMS_BILLING,
    METHOD_DISABLED,
    ACCOUNT_DISABLED,
    CODE_WRONG,
    CODE_EXPIRED,
    SMS_QUOTA,
    EMAIL_INVALID,
    PASSWORD_TOO_SHORT,
    /** A new password starting or ending with a space, easy to type by accident and then never again (#266). */
    PASSWORD_EDGE_SPACE,
    WRONG_EMAIL_OR_PASSWORD,
    EMAIL_IN_USE,
    UNKNOWN,
    ;

    /** Shown on the field it's about rather than in the banner under the form. */
    val isFieldError: Boolean get() = this == PHONE_INVALID || this == EMAIL_INVALID || this == PASSWORD_TOO_SHORT || this == PASSWORD_EDGE_SPACE
}

/** Classifies a Firebase Auth failure so a player gets something they can act on. */
fun Throwable.toSignInError(): SignInError {
    val raw = message.orEmpty()
    val code = (this as? FirebaseAuthException)?.code.orEmpty()
    return when {
        this is FirebaseNetworkException -> SignInError.OFFLINE
        this is FirebaseTooManyRequestsException -> SignInError.TOO_MANY_ATTEMPTS
        // Before the generic collision: signing up with an email that already has an account, Google included.
        code == "ERROR_EMAIL_ALREADY_IN_USE" -> SignInError.EMAIL_IN_USE
        this is FirebaseAuthUserCollisionException -> SignInError.ACCOUNT_EXISTS
        this is FirebaseAuthWeakPasswordException -> SignInError.PASSWORD_TOO_SHORT
        this is SignInNotConfiguredException -> SignInError.METHOD_DISABLED
        // New Firebase projects allow SMS to no regions until one is added under Auth → Settings → SMS region policy.
        "region enabled" in raw -> SignInError.SMS_REGION
        "BILLING_NOT_ENABLED" in raw -> SignInError.SMS_BILLING
        // CONFIGURATION_NOT_FOUND: Authentication was never set up for the Firebase project in google-services.json.
        code == "ERROR_OPERATION_NOT_ALLOWED" || "OPERATION_NOT_ALLOWED" in raw || "CONFIGURATION_NOT_FOUND" in raw ->
            SignInError.METHOD_DISABLED
        code == "ERROR_USER_DISABLED" -> SignInError.ACCOUNT_DISABLED
        code == "ERROR_INVALID_PHONE_NUMBER" -> SignInError.PHONE_INVALID
        code == "ERROR_INVALID_VERIFICATION_CODE" -> SignInError.CODE_WRONG
        code == "ERROR_SESSION_EXPIRED" -> SignInError.CODE_EXPIRED
        code == "ERROR_QUOTA_EXCEEDED" -> SignInError.SMS_QUOTA
        code == "ERROR_INVALID_EMAIL" -> SignInError.EMAIL_INVALID
        // With email enumeration protection on, a missing account and a wrong password both come back as
        // INVALID_CREDENTIAL, so they share one message.
        code == "ERROR_INVALID_CREDENTIAL" || code == "ERROR_WRONG_PASSWORD" || code == "ERROR_USER_NOT_FOUND" ||
            "INVALID_LOGIN_CREDENTIALS" in raw -> SignInError.WRONG_EMAIL_OR_PASSWORD
        else -> SignInError.UNKNOWN
    }
}
