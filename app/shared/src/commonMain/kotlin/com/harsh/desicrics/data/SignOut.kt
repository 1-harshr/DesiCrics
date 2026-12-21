package com.harsh.desicrics.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** This phone's push token, kept apart from the screens so signing out can be tested without Firebase. */
interface PushTokens {
    /** The token the server sends this phone's notifications to, or null if push isn't set up. */
    suspend fun current(): String?

    /** Throws the token away; the phone gets a new one when the next account registers. */
    suspend fun forget()

    companion object {
        /** For platforms without push. */
        val None = object : PushTokens {
            override suspend fun current(): String? = null
            override suspend fun forget() = Unit
        }
    }
}

/** The Firebase side of leaving an account. */
interface SessionAuth {
    suspend fun signOut()

    /** Deletes the Firebase login; false if Firebase refused (or the server already deleted it). */
    suspend fun deleteFirebaseUser(): Boolean
}

/**
 * Leaving an account on this phone, so it stops getting that account's notifications (#182): the server
 * forgets the push token while the user can still prove who they are, then Firebase signs out, then the
 * token itself is thrown away. The token goes last because Firebase may hand out a new one straight away,
 * and with nobody signed in by then the app doesn't register it. Each push step gives up after
 * [stepTimeoutMs], so a phone with no connection still signs out at once.
 */
class SignOut(
    private val auth: SessionAuth,
    private val removeToken: suspend (String) -> Unit,
    private val push: PushTokens,
    private val stepTimeoutMs: Long = 3_000,
) {
    suspend fun signOut() {
        val token = bestEffort { push.current() }
        if (token != null) bestEffort { removeToken(token) }
        auth.signOut()
        bestEffort { push.forget() }
    }

    /**
     * After the server deleted the account, which also dropped its push tokens: the Firebase login goes too
     * (the server deletes it itself when it can, so a refusal here is fine), then the user is signed out.
     */
    suspend fun afterAccountDeleted() {
        auth.deleteFirebaseUser()
        auth.signOut()
        bestEffort { push.forget() }
    }

    private suspend fun <T> bestEffort(block: suspend () -> T): T? = try {
        withTimeoutOrNull(stepTimeoutMs) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
