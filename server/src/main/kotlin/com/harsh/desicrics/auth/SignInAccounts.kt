package com.harsh.desicrics.auth

import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.AuthErrorCode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream

/** Firebase logins (email, phone or Google), which the server can delete when it has admin access. */
interface SignInAccounts {
    /** False without a service account: then only the app can delete a login, and only after a recent sign-in. */
    val canDelete: Boolean

    /** Deletes the login, so the same email, phone or Google account starts a new account next time. */
    suspend fun delete(uid: String)

    companion object {
        val None = object : SignInAccounts {
            override val canDelete = false
            override suspend fun delete(uid: String) = Unit
        }
    }
}

/** Through the Firebase Admin SDK. */
class FirebaseSignInAccounts(app: FirebaseApp) : SignInAccounts {
    private val auth = FirebaseAuth.getInstance(app)

    override val canDelete = true

    override suspend fun delete(uid: String) = withContext(Dispatchers.IO) {
        try {
            auth.deleteUser(uid)
        } catch (e: FirebaseAuthException) {
            // Already gone (the app may have deleted it first) is what we wanted.
            if (e.authErrorCode != AuthErrorCode.USER_NOT_FOUND) throw e
        }
    }
}

/** The one Firebase Admin app, for push and deleting logins, with the service account key at [serviceAccountPath]. */
@Synchronized
fun firebaseAdminApp(serviceAccountPath: String, projectId: String): FirebaseApp =
    FirebaseApp.getApps().firstOrNull { it.name == ADMIN_APP } ?: FirebaseApp.initializeApp(
        FirebaseOptions.builder()
            .setCredentials(FileInputStream(serviceAccountPath).use { GoogleCredentials.fromStream(it) })
            .setProjectId(projectId)
            .build(),
        ADMIN_APP,
    )

private const val ADMIN_APP = "desicrics-admin"
