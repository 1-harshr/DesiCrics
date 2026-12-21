package com.harsh.desicrics

import com.harsh.desicrics.data.PushTokens
import com.harsh.desicrics.data.SessionAuth
import com.harsh.desicrics.data.SignOut
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

/** Signing out stops this phone getting the account's notifications (#182). */
class SignOutTest {

    private val steps = CopyOnWriteArrayList<String>()

    private val auth = object : SessionAuth {
        override suspend fun signOut() { steps += "sign out" }
        override suspend fun deleteFirebaseUser(): Boolean { steps += "delete login"; return false }
    }

    private fun push(token: String? = "device-1") = object : PushTokens {
        override suspend fun current(): String? = token
        override suspend fun forget() { steps += "forget token" }
    }

    @Test
    fun theServerForgetsThePhoneBeforeFirebaseSignsOut() = runTest {
        SignOut(auth, { steps += "remove $it" }, push()).signOut()
        assertEquals(listOf("remove device-1", "sign out", "forget token"), steps)
    }

    @Test
    fun noConnectionStillSignsOut() = runTest {
        val offline = SignOut(auth, { error("No connection") }, push())
        offline.signOut()
        assertEquals(listOf("sign out", "forget token"), steps)
    }

    @Test
    fun aServerThatNeverAnswersDoesNotHoldUpSigningOut() = runTest {
        SignOut(auth, { awaitCancellation() }, push()).signOut()
        assertEquals(listOf("sign out", "forget token"), steps)
    }

    @Test
    fun withoutPushItJustSignsOut() = runTest {
        SignOut(auth, { steps += "remove $it" }, push(token = null)).signOut()
        assertEquals(listOf("sign out", "forget token"), steps)
    }

    @Test
    fun afterDeletingTheAccountTheLoginAndTokenGoToo() = runTest {
        SignOut(auth, { steps += "remove $it" }, push()).afterAccountDeleted()
        // The server already dropped the account's tokens, and a refused login delete still signs out.
        assertEquals(listOf("delete login", "sign out", "forget token"), steps)
    }
}
